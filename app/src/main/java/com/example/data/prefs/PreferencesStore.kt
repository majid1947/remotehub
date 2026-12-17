package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ShortcutOption
import com.example.model.TvDevice
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tvRemoteDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tv_remote_prefs"
)

data class UserPreferences(
    val savedTvs: List<TvDevice> = emptyList(),
    val activeTvId: String? = null,
    val hapticsEnabled: Boolean = true,
    val autoReconnect: Boolean = true,
    val leftShortcut: ShortcutOption? = null,
    val rightShortcut: ShortcutOption? = null,
    val adFreeUntilEpochMs: Long = 0L,
    val previewUntilEpochMs: Long = 0L,
    val lastPreviewGrantEpochMs: Long = 0L,
    val onboardingDone: Boolean = false,
    val ratingAsked: Boolean = false,
    val successfulKeyPresses: Long = 0L,
    val volumeButtonsControlTv: Boolean = true
)

class PreferencesStore(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val tvListType = Types.newParameterizedType(List::class.java, TvDevice::class.java)
    private val tvListAdapter = moshi.adapter<List<TvDevice>>(tvListType)

    private object Keys {
        val SAVED_TVS = stringPreferencesKey("saved_tvs_json")
        val ACTIVE_TV_ID = stringPreferencesKey("active_tv_id")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val LEFT_SHORTCUT = stringPreferencesKey("left_shortcut")
        val RIGHT_SHORTCUT = stringPreferencesKey("right_shortcut")
        val AD_FREE_UNTIL_MS = longPreferencesKey("ad_free_until_epoch_ms")
        val PREVIEW_UNTIL_MS = longPreferencesKey("preview_until_epoch_ms")
        val LAST_PREVIEW_GRANT_MS = longPreferencesKey("last_preview_grant_epoch_ms")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val RATING_ASKED = booleanPreferencesKey("rating_asked")
        val SUCCESSFUL_KEY_PRESSES = longPreferencesKey("successful_key_presses")
        val VOLUME_BUTTONS_TV = booleanPreferencesKey("volume_buttons_control_tv")
    }

    val preferencesFlow: Flow<UserPreferences> = context.tvRemoteDataStore.data.map { prefs ->
        val rawJson = prefs[Keys.SAVED_TVS]
        val savedTvs = if (rawJson.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { tvListAdapter.fromJson(rawJson).orEmpty() }.getOrDefault(emptyList())
        }

        UserPreferences(
            savedTvs = savedTvs,
            activeTvId = prefs[Keys.ACTIVE_TV_ID],
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            leftShortcut = prefs[Keys.LEFT_SHORTCUT]?.let { name ->
                ShortcutOption.entries.firstOrNull { it.name == name }
            },
            rightShortcut = prefs[Keys.RIGHT_SHORTCUT]?.let { name ->
                ShortcutOption.entries.firstOrNull { it.name == name }
            },
            adFreeUntilEpochMs = prefs[Keys.AD_FREE_UNTIL_MS] ?: 0L,
            previewUntilEpochMs = prefs[Keys.PREVIEW_UNTIL_MS] ?: 0L,
            lastPreviewGrantEpochMs = prefs[Keys.LAST_PREVIEW_GRANT_MS] ?: 0L,
            onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: false,
            ratingAsked = prefs[Keys.RATING_ASKED] ?: false,
            successfulKeyPresses = prefs[Keys.SUCCESSFUL_KEY_PRESSES] ?: 0L,
            volumeButtonsControlTv = prefs[Keys.VOLUME_BUTTONS_TV] ?: true
        )
    }

    suspend fun saveOrUpdateTv(device: TvDevice, makeActive: Boolean = true) {
        context.tvRemoteDataStore.edit { prefs ->
            val current = parseList(prefs[Keys.SAVED_TVS])
            val updated = (listOf(device) + current.filterNot { it.id == device.id })
                .sortedByDescending { it.lastConnectedEpochMs }
            prefs[Keys.SAVED_TVS] = tvListAdapter.toJson(updated)
            if (makeActive) {
                prefs[Keys.ACTIVE_TV_ID] = device.id
            }
        }
    }

    suspend fun removeTv(tvId: String) {
        context.tvRemoteDataStore.edit { prefs ->
            val updated = parseList(prefs[Keys.SAVED_TVS]).filterNot { it.id == tvId }
            prefs[Keys.SAVED_TVS] = tvListAdapter.toJson(updated)
            if (prefs[Keys.ACTIVE_TV_ID] == tvId) {
                prefs[Keys.ACTIVE_TV_ID] = updated.firstOrNull()?.id ?: ""
                if (updated.isEmpty()) {
                    prefs.remove(Keys.ACTIVE_TV_ID)
                }
            }
        }
    }

    suspend fun setActiveTv(tvId: String) {
        context.tvRemoteDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_TV_ID] = tvId
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.tvRemoteDataStore.edit { prefs ->
            prefs[Keys.HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun setOnboardingDone() {
        context.tvRemoteDataStore.edit { prefs -> prefs[Keys.ONBOARDING_DONE] = true }
    }

    suspend fun setRatingAsked() {
        context.tvRemoteDataStore.edit { prefs -> prefs[Keys.RATING_ASKED] = true }
    }

    suspend fun setSuccessfulKeyPresses(count: Long) {
        context.tvRemoteDataStore.edit { prefs -> prefs[Keys.SUCCESSFUL_KEY_PRESSES] = count }
    }

    suspend fun setVolumeButtonsControlTv(enabled: Boolean) {
        context.tvRemoteDataStore.edit { prefs -> prefs[Keys.VOLUME_BUTTONS_TV] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.tvRemoteDataStore.edit { prefs ->
            prefs[Keys.AUTO_RECONNECT] = enabled
        }
    }

    suspend fun setShortcut(isLeft: Boolean, option: ShortcutOption?) {
        context.tvRemoteDataStore.edit { prefs ->
            val key = if (isLeft) Keys.LEFT_SHORTCUT else Keys.RIGHT_SHORTCUT
            if (option == null) {
                prefs.remove(key)
            } else {
                prefs[key] = option.name
            }
        }
    }

    suspend fun setAdFreeUntil(epochMs: Long) {
        context.tvRemoteDataStore.edit { prefs ->
            prefs[Keys.AD_FREE_UNTIL_MS] = epochMs
        }
    }

    suspend fun setFreePreview(untilEpochMs: Long, grantedAtEpochMs: Long) {
        context.tvRemoteDataStore.edit { prefs ->
            prefs[Keys.PREVIEW_UNTIL_MS] = untilEpochMs
            prefs[Keys.LAST_PREVIEW_GRANT_MS] = grantedAtEpochMs
        }
    }

    private fun parseList(rawJson: String?): List<TvDevice> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching { tvListAdapter.fromJson(rawJson).orEmpty() }.getOrDefault(emptyList())
    }
}
