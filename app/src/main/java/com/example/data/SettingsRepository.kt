package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.turboRecDataStore: DataStore<Preferences> by preferencesDataStore(name = "turborec_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val PROFILE = stringPreferencesKey("profile")
        val RESOLUTION = stringPreferencesKey("resolution")
        val FPS = intPreferencesKey("fps")
        val BITRATE_MBPS = intPreferencesKey("bitrate_mbps")
        val CODEC = stringPreferencesKey("codec")
        val AUDIO_MODE = stringPreferencesKey("audio_mode")
        val INTERNAL_GAIN = floatPreferencesKey("internal_gain")
        val MIC_GAIN = floatPreferencesKey("mic_gain")
        val COUNTDOWN = stringPreferencesKey("countdown")
        val LOW_RAM_MODE = booleanPreferencesKey("low_ram_mode")
        val STEALTH_ON_RECORD = booleanPreferencesKey("stealth_on_record")
        val STEALTH_ALPHA = floatPreferencesKey("stealth_alpha")
        val HIDE_PILL_DURING_RECORD = booleanPreferencesKey("hide_pill_during_record")
        val PILL_SIZE_DP = intPreferencesKey("pill_size_dp")
        val SHAKE_TO_RECORD = booleanPreferencesKey("shake_to_record")
        val SHAKE_SENSITIVITY = floatPreferencesKey("shake_sensitivity")
        val PILL_DOUBLE_TAP = stringPreferencesKey("pill_double_tap")
        val SWIPE_UP_LAUNCHES_PILL = booleanPreferencesKey("swipe_up_launches_pill")
        val VIBRATE_FEEDBACK = booleanPreferencesKey("vibrate_feedback")
        val OPT_OUT_SINGLE_APP = booleanPreferencesKey("opt_out_single_app")
        val BOOKMARKS_MAP = stringPreferencesKey("bookmarks_map")
    }

    val settingsFlow: Flow<RecorderSettings> = context.turboRecDataStore.data.map { prefs ->
        RecorderSettings(
            profile = prefs[Keys.PROFILE].toEnumOrDefault(EsportsProfile.NARZO_TURBO_90),
            resolution = prefs[Keys.RESOLUTION].toEnumOrDefault(ResolutionPreset.FHD_1080P),
            fps = (prefs[Keys.FPS] ?: 90).coerceIn(24, 120),
            bitrateMbps = (prefs[Keys.BITRATE_MBPS] ?: 20).coerceIn(4, 40),
            codec = prefs[Keys.CODEC].toEnumOrDefault(VideoCodec.H265),
            audioMode = prefs[Keys.AUDIO_MODE].toEnumOrDefault(AudioSourceMode.INTERNAL_AND_MIC),
            internalGain = (prefs[Keys.INTERNAL_GAIN] ?: 1.0f).coerceIn(0f, 1.5f),
            micGain = (prefs[Keys.MIC_GAIN] ?: 1.15f).coerceIn(0f, 2.0f),
            countdown = prefs[Keys.COUNTDOWN].toEnumOrDefault(CountdownOption.THREE),
            lowRamMode = prefs[Keys.LOW_RAM_MODE] ?: true,
            stealthOnRecord = prefs[Keys.STEALTH_ON_RECORD] ?: true,
            stealthAlpha = (prefs[Keys.STEALTH_ALPHA] ?: 0.25f).coerceIn(0.15f, 0.9f),
            hidePillDuringRecord = prefs[Keys.HIDE_PILL_DURING_RECORD] ?: false,
            floatingPillSizeDp = (prefs[Keys.PILL_SIZE_DP] ?: 46).coerceIn(38, 60),
            shakeToRecord = prefs[Keys.SHAKE_TO_RECORD] ?: false,
            shakeSensitivity = (prefs[Keys.SHAKE_SENSITIVITY] ?: 1.0f).coerceIn(0.6f, 1.6f),
            pillDoubleTapAction = prefs[Keys.PILL_DOUBLE_TAP].toEnumOrDefault(PillDoubleTapAction.PAUSE_RESUME),
            swipeUpRecordLaunchesPill = prefs[Keys.SWIPE_UP_LAUNCHES_PILL] ?: true,
            vibrateFeedback = prefs[Keys.VIBRATE_FEEDBACK] ?: true,
            optOutSingleAppShare = prefs[Keys.OPT_OUT_SINGLE_APP] ?: true,
        )
    }

    val bookmarksMapFlow: Flow<Map<String, List<Long>>> = context.turboRecDataStore.data.map { prefs ->
        decodeBookmarks(prefs[Keys.BOOKMARKS_MAP].orEmpty())
    }

    suspend fun currentSettings(): RecorderSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (RecorderSettings) -> RecorderSettings) {
        val updated = transform(currentSettings())
        context.turboRecDataStore.edit { prefs ->
            prefs[Keys.PROFILE] = updated.profile.name
            prefs[Keys.RESOLUTION] = updated.resolution.name
            prefs[Keys.FPS] = updated.fps
            prefs[Keys.BITRATE_MBPS] = updated.bitrateMbps
            prefs[Keys.CODEC] = updated.codec.name
            prefs[Keys.AUDIO_MODE] = updated.audioMode.name
            prefs[Keys.INTERNAL_GAIN] = updated.internalGain
            prefs[Keys.MIC_GAIN] = updated.micGain
            prefs[Keys.COUNTDOWN] = updated.countdown.name
            prefs[Keys.LOW_RAM_MODE] = updated.lowRamMode
            prefs[Keys.STEALTH_ON_RECORD] = updated.stealthOnRecord
            prefs[Keys.STEALTH_ALPHA] = updated.stealthAlpha
            prefs[Keys.HIDE_PILL_DURING_RECORD] = updated.hidePillDuringRecord
            prefs[Keys.PILL_SIZE_DP] = updated.floatingPillSizeDp
            prefs[Keys.SHAKE_TO_RECORD] = updated.shakeToRecord
            prefs[Keys.SHAKE_SENSITIVITY] = updated.shakeSensitivity
            prefs[Keys.PILL_DOUBLE_TAP] = updated.pillDoubleTapAction.name
            prefs[Keys.SWIPE_UP_LAUNCHES_PILL] = updated.swipeUpRecordLaunchesPill
            prefs[Keys.VIBRATE_FEEDBACK] = updated.vibrateFeedback
            prefs[Keys.OPT_OUT_SINGLE_APP] = updated.optOutSingleAppShare
        }
    }

    suspend fun applyProfile(profile: EsportsProfile) {
        if (profile == EsportsProfile.CUSTOM) {
            updateSettings { it.copy(profile = EsportsProfile.CUSTOM) }
            return
        }
        updateSettings { current ->
            current.copy(
                profile = profile,
                resolution = profile.resolution ?: current.resolution,
                fps = profile.fps ?: current.fps,
                bitrateMbps = profile.bitrateMbps ?: current.bitrateMbps,
                codec = profile.codec ?: current.codec,
                audioMode = profile.audioMode ?: current.audioMode,
                countdown = profile.countdown ?: current.countdown,
                lowRamMode = profile.lowRamMode ?: current.lowRamMode,
                stealthAlpha = profile.stealthPillAlpha ?: current.stealthAlpha,
            )
        }
    }

    suspend fun saveBookmarksForClip(clipKey: String, bookmarksMs: List<Long>) {
        if (bookmarksMs.isEmpty()) return
        context.turboRecDataStore.edit { prefs ->
            val map = decodeBookmarks(prefs[Keys.BOOKMARKS_MAP].orEmpty()).toMutableMap()
            map[clipKey] = bookmarksMs.distinct().sorted()
            // Keep store lean on 6GB RAM phones (max 40 recent clips' bookmarks)
            while (map.size > 40) {
                val oldestKey = map.keys.firstOrNull() ?: break
                map.remove(oldestKey)
            }
            prefs[Keys.BOOKMARKS_MAP] = encodeBookmarks(map)
        }
    }

    suspend fun removeBookmarksForClip(clipKey: String) {
        context.turboRecDataStore.edit { prefs ->
            val map = decodeBookmarks(prefs[Keys.BOOKMARKS_MAP].orEmpty()).toMutableMap()
            if (map.remove(clipKey) != null) {
                prefs[Keys.BOOKMARKS_MAP] = encodeBookmarks(map)
            }
        }
    }

    private fun encodeBookmarks(map: Map<String, List<Long>>): String =
        map.entries.joinToString(";") { (key, values) ->
            val safeKey = key.replace(";", "_").replace("=", "_")
            "$safeKey=${values.joinToString(",")}"
        }

    private fun decodeBookmarks(raw: String): Map<String, List<Long>> {
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, List<Long>>()
        raw.split(";").forEach { entry ->
            val parts = entry.split("=", limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank()) {
                val values = parts[1].split(",")
                    .mapNotNull { it.trim().toLongOrNull() }
                    .sorted()
                if (values.isNotEmpty()) {
                    result[parts[0]] = values
                }
            }
        }
        return result
    }

    private inline fun <reified T : Enum<T>> String?.toEnumOrDefault(default: T): T {
        if (this == null) return default
        return runCatching { enumValueOf<T>(this) }.getOrDefault(default)
    }
}
