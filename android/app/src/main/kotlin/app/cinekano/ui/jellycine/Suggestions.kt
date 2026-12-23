// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.Models.Anime
import kotlin.math.abs

@Composable
internal fun SuggestionsStoriesView(m: PhoneModel, suggestions: List<Anime>) {
    if (suggestions.isEmpty()) return
    val itemCount = suggestions.size
    val initialPage =
        remember(itemCount) {
            if (itemCount <= 1) {
                0
            } else {
                val midpoint = Int.MAX_VALUE / 2
                midpoint - (midpoint % itemCount)
            }
        }
    val pagerState =
        rememberPagerState(
            initialPage = initialPage,
            pageCount = { if (itemCount <= 1) 1 else Int.MAX_VALUE },
        )
    val currentItemIndex = ((pagerState.currentPage % itemCount) + itemCount) % itemCount
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val isTablet = screenWidthDp >= 600.dp
    val tabletPageWidth = 320.dp
    val navigationBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val horizontalContentPadding =
        if (isTablet) {
            ((screenWidthDp - tabletPageWidth) / 2).coerceAtLeast(24.dp)
        } else {
            60.dp
        }
    val pagerBottomPadding = 72.dp + navigationBarInset
    val detailsBottomPadding = 160.dp + navigationBarInset
    val indicatorBottomPadding = 118.dp + navigationBarInset

    Box(Modifier.fillMaxSize()) {
        val current = suggestions[currentItemIndex]
        val currentMeta = heroMetadata(current, m.media, m.en)
        val currentBackdrop =
            currentMeta?.backdrop.orEmpty().ifBlank { current.backdrop.ifBlank { current.poster } }
        Artwork(
            currentBackdrop,
            null,
            Modifier.fillMaxSize(),
            1200,
            anime = current,
            site = m.site,
            source = m.artworkSource(),
            fallbackUrl = current.backdrop.ifBlank { current.poster },
            media = m.media,
            en = m.en,
        )
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors =
                                listOf(
                                    Color.Black.copy(alpha = 0.3f),
                                    Color.Black.copy(alpha = 0.6f),
                                    Color.Black.copy(alpha = 0.9f),
                                ),
                            radius = 1200f,
                        )
                    )
        )

        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.2f),
                                    Color.Black.copy(alpha = 0.8f),
                                ),
                            startY = 0f,
                            endY = Float.POSITIVE_INFINITY,
                        )
                    )
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().padding(bottom = pagerBottomPadding),
            contentPadding = PaddingValues(horizontal = horizontalContentPadding),
            pageSpacing = 16.dp,
            pageSize = if (isTablet) PageSize.Fixed(tabletPageWidth) else PageSize.Fill,
        ) { page ->
            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            val itemIndex = ((page % itemCount) + itemCount) % itemCount

            val anchor = rememberCover(suggestions[itemIndex].url)
            SuggestionsCard(
                anchor = anchor,
                item = suggestions[itemIndex],
                isActive = itemIndex == currentItemIndex,
                pageOffset = pageOffset,
                onItemClick = { anchor.open(m, suggestions[itemIndex].url) },
                m = m,
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter)
                .padding(bottom = detailsBottomPadding, start = 32.dp, end = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                catalogueDisplayTitle(m, current),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = titleCardInfo(current, currentMeta, m.media, m.en).ifBlank { current.label.ifBlank { metadataBadgeLabel(currentMeta) } }
            if (subtitle.isNotBlank()) Text(subtitle, maxLines = 1, fontSize = 13.sp)
        }
        if (suggestions.size > 1) {
            val totalPages = itemCount
            val maxVisibleDots = 7
            val visibleCount = minOf(totalPages, maxVisibleDots)
            val centerSlot = visibleCount / 2

            val slotWidth = 10.dp
            val slotHeight = 6.dp
            val slotSpacing = 7.dp
            val step = slotWidth + slotSpacing
            val offsetFraction = pagerState.currentPageOffsetFraction.coerceIn(-1f, 1f)
            val trackOffset = step * (-offsetFraction)

            Box(
                modifier =
                    Modifier.align(Alignment.BottomCenter).padding(bottom = indicatorBottomPadding),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.offset(x = trackOffset),
                    horizontalArrangement = Arrangement.spacedBy(slotSpacing),
                ) {
                    repeat(visibleCount) { slot ->
                        val relative = slot - centerSlot
                        val distanceFromCenter = abs(relative + offsetFraction)
                        val dotWidth =
                            when {
                                distanceFromCenter < 0.6f -> 10.dp
                                distanceFromCenter < 1.6f -> 8.dp
                                else -> 6.dp
                            }
                        val dotAlpha =
                            when {
                                distanceFromCenter < 0.6f -> 0.40f
                                distanceFromCenter < 1.6f -> 0.32f
                                else -> 0.24f
                            }

                        Box(modifier = Modifier.width(slotWidth).height(slotHeight)) {
                            Box(
                                modifier =
                                    Modifier.align(Alignment.Center)
                                        .width(dotWidth)
                                        .height(slotHeight)
                                        .background(
                                            color = Color.White.copy(alpha = dotAlpha),
                                            shape = CircleShape,
                                        )
                            )
                        }
                    }
                }

                Box(
                    modifier =
                        Modifier.width(16.dp)
                            .height(slotHeight)
                            .background(
                                brush =
                                    Brush.horizontalGradient(
                                        colors = listOf(Ocean, if (tvUi) Color(0xFF831843) else Panel)
                                    ),
                                shape = CircleShape,
                            )
                            .graphicsLayer { shadowElevation = 6.dp.toPx() }
                )
            }
        }
    }
}

@Composable
private fun SuggestionsCard(
    anchor: CoverAnchor,
    item: Anime,
    isActive: Boolean,
    pageOffset: Float,
    onItemClick: () -> Unit,
    m: PhoneModel,
) {
    var isPressed by remember { mutableStateOf(false) }

    val scale by
        animateFloatAsState(
            targetValue =
                when {
                    isPressed -> 0.95f
                    isActive -> 1.0f
                    else -> 0.85f
                },
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            label = "scale",
        )

    val alpha by
        animateFloatAsState(
            targetValue = if (isActive) 1.0f else 0.6f,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            label = "alpha",
        )

    Box(
        modifier =
            Modifier.fillMaxSize()
                .graphicsLayer {
                    val rotation = pageOffset * 25f
                    val translationX = pageOffset * 50f

                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    rotationY = rotation
                    this.translationX = translationX
                    cameraDistance = 12f * density
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .pointerInput(item.url) {
                    detectTapGestures(
                        onPress = {
                            isPressed = true
                            tryAwaitRelease()
                            isPressed = false
                        },
                        onTap = { onItemClick() },
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.width(280.dp).aspectRatio(0.67f),
            colors = CardDefaults.cardColors(containerColor = Color.Black),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 12.dp else 6.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val cardMeta = cardMetadata(item, m.media, m.en, m.customTitle(item.url))
                Artwork(
                    if (m.media == "series" && item.poster.contains("/backdrop/")) ""
                    else item.poster,
                    null,
                    Modifier.fillMaxSize(),
                    anime = item, anchor = anchor,
                    site = m.site,
                    source = m.artworkSource(),
                    fallbackUrl = cardMeta?.poster.orEmpty(),
                    media = m.media,
                    en = m.en,
                )
                TitleCardRating(item, cardMeta, Modifier.align(Alignment.TopEnd).padding(10.dp))
            }
        }
    }
}
