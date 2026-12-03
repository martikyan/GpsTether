package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = SignalTealDark,
    onPrimary = OnSignalTealDark,
    primaryContainer = SignalTealContainerDark,
    onPrimaryContainer = OnSignalTealContainerDark,
    secondary = SatelliteSlateDark,
    onSecondary = OnSatelliteSlateDark,
    secondaryContainer = SatelliteSlateContainerDark,
    onSecondaryContainer = OnSatelliteSlateContainerDark,
    tertiary = BeaconAmberDark,
    onTertiary = OnBeaconAmberDark,
    tertiaryContainer = BeaconAmberContainerDark,
    onTertiaryContainer = OnBeaconAmberContainerDark,
    background = CockpitBackgroundDark,
    onBackground = OnCockpitBackgroundDark,
    surface = CockpitSurfaceDark,
    onSurface = OnCockpitBackgroundDark,
    surfaceContainerLow = CockpitSurfaceContainerLowDark,
    surfaceContainer = CockpitSurfaceContainerDark,
    surfaceContainerHigh = CockpitSurfaceContainerHighDark,
    outline = CockpitOutlineDark,
    outlineVariant = CockpitOutlineVariantDark,
    error = StatusErrorDark,
    errorContainer = StatusErrorContainerDark,
    onErrorContainer = OnStatusErrorContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = SignalTealLight,
    onPrimary = OnSignalTealLight,
    primaryContainer = SignalTealContainerLight,
    onPrimaryContainer = OnSignalTealContainerLight,
    secondary = SatelliteSlateLight,
    onSecondary = OnSatelliteSlateLight,
    secondaryContainer = SatelliteSlateContainerLight,
    onSecondaryContainer = OnSatelliteSlateContainerLight,
    tertiary = BeaconAmberLight,
    onTertiary = OnBeaconAmberLight,
    tertiaryContainer = BeaconAmberContainerLight,
    onTertiaryContainer = OnBeaconAmberContainerLight,
    background = MineralBackgroundLight,
    onBackground = OnMineralBackgroundLight,
    surface = MineralSurfaceLight,
    onSurface = OnMineralBackgroundLight,
    surfaceContainerLow = MineralSurfaceContainerLowLight,
    surfaceContainer = MineralSurfaceContainerLight,
    surfaceContainerHigh = MineralSurfaceContainerHighLight,
    outline = MineralOutlineLight,
    outlineVariant = MineralOutlineVariantLight,
    error = StatusErrorLight,
    errorContainer = StatusErrorContainerLight,
    onErrorContainer = OnStatusErrorContainerLight,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GpsTetherTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content,
    )
}
