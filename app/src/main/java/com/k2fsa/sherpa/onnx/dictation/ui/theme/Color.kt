package com.k2fsa.sherpa.onnx.dictation.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ==========================================
// 1. Raw Static Colors (for non-composable / initializers)
// ==========================================
val RawDarkBackground = Color(0xFF121214)
val RawDarkCardBackground = Color(0xFF1C1C1F)
val RawDarkCardBorder = Color(0xFF2D2B28)
val RawDarkCardHighlight = Color(0xFF262522)
val RawDarkTextPrimary = Color(0xFFF7F4EE)
val RawDarkTextSecondary = Color(0xFFA39B8F)
val RawDarkTextMuted = Color(0xFF726B61)
val RawDarkBottomNav = Color(0xFF1A1A1D)

val RawLightBackground = Color(0xFFF7F4EE)
val RawLightCardBackground = Color(0xFFFFFFFF)
val RawLightCardBorder = Color(0x0F18181B)
val RawLightCardHighlight = Color(0xFFF1ECE1)
val RawLightTextPrimary = Color(0xFF18181B)
val RawLightTextSecondary = Color(0xFF52525B)
val RawLightTextMuted = Color(0xFF8E8E93)
val RawLightBottomNav = Color(0xFFFFFFFF)

// 黑金声学 · 杂志编辑风 (Black-Gold Acoustic Editorial)
val WarmGold = Color(0xFFC88D32)
val WarmGoldLight = Color(0xFFD49B3B)
val WarmGoldDark = Color(0xFF9E6C1E)
val WarmCreamBg = Color(0xFFF1ECE1)
val WarmCardBorder = Color(0x0F18181B)
val DarkEspresso = Color(0xFF18181B)

val EditorialSurfaceDark = Color(0xFF161618)
val EditorialSurfaceDark2 = Color(0xFF222124)
val EditorialInkOnDark = Color(0xFFFAF8F5)
val EditorialInkOnDarkMuted = Color(0xFFA19B91)
val EditorialAccentSoft = Color(0x24C88D32)
val EditorialAccentGlow = Color(0x4DD49B3B)
val EditorialGoldSoft = Color(0xFFFBF4E8)
val EditorialGoldBorder = Color(0x40C88D32)
val EditorialBorderStrong = Color(0x1F18181B)
val EditorialEmerald = Color(0xFF15803D)
val EditorialEmeraldBright = Color(0xFF34D399)
val EditorialEmeraldSoft = Color(0xFFECFDF5)
val EditorialTerracotta = Color(0xFFC85A44)
val EditorialTerracottaSoft = Color(0xFFFDF2F0)
val EditorialSlate = Color(0xFF3B5B78)
val EditorialSlateSoft = Color(0xFFF0F4F8)
val EditorialSage = Color(0xFF15803D)
val EditorialSageSoft = Color(0xFFECFDF5)
val EditorialTransferBg = Color(0xFFF3E9D6)
val EditorialTransferInk = Color(0xFF7A541A)

// Static Accent & State Colors (harmonized to Editorial Black-Gold)
val AccentOrange = Color(0xFFC88D32)
val AccentOrangeLight = Color(0xFFD49B3B)
val AccentOrangeDark = Color(0xFF9E6C1E)
val AccentOrangeTransparent = Color(0x24C88D32)

val StateSuccess = Color(0xFF15803D)
val SuccessGreen = Color(0xFF15803D)
val StateBlue = Color(0xFF3B5B78)
val StatePurple = Color(0xFF9E6C1E)

// ==========================================
// 2. Dynamic Composable Colors (flip dynamically based on light/dark mode)
// ==========================================
val DarkBackground: Color
    @Composable
    get() = LocalAppColors.current.background

val CardBackground: Color
    @Composable
    get() = LocalAppColors.current.cardBackground

val CardBorder: Color
    @Composable
    get() = LocalAppColors.current.cardBorder

val CardHighlight: Color
    @Composable
    get() = LocalAppColors.current.cardHighlight

val TextPrimary: Color
    @Composable
    get() = LocalAppColors.current.textPrimary

val TextSecondary: Color
    @Composable
    get() = LocalAppColors.current.textSecondary

val TextMuted: Color
    @Composable
    get() = LocalAppColors.current.textMuted

val SurfaceDark: Color
    @Composable
    get() = LocalAppColors.current.surfaceVariant

val BottomNavBackground: Color
    @Composable
    get() = LocalAppColors.current.bottomNavBackground
