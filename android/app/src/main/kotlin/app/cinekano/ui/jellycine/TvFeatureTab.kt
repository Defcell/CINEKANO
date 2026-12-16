// Adapted from JellyCine TV FeatureTab.kt. Copyright JellyCine contributors. GPL-3.0.
package app.cinekano

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cinekano.core.Models.Anime
import kotlinx.coroutines.delay

@Composable
internal fun TvFeatureTab(m: PhoneModel, featured: List<Anime>) {
    var profile by remember { mutableStateOf(false) }
    val height = (LocalConfiguration.current.screenHeightDp.dp * .62f).coerceIn(380.dp, 620.dp)
    Box(Modifier.fillMaxWidth().height(if (featured.isEmpty()) 72.dp else height)) {
        if (featured.isNotEmpty()) {
            var page by remember(m.media, featured.map { it.url }) { mutableIntStateOf(0) }
            val activeIndex = page.mod(featured.size)
            val currentItem = featured[activeIndex]
            LaunchedEffect(m.media, currentItem.url, featured) {
                if (featured.size > 1) {
                    delay(10000)
                    page = (activeIndex + 1) % featured.size
                }
            }
            if (featured.size > 1) {
                val nextItem = featured[(activeIndex + 1) % featured.size]
                heroMetadata(nextItem, m.media, m.en, m.customTitle(nextItem.url))
            }

            Box(Modifier.fillMaxSize()) {
                Crossfade(
                    targetState = currentItem,
                    animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
                    label = "tv_hero_backdrop",
                    modifier = Modifier.fillMaxSize(),
                ) { item ->
                    val artwork = heroMetadata(item, m.media, m.en, m.customTitle(item.url))
                    Artwork(
                        artwork?.backdrop.orEmpty().ifBlank {
                            artwork?.poster.orEmpty().ifBlank {
                                item.backdrop.ifBlank { item.poster }
                            }
                        },
                        null,
                        Modifier.fillMaxSize(),
                        1920,
                        anime = item,
                        site = m.site,
                        source = m.artworkSource(),
                        fallbackUrl = item.backdrop.ifBlank { item.poster },
                        media = m.media,
                        en = m.en,
                    )
                }
                Box(
                    Modifier.fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    TvBackground,
                                    TvBackground.copy(alpha = .2f),
                                    Color.Transparent,
                                )
                            )
                        )
                )
                Box(
                    Modifier.fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Transparent, TvBackground)
                            )
                        )
                )
                Column(
                    Modifier.align(Alignment.BottomStart)
                        .widthIn(max = 460.dp)
                        .padding(start = 42.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Crossfade(
                        targetState = currentItem,
                        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
                        label = "tv_hero_text",
                    ) { item ->
                        val artwork = heroMetadata(item, m.media, m.en, m.customTitle(item.url))
                        LaunchedEffect(item.url) { m.prepareFeatured(item) }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeroTitle(
                                title = artwork?.title.orEmpty().ifBlank { item.title },
                                logo = artwork?.logo.orEmpty(),
                            )
                            val heroLabel = heroMetadataLabel(
                                m.mediaBadgeLabel(),
                                artwork,
                                m.featuredInfo[item.url]?.label.orEmpty().ifBlank { item.label },
                            )
                            if (heroLabel.isNotBlank()) Text(heroLabel, color = Muted)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { m.openDetail(currentItem.url) },
                            shape = CircleShape,
                            modifier = Modifier.tvFocus(CircleShape),
                        ) {
                            Text(m.tr("Details", "Details"))
                        }
                        if (featured.size > 1) {
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = TvLight),
                                onClick = { page = (activeIndex + 1) % featured.size },
                                shape = CircleShape,
                                modifier = Modifier.tvFocus(CircleShape),
                            ) {
                                Text(m.tr("Nächster Titel", "Next title"))
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(start = 48.dp, end = 16.dp, top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf("anime", "movies", "series").forEach { category ->
                    val selected = category == m.media
                    Column(
                        Modifier.tvFocus(RoundedCornerShape(50))
                            .testTag("tv-category-" + category)
                            .onPreviewKeyEvent { event ->
                                if (
                                    event.type == KeyEventType.KeyDown &&
                                        event.key in
                                        listOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)
                                ) {
                                    if (event.nativeKeyEvent.repeatCount == 0) m.navigate(category)
                                    true
                                } else false
                            }
                            .tvFocusAction { m.navigate(category) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            m.categoryTitle(category),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            Modifier.width(if (selected) 18.dp else 0.dp)
                                .height(2.dp)
                                .background(TvLight)
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(
                    painterResource(R.drawable.brand_wordmark),
                    "CINEKANO",
                    Modifier.width(116.dp).height(28.dp),
                )
                IconButton(onClick = { profile = true }, modifier = Modifier.tvFocus(CircleShape)) {
                    Icon(Icons.Rounded.Person, m.tr("Profil", "Profile"))
                }
            }
        }
    }
    if (profile) AccountOverview(m) { profile = false }
}
