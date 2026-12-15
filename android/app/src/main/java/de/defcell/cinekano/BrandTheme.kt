package de.defcell.cinekano

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext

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
                    background = Color(brand.background),
                    onBackground = Color(brand.text),
                    surface = Color(brand.surface),
                    onSurface = Color(brand.text),
                    surfaceVariant = Color(brand.surface),
                    onSurfaceVariant = Color(brand.text),
                    surfaceContainer = Color(brand.surface),
                    surfaceContainerLow = Color(brand.top),
                    surfaceContainerHigh = Color(brand.surface),
                    surfaceContainerHighest = Color(brand.surface),
                    surfaceContainerLowest = Color(brand.background),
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
    val context = LocalContext.current
    val brand = LocalPhoneBrand.current
    val bitmap =
        remember(context, brand, wide) {
            val file = if (wide) "wordmark.png" else "emblem.png"
            context.assets.open("${brand.assetFolder()}/$file").use {
                BitmapFactory.decodeStream(it).asImageBitmap()
            }
        }
    Image(bitmap, "CINEKANO", modifier)
}
