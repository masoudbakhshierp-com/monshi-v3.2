package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ============================================================================
// Core Purple Gradient & Glassmorphic Palette Constants
// ============================================================================
val DarkColorCanvasStart = Color(0xFF0E071D) // Deep cosmic purple top
val DarkColorCanvasEnd = Color(0xFF1E103D) // Deep plum-indigo bottom
val DarkColorSurfaceBase = Color(0xD9211442) // Translucent glass violet card surface
val DarkColorSurfaceElevated = Color(0xF028194E) // Dialogs, dropdowns, bottom sheets
val DarkColorSurfaceVariant = Color(0xB8190E33) // Input pills & nested inner surfaces
val DarkColorOutline = Color(0x4FC4B5FD) // Luminous frosted violet glass border
val DarkColorOutlineVariant = Color(0x30A78BFA)
val DarkColorOnSurface = Color(0xFFF5F3FF) // High-contrast pearl violet-white
val DarkColorOnSurfaceMuted = Color(0xFFC4B5FD) // Muted lavender secondary text

val LightColorCanvasStart = Color(0xFFF7F3FF) // Luminous soft lavender-pearl canvas
val LightColorCanvasEnd = Color(0xFFE6DAFE) // Rich harmonious lilac-violet gradient end
val LightColorSurfaceBase = Color(0xE0FFFFFF) // Frosted pearlescent glass card surface
val LightColorSurfaceElevated = Color(0xF7FAF7FF) // Crisp frosted dialogs & menus
val LightColorSurfaceVariant = Color(0xCCF3ECFF) // Soft lilac input/pill surface
val LightColorOutline = Color(0x528B5CF6) // Crisp violet-tinted glass border
val LightColorOutlineVariant = Color(0x387C3AED)
val LightColorOnSurface = Color(0xFF1E1038) // Deep royal plum readable text
val LightColorOnSurfaceMuted = Color(0xFF5B4882) // Muted violet secondary text

// Purple Brand Tokens (Static & Dynamic)
val PurpleSolidPrimary = Color(0xFF7C3AED) // Solid royal purple for filled badges/containers
val PurpleSolidDeep = Color(0xFF5B21B6)
val PurpleSolidBright = Color(0xFF9333EA)

// Glassmorphic Orange CTA Tokens
val GlassOrangeStart = Color(0xFFFB923C)
val GlassOrangeMid = Color(0xFFF97316)
val GlassOrangeEnd = Color(0xFFEA580C)
val GlassOrangeDeep = Color(0xFFC2410C)
val GlassOrangeBorderLight = Color(0xFFFFEDD5)

// Secondary / Warning & Pending Accents (Warm Orange)
val CleanOrangeAccent = Color(0xFFF97316)

// Alert / Error
val CleanRedError = Color(0xFFF43F5E)

// Semantic Live / Online Indicator (kept subtle for connectivity/answer semantics)
val SemanticOnlineGreen = Color(0xFF10B981)

// Dynamic Purple Brand Accessors (Automatically contrast-calibrated for Light & Dark)
val CleanGreenPrimary: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.primary

val CleanGreenAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.secondary

val CleanGreenDarkHeader: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) Color(0xFF3B1370) else Color(0xFF6D28D9)

// ============================================================================
// Dynamic Theme-Aware Getters (Automatically adapt to Day/Night mode across all screens)
// ============================================================================
val DarkCanvasStart: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) DarkColorCanvasStart else LightColorCanvasStart

val DarkCanvasEnd: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) DarkColorCanvasEnd else LightColorCanvasEnd

val DarkSurfaceBase: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surface

val DarkSurfaceElevated: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) DarkColorSurfaceElevated else LightColorSurfaceElevated

val DarkSurfaceVariant: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surfaceVariant

val DarkOutline: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.outline

val DarkOutlineVariant: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.outlineVariant

val DarkOnSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onSurface

val DarkOnSurfaceMuted: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onSurfaceVariant

val CleanLightBackground: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.background

val CleanLightSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surface

val CleanLightSurfaceVariant: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surfaceVariant

val CleanLightOnSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onSurface

val CleanLightOnSurfaceMuted: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onSurfaceVariant

val CleanLightOutline: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.outline

val CleanLightOutlineVariant: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.outlineVariant

// Dark Surfaces aliases
val CleanDarkBackground: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.background

val CleanDarkSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surface

