package de.defcell.cinekano

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

internal val LocalPhoneBrand = staticCompositionLocalOf { PhoneBrand.BLUE }

@Composable
internal fun CinekanoTheme(brand: PhoneBrand, content: @Composable () -> Unit) {
    val scheme =
        remember(brand) {
            if (tvUi) OceanScheme
            else
                darkColorScheme(
                    primary = Color(brand.accent),
                    onPrimary = Color(brand.background),
                    secondary = Color(brand.secondary),
                    onSecondary = Color(brand.background),
                    tertiary = Color(brand.text),
                    onTertiary = Color(brand.background),
                    background = Color.Black,
                    onBackground = Color(brand.text),
                    surface = Color.Black,
                    onSurface = Color(brand.text),
                    surfaceVariant = Color.Black,
                    onSurfaceVariant = Color(brand.text),
                    surfaceContainer = Color.Black,
                    surfaceContainerLow = Color.Black,
                    surfaceContainerHigh = Color.Black,
                    surfaceContainerHighest = Color.Black,
                    surfaceContainerLowest = Color.Black,
                    surfaceDim = Color.Black,
                    surfaceBright = Color.Black,
                    outline = Color(brand.secondary),
                    outlineVariant = Color(brand.secondary).copy(alpha = .55f),
                )
        }
    CompositionLocalProvider(LocalPhoneBrand provides brand) {
        MaterialTheme(
            scheme,
            typography = de.defcell.cinekano.ui.jellycine.JellyTypography,
            content = content,
        )
    }
}

@Composable
internal fun PhoneBrandLogo(wide: Boolean, modifier: Modifier = Modifier) {
    Image(
        androidx.compose.ui.res.painterResource(if (wide) R.drawable.brand_wordmark else R.drawable.brand_emblem),
        "CINEKANO",
        modifier,
    )
}
