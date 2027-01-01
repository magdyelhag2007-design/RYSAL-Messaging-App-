package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// RYSAL Touch — Calm Eye-Comfort Palette (ZERO neon green, ZERO loud blue/purple, ZERO gold)
// Natural botanical sage-emerald identity tuned for long reading comfort in Light & Dark modes.

// Core RYSAL Natural Greens
val RysalSagePrimaryLight = Color(0xFF2E6F56)   // Calm natural forest-sage (WCAG AA+ on white/warm-white)
val RysalSagePrimaryDark = Color(0xFF6AB095)    // Restful desaturated sage accent for dark charcoal
val RysalSageActionLight = Color(0xFF357A60)    // Slightly warmer action green for buttons/FAB
val RysalSageActionDark = Color(0xFF4F967B)     // Soft emerald-sage for dark buttons/active chips
val RysalSageDeep = Color(0xFF235744)           // Deep calm pine for subtle emphasis
val RysalSageSoftLight = Color(0xFFDCEEE1)      // Soft outgoing bubble & active pill (Light)
val RysalSageSoftDark = Color(0xFF214237)       // Calm deep sage pill / container (Dark)
val RysalBubbleOutDark = Color(0xFF20463A)      // Restful dark mode outgoing bubble

// Backwards-compatible aliases (mapped strictly to calm RYSAL sage tones)
val WaGreenPrimary = RysalSagePrimaryLight
val WaGreenAction = RysalSageActionDark
val WaGreenBright = Color(0xFF5FA889)           // Soft natural online indicator (no neon!)
val WaGreenSoftDark = RysalSageSoftDark
val WaGreenSoftLight = RysalSageSoftLight
val WaGreenBubbleDark = RysalBubbleOutDark
val WaGreenTealDeep = RysalSageDeep

val GoldPrimary = RysalSageActionLight
val GoldBright = WaGreenBright
val GoldMuted = RysalSagePrimaryLight
val GoldAntiqueLight = RysalSagePrimaryLight
val GoldContainerDark = RysalSageSoftDark
val GoldContainerLight = RysalSageSoftLight

// Dark Mode — Restful Warm Charcoal (NOT pure black, zero harsh contrast glare)
val ObsidianBg = Color(0xFF161B1A)
val ObsidianSurface = Color(0xFF1E2524)
val ObsidianElevated = Color(0xFF262F2D)
val ObsidianOutline = Color(0xFF323D3A)
val ObsidianDivider = Color(0xFF283230)
val ObsidianBubbleOutgoing = RysalBubbleOutDark
val ObsidianBubbleIncoming = Color(0xFF232B29)
val ObsidianQuoteBg = Color(0xFF19372D)
val ObsidianComposerBg = Color(0xFF161B1A)
val ObsidianComposerInput = Color(0xFF252E2C)
val ObsidianDatePill = Color(0xE8212A28)
val ObsidianChatCanvas = Color(0xFF141918)

// AMOLED Mode — Softened deep slate-black option (kept gentle on eyes)
val AmoledBg = Color(0xFF0A0D0C)
val AmoledSurface = Color(0xFF121716)
val AmoledElevated = Color(0xFF1A2220)
val AmoledOutline = Color(0xFF26302E)
val AmoledDivider = Color(0xFF1C2422)
val AmoledBubbleOutgoing = Color(0xFF1B3B31)
val AmoledBubbleIncoming = Color(0xFF171E1C)
val AmoledDatePill = Color(0xE8161D1B)

// Light Mode — Warm Off-White & Soft Neutral Paper
val IvoryBg = Color(0xFFF7F6F2)
val IvorySurface = Color(0xFFFCFCF9)
val IvoryElevated = Color(0xFFEFEEE8)
val IvoryOutline = Color(0xFFDCDBD3)
val IvoryDivider = Color(0xFFE5E4DC)
val IvoryBubbleOutgoing = RysalSageSoftLight
val IvoryBubbleIncoming = Color(0xFFFCFCF9)
val IvoryQuoteBg = Color(0xFFCDE4D4)
val IvoryComposerBg = Color(0xFFEDEBE4)
val IvoryComposerInput = Color(0xFFFCFCF9)
val IvoryDatePill = Color(0xF2F7F6F2)
val WaChatBgLight = Color(0xFFEDEBE4)

// Typography Neutrals (high legibility, low eye fatigue)
val TextPrimaryDark = Color(0xFFE3E7E5)         // Soft off-white
val TextSecondaryDark = Color(0xFF96A39E)       // Calm light sage-gray
val TextPrimaryLight = Color(0xFF1E2623)        // Clear warm charcoal
val TextSecondaryLight = Color(0xFF56645F)      // Clear muted slate (WCAG AA+)

// Semantic Status Accents — Softened & Eye-Friendly
val EmeraldOnline = Color(0xFF4C9A7A)
val CrimsonDanger = Color(0xFFC95A52)
val AmberWarning = Color(0xFF9E7B42)
val InfoBlue = Color(0xFF4E7E86)                // Calm slate-teal (no loud neon blue)
val ReadTickLight = Color(0xFF2F8278)           // Calm read-receipt teal
val ReadTickDark = Color(0xFF6BBDB3)            // Gentle dark-mode read tick
val VioletBadge = Color(0xFF6D6A8A)             // Muted dusty slate-violet
val TealBadge = Color(0xFF3A7B68)
val StarMutedAccent = Color(0xFFC29044)         // Calm warm ochre for starred icon
