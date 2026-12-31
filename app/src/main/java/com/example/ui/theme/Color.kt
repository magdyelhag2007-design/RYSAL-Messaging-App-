package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// RYSAL × WhatsApp Authentic Palette — ZERO GOLD anywhere inside the app!
val WaGreenPrimary = Color(0xFF008069)       // Classic WhatsApp deep teal-green header/buttons
val WaGreenAction = Color(0xFF00A884)        // Vibrant WhatsApp emerald green (dark mode accent / FAB)
val WaGreenBright = Color(0xFF25D366)        // Signature WhatsApp bright green (online / badges)
val WaGreenSoftDark = Color(0xFF103529)      // Active chip / nav pill in dark mode
val WaGreenSoftLight = Color(0xFFD9FDD3)     // Active chip / nav pill / sent bubble in light mode
val WaGreenBubbleDark = Color(0xFF005C4B)    // Iconic WhatsApp dark mode sent bubble
val WaGreenTealDeep = Color(0xFF004D40)      // Deep teal accent

// Backwards-compatible aliases (mapped 100% to WhatsApp greens so ZERO gold can render)
val GoldPrimary = WaGreenAction
val GoldBright = WaGreenBright
val GoldMuted = WaGreenPrimary
val GoldAntiqueLight = WaGreenPrimary
val GoldContainerDark = WaGreenSoftDark
val GoldContainerLight = WaGreenSoftLight

// Dark — Authentic WhatsApp Dark Mode (deep blue-charcoal, super easy on the eyes)
val ObsidianBg = Color(0xFF0B141A)
val ObsidianSurface = Color(0xFF1F2C34)
val ObsidianElevated = Color(0xFF2A3942)
val ObsidianOutline = Color(0xFF2C3B44)
val ObsidianDivider = Color(0xFF1F2C34)
val ObsidianBubbleOutgoing = WaGreenBubbleDark
val ObsidianBubbleIncoming = Color(0xFF202C33)
val ObsidianQuoteBg = Color(0xFF025144)
val ObsidianComposerBg = Color(0xFF0B141A)
val ObsidianComposerInput = Color(0xFF2A3942)
val ObsidianDatePill = Color(0xE6182229)

// AMOLED — True Pure Black + WhatsApp Emerald
val AmoledBg = Color(0xFF000000)
val AmoledSurface = Color(0xFF0D1419)
val AmoledElevated = Color(0xFF162127)
val AmoledOutline = Color(0xFF202D35)
val AmoledDivider = Color(0xFF141E24)
val AmoledBubbleOutgoing = Color(0xFF005142)
val AmoledBubbleIncoming = Color(0xFF162026)
val AmoledDatePill = Color(0xE6141F25)

// Light — Authentic WhatsApp Green & White
val IvoryBg = Color(0xFFFFFFFF)
val IvorySurface = Color(0xFFFFFFFF)
val IvoryElevated = Color(0xFFF0F2F5)
val IvoryOutline = Color(0xFFE0E6E9)
val IvoryDivider = Color(0xFFE9EDEF)
val IvoryBubbleOutgoing = Color(0xFFD9FDD3)
val IvoryBubbleIncoming = Color(0xFFFFFFFF)
val IvoryQuoteBg = Color(0xFFCFF4C8)
val IvoryComposerBg = Color(0xFFEFEAE2)
val IvoryComposerInput = Color(0xFFFFFFFF)
val IvoryDatePill = Color(0xF0FFFFFF)
val WaChatBgLight = Color(0xFFEFEAE2)

// Typography Neutrals
val TextPrimaryDark = Color(0xFFE9EDEF)
val TextSecondaryDark = Color(0xFF8696A0)
val TextPrimaryLight = Color(0xFF111B21)
val TextSecondaryLight = Color(0xFF667781)

// Semantic Status Accents (no gold/yellow accents)
val EmeraldOnline = Color(0xFF25D366)
val CrimsonDanger = Color(0xFFEA4335)
val AmberWarning = Color(0xFF008069) // Mapped to calm teal-green (no yellow/gold banners)
val InfoBlue = Color(0xFF53BDEB)
val ReadTickLight = Color(0xFF53BDEB)
val VioletBadge = Color(0xFF7C6CE0)
val TealBadge = Color(0xFF00A884)
