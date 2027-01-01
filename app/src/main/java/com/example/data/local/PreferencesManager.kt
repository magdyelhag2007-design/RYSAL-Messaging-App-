package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CallVideoQuality
import com.example.data.model.VirtualBackdrop
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.rysalPrefs by preferencesDataStore(name = "rysal_settings")

enum class ThemeMode { OBSIDIAN_GOLD, ROYAL_AMOLED, WARM_LIGHT }

data class AppPreferences(
    val language: String = "ar",
    val themeMode: ThemeMode = ThemeMode.WARM_LIGHT,
    val notificationsEnabled: Boolean = true,
    val reactionNotificationsEnabled: Boolean = true,
    val replyNotificationsEnabled: Boolean = true,
    val friendNotificationsEnabled: Boolean = true,
    val storyNotificationsEnabled: Boolean = true,
    val compactBubbles: Boolean = false,
    val sessionId: String = "",
    val turnServerUrl: String = "",
    val turnUsername: String = "",
    val turnCredential: String = "",
    // Phase 2 preferences
    val compressImagesForDataSaver: Boolean = false,
    val lowDataMode: Boolean = false,
    val quickRepliesEnabled: Boolean = true,
    val callVideoQuality: CallVideoQuality = CallVideoQuality.AUTO,
    val callVirtualBackdrop: VirtualBackdrop = VirtualBackdrop.NONE,
    val callNoiseSuppression: Boolean = true,
    val callTranslateLang: String = "ar",
    val chatToneUris: Map<String, String> = emptyMap(),
    val chatMutedUntilMs: Map<String, Long> = emptyMap(),
    val lastOpenedAppMs: Long = 0L,
    // Phase 4: RYSAL Touch & eye-comfort preferences
    val reduceMotion: Boolean = false,
    val chatSoundsEnabled: Boolean = true,
    val reactionEffectsEnabled: Boolean = true,
    val showTypingIndicator: Boolean = true,
    val chatCustomizations: Map<String, String> = emptyMap(),
    val lastReadMarkers: Map<String, String> = emptyMap()
) {
    fun isChatMutedNow(convId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val until = chatMutedUntilMs[convId] ?: return false
        return until == Long.MAX_VALUE || until > nowMs
    }
}

