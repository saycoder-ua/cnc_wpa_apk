/**
 * Conflict-free localStorage offline sync engine for CNC Plus WPA PWA.
 * Mirrors SyncMergeEngine.kt semantics 1:1 so downtimes, defects, and timesheets
 * converge commutatively (merge(A, B) === merge(B, A)) upon reconnect.
 */
(function (root) {
  'use strict';

  const STATE_KEY = 'cnc_wpa_state_v1';
  const OUTBOX_KEY = 'cnc_wpa_outbox_v1';
  const META_KEY = 'cnc_wpa_meta_v1';
  const MAX_OUTBOX_ITEMS = 500;
  const REQUEST_TIMEOUT_MS = 10000;

  function emptySnapshot() {
    return {
      machines: [],
      downtimes: [],
      defects: [],
      sosAlerts: [],
      employees: [],
      shiftTemplates: [],
      timesheets: [],
      registrations: [],
      auditLogs: [],
      productionOrders: [],
      shiftHandovers: [],
      inventoryItems: [],
      inventoryMovements: [],
      shiftChecklists: [],
      qualityInspections: [],
      maintenanceTasks: [],
      techCards: [],
    };
  }

  function randomId() {
    if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
      return crypto.randomUUID();
    }
    return 'pwa-' + Date.now() + '-' + Math.random().toString(16).slice(2, 10);
  }

  function safeStorageGet(storage, key, fallback) {
    if (!storage) return fallback;
    try {
      const raw = storage.getItem(key);
      if (!raw) return fallback;
      return JSON.parse(raw);
    } catch (_err) {
      try { storage.removeItem(key); } catch (_e) {}
      return fallback;
    }
  }

  function safeStorageSet(storage, key, value) {
    if (!storage) return { ok: false, error: 'localStorage unavailable' };
    try {
      storage.setItem(key, JSON.stringify(value));
      return { ok: true };
    } catch (err) {
      return { ok: false, error: err && err.message ? err.message : 'Storage quota exceeded' };
    }
  }

  function normalizeSnapshot(input) {
    const base = emptySnapshot();
    if (!input || typeof input !== 'object') return base;
    for (const k of Object.keys(base)) {
      base[k] = Array.isArray(input[k]) ? input[k].slice() : [];
    }
    return base;
  }

  function nonBlank(val) {
    return typeof val === 'string' && val.trim().length > 0 ? val : '';
  }

  function shouldAcceptRemote(lVer, lUpd, rVer, rUpd, lTie, rTie) {
    const lv = Number(lVer) || 0;
    const rv = Number(rVer) || 0;
    const lu = Number(lUpd) || 0;
    const ru = Number(rUpd) || 0;
    if (ru > lu) return true;
    if (ru < lu) return false;
    if (rv > lv) return true;
    if (rv < lv) return false;
    return String(rTie || '') > String(lTie || '');
  }

  function mergeSingleDowntime(local, remote) {
    const lClosed = local.endedAt !== null && local.endedAt !== undefined;
    const rClosed = remote.endedAt !== null && remote.endedAt !== undefined;
    let winner = local;
    if (rClosed && !lClosed) {
      winner = remote;
    } else if (lClosed && !rClosed) {
      winner = local;
    } else if (lClosed && rClosed) {
      const lEnd = Number(local.endedAt) || 0;
      const rEnd = Number(remote.endedAt) || 0;
      const lDur = Number(local.durationSec) || 0;
      const rDur = Number(remote.durationSec) || 0;
      if (rEnd > lEnd) winner = remote;
      else if (rEnd < lEnd) winner = local;
      else if (rDur > lDur) winner = remote;
      else if (rDur < lDur) winner = local;
      else {
        const lt = (local.reasonLabel || '') + '|' + (local.note || '');
        const rt = (remote.reasonLabel || '') + '|' + (remote.note || '');
        winner = rt > lt ? remote : local;
      }
    } else {
      const lStart = Number(local.startedAt) || 0;
      const rStart = Number(remote.startedAt) || 0;
      if (rStart < lStart) winner = remote;
      else if (rStart > lStart) winner = local;
      else {
        const lt = (local.reasonLabel || '') + '|' + (local.note || '');
        const rt = (remote.reasonLabel || '') + '|' + (remote.note || '');
        winner = rt > lt ? remote : local;
      }
    }
    const other = winner === remote ? local : remote;
    return Object.assign({}, winner, {
      note: nonBlank(winner.note) || other.note || '',
      operatorName: nonBlank(winner.operatorName) || other.operatorName || '',
      operatorId: winner.operatorId != null ? winner.operatorId : (other.operatorId != null ? other.operatorId : null),
    });
  }

  function mergeSingleDefect(local, remote) {
    const lc = Number(local.createdAt) || 0;
    const rc = Number(remote.createdAt) || 0;
    const lq = Number(local.qty) || 0;
    const rq = Number(remote.qty) || 0;
    let winner = local;
    if (rc > lc) winner = remote;
    else if (rc < lc) winner = local;
    else if (rq > lq) winner = remote;
    else if (rq < lq) winner = local;
    else {
      const lt = (local.reason || '') + '|' + (local.note || '');
      const rt = (remote.reason || '') + '|' + (remote.note || '');
      winner = rt > lt ? remote : local;
    }
    const other = winner === remote ? local : remote;
    return Object.assign({}, winner, {
      note: nonBlank(winner.note) || other.note || '',
      operationName: nonBlank(winner.operationName) || other.operationName || '',
      toolRef: nonBlank(winner.toolRef) || other.toolRef || '',
      photoPath: nonBlank(winner.photoPath) || other.photoPath || '',
      operatorName: nonBlank(winner.operatorName) || other.operatorName || '',
      operatorId: winner.operatorId != null ? winner.operatorId : (other.operatorId != null ? other.operatorId : null),
    });
  }

  function mergeSingleTimesheet(local, remote) {
    const lTie = (local.updatedByDeviceId || '') + '|' + (local.actualHours || 0) + '|' + (local.overtimeHours || 0) + '|' + (local.bonusAmount || 0) + '|' + (local.penaltyAmount || 0) + '|' + (local.note || '');
    const rTie = (remote.updatedByDeviceId || '') + '|' + (remote.actualHours || 0) + '|' + (remote.overtimeHours || 0) + '|' + (remote.bonusAmount || 0) + '|' + (remote.penaltyAmount || 0) + '|' + (remote.note || '');
    const winner = shouldAcceptRemote(local.version, local.updatedAt, remote.version, remote.updatedAt, lTie, rTie) ? remote : local;
    const other = winner === remote ? local : remote;
    return Object.assign({}, winner, {
      note: nonBlank(winner.note) || other.note || '',
    });
  }

  function sosRank(status) {
    if (status === 'RESOLVED') return 2;
    if (status === 'ACCEPTED') return 1;
    return 0;
  }

  function mergeLwwList(localList, remoteList, tieFn, stats) {
    const map = new Map();
    for (const item of localList) {
      if (item && item.id) map.set(item.id, item);
    }
    let mergedCount = 0;
    for (const r of remoteList) {
      if (!r || !r.id) continue;
      const l = map.get(r.id);
      if (!l) {
        map.set(r.id, r);
        mergedCount++;
      } else if (shouldAcceptRemote(l.version, l.updatedAt, r.version, r.updatedAt, tieFn(l), tieFn(r))) {
        if (JSON.stringify(l) !== JSON.stringify(r)) stats.conflictsResolved++;
        map.set(r.id, r);
        mergedCount++;
      }
    }
    return { list: Array.from(map.values()), mergedCount };
  }

  function mergeDedupList(localList, remoteList) {
    const map = new Map();
    for (const item of localList) {
      if (item && item.id) map.set(item.id, item);
    }
    let added = 0;
    for (const r of remoteList) {
      if (!r || !r.id) continue;
      if (!map.has(r.id)) {
        map.set(r.id, r);
        added++;
      }
    }
    return { list: Array.from(map.values()), added };
  }

  function mergeSnapshots(localInput, remoteInput) {
    const local = normalizeSnapshot(localInput);
    const remote = normalizeSnapshot(remoteInput);
    const stats = {
      downtimesMerged: 0,
      defectsMerged: 0,
      timesheetsMerged: 0,
      eventsAdded: 0,
      conflictsResolved: 0,
    };

    const machinesRes = mergeLwwList(
      local.machines,
      remote.machines,
      (m) => (m.updatedByDeviceId || '') + '|' + (m.status || '') + '|' + (m.completedQty || 0) + '|' + (m.scrapQty || 0),
      stats
    );

    const ordersRes = mergeLwwList(
      local.productionOrders,
      remote.productionOrders,
      (o) => (o.status || '') + '|' + (o.completedQty || 0) + '|' + (o.priority || 0),
      stats
    );

    const invRes = mergeLwwList(
      local.inventoryItems,
      remote.inventoryItems,
      (i) => (i.quantity || 0) + '|' + (i.location || '') + '|' + (i.name || ''),
      stats
    );

    const maintRes = mergeLwwList(
      local.maintenanceTasks,
      remote.maintenanceTasks,
      (m) => (m.lastDoneAt || 0) + '|' + (m.lastDoneMotoHours || 0) + '|' + (m.title || ''),
      stats
    );

    const techRes = mergeLwwList(
      local.techCards,
      remote.techCards,
      (t) => (t.programVersion || '') + '|' + (t.isActiveVersion ? 1 : 0) + '|' + (t.partCode || ''),
      stats
    );

    // Timesheets
    const tsMap = new Map();
    for (const item of local.timesheets) {
      if (item && item.id) tsMap.set(item.id, item);
    }
    for (const r of remote.timesheets) {
      if (!r || !r.id) continue;
      const l = tsMap.get(r.id);
      if (!l) {
        tsMap.set(r.id, r);
        stats.timesheetsMerged++;
      } else {
        const merged = mergeSingleTimesheet(l, r);
        if (JSON.stringify(merged) !== JSON.stringify(l)) {
          stats.timesheetsMerged++;
          stats.conflictsResolved++;
        }
        tsMap.set(r.id, merged);
      }
    }

    // Downtimes
    const dtMap = new Map();
    for (const item of local.downtimes) {
      if (item && item.id) dtMap.set(item.id, item);
    }
    for (const r of remote.downtimes) {
      if (!r || !r.id) continue;
      const l = dtMap.get(r.id);
      if (!l) {
        dtMap.set(r.id, r);
        stats.downtimesMerged++;
        stats.eventsAdded++;
      } else {
        const merged = mergeSingleDowntime(l, r);
        if (JSON.stringify(merged) !== JSON.stringify(l)) {
          stats.downtimesMerged++;
          stats.conflictsResolved++;
        }
        dtMap.set(r.id, merged);
      }
    }

    // Defects
    const dfMap = new Map();
    for (const item of local.defects) {
      if (item && item.id) dfMap.set(item.id, item);
    }
    for (const r of remote.defects) {
      if (!r || !r.id) continue;
      const l = dfMap.get(r.id);
      if (!l) {
        dfMap.set(r.id, r);
        stats.defectsMerged++;
        stats.eventsAdded++;
      } else {
        const merged = mergeSingleDefect(l, r);
        if (JSON.stringify(merged) !== JSON.stringify(l)) {
          stats.defectsMerged++;
          stats.conflictsResolved++;
        }
        dfMap.set(r.id, merged);
      }
    }

    // SOS alerts (monotonic OPEN -> ACCEPTED -> RESOLVED)
    const sosMap = new Map();
    for (const item of local.sosAlerts) {
      if (item && item.id) sosMap.set(item.id, item);
    }
    for (const r of remote.sosAlerts) {
      if (!r || !r.id) continue;
      const l = sosMap.get(r.id);
      if (!l) {
        sosMap.set(r.id, r);
        stats.eventsAdded++;
      } else if (sosRank(r.status) > sosRank(l.status)) {
        sosMap.set(r.id, r);
        stats.conflictsResolved++;
      }
    }

    // Employees
    const empRes = mergeLwwList(
      local.employees,
      remote.employees,
      (e) => (e.fullName || '') + '|' + (e.role || '') + '|' + (e.shiftType || ''),
      stats
    );

    const snapshot = {
      machines: machinesRes.list.sort((a, b) => String(a.code || '').localeCompare(String(b.code || ''))),
      downtimes: Array.from(dtMap.values()).sort((a, b) => (Number(b.startedAt) || 0) - (Number(a.startedAt) || 0)),
      defects: Array.from(dfMap.values()).sort((a, b) => (Number(b.createdAt) || 0) - (Number(a.createdAt) || 0)),
      sosAlerts: Array.from(sosMap.values()).sort((a, b) => (Number(b.createdAt) || 0) - (Number(a.createdAt) || 0)),
      employees: empRes.list.sort((a, b) => String(a.fullName || '').localeCompare(String(b.fullName || ''))),
      shiftTemplates: mergeDedupList(local.shiftTemplates, remote.shiftTemplates).list,
      timesheets: Array.from(tsMap.values()).sort((a, b) => String(b.dateIso || '').localeCompare(String(a.dateIso || ''))),
      registrations: mergeDedupList(local.registrations, remote.registrations).list,
      auditLogs: mergeDedupList(local.auditLogs, remote.auditLogs).list,
      productionOrders: ordersRes.list,
      shiftHandovers: mergeDedupList(local.shiftHandovers, remote.shiftHandovers).list,
      inventoryItems: invRes.list,
      inventoryMovements: mergeDedupList(local.inventoryMovements, remote.inventoryMovements).list,
      shiftChecklists: mergeDedupList(local.shiftChecklists, remote.shiftChecklists).list,
      qualityInspections: mergeDedupList(local.qualityInspections, remote.qualityInspections).list,
      maintenanceTasks: maintRes.list,
      techCards: techRes.list,
    };

    return { snapshot, stats };
  }

  function createSyncStore(options) {
    const opts = options || {};
    const storage = opts.storage || (typeof window !== 'undefined' ? window.localStorage : null);
    const fetchImpl = opts.fetchImpl || (typeof fetch !== 'undefined' ? fetch.bind(window) : null);

    let syncInFlight = false;
    let backoffMs = 0;

    function loadMeta() {
      const m = safeStorageGet(storage, META_KEY, {});
      return {
        serverUrl: typeof m.serverUrl === 'string' ? m.serverUrl : '',
        accessKey: typeof m.accessKey === 'string' ? m.accessKey : '',
        deviceId: typeof m.deviceId === 'string' && m.deviceId ? m.deviceId : 'pwa-' + randomId().slice(0, 8),
        lastSyncAt: Number(m.lastSyncAt) || 0,
      };
    }

    function saveMeta(patch) {
      const next = Object.assign(loadMeta(), patch || {});
      safeStorageSet(storage, META_KEY, next);
      return next;
    }

    function loadState() {
      return normalizeSnapshot(safeStorageGet(storage, STATE_KEY, emptySnapshot()));
    }

    function saveState(snapshot) {
      return safeStorageSet(storage, STATE_KEY, normalizeSnapshot(snapshot));
    }

    function loadOutbox() {
      const arr = safeStorageGet(storage, OUTBOX_KEY, []);
      return Array.isArray(arr) ? arr : [];
    }

    function saveOutbox(items) {
      const bounded = items.slice().sort((a, b) => (Number(b.updatedAt) || 0) - (Number(a.updatedAt) || 0)).slice(0, MAX_OUTBOX_ITEMS);
      return safeStorageSet(storage, OUTBOX_KEY, bounded);
    }

    function enqueueMutation(entityType, entityId, updatedAt, version) {
      const meta = loadMeta();
      const id = entityType + ':' + entityId;
      const list = loadOutbox().filter((m) => m.id !== id);
      list.unshift({
        id,
        entityType,
        entityId,
        updatedAt: Number(updatedAt) || Date.now(),
        version: Number(version) || 1,
        deviceId: meta.deviceId,
      });
      saveOutbox(list);
      return list.length;
    }

    function recordDowntime(input) {
      const state = loadState();
      const now = Date.now();
      const entry = {
        id: input.id || randomId(),
        machineId: input.machineId || input.machineCode || 'unknown',
        machineCode: input.machineCode || 'ЧПУ',
        reasonCode: Number(input.reasonCode) || 11,
        reasonLabel: input.reasonLabel || 'Простой',
        note: String(input.note || '').trim(),
        startedAt: Number(input.startedAt) || now,
        endedAt: input.endedAt != null ? Number(input.endedAt) : null,
        durationSec: Number(input.durationSec) || 0,
        operatorId: input.operatorId || null,
        operatorName: String(input.operatorName || '').trim(),
      };
      const idx = state.downtimes.findIndex((d) => d.id === entry.id);
      if (idx >= 0) {
        state.downtimes[idx] = mergeSingleDowntime(state.downtimes[idx], entry);
      } else {
        state.downtimes.unshift(entry);
      }
      const saved = saveState(state);
      enqueueMutation('downtime', entry.id, now, entry.endedAt != null ? 2 : 1);
      return { ok: saved.ok, entry, error: saved.error };
    }

    function recordDefect(input) {
      const state = loadState();
      const now = Date.now();
      const entry = {
        id: input.id || randomId(),
        machineId: input.machineId || input.machineCode || 'unknown',
        machineCode: input.machineCode || 'ЧПУ',
        partCode: String(input.partCode || 'Без заказа').trim(),
        qty: Math.max(1, Number(input.qty) || 1),
        reason: String(input.reason || 'Брак').trim(),
        note: String(input.note || '').trim(),
        operatorId: input.operatorId || null,
        operatorName: String(input.operatorName || '').trim(),
        operationName: String(input.operationName || '').trim(),
        toolRef: String(input.toolRef || '').trim(),
        photoPath: String(input.photoPath || '').trim(),
        createdAt: Number(input.createdAt) || now,
      };
      const idx = state.defects.findIndex((d) => d.id === entry.id);
      if (idx >= 0) {
        state.defects[idx] = mergeSingleDefect(state.defects[idx], entry);
      } else {
        state.defects.unshift(entry);
      }
      const saved = saveState(state);
      enqueueMutation('defect', entry.id, now, 1);
      return { ok: saved.ok, entry, error: saved.error };
    }

    function recordTimesheet(input) {
      const state = loadState();
      const meta = loadMeta();
      const now = Date.now();
      const employeeId = String(input.employeeId || '').trim();
      const dateIso = String(input.dateIso || '').trim();
      const id = input.id || (employeeId + '_' + dateIso);
      const prev = state.timesheets.find((t) => t.id === id);
      const entry = {
        id,
        employeeId,
        dateIso,
        shiftTemplateId: String(input.shiftTemplateId || 'custom'),
        shiftLabel: String(input.shiftLabel || 'Д12'),
        plannedHours: Math.max(0, Number(input.plannedHours) || Number(input.actualHours) || 0),
        actualHours: Math.min(24, Math.max(0, Number(input.actualHours) || 0)),
        overtimeHours: Math.min(16, Math.max(0, Number(input.overtimeHours) || 0)),
        nightHours: Math.min(24, Math.max(0, Number(input.nightHours) || 0)),
        multiplier: Math.max(0.5, Number(input.multiplier) || 1.0),
        bonusAmount: Math.max(0, Number(input.bonusAmount) || 0),
        penaltyAmount: Math.max(0, Number(input.penaltyAmount) || 0),
        note: String(input.note || '').trim(),
        updatedAt: now,
        updatedByDeviceId: meta.deviceId,
        version: (prev ? (Number(prev.version) || 0) : 0) + 1,
      };
      const merged = prev ? mergeSingleTimesheet(prev, entry) : entry;
      const idx = state.timesheets.findIndex((t) => t.id === id);
      if (idx >= 0) state.timesheets[idx] = merged;
      else state.timesheets.unshift(merged);
      const saved = saveState(state);
      enqueueMutation('timesheet', entry.id, entry.updatedAt, entry.version);
      return { ok: saved.ok, entry: merged, error: saved.error };
    }

    async function syncWithServer() {
      if (syncInFlight) return { ok: false, reason: 'already_syncing' };
      const meta = loadMeta();
      const baseUrl = (meta.serverUrl || (typeof window !== 'undefined' && window.location ? window.location.origin : '')).replace(/\/+$/, '');
      if (!baseUrl) return { ok: false, reason: 'no_server_url' };
      if (!meta.accessKey) return { ok: false, reason: 'no_access_key' };
      if (!fetchImpl) return { ok: false, reason: 'no_fetch' };

      syncInFlight = true;
      const started = Date.now();
      const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
      const timer = controller ? setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS) : null;
      try {
        const local = loadState();
        const res = await fetchImpl(baseUrl + '/api/sync', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'x-key': meta.accessKey,
          },
          body: JSON.stringify({
            deviceId: meta.deviceId,
            timestamp: started,
            state: local,
          }),
          signal: controller ? controller.signal : undefined,
        });
        if (!res.ok) {
          throw new Error('HTTP ' + res.status);
        }
        const payload = await res.json();
        const remote = payload && payload.state ? payload.state : payload;
        const mergedResult = mergeSnapshots(local, remote);
        saveState(mergedResult.snapshot);
        const remaining = loadOutbox().filter((m) => (Number(m.updatedAt) || 0) > started);
        saveOutbox(remaining);
        saveMeta({ lastSyncAt: Date.now() });
        backoffMs = 0;
        return {
          ok: true,
          stats: mergedResult.stats,
          pendingCount: remaining.length,
        };
      } catch (err) {
        backoffMs = backoffMs ? Math.min(backoffMs * 2, 60000) : 2000;
        return {
          ok: false,
          reason: err && err.message ? err.message : 'network_error',
          retryInMs: backoffMs,
        };
      } finally {
        if (timer) clearTimeout(timer);
        syncInFlight = false;
      }
    }

    return {
      STATE_KEY,
      OUTBOX_KEY,
      META_KEY,
      loadMeta,
      saveMeta,
      loadState,
      saveState,
      loadOutbox,
      enqueueMutation,
      recordDowntime,
      recordDefect,
      recordTimesheet,
      syncWithServer,
      mergeSnapshots,
    };
  }

  const api = {
    STATE_KEY,
    OUTBOX_KEY,
    META_KEY,
    emptySnapshot,
    mergeSingleDowntime,
    mergeSingleDefect,
    mergeSingleTimesheet,
    mergeSnapshots,
    createSyncStore,
  };

  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  root.CncWpaSync = api;
})(typeof globalThis !== 'undefined' ? globalThis : window);
