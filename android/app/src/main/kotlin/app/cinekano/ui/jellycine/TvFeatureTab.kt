// Adapted from JellyCine TV FeatureTab.kt. Copyright JellyCine contributors. GPL-3.0.
package app.cinekano

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.Models.Anime
import kotlinx.coroutines.launch

@Composable
internal fun TvFeatureTab(m: PhoneModel, featured: List<Anime>) {
    var profile by remember { mutableStateOf(false) }
    val height = (LocalConfiguration.current.screenHeightDp.dp * .62f).coerceIn(380.dp, 620.dp)
    Box(Modifier.fillMaxWidth().height(if (featured.isEmpty()) 72.dp else height)) {
        if (featured.isNotEmpty()) {
            val pager = rememberPagerState(pageCount = { featured.size })
            val scope = rememberCoroutineScope()
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                val item = featured[page]
                val artwork = heroMetadata(item, m.media, m.en, m.customTitle(item.url))
                Box(Modifier.fillMaxSize()) {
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
                        Text(
                            m.displayTitle(item.url, artwork?.title.orEmpty().ifBlank { item.title }),
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val heroLabel = item.label.ifBlank { metadataBadgeLabel(artwork) }
                        if (heroLabel.isNotBlank()) Text(heroLabel, color = Muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { m.openDetail(item.url) },
                                modifier = Modifier.tvFocus(RoundedCornerShape(50)),
                            ) {
                                Text(m.tr("Details", "Details"))
                            }
                            if (featured.size > 1) {
                                Button(
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = TvLight),
                                    onClick = {
                                        scope.launch {
                                            pager.animateScrollToPage((page + 1) % featured.size)
                                        }
                                    },
                                    modifier = Modifier.tvFocus(RoundedCornerShape(50)),
                                ) {
                                    Text(m.tr("Nächster Titel", "Next title"))
                                }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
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
