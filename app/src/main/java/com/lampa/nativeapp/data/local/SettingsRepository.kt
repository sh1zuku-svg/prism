package com.lampa.nativeapp.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.CubAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.lampaDataStore: DataStore<Preferences> by preferencesDataStore(name = "lampa_prefs")

@Serializable
data class LampaBackupPayload(
    val version: Int = 1,
    val settings: AppSettings,
    val plugins: List<String> = emptyList(),
    val bookmarks: List<BackupBookmark> = emptyList(),
    val timelines: List<BackupTimeline> = emptyList()
)

@Serializable
data class BackupBookmark(
    val cardId: Int,
    val bookmarkType: String,
    val mediaType: String,
    val title: String,
    val originalTitle: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseDate: String,
    val voteAverage: Double,
    val source: String,
    val imdbId: String?
)

@Serializable
data class BackupTimeline(
    val timelineKey: String,
    val cardId: Int,
    val mediaType: String,
    val season: Int,
    val episode: Int,
    val positionMs: Long,
    val durationMs: Long,
    val percent: Int
)

class SettingsRepository(
    private val context: Context,
    private val json: Json
) {
    private val keySettings = stringPreferencesKey("app_settings_json")
    private val keyAccount = stringPreferencesKey("cub_account_json")
    private val keyUid = stringPreferencesKey("lampa_uid")
    private val keyMineReactions = stringPreferencesKey("mine_reactions_json")

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO
    )

    val settingsFlow: SharedFlow<AppSettings> = context.lampaDataStore.data
        .map { prefs -> prefs[keySettings] }
        .distinctUntilChanged()
        .map { raw ->
            if (raw.isNullOrBlank()) {
                AppSettings()
            } else {
                runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
            }
        }
        .shareIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            replay = 1
        )

    val accountFlow: SharedFlow<CubAccount> = context.lampaDataStore.data
        .map { prefs -> prefs[keyAccount] }
        .distinctUntilChanged()
        .map { raw ->
            if (raw.isNullOrBlank()) {
                CubAccount()
            } else {
                runCatching { json.decodeFromString<CubAccount>(raw) }.getOrDefault(CubAccount())
            }
        }
        .shareIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            replay = 1
        )

    suspend fun currentSettings(): AppSettings = settingsFlow.first()

    suspend fun currentAccount(): CubAccount = accountFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.lampaDataStore.edit { prefs ->
            val current = prefs[keySettings]?.let {
                runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull()
            } ?: AppSettings()
            val updated = transform(current)
            prefs[keySettings] = json.encodeToString(updated)
        }
    }

    suspend fun saveAccount(account: CubAccount) {
        context.lampaDataStore.edit { prefs ->
            prefs[keyAccount] = json.encodeToString(account)
        }
    }

    suspend fun clearAccount() {
        context.lampaDataStore.edit { prefs ->
            prefs.remove(keyAccount)
        }
    }

    suspend fun getOrCreateUid(): String {
        val prefs = context.lampaDataStore.data.first()
        val existing = prefs[keyUid]
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString().replace("-", "").take(16)
        context.lampaDataStore.edit { it[keyUid] = generated }
        return generated
    }

    suspend fun getVotedReactions(): Map<String, Set<String>> {
        val raw = context.lampaDataStore.data.first()[keyMineReactions] ?: return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, List<String>>>(raw)
                .mapValues { it.value.toSet() }
        }.getOrDefault(emptyMap())
    }

    suspend fun markReactionVoted(mediaKey: String, reactionType: String) {
        context.lampaDataStore.edit { prefs ->
            val current = prefs[keyMineReactions]?.let {
                runCatching { json.decodeFromString<Map<String, List<String>>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            val updatedList = (current[mediaKey].orEmpty() + reactionType).distinct()
            current[mediaKey] = updatedList
            prefs[keyMineReactions] = json.encodeToString(current)
        }
    }
}
