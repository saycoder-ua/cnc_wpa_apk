package com.example.sync

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class OfflineMutation(
  val id: String,
  val entityType: String,
  val entityId: String,
  val updatedAt: Long,
  val version: Long,
  val deviceId: String,
  val createdAt: Long = updatedAt,
)

/**
 * Persistent crash-safe offline mutation journal backed by SharedPreferences JSON.
 * Serves as the Android APK counterpart to the PWA `localStorage` outbox (`cnc_wpa_outbox_v1`),
 * ensuring downtimes, defects, and timesheet edits remain tracked across restarts until synced.
 */
class OfflineSyncQueueStore(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val lock = Any()

  private val _pendingCount = MutableStateFlow(loadInternal().size)
  val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

  private val _items = MutableStateFlow(loadInternal())
  val items: StateFlow<List<OfflineMutation>> = _items.asStateFlow()

  fun enqueue(
    entityType: String,
    entityId: String,
    updatedAt: Long,
    version: Long,
    deviceId: String,
  ) {
    val cleanId = "${entityType}:${entityId}"
    val mutation =
      OfflineMutation(
        id = cleanId,
        entityType = entityType,
        entityId = entityId,
        updatedAt = updatedAt,
        version = version,
        deviceId = deviceId,
        createdAt = updatedAt,
      )
    synchronized(lock) {
      val map = loadInternal().associateBy { it.id }.toMutableMap()
      val prev = map[cleanId]
      if (prev == null || mutation.updatedAt >= prev.updatedAt || mutation.version >= prev.version) {
        map[cleanId] = mutation
      }
      val bounded =
        map.values
          .sortedByDescending { it.updatedAt }
          .take(MAX_QUEUE_ITEMS)
      saveInternal(bounded)
      _items.value = bounded
      _pendingCount.value = bounded.size
    }
  }

  fun listPending(): List<OfflineMutation> = synchronized(lock) { loadInternal() }

  /**
   * Removes queued entries whose version/timestamp is covered by the completed sync timestamp.
   */
  fun markSyncedUpTo(syncStartedAtMillis: Long) {
    synchronized(lock) {
      val remaining = loadInternal().filter { it.updatedAt > syncStartedAtMillis }
      saveInternal(remaining)
      _items.value = remaining
      _pendingCount.value = remaining.size
    }
  }

  fun markSyncedIds(ids: Set<String>) {
    if (ids.isEmpty()) return
    synchronized(lock) {
      val remaining = loadInternal().filterNot { ids.contains(it.id) || ids.contains(it.entityId) }
      saveInternal(remaining)
      _items.value = remaining
      _pendingCount.value = remaining.size
    }
  }

  fun clear() {
    synchronized(lock) {
      prefs.edit().remove(KEY_OUTBOX).apply()
      _items.value = emptyList()
      _pendingCount.value = 0
    }
  }

  private fun loadInternal(): List<OfflineMutation> {
    val raw = prefs.getString(KEY_OUTBOX, null).orEmpty()
    if (raw.isBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id")
          val type = o.optString("entityType")
          val entityId = o.optString("entityId")
          if (id.isBlank() || type.isBlank() || entityId.isBlank()) continue
          add(
            OfflineMutation(
              id = id,
              entityType = type,
              entityId = entityId,
              updatedAt = o.optLong("updatedAt", 0L),
              version = o.optLong("version", 1L),
              deviceId = o.optString("deviceId"),
              createdAt = o.optLong("createdAt", 0L),
            )
          )
        }
      }
    }.getOrElse {
      // Recover safely from corrupted JSON without losing app stability
      prefs.edit().remove(KEY_OUTBOX).apply()
      emptyList()
    }
  }

  private fun saveInternal(items: List<OfflineMutation>) {
    val arr = JSONArray()
    for (m in items) {
      arr.put(
        JSONObject()
          .put("id", m.id)
          .put("entityType", m.entityType)
          .put("entityId", m.entityId)
          .put("updatedAt", m.updatedAt)
          .put("version", m.version)
          .put("deviceId", m.deviceId)
          .put("createdAt", m.createdAt)
      )
    }
    prefs.edit().putString(KEY_OUTBOX, arr.toString()).apply()
  }

  companion object {
    private const val PREFS_NAME = "cnc_wpa_offline_sync_v1"
    private const val KEY_OUTBOX = "outbox_json"
    private const val MAX_QUEUE_ITEMS = 500
  }
}
