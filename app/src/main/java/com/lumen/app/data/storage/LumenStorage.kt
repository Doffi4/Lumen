package com.lumen.app.data.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lumen.app.domain.model.QueueId
import com.lumen.app.domain.model.SavedPreset
import com.lumen.app.domain.model.ScheduleSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.lumenDataStore: DataStore<Preferences> by preferencesDataStore(name = "lumen_prefs")

data class UserSettings(
    val selectedQueue: QueueId = QueueId.Q1_1,
    val presets: List<SavedPreset> = emptyList(),
    val islandLeadMinutes: Int = 30,
    val notifyOnScheduleChange: Boolean = true,
    val notifyOnEmergency: Boolean = true,
    val lastNotifiedScheduleHash: String = "",
    val lastNotifiedEmergencyId: Long = 0L,
)

class LumenStorage(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val settings: Flow<UserSettings> = context.lumenDataStore.data.map { prefs ->
        val queue = prefs[KEY_SELECTED_QUEUE]?.let { QueueId.fromLabel(it) } ?: QueueId.Q1_1
        val presetsJson = prefs[KEY_PRESETS]
        val presets = if (presetsJson.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<SavedPreset>>(presetsJson) }.getOrDefault(emptyList())
        }
        UserSettings(
            selectedQueue = queue,
            presets = presets,
            islandLeadMinutes = prefs[KEY_ISLAND_LEAD_MINUTES] ?: 30,
            notifyOnScheduleChange = prefs[KEY_NOTIFY_SCHEDULE] ?: true,
            notifyOnEmergency = prefs[KEY_NOTIFY_EMERGENCY] ?: true,
            lastNotifiedScheduleHash = prefs[KEY_LAST_SCHEDULE_HASH] ?: "",
            lastNotifiedEmergencyId = prefs[KEY_LAST_EMERGENCY_ID] ?: 0L,
        )
    }

    val cachedSnapshot: Flow<ScheduleSnapshot?> = context.lumenDataStore.data.map { prefs ->
        val raw = prefs[KEY_SNAPSHOT_JSON] ?: return@map null
        runCatching { json.decodeFromString<ScheduleSnapshot>(raw) }.getOrNull()
    }

    suspend fun saveSnapshot(snapshot: ScheduleSnapshot) {
        val encoded = json.encodeToString(snapshot)
        context.lumenDataStore.edit { it[KEY_SNAPSHOT_JSON] = encoded }
    }

    suspend fun setSelectedQueue(queue: QueueId) {
        context.lumenDataStore.edit { it[KEY_SELECTED_QUEUE] = queue.label }
    }

    suspend fun savePresets(presets: List<SavedPreset>) {
        context.lumenDataStore.edit { it[KEY_PRESETS] = json.encodeToString(presets) }
    }

    suspend fun setIslandLeadMinutes(minutes: Int) {
        context.lumenDataStore.edit { it[KEY_ISLAND_LEAD_MINUTES] = minutes }
    }

    suspend fun setNotifyOnScheduleChange(enabled: Boolean) {
        context.lumenDataStore.edit { it[KEY_NOTIFY_SCHEDULE] = enabled }
    }

    suspend fun setNotifyOnEmergency(enabled: Boolean) {
        context.lumenDataStore.edit { it[KEY_NOTIFY_EMERGENCY] = enabled }
    }

    suspend fun markScheduleNotified(hash: String) {
        context.lumenDataStore.edit { it[KEY_LAST_SCHEDULE_HASH] = hash }
    }

    suspend fun markEmergencyNotified(messageId: Long) {
        context.lumenDataStore.edit { it[KEY_LAST_EMERGENCY_ID] = messageId }
    }

    companion object {
        private val KEY_SELECTED_QUEUE = stringPreferencesKey("selected_queue")
        private val KEY_PRESETS = stringPreferencesKey("saved_presets")
        private val KEY_ISLAND_LEAD_MINUTES = intPreferencesKey("island_lead_minutes")
        private val KEY_NOTIFY_SCHEDULE = booleanPreferencesKey("notify_schedule")
        private val KEY_NOTIFY_EMERGENCY = booleanPreferencesKey("notify_emergency")
        private val KEY_LAST_SCHEDULE_HASH = stringPreferencesKey("last_schedule_hash")
        private val KEY_LAST_EMERGENCY_ID = longPreferencesKey("last_emergency_id")
        private val KEY_SNAPSHOT_JSON = stringPreferencesKey("snapshot_json")
    }
}
