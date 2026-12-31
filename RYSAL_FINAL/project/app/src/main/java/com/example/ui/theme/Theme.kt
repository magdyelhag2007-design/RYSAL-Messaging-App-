package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.ThemeMode

@Immutable
data class RysalExtendedColors(
    val isDark: Boolean,
    val accent: Color,
    val accentStrong: Color,
    val accentSoftBg: Color,
    val onAccent: Color,
    val bubbleOutgoing: Color,
    val bubbleOutgoingText: Color,
    val bubbleOutgoingBorder: Color,
    val bubbleIncoming: Color,
    val bubbleIncomingText: Color,
    val bubbleIncomingBorder: Color,
    val bubbleMeta: Color,
    val chatQuoteBgOutgoing: Color,
    val chatQuoteBgIncoming: Color,
    val chatWallpaperScrim: Color,
    val chatCanvasBg: Color,
    val dividerSubtle: Color,
    val composerBarBg: Color,
    val composerInputBg: Color,
    val datePillBg: Color,
    val datePillText: Color,
    val tickRead: Color,
    val avatarFallbackStart: Color,
    val avatarFallbackEnd: Color,
    val avatarFallbackText: Color,
    val searchPillBg: Color,
    val headerBarBg: Color,
    val selectionHighlight: Color
)

private val WhatsAppDarkExtended = RysalExtendedColors(
    isDark = true,
    accent = WaGreenAction,
    accentStrong = WaGreenBright,
    accentSoftBg = WaGreenSoftDark,
    onAccent = Color(0xFFFFFFFF),
    bubbleOutgoing = ObsidianBubbleOutgoing,
    bubbleOutgoingText = Color(0xFFE9EDEF),
    bubbleOutgoingBorder = Color(0xFF006D58),
    bubbleIncoming = ObsidianBubbleIncoming,
    bubbleIncomingText = Color(0xFFE9EDEF),
    bubbleIncomingBorder = Color(0xFF26353D),
    bubbleMeta = Color(0xFF8FA3AD),
    chatQuoteBgOutgoing = ObsidianQuoteBg,
    chatQuoteBgIncoming = Color(0xFF1A252C),
    chatWallpaperScrim = Color(0x280B141A),
    chatCanvasBg = ObsidianBg,
    dividerSubtle = ObsidianDivider,
    composerBarBg = Color.Transparent,
    composerInputBg = ObsidianComposerInput,
    datePillBg = ObsidianDatePill,
    datePillText = Color(0xFFD1D7DB),
    tickRead = InfoBlue,
    avatarFallbackStart = Color(0xFF1E3A34),
    avatarFallbackEnd = Color(0xFF2A3942),
    avatarFallbackText = Color(0xFFD9FDD3),
    searchPillBg = Color(0xFF202C33),
    headerBarBg = Color(0xFF0B141A),
    selectionHighlight = Color(0x4000A884)
)

private val AmoledExtended = WhatsAppDarkExtended.copy(
    bubbleOutgoing = AmoledBubbleOutgoing,
    bubbleOutgoingBorder = Color(0xFF006653),
    bubbleIncoming = AmoledBubbleIncoming,
    bubbleIncomingBorder = Color(0xFF1F2B32),
    chatWallpaperScrim = Color(0x70000000),
    chatCanvasBg = AmoledBg,
    dividerSubtle = AmoledDivider,
    composerInputBg = AmoledElevated,
    datePillBg = AmoledDatePill,
    searchPillBg = AmoledElevated,
    headerBarBg = AmoledBg
)

private val WhatsAppLightExtended = RysalExtendedColors(
    isDark = false,
    accent = WaGreenPrimary,
    accentStrong = WaGreenPrimary,
    accentSoftBg = WaGreenSoftLight,
    onAccent = Color(0xFFFFFFFF),
    bubbleOutgoing = IvoryBubbleOutgoing,
    bubbleOutgoingText = TextPrimaryLight,
    bubbleOutgoingBorder = Color(0xFFC8EFC1),
    bubbleIncoming = IvoryBubbleIncoming,
    bubbleIncomingText = TextPrimaryLight,
    bubbleIncomingBorder = Color(0xFFE5EAE6),
    bubbleMeta = TextSecondaryLight,
    chatQuoteBgOutgoing = IvoryQuoteBg,
    chatQuoteBgIncoming = Color(0xFFF0F2F5),
    chatWallpaperScrim = Color(0x14EFEAE2),
    chatCanvasBg = WaChatBgLight,
    dividerSubtle = IvoryDivider,
    composerBarBg = Color.Transparent,
    composerInputBg = IvoryComposerInput,
    datePillBg = IvoryDatePill,
    datePillText = Color(0xFF54656F),
    tickRead = ReadTickLight,
    avatarFallbackStart = Color(0xFFD9FDD3),
    avatarFallbackEnd = Color(0xFFBBEAC3),
    avatarFallbackText = Color(0xFF005C4B),
    searchPillBg = IvoryElevated,
    headerBarBg = Color(0xFFFFFFFF),
    selectionHighlight = Color(0x2E00A884)
)

val LocalRysalColors = staticCompositionLocalOf { WhatsAppLightExtended }

private val WhatsAppDarkColorScheme = darkColorScheme(
    primary = WaGreenAction,
    onPrimary = Color(0xFF06211A),
    primaryContainer = WaGreenSoftDark,
    onPrimaryContainer = WaGreenSoftLight,
    secondary = WaGreenBright,
    onSecondary = Color(0xFF052014),
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = InfoBlue,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = ObsidianOutline,
    outlineVariant = ObsidianDivider,
    error = CrimsonDanger,
    onError = Color.White
)

private val AmoledColorScheme = WhatsAppDarkColorScheme.copy(
    background = AmoledBg,
    surface = AmoledSurface,
    surfaceVariant = AmoledElevated,
    outline = AmoledOutline,
    outlineVariant = AmoledDivider
)

private val WhatsAppLightColorScheme = lightColorScheme(
    primary = WaGreenPrimary,
    onPrimary = Color.White,
    primaryContainer = WaGreenSoftLight,
    onPrimaryContainer = Color(0xFF004D40),
    secondary = WaGreenAction,
    onSecondary = Color.White,
    secondaryContainer = IvoryElevated,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = InfoBlue,
    background = IvoryBg,
    onBackground = TextPrimaryLight,
    surface = IvorySurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = IvoryElevated,
    onSurfaceVariant = TextSecondaryLight,
    outline = IvoryOutline,
    outlineVariant = IvoryDivider,
    error = CrimsonDanger,
    onError = Color.White
)

private val RysalShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun RysalTheme(
    themeMode: ThemeMode = ThemeMode.WARM_LIGHT,
    language: String = "ar",
    content: @Composable () -> Unit
) {
    val (colors, extended) = when (themeMode) {
        ThemeMode.OBSIDIAN_GOLD -> WhatsAppDarkColorScheme to WhatsAppDarkExtended
        ThemeMode.ROYAL_AMOLED -> AmoledColorScheme to AmoledExtended
        ThemeMode.WARM_LIGHT -> WhatsAppLightColorScheme to WhatsAppLightExtended
    }
    val direction = if (language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val activity = view.context as? android.app.Activity
            val window = activity?.window
            if (window != null) {
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !extended.isDark
                controller.isAppearanceLightNavigationBars = !extended.isDark
            }
        }
    }
    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalRysalColors provides extended
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = RysalTypography,
            shapes = RysalShapes,
            content = content
        )
    }
}
