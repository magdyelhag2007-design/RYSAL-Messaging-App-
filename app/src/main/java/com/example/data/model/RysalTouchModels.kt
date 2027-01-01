package com.example.data.model

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.data.security.SecurityGuard
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * RYSAL Phase 4 — Calm, Eye-Comfort Touch Models & Pure Helpers.
 *
 * Includes:
 * - Contrast-verified Light & Dark wallpaper and bubble presets
 * - Per-chat customization & last-read divider encoding/calculation
 * - Privacy-safe structured link preview parsing (ZERO network fetching)
 * - Advanced in-chat search & filtering (text, media types, starred, date, sender)
 * - Subtle haptic / click sound helper honoring user preferences
 */

data class ChatWallpaperPreset(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val lightBgHex: Long,
    val lightAccentHex: Long,
    val darkBgHex: Long,
    val darkAccentHex: Long
) {
    fun bgColor(isDark: Boolean): Color = Color(if (isDark) darkBgHex else lightBgHex)
    fun patternAccent(isDark: Boolean): Color = Color(if (isDark) darkAccentHex else lightAccentHex)
}

data class ChatBubblePreset(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val lightOutgoingBgHex: Long,
    val lightOutgoingFgHex: Long,
    val lightBorderHex: Long,
    val darkOutgoingBgHex: Long,
    val darkOutgoingFgHex: Long,
    val darkBorderHex: Long
) {
    fun outgoingBg(isDark: Boolean): Color = Color(if (isDark) darkOutgoingBgHex else lightOutgoingBgHex)
    fun outgoingFg(isDark: Boolean): Color = Color(if (isDark) darkOutgoingFgHex else lightOutgoingFgHex)
    fun border(isDark: Boolean): Color = Color(if (isDark) darkBorderHex else lightBorderHex)

    fun isAccessible(isDark: Boolean, minRatio: Double = 4.5): Boolean =
        ContrastGuard.contrastRatio(outgoingFg(isDark), outgoingBg(isDark)) >= minRatio
}

object ContrastGuard {
    const val MIN_TEXT_CONTRAST: Double = 4.5

    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = foreground.luminance().toDouble()
        val l2 = background.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun isReadable(foreground: Color, background: Color, minRatio: Double = MIN_TEXT_CONTRAST): Boolean =
        contrastRatio(foreground, background) >= minRatio

    /**
     * Ensures outgoing bubble text is never unreadable; if a custom foreground drops below 4.5:1,
     * falls back to crisp dark or soft ivory ink depending on background luminance.
     */
    fun safeForeground(preferred: Color, background: Color): Color {
        if (isReadable(preferred, background)) return preferred
        val darkInk = Color(0xFF1A2220)
        val lightInk = Color(0xFFEDF1EF)
        return if (contrastRatio(darkInk, background) >= contrastRatio(lightInk, background)) {
            darkInk
        } else {
            lightInk
        }
    }
}

object RysalTouchPresets {
    const val DEFAULT_WALLPAPER_ID = "warm_linen"
    const val DEFAULT_BUBBLE_ID = "sage_classic"

    val wallpapers: List<ChatWallpaperPreset> = listOf(
        ChatWallpaperPreset(
            id = "warm_linen",
            labelAr = "كتان هادئ",
            labelEn = "Warm Linen",
            lightBgHex = 0xFFEDEBE4,
            lightAccentHex = 0xFFD9D5C9,
            darkBgHex = 0xFF141918,
            darkAccentHex = 0xFF202A28
        ),
        ChatWallpaperPreset(
            id = "sage_mist",
            labelAr = "ضباب الميرمية",
            labelEn = "Sage Mist",
            lightBgHex = 0xFFE6EEE9,
            lightAccentHex = 0xFFCBDAD1,
            darkBgHex = 0xFF131C19,
            darkAccentHex = 0xFF1E2D28
        ),
        ChatWallpaperPreset(
            id = "sand_paper",
            labelAr = "ورق رملي",
            labelEn = "Sand Paper",
            lightBgHex = 0xFFEEE9DE,
            lightAccentHex = 0xFFDDD4C2,
            darkBgHex = 0xFF1B1916,
            darkAccentHex = 0xFF2A2621
        ),
        ChatWallpaperPreset(
            id = "quiet_stone",
            labelAr = "حجر هادئ",
            labelEn = "Quiet Stone",
            lightBgHex = 0xFFE9ECEB,
            lightAccentHex = 0xFFD3D9D7,
            darkBgHex = 0xFF171A1B,
            darkAccentHex = 0xFF24292B
        ),
        ChatWallpaperPreset(
            id = "olive_dawn",
            labelAr = "فجر زيتوني",
            labelEn = "Olive Dawn",
            lightBgHex = 0xFFECEEE4,
            lightAccentHex = 0xFFD6DAC7,
            darkBgHex = 0xFF161915,
            darkAccentHex = 0xFF242921
        ),
        ChatWallpaperPreset(
            id = "pine_dusk",
            labelAr = "غسق الصنوبر",
            labelEn = "Pine Dusk",
            lightBgHex = 0xFFE4EAE8,
            lightAccentHex = 0xFFCAD6D2,
            darkBgHex = 0xFF111817,
            darkAccentHex = 0xFF1C2927
        )
    )

