package com.example.sync

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SyncConflictRecord(
  val id: String,
  val timestamp: Long,
  val entityType: String,
  val entityId: String,
  val summary: String,
  val winnerDeviceId: String = "",
  val resolutionRule: String = "LWW",
  val source: String = "SYNC",
)

/**
 * Persistent crash-safe journal of resolved sync conflicts (SharedPreferences JSON).
 * Tracks conflicts merged from both outbound client syncs and incoming LAN/PWA client syncs
 * so operators and admins can audit every automatic resolution in one unified view.
 */
class SyncConflictLogStore(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val lock = Any()

  private val _records = MutableStateFlow(loadInternal())
  val records: StateFlow<List<SyncConflictRecord>> = _records.asStateFlow()

  fun appendAll(newRecords: List<SyncConflictRecord>, source: String = "SYNC") {
    if (newRecords.isEmpty()) return
    synchronized(lock) {
      val existing = loadInternal()
      val tagged = newRecords.map { it.copy(source = source) }
      val merged =
        (tagged + existing)
          .distinctBy { it.id }
          .sortedByDescending { it.timestamp }
          .take(MAX_RECORDS)
      saveInternal(merged)
      _records.value = merged
    }
  }

  fun clear() {
    synchronized(lock) {
      prefs.edit().remove(KEY_CONFLICTS).apply()
      _records.value = emptyList()
    }
  }

  fun countSince(sinceMillis: Long): Int =
    _records.value.count { it.timestamp >= sinceMillis }

  private fun loadInternal(): List<SyncConflictRecord> {
    val raw = prefs.getString(KEY_CONFLICTS, null).orEmpty()
    if (raw.isBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id")
          if (id.isBlank()) continue
          add(
            SyncConflictRecord(
              id = id,
              timestamp = o.optLong("timestamp", 0L),
              entityType = o.optString("entityType"),
              entityId = o.optString("entityId"),
              summary = o.optString("summary"),
              winnerDeviceId = o.optString("winnerDeviceId"),
              resolutionRule = o.optString("resolutionRule", "LWW"),
              source = o.optString("source", "SYNC"),
            )
          )
        }
      }
    }.getOrElse {
      prefs.edit().remove(KEY_CONFLICTS).apply()
      emptyList()
    }
  }

  private fun saveInternal(items: List<SyncConflictRecord>) {
    val arr = JSONArray()
    for (r in items) {
      arr.put(
        JSONObject()
          .put("id", r.id)
          .put("timestamp", r.timestamp)
          .put("entityType", r.entityType)
          .put("entityId", r.entityId)
          .put("summary", r.summary)
          .put("winnerDeviceId", r.winnerDeviceId)
          .put("resolutionRule", r.resolutionRule)
          .put("source", r.source)
      )
    }
    prefs.edit().putString(KEY_CONFLICTS, arr.toString()).apply()
  }

  companion object {
    private const val PREFS_NAME = "cnc_wpa_sync_conflicts_v1"
    private const val KEY_CONFLICTS = "conflicts_json"
    private const val MAX_RECORDS = 150
  }
}