val CleanDarkSurfaceVariant: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surfaceVariant

val CleanDarkOnSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onSurface

val CleanDarkOutline: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.outline

val CleanDarkOutlineVariant: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.outlineVariant

// Dynamic Containers and Accents
val CleanGreenPrimaryLight: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.primaryContainer

val CleanGreenPrimaryDark: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onPrimaryContainer

val CleanWarningBg: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.tertiaryContainer

val CleanWarningText: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onTertiaryContainer

val CleanRedContainer: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.errorContainer

val GlassCardBorderColor: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) Color(0x52C4B5FD) else Color(0x558B5CF6)

val HeaderSubtitleColor: Color
    @Composable
    @ReadOnlyComposable
    get() = Color(0xFFE9D5FF)

// ============================================================================
// Purple & Glassmorphic Gradients (Light & Dark Harmonized)
// ============================================================================
val ModernAppBackgroundGradient: Brush
    @Composable
    get() = if (LocalIsDarkTheme.current) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0E071D),
                Color(0xFF1A0F36),
                Color(0xFF231147),
                Color(0xFF120926)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFF8F5FF),
                Color(0xFFEEE4FF),
                Color(0xFFE4D5FE),
                Color(0xFFF3ECFF)
            )
        )
    }

val ModernCardGradient: Brush
    @Composable
    get() = if (LocalIsDarkTheme.current) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xD42A1B52),
                Color(0xBD1A1036)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color(0xE8FFFFFF),
                Color(0xD4F2E9FF)
            )
        )
    }

val ModernHeaderGradient: Brush
    @Composable
    get() = if (LocalIsDarkTheme.current) {
        Brush.horizontalGradient(
            colors = listOf(Color(0xFF2E1065), Color(0xFF5B21B6), Color(0xFF7C3AED))
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(Color(0xFF5B21B6), Color(0xFF7C3AED), Color(0xFF9333EA))
        )
    }

val ModernPrimaryButtonGradient: Brush
    @Composable
    get() = if (LocalIsDarkTheme.current) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xEBFF8A2B),
                Color(0xDCF97316),
                Color(0xD9C2410C)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color(0xF5FB923C),
                Color(0xF5F97316),
                Color(0xEBE04F0A)
            )
        )
    }

val ModernPurpleBubbleGradient: Brush
    @Composable
    get() = if (LocalIsDarkTheme.current) {
        Brush.horizontalGradient(
            colors = listOf(Color(0xFF5B21B6), Color(0xFF7C3AED))
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(Color(0xFF6D28D9), Color(0xFF9333EA))
        )
    }

val ModernWarningGradient: Brush
    get() = Brush.horizontalGradient(
        colors = listOf(Color(0xFFEA580C), Color(0xFFF97316))
    )

val ModernBottomNavGradient: Brush
    @Composable
    get() = if (LocalIsDarkTheme.current) {
        Brush.verticalGradient(listOf(Color(0xEB221445), Color(0xF7120A26)))
    } else {
        Brush.verticalGradient(listOf(Color(0xEDFCF9FF), Color(0xF5EDE2FF)))
    }

// Aliases for backwards compatibility with existing screen references
val CleanBluePrimary: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenPrimary

val CleanBluePrimaryLight: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenAccent

val CleanBlueOnPrimary = Color(0xFFFFFFFF)

val CleanBlueContainer: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.primaryContainer

val CleanBlueOnContainer: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onPrimaryContainer

val CleanTealAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenAccent

val CleanTealContainer: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.secondaryContainer

val CleanPurpleAccent = CleanOrangeAccent

val CleanPurpleContainer: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.tertiaryContainer

val CleanRedAccent = CleanRedError

val EmeraldMint: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenPrimaryLight

val EmeraldDarkGreen: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenPrimary

val GoldLight: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanWarningBg

val GoldAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanWarningText

// Semantic Status Colors
val StatusPendingBg: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanWarningBg

val StatusPendingText: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanWarningText

val StatusAssignedBg: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanWarningBg

val StatusAssignedText: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanWarningText

val StatusInspectionBg: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenPrimaryLight

val StatusInspectionText: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenPrimaryDark

val StatusWorkshopBg: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenPrimaryLight

val StatusWorkshopText: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenAccent

val StatusSettledBg: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenPrimaryLight

val StatusSettledText: Color
    @Composable
    @ReadOnlyComposable
    get() = CleanGreenAccent