    val bubbles: List<ChatBubblePreset> = listOf(
        ChatBubblePreset(
            id = "sage_classic",
            labelAr = "أخضر ريسال",
            labelEn = "RYSAL Sage",
            lightOutgoingBgHex = 0xFFDCEEE1,
            lightOutgoingFgHex = 0xFF1E2623,
            lightBorderHex = 0xFFC2DEC9,
            darkOutgoingBgHex = 0xFF20463A,
            darkOutgoingFgHex = 0xFFE3E7E5,
            darkBorderHex = 0xFF2C5E4E
        ),
        ChatBubblePreset(
            id = "olive_leaf",
            labelAr = "زيتون ناعم",
            labelEn = "Soft Olive",
            lightOutgoingBgHex = 0xFFE3EBD6,
            lightOutgoingFgHex = 0xFF22281D,
            lightBorderHex = 0xFFC8D6B4,
            darkOutgoingBgHex = 0xFF2E3D26,
            darkOutgoingFgHex = 0xFFE5EAE0,
            darkBorderHex = 0xFF3E5233
        ),
        ChatBubblePreset(
            id = "eucalyptus",
            labelAr = "كافور مريح",
            labelEn = "Eucalyptus",
            lightOutgoingBgHex = 0xFFD8EBE8,
            lightOutgoingFgHex = 0xFF1B2826,
            lightBorderHex = 0xFFBBD8D3,
            darkOutgoingBgHex = 0xFF1E3E3B,
            darkOutgoingFgHex = 0xFFE2EAE9,
            darkBorderHex = 0xFF2B5450
        ),
        ChatBubblePreset(
            id = "warm_oat",
            labelAr = "شوفان دافئ",
            labelEn = "Warm Oat",
            lightOutgoingBgHex = 0xFFEDE6D6,
            lightOutgoingFgHex = 0xFF28241C,
            lightBorderHex = 0xFFD7CCB4,
            darkOutgoingBgHex = 0xFF3A3428,
            darkOutgoingFgHex = 0xFFEBE7DF,
            darkBorderHex = 0xFF4F4636
        ),
        ChatBubblePreset(
            id = "soft_slate",
            labelAr = "رمادي طبيعي",
            labelEn = "Soft Slate",
            lightOutgoingBgHex = 0xFFE2E6E5,
            lightOutgoingFgHex = 0xFF1E2423,
            lightBorderHex = 0xFFC8CFCD,
            darkOutgoingBgHex = 0xFF2C3433,
            darkOutgoingFgHex = 0xFFE4E8E7,
            darkBorderHex = 0xFF3D4746
        ),
        ChatBubblePreset(
            id = "forest_deep",
            labelAr = "غابة هادئة",
            labelEn = "Calm Forest",
            lightOutgoingBgHex = 0xFFCFE4D6,
            lightOutgoingFgHex = 0xFF16241C,
            lightBorderHex = 0xFFB1D1BC,
            darkOutgoingBgHex = 0xFF1B3A2F,
            darkOutgoingFgHex = 0xFFE2EAE6,
            darkBorderHex = 0xFF285243
        )
    )

    fun wallpaperById(id: String?): ChatWallpaperPreset =
        wallpapers.firstOrNull { it.id == id } ?: wallpapers.first()

    fun bubbleById(id: String?): ChatBubblePreset =
        bubbles.firstOrNull { it.id == id } ?: bubbles.first()

    fun isValidWallpaperId(id: String): Boolean = wallpapers.any { it.id == id }
    fun isValidBubbleId(id: String): Boolean = bubbles.any { it.id == id }
}

