package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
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
    val headerBarFg: Color,
    val headerBarSub: Color,
    val selectionHighlight: Color,
    val motdBannerBg: Color,
    val motdBannerText: Color,
    val unreadDividerBg: Color,
    val unreadDividerText: Color,
    val linkPreviewBg: Color
)

private val CalmDarkExtended = RysalExtendedColors(
    isDark = true,
    accent = RysalSageActionDark,
    accentStrong = RysalSagePrimaryDark,
    accentSoftBg = RysalSageSoftDark,
    onAccent = Color(0xFFF2F6F4),
    bubbleOutgoing = ObsidianBubbleOutgoing,
    bubbleOutgoingText = TextPrimaryDark,
    bubbleOutgoingBorder = Color(0xFF2B594A),
    bubbleIncoming = ObsidianBubbleIncoming,
    bubbleIncomingText = TextPrimaryDark,
    bubbleIncomingBorder = Color(0xFF2E3835),
    bubbleMeta = TextSecondaryDark,
    chatQuoteBgOutgoing = ObsidianQuoteBg,
    chatQuoteBgIncoming = Color(0xFF1B2220),
    chatWallpaperScrim = Color(0xB8141918),
    chatCanvasBg = ObsidianChatCanvas,
    dividerSubtle = ObsidianDivider,
    composerBarBg = Color.Transparent,
    composerInputBg = ObsidianComposerInput,
    datePillBg = ObsidianDatePill,
    datePillText = Color(0xFFCBD4D0),
    tickRead = ReadTickDark,
    avatarFallbackStart = Color(0xFF223B33),
    avatarFallbackEnd = Color(0xFF2A3633),
    avatarFallbackText = Color(0xFFD6EADF),
    searchPillBg = Color(0xFF202726),
    headerBarBg = Color(0xFF1D2423),
    headerBarFg = TextPrimaryDark,
    headerBarSub = TextSecondaryDark,
    selectionHighlight = Color(0x334F967B),
    motdBannerBg = Color(0xFF1E322B),
    motdBannerText = Color(0xFFCDE2D6),
    unreadDividerBg = Color(0xFF213C33),
    unreadDividerText = Color(0xFFBFE0CF),
    linkPreviewBg = Color(0xFF1B2321)
)

private val AmoledExtended = CalmDarkExtended.copy(
    bubbleOutgoing = AmoledBubbleOutgoing,
    bubbleOutgoingBorder = Color(0xFF264E41),
    bubbleIncoming = AmoledBubbleIncoming,
    bubbleIncomingBorder = Color(0xFF222B28),
    chatWallpaperScrim = Color(0xCC0A0D0C),
    chatCanvasBg = AmoledBg,
    dividerSubtle = AmoledDivider,
    composerInputBg = AmoledElevated,
    datePillBg = AmoledDatePill,
    searchPillBg = AmoledElevated,
    headerBarBg = AmoledSurface,
    motdBannerBg = Color(0xFF152620),
    unreadDividerBg = Color(0xFF193028),
    linkPreviewBg = Color(0xFF131A18)
)

private val CalmLightExtended = RysalExtendedColors(
    isDark = false,
    accent = RysalSagePrimaryLight,
    accentStrong = RysalSageDeep,
    accentSoftBg = RysalSageSoftLight,
    onAccent = Color(0xFFFAFBF9),
    bubbleOutgoing = IvoryBubbleOutgoing,
    bubbleOutgoingText = TextPrimaryLight,
    bubbleOutgoingBorder = Color(0xFFC2DCC9),
    bubbleIncoming = IvoryBubbleIncoming,
    bubbleIncomingText = TextPrimaryLight,
    bubbleIncomingBorder = Color(0xFFE1E0D8),
    bubbleMeta = TextSecondaryLight,
    chatQuoteBgOutgoing = IvoryQuoteBg,
    chatQuoteBgIncoming = Color(0xFFF0EFEA),
    chatWallpaperScrim = Color(0xC2EDEBE4),
    chatCanvasBg = WaChatBgLight,
    dividerSubtle = IvoryDivider,
    composerBarBg = Color.Transparent,
    composerInputBg = IvoryComposerInput,
    datePillBg = IvoryDatePill,
    datePillText = Color(0xFF4B5954),
    tickRead = ReadTickLight,
    avatarFallbackStart = Color(0xFFDCEEE1),
    avatarFallbackEnd = Color(0xFFC7E0CE),
    avatarFallbackText = Color(0xFF1F503E),
    searchPillBg = IvoryElevated,
    headerBarBg = RysalSagePrimaryLight,
    headerBarFg = Color(0xFFF8FAF8),
    headerBarSub = Color(0xFFDCECE4),
    selectionHighlight = Color(0x282E6F56),
    motdBannerBg = Color(0xFFE6EFE8),
    motdBannerText = Color(0xFF214A3B),
    unreadDividerBg = Color(0xFFDDEBE1),
    unreadDividerText = Color(0xFF235744),
    linkPreviewBg = Color(0xFFF3F2EC)
)

val LocalRysalColors = staticCompositionLocalOf { CalmLightExtended }
val LocalReduceMotion = staticCompositionLocalOf { false }

private val CalmDarkColorScheme = darkColorScheme(
    primary = RysalSagePrimaryDark,
    onPrimary = Color(0xFF0E261E),
    primaryContainer = RysalSageSoftDark,
    onPrimaryContainer = Color(0xFFD7EBDF),
    secondary = WaGreenBright,
    onSecondary = Color(0xFF0E261E),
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

private val AmoledColorScheme = CalmDarkColorScheme.copy(
    background = AmoledBg,
    surface = AmoledSurface,
    surfaceVariant = AmoledElevated,
    outline = AmoledOutline,
    outlineVariant = AmoledDivider
)

private val CalmLightColorScheme = lightColorScheme(
    primary = RysalSagePrimaryLight,
    onPrimary = Color(0xFFFCFCF9),
    primaryContainer = RysalSageSoftLight,
    onPrimaryContainer = RysalSageDeep,
    secondary = RysalSageActionLight,
    onSecondary = Color(0xFFFCFCF9),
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
private fun animateScheme(target: ColorScheme, durationMs: Int): ColorScheme {
    if (durationMs <= 0) return target
    val spec = tween<Color>(durationMillis = durationMs)
    val primary by animateColorAsState(target.primary, spec, label = "csPrimary")
    val background by animateColorAsState(target.background, spec, label = "csBg")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "csOnBg")
    val surface by animateColorAsState(target.surface, spec, label = "csSurface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "csOnSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "csSurfaceVar")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "csOnSurfaceVar")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "csPrimCont")
    return target.copy(
        primary = primary,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        primaryContainer = primaryContainer
    )
}

@Composable
fun RysalTheme(
    themeMode: ThemeMode = ThemeMode.WARM_LIGHT,
    language: String = "ar",
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val (targetColors, extended) = when (themeMode) {
        ThemeMode.OBSIDIAN_GOLD -> CalmDarkColorScheme to CalmDarkExtended
        ThemeMode.ROYAL_AMOLED -> AmoledColorScheme to AmoledExtended
        ThemeMode.WARM_LIGHT -> CalmLightColorScheme to CalmLightExtended
    }
    val colors = animateScheme(targetColors, if (reduceMotion) 0 else 220)
    val direction = if (language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val activity = view.context as? android.app.Activity
            val window = activity?.window
            if (window != null) {
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = !extended.isDark
            }
        }
    }
    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalRysalColors provides extended,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = RysalTypography,
            shapes = RysalShapes,
            content = content
        )
    }
}