class PreferencesManager(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val REACTION_NOTIFS = booleanPreferencesKey("reaction_notifications_enabled")
        val REPLY_NOTIFS = booleanPreferencesKey("reply_notifications_enabled")
        val FRIEND_NOTIFS = booleanPreferencesKey("friend_notifications_enabled")
        val STORY_NOTIFS = booleanPreferencesKey("story_notifications_enabled")
        val COMPACT_BUBBLES = booleanPreferencesKey("compact_bubbles")
        val SESSION_ID = stringPreferencesKey("session_id")
        val TURN_URL = stringPreferencesKey("turn_server_url")
        val TURN_USERNAME = stringPreferencesKey("turn_username")
        val TURN_CREDENTIAL = stringPreferencesKey("turn_credential")
        val COMPRESS_IMAGES = booleanPreferencesKey("compress_images_data_saver")
        val LOW_DATA_MODE = booleanPreferencesKey("low_data_mode")
        val QUICK_REPLIES = booleanPreferencesKey("quick_replies_enabled")
        val CALL_VIDEO_QUALITY = stringPreferencesKey("call_video_quality")
        val CALL_BACKDROP = stringPreferencesKey("call_virtual_backdrop")
        val CALL_NOISE_SUPP = booleanPreferencesKey("call_noise_suppression")
        val CALL_TRANSLATE_LANG = stringPreferencesKey("call_translate_lang")
        val CHAT_TONES_JSON = stringPreferencesKey("chat_tones_json")
        val CHAT_MUTE_JSON = stringPreferencesKey("chat_mute_until_json")
        val LAST_OPENED_MS = longPreferencesKey("last_opened_app_ms")
        // Phase 4 keys
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val CHAT_SOUNDS = booleanPreferencesKey("chat_sounds_enabled")
        val REACTION_EFFECTS = booleanPreferencesKey("reaction_effects_enabled")
        val SHOW_TYPING_INDICATOR = booleanPreferencesKey("show_typing_indicator")
        val CHAT_CUSTOMIZATIONS_JSON = stringPreferencesKey("chat_customizations_json")
        val LAST_READ_MARKERS_JSON = stringPreferencesKey("last_read_markers_json")
    }

    val preferences: Flow<AppPreferences> = context.rysalPrefs.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.WARM_LIGHT.name
        val theme = enumValues<ThemeMode>().firstOrNull { it.name == rawTheme } ?: ThemeMode.WARM_LIGHT
        val rawQuality = prefs[Keys.CALL_VIDEO_QUALITY] ?: CallVideoQuality.AUTO.name
        val quality = enumValues<CallVideoQuality>().firstOrNull { it.name == rawQuality } ?: CallVideoQuality.AUTO
        val rawBackdrop = prefs[Keys.CALL_BACKDROP] ?: VirtualBackdrop.NONE.name
        val backdrop = enumValues<VirtualBackdrop>().firstOrNull { it.name == rawBackdrop } ?: VirtualBackdrop.NONE

        AppPreferences(
            language = prefs[Keys.LANGUAGE] ?: "ar",
            themeMode = theme,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
            reactionNotificationsEnabled = prefs[Keys.REACTION_NOTIFS] ?: true,
            replyNotificationsEnabled = prefs[Keys.REPLY_NOTIFS] ?: true,
            friendNotificationsEnabled = prefs[Keys.FRIEND_NOTIFS] ?: true,
            storyNotificationsEnabled = prefs[Keys.STORY_NOTIFS] ?: true,
            compactBubbles = prefs[Keys.COMPACT_BUBBLES] ?: false,
            sessionId = prefs[Keys.SESSION_ID] ?: "",
            turnServerUrl = prefs[Keys.TURN_URL] ?: "",
            turnUsername = prefs[Keys.TURN_USERNAME] ?: "",
            turnCredential = prefs[Keys.TURN_CREDENTIAL] ?: "",
            compressImagesForDataSaver = prefs[Keys.COMPRESS_IMAGES] ?: false,
            lowDataMode = prefs[Keys.LOW_DATA_MODE] ?: false,
            quickRepliesEnabled = prefs[Keys.QUICK_REPLIES] ?: true,
            callVideoQuality = quality,
            callVirtualBackdrop = backdrop,
            callNoiseSuppression = prefs[Keys.CALL_NOISE_SUPP] ?: true,
            callTranslateLang = prefs[Keys.CALL_TRANSLATE_LANG] ?: "ar",
            chatToneUris = decodeStringMap(prefs[Keys.CHAT_TONES_JSON]),
            chatMutedUntilMs = decodeLongMap(prefs[Keys.CHAT_MUTE_JSON]),
            lastOpenedAppMs = prefs[Keys.LAST_OPENED_MS] ?: 0L,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            chatSoundsEnabled = prefs[Keys.CHAT_SOUNDS] ?: true,
            reactionEffectsEnabled = prefs[Keys.REACTION_EFFECTS] ?: true,
            showTypingIndicator = prefs[Keys.SHOW_TYPING_INDICATOR] ?: true,
            chatCustomizations = decodeStringMap(prefs[Keys.CHAT_CUSTOMIZATIONS_JSON]),
            lastReadMarkers = decodeStringMap(prefs[Keys.LAST_READ_MARKERS_JSON])
        )
    }

    suspend fun setLanguage(lang: String) { context.rysalPrefs.edit { it[Keys.LANGUAGE] = lang } }
    suspend fun setThemeMode(mode: ThemeMode) { context.rysalPrefs.edit { it[Keys.THEME_MODE] = mode.name } }
    suspend fun setNotificationsEnabled(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.NOTIFICATIONS] = enabled } }
    suspend fun setReactionNotifications(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.REACTION_NOTIFS] = enabled } }
    suspend fun setReplyNotifications(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.REPLY_NOTIFS] = enabled } }
    suspend fun setFriendNotifications(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.FRIEND_NOTIFS] = enabled } }
    suspend fun setStoryNotifications(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.STORY_NOTIFS] = enabled } }
    suspend fun setCompactBubbles(compact: Boolean) { context.rysalPrefs.edit { it[Keys.COMPACT_BUBBLES] = compact } }
    suspend fun setSessionId(id: String) { context.rysalPrefs.edit { it[Keys.SESSION_ID] = id } }
    suspend fun setCompressImagesForDataSaver(compress: Boolean) { context.rysalPrefs.edit { it[Keys.COMPRESS_IMAGES] = compress } }
    suspend fun setLowDataMode(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.LOW_DATA_MODE] = enabled } }
    suspend fun setQuickRepliesEnabled(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.QUICK_REPLIES] = enabled } }
    suspend fun setCallVideoQuality(quality: CallVideoQuality) { context.rysalPrefs.edit { it[Keys.CALL_VIDEO_QUALITY] = quality.name } }
    suspend fun setCallVirtualBackdrop(backdrop: VirtualBackdrop) { context.rysalPrefs.edit { it[Keys.CALL_BACKDROP] = backdrop.name } }
    suspend fun setCallNoiseSuppression(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.CALL_NOISE_SUPP] = enabled } }
    suspend fun setCallTranslateLang(lang: String) { context.rysalPrefs.edit { it[Keys.CALL_TRANSLATE_LANG] = lang } }
    suspend fun markAppOpened(tsMs: Long = System.currentTimeMillis()) { context.rysalPrefs.edit { it[Keys.LAST_OPENED_MS] = tsMs } }
    suspend fun setReduceMotion(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.REDUCE_MOTION] = enabled } }
    suspend fun setChatSoundsEnabled(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.CHAT_SOUNDS] = enabled } }
    suspend fun setReactionEffectsEnabled(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.REACTION_EFFECTS] = enabled } }
    suspend fun setShowTypingIndicator(enabled: Boolean) { context.rysalPrefs.edit { it[Keys.SHOW_TYPING_INDICATOR] = enabled } }

    suspend fun setChatToneUri(convId: String, toneUri: String?) {
        context.rysalPrefs.edit { prefs ->
            val map = decodeStringMap(prefs[Keys.CHAT_TONES_JSON]).toMutableMap()
            if (toneUri.isNullOrBlank()) map.remove(convId) else map[convId] = toneUri
            prefs[Keys.CHAT_TONES_JSON] = encodeStringMap(map)
        }
    }

    suspend fun setChatMutedUntil(convId: String, untilMs: Long?) {
        context.rysalPrefs.edit { prefs ->
            val map = decodeLongMap(prefs[Keys.CHAT_MUTE_JSON]).toMutableMap()
            if (untilMs == null || untilMs <= 0L) map.remove(convId) else map[convId] = untilMs
            prefs[Keys.CHAT_MUTE_JSON] = encodeLongMap(map)
        }
    }

    suspend fun setChatCustomizationRaw(convId: String, encoded: String?) {
        context.rysalPrefs.edit { prefs ->
            val map = decodeStringMap(prefs[Keys.CHAT_CUSTOMIZATIONS_JSON]).toMutableMap()
            if (encoded.isNullOrBlank()) map.remove(convId) else map[convId] = encoded
            prefs[Keys.CHAT_CUSTOMIZATIONS_JSON] = encodeStringMap(map)
        }
    }

    suspend fun setLastReadMarkerRaw(convId: String, encoded: String?) {
        context.rysalPrefs.edit { prefs ->
            val map = decodeStringMap(prefs[Keys.LAST_READ_MARKERS_JSON]).toMutableMap()
            if (encoded.isNullOrBlank()) map.remove(convId) else map[convId] = encoded
            prefs[Keys.LAST_READ_MARKERS_JSON] = encodeStringMap(map)
        }
    }

    suspend fun setTurnConfig(url: String, username: String, credential: String) {
        context.rysalPrefs.edit {
            it[Keys.TURN_URL] = url.trim()
            it[Keys.TURN_USERNAME] = username.trim()
            it[Keys.TURN_CREDENTIAL] = credential.trim()
        }
    }

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { obj.optString(it) }
        }.getOrDefault(emptyMap())
    }

    private fun encodeStringMap(map: Map<String, String>): String =
        JSONObject().apply { map.forEach { (k, v) -> put(k, v) } }.toString()

    private fun decodeLongMap(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { obj.optLong(it, 0L) }
        }.getOrDefault(emptyMap())
    }

    private fun encodeLongMap(map: Map<String, Long>): String =
        JSONObject().apply { map.forEach { (k, v) -> put(k, v) } }.toString()
}