data class ChatCustomization(
    val wallpaperId: String = RysalTouchPresets.DEFAULT_WALLPAPER_ID,
    val bubbleId: String = RysalTouchPresets.DEFAULT_BUBBLE_ID
) {
    val isDefault: Boolean
        get() = wallpaperId == RysalTouchPresets.DEFAULT_WALLPAPER_ID &&
            bubbleId == RysalTouchPresets.DEFAULT_BUBBLE_ID

    val wallpaper: ChatWallpaperPreset get() = RysalTouchPresets.wallpaperById(wallpaperId)
    val bubble: ChatBubblePreset get() = RysalTouchPresets.bubbleById(bubbleId)

    fun encode(): String = "$wallpaperId|$bubbleId"

    companion object {
        fun decode(raw: String?): ChatCustomization {
            if (raw.isNullOrBlank()) return ChatCustomization()
            val parts = raw.split("|")
            val wp = parts.getOrNull(0)?.takeIf { RysalTouchPresets.isValidWallpaperId(it) }
                ?: RysalTouchPresets.DEFAULT_WALLPAPER_ID
            val bb = parts.getOrNull(1)?.takeIf { RysalTouchPresets.isValidBubbleId(it) }
                ?: RysalTouchPresets.DEFAULT_BUBBLE_ID
            return ChatCustomization(wallpaperId = wp, bubbleId = bb)
        }
    }
}

data class ChatLastReadMarker(
    val messageId: String = "",
    val lastReadAtMs: Long = 0L
) {
    fun encode(): String = "$messageId|$lastReadAtMs"

    companion object {
        fun decode(raw: String?): ChatLastReadMarker {
            if (raw.isNullOrBlank()) return ChatLastReadMarker()
            val parts = raw.split("|")
            val msgId = parts.getOrNull(0).orEmpty()
            val ts = parts.getOrNull(1)?.toLongOrNull() ?: 0L
            return ChatLastReadMarker(messageId = msgId, lastReadAtMs = ts)
        }
    }
}

/**
 * Pure helper to determine the single message ID immediately BEFORE which
 * the calm "Last Read" divider should appear. Guarantees:
 * - Zero duplication (returns at most one messageId)
 * - Never counts the current user's own messages as unread
 * - Never modifies Firestore unreadCounts
 */
object LastReadDividerHelper {
    fun firstUnreadMessageId(
        messages: List<ChatMessage>,
        marker: ChatLastReadMarker?,
        currentUid: String
    ): String? {
        if (messages.isEmpty() || marker == null || currentUid.isBlank()) return null
        val anchorId = marker.messageId.trim()
        val anchorMs = marker.lastReadAtMs
        if (anchorId.isEmpty() && anchorMs <= 0L) return null

        val anchorIndex = if (anchorId.isNotEmpty()) {
            messages.indexOfFirst { it.id == anchorId }
        } else {
            -1
        }

        val candidate = if (anchorIndex >= 0) {
            if (anchorIndex >= messages.lastIndex) return null
            messages.subList(anchorIndex + 1, messages.size)
                .firstOrNull { !it.deletedForAll && it.senderUid != currentUid && it.messageType != MessageType.SYSTEM }
        } else if (anchorMs > 0L) {
            messages.firstOrNull { msg ->
                !msg.deletedForAll &&
                    msg.senderUid != currentUid &&
                    msg.messageType != MessageType.SYSTEM &&
                    (msg.createdAt?.toDate()?.time ?: Long.MAX_VALUE) > anchorMs
            }
        } else {
            null
        }
        return candidate?.id
    }
}

/**
 * Privacy-safe link preview metadata derived strictly by local URL parsing.
 * ZERO network calls are performed — no remote images, titles, or tracking pixels are fetched.
 */
data class LinkPreviewData(
    val rawUrl: String,
    val normalizedUrl: String,
    val scheme: String,
    val domain: String,
    val pathSnippet: String,
    val isHttps: Boolean,
    val isSuspicious: Boolean,
    val warnings: List<String>
)

object LinkPreviewHelper {
    fun firstPreview(text: String): LinkPreviewData? {
        val url = SecurityGuard.extractUrls(text).firstOrNull() ?: return null
        return parseSafePreview(url)
    }

