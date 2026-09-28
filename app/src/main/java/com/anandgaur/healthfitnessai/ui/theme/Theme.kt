package com.anandgaur.healthfitnessai.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * VitalAI theme. Always light + branded with a single calm health-green accent (dynamic color and
 * gradients intentionally disabled) so the identity is clean and consistent on every device.
 */
private val VitalColorScheme = lightColorScheme(
    primary = Primary,
    onPrimary = OnAccent,
    primaryContainer = PrimarySoft,
    onPrimaryContainer = PrimaryDeep,
    secondary = Teal,
    onSecondary = OnAccent,
    secondaryContainer = TealSoft,
    onSecondaryContainer = TealDeep,
    tertiary = Sky,
    onTertiary = OnAccent,
    background = AppBackground,
    onBackground = InkStrong,
    surface = SurfaceWhite,
    onSurface = InkStrong,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = InkMuted,
    outline = Hairline,
    outlineVariant = Hairline,
    error = Red,
    onError = OnAccent,
    errorContainer = DangerSoft,
    onErrorContainer = Red,
)

private val VitalShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

/**
 * Central brand "fills". These are intentionally SOLID (no gradients) — kept as [Brush] so existing
 * call sites compile unchanged while rendering a flat, premium health-green.
 */
object VitalGradients {
    val brand: Brush = SolidColor(Primary)
    val brandVertical: Brush = SolidColor(Primary)
    val brandSoft: Brush = SolidColor(PrimarySoft)
    val heroSweep: Brush = SolidColor(Primary)
}

@Composable
fun HealthFitnessAITheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = true
        }
    }

    MaterialTheme(
        colorScheme = VitalColorScheme,
        typography = Typography,
        shapes = VitalShapes,
        content = content,
    )
}
