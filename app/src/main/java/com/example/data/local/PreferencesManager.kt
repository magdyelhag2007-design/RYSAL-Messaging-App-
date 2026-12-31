package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CallVideoQuality
import com.example.data.model.VirtualBackdrop
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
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
    val chatLockedIds: Set<String> = emptySet(),
    val chatPinConfigured: Boolean = false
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
        val CHAT_LOCKED_IDS = stringSetPreferencesKey("chat_locked_ids")
        val CHAT_PIN_SALT = stringPreferencesKey("chat_pin_salt")
        val CHAT_PIN_HASH = stringPreferencesKey("chat_pin_hash")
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
            chatLockedIds = prefs[Keys.CHAT_LOCKED_IDS] ?: emptySet(),
            chatPinConfigured = !prefs[Keys.CHAT_PIN_SALT].isNullOrBlank() &&
                !prefs[Keys.CHAT_PIN_HASH].isNullOrBlank()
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

    suspend fun setChatLocked(convId: String, locked: Boolean) {
        require(convId.isNotBlank()) { "Conversation ID is required" }
        context.rysalPrefs.edit { prefs ->
            val ids = (prefs[Keys.CHAT_LOCKED_IDS] ?: emptySet()).toMutableSet()
            if (locked) ids.add(convId) else ids.remove(convId)
            prefs[Keys.CHAT_LOCKED_IDS] = ids
        }
    }

    suspend fun setChatPin(pin: String) {
        require(pin.matches(Regex("^[0-9]{4,8}$"))) {
            "PIN must contain 4 to 8 digits"
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derivePinHash(pin, salt)
        context.rysalPrefs.edit { prefs ->
            prefs[Keys.CHAT_PIN_SALT] = salt.toHex()
            prefs[Keys.CHAT_PIN_HASH] = hash.toHex()
        }
    }

    suspend fun verifyChatPin(pin: String): Boolean {
        if (!pin.matches(Regex("^[0-9]{4,8}$"))) return false
        val prefs = context.rysalPrefs.data.first()
        val salt = prefs[Keys.CHAT_PIN_SALT]?.hexToBytes() ?: return false
        val expected = prefs[Keys.CHAT_PIN_HASH]?.hexToBytes() ?: return false
        val actual = derivePinHash(pin, salt)
        return MessageDigest.isEqual(expected, actual)
    }

    suspend fun changeChatPin(currentPin: String, newPin: String): Boolean {
        if (!verifyChatPin(currentPin)) return false
        if (!newPin.matches(Regex("^[0-9]{4,8}$"))) return false
        setChatPin(newPin)
        return true
    }

    private fun derivePinHash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun String.hexToBytes(): ByteArray? {
        if (length % 2 != 0 || !matches(Regex("^[0-9a-fA-F]*$"))) return null
        return runCatching {
            chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        }.getOrNull()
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