    fun parseSafePreview(rawUrl: String): LinkPreviewData {
        val trimmed = rawUrl.trim()
        val hasScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        val normalized = if (hasScheme) trimmed else "https://$trimmed"
        val scheme = normalized.substringBefore("://").lowercase()
        val afterScheme = normalized.substringAfter("://", "")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val domain = authority.substringAfter('@').substringBefore(':').lowercase().ifBlank { trimmed }
        val restPath = afterScheme.substringAfter('/', "")
        val pathSnippet = if (restPath.isBlank()) "" else "/${restPath.take(44)}${if (restPath.length > 44) "…" else ""}"
        val report = SecurityGuard.analyzeUrl(trimmed)
        return LinkPreviewData(
            rawUrl = trimmed,
            normalizedUrl = normalized,
            scheme = scheme,
            domain = domain,
            pathSnippet = pathSnippet,
            isHttps = scheme == "https",
            isSuspicious = report.isSuspicious,
            warnings = report.reasons
        )
    }
}

enum class ChatSearchTypeFilter {
    ALL,
    TEXT,
    IMAGE,
    VIDEO,
    FILE,
    VOICE,
    STARRED
}

enum class ChatSearchDateFilter {
    ANY,
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS
}

data class ChatSearchFilter(
    val query: String = "",
    val type: ChatSearchTypeFilter = ChatSearchTypeFilter.ALL,
    val date: ChatSearchDateFilter = ChatSearchDateFilter.ANY,
    val senderUid: String? = null
) {
    val isActive: Boolean
        get() = query.isNotBlank() ||
            type != ChatSearchTypeFilter.ALL ||
            date != ChatSearchDateFilter.ANY ||
            !senderUid.isNullOrBlank()
}

fun filterMessagesAdvanced(
    messages: List<ChatMessage>,
    filter: ChatSearchFilter,
    currentUid: String,
    nowMs: Long = System.currentTimeMillis()
): List<ChatMessage> {
    val q = filter.query.trim().lowercase()
    val startMs = when (filter.date) {
        ChatSearchDateFilter.ANY -> Long.MIN_VALUE
        ChatSearchDateFilter.TODAY -> {
            Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        ChatSearchDateFilter.LAST_7_DAYS -> nowMs - TimeUnit.DAYS.toMillis(7)
        ChatSearchDateFilter.LAST_30_DAYS -> nowMs - TimeUnit.DAYS.toMillis(30)
    }

    return messages.filter { msg ->
        if (msg.deletedForAll) return@filter false
        if (!filter.senderUid.isNullOrBlank() && msg.senderUid != filter.senderUid) return@filter false

        val createdMs = msg.createdAt?.toDate()?.time ?: nowMs
        if (filter.date != ChatSearchDateFilter.ANY && createdMs < startMs) return@filter false

        val typeMatches = when (filter.type) {
            ChatSearchTypeFilter.ALL -> true
            ChatSearchTypeFilter.TEXT -> msg.messageType == MessageType.TEXT
            ChatSearchTypeFilter.IMAGE -> msg.messageType == MessageType.IMAGE
            ChatSearchTypeFilter.VIDEO -> msg.messageType == MessageType.VIDEO
            ChatSearchTypeFilter.FILE -> msg.messageType == MessageType.FILE
            ChatSearchTypeFilter.VOICE -> msg.messageType == MessageType.VOICE
            ChatSearchTypeFilter.STARRED -> msg.isStarredBy(currentUid)
        }
        if (!typeMatches) return@filter false

        if (q.isNotEmpty()) {
            val haystack = buildString {
                append(msg.text.lowercase())
                append(' ')
                append(msg.attachmentName.orEmpty().lowercase())
                append(' ')
                append(msg.senderName.lowercase())
            }
            if (!haystack.contains(q)) return@filter false
        }
        true
    }
}

/**
 * Gentle, opt-in tactile and click sound helper for RYSAL Touch.
 * Always respects reduceMotion and chatSoundsEnabled toggles.
 */
object ChatFeedbackHelper {
    fun gentleTap(view: View?, soundsEnabled: Boolean, reduceMotion: Boolean) {
        if (view == null) return
        if (!reduceMotion) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        }
        if (soundsEnabled) {
            runCatching { view.playSoundEffect(SoundEffectConstants.CLICK) }
        }
    }

    fun gentleReaction(view: View?, soundsEnabled: Boolean, reduceMotion: Boolean) {
        if (view == null) return
        if (!reduceMotion) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
        }
        if (soundsEnabled) {
            runCatching { view.playSoundEffect(SoundEffectConstants.CLICK) }
        }
    }
}
