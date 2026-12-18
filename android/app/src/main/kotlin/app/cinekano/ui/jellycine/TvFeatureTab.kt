// Adapted from JellyCine TV FeatureTab.kt. Copyright JellyCine contributors. GPL-3.0.
package app.cinekano

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cinekano.core.Models.Anime
import kotlinx.coroutines.delay

@Composable
internal fun TvFeatureTab(
    m: PhoneModel,
    featured: List<Anime>,
    detailsFocus: FocusRequester,
    onControlsFocused: (Boolean) -> Unit,
) {
    var profile by remember { mutableStateOf(false) }
    val height = (LocalConfiguration.current.screenHeightDp.dp * .63f).coerceIn(240.dp, 520.dp)
    Box(Modifier.fillMaxWidth().height(if (featured.isEmpty()) 72.dp else height)) {
        if (featured.isNotEmpty()) {
            var page by remember(m.media, featured.map { it.url }) { mutableIntStateOf(0) }
            val activeIndex = page.mod(featured.size)
            val currentItem = featured[activeIndex]
            val anchor = rememberCover(currentItem.url)
            FocusTvEntry(m, "home", detailsFocus)
            LaunchedEffect(m.media, currentItem.url, featured, m.route) {
                if (m.route == "detail") return@LaunchedEffect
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
                        anime = item, anchor = anchor.takeIf { item == currentItem },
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
                        .fillMaxWidth()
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
                        Box(Modifier.widthIn(max = 460.dp)) {
                            HeroTitle(
                                title = artwork?.title.orEmpty().ifBlank { item.title },
                                logo = artwork?.logo.orEmpty(),
                            )
                        }
                    }
                    val artwork = heroMetadata(currentItem, m.media, m.en, m.customTitle(currentItem.url))
                    val heroLabel = heroMetadataLabel(
                        m.mediaBadgeLabel(), artwork,
                        m.featuredInfo[currentItem.url]?.label.orEmpty().ifBlank { currentItem.label },
                    )
                    Row(Modifier.onFocusChanged { onControlsFocused(it.hasFocus) }.focusGroup(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (featured.size > 1) {
                            TvHeroArrow(m.tr("Vorheriger Titel", "Previous title"), "left") {
                                page = (activeIndex + featured.size - 1) % featured.size
                            }
                        }
                        androidx.compose.material3.Surface(
                            shape = CircleShape,
                            color = Ocean,
                            contentColor = Color.Black,
                            modifier = Modifier.focusRequester(detailsFocus).focusRequester(anchor.focus).tvFocus(CircleShape)
                                .testTag("tv-hero-details")
                                .tvFocusAction { anchor.open(m, currentItem.url) },
                        ) {
                            Text(m.tr("Details", "Details"), Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                                style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
                        }
                        if (featured.size > 1) {
                            TvHeroArrow(m.tr("Nächster Titel", "Next title"), "right") {
                                page = (activeIndex + 1) % featured.size
                            }
                        }
                        Text(
                            heroLabel,
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                            color = Muted,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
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
                listOf("anime", "series", "movies").forEach { category ->
                    val selected = category == m.media
                    val categoryFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                    FocusTvEntry(m, "home", categoryFocus, featured.isEmpty() && !m.busy && selected)
                    Column(
                        Modifier.focusRequester(categoryFocus).tvFocus(RoundedCornerShape(50))
                            .testTag("tv-category-" + category)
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
                Box(
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("tv_top_bar_logo"),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(R.drawable.brand_wordmark),
                        "CINEKANO",
                        Modifier.width(116.dp).height(28.dp),
                    )
                }
                HeaderProfileAndNotificationButtons(
                    m = m,
                    onOpenProfileMenu = { profile = true },
                    pillStyle = false,
                )
            }
        }
    }
    if (profile) AccountOverview(m) { profile = false }
}

@Composable
private fun TvHeroArrow(label: String, direction: String, move: () -> Unit) {
    androidx.compose.material3.Surface(
        shape = CircleShape,
        color = Color.Black,
        contentColor = TvLight,
        modifier = Modifier.size(42.dp).tvFocus(CircleShape)
            .testTag("tv-hero-$direction").tvFocusAction(move),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                if (direction == "left") "‹" else "›",
                Modifier.semantics { contentDescription = label },
                style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
            )
        }
    }
}
