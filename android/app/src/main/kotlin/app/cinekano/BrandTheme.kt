package app.cinekano

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource

internal val LocalPhoneBrand = staticCompositionLocalOf { PhoneBrand.BLUE }
internal val LocalTvUi = staticCompositionLocalOf { false }

@Composable
internal fun CinekanoTheme(brand: PhoneBrand, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val tv = remember(context) { isTvDevice(context) }
    val scheme = remember(brand, tv) {
        if (tv) oceanScheme(true)
        else darkColorScheme(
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
    CompositionLocalProvider(
        LocalTvUi provides tv,
        LocalPhoneBrand provides brand,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = app.cinekano.ui.jellycine.JellyTypography,
            content = content,
        )
    }
}

@Composable
internal fun PhoneBrandLogo(wide: Boolean, modifier: Modifier = Modifier) {
    Image(
        painterResource(if (wide) R.drawable.brand_wordmark else R.drawable.brand_emblem),
        "CINEKANO",
        modifier,
    )
}
