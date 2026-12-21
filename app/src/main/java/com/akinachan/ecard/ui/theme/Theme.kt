package com.akinachan.ecard.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = WalletBlueDark,
    onPrimary = WalletOnBlueDark,
    primaryContainer = WalletBlueContainerDark,
    onPrimaryContainer = WalletOnBlueContainerDark,
    secondary = WalletSecondaryDark,
    secondaryContainer = WalletSecondaryContainerDark,
    onSecondaryContainer = WalletOnSecondaryContainerDark,
    background = WalletSurfaceDark,
    surface = WalletSurfaceDark,
    surfaceContainerLow = WalletSurfaceContainerLowDark,
    surfaceContainer = WalletSurfaceContainerDark,
    surfaceContainerHigh = WalletSurfaceContainerHighDark,
    onBackground = WalletOnSurfaceDark,
    onSurface = WalletOnSurfaceDark,
    onSurfaceVariant = WalletOnSurfaceVariantDark,
    outlineVariant = WalletOutlineVariantDark
)

private val LightColorScheme = lightColorScheme(
    primary = WalletBlueLight,
    onPrimary = WalletOnBlueLight,
    primaryContainer = WalletBlueContainerLight,
    onPrimaryContainer = WalletOnBlueContainerLight,
    secondary = WalletSecondaryLight,
    secondaryContainer = WalletSecondaryContainerLight,
    onSecondaryContainer = WalletOnSecondaryContainerLight,
    background = WalletSurfaceLight,
    surface = WalletSurfaceLight,
    surfaceContainerLow = WalletSurfaceContainerLowLight,
    surfaceContainer = WalletSurfaceContainerLight,
    surfaceContainerHigh = WalletSurfaceContainerHighLight,
    onBackground = WalletOnSurfaceLight,
    onSurface = WalletOnSurfaceLight,
    onSurfaceVariant = WalletOnSurfaceVariantLight,
    outlineVariant = WalletOutlineVariantLight
)

@Composable
fun ECardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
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
        content = content
    )
}
