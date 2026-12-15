// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package de.defcell.cinekano

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import de.defcell.cinekano.core.Models.*
import kotlin.math.*
import kotlinx.coroutines.delay

internal data class FeatureHeroSizing(
    val height: Dp,
    val logoHeight: Dp,
    val logoWidthFraction: Float,
    val logoFallbackHeight: Dp,
    val contentHorizontalPadding: Dp,
    val contentVerticalPadding: Dp,
    val contentSpacing: Dp,
    val bottomFadeHeight: Dp,
    val lowerGradientAlpha: Float,
    val bottomGradientAlpha: Float,
    val bottomEdgeHeight: Dp,
    val bottomEdgeAlpha: Float,
    val vignetteAlpha: Float,
    val backdropParallaxMultiplier: Float,
    val backdropScale: Float,
    val cardWidthFraction: Float,
    val cardCornerRadius: Dp,
    val carouselTopPadding: Dp,
    val carouselHorizontalPadding: Dp,
    val carouselItemSpacing: Dp,
)

private fun largeHero(screenHeight: Dp) =
    FeatureHeroSizing(
        height = (screenHeight * 0.76f).coerceIn(520.dp, 820.dp),
        logoHeight = 96.dp,
        logoWidthFraction = 0.82f,
        logoFallbackHeight = 30.dp,
        contentHorizontalPadding = 18.dp,
        contentVerticalPadding = 18.dp,
        contentSpacing = 8.dp,
        bottomFadeHeight = 64.dp,
        lowerGradientAlpha = 0.48f,
        bottomGradientAlpha = 0.72f,
        bottomEdgeHeight = 18.dp,
        bottomEdgeAlpha = 0.72f,
        vignetteAlpha = 0.32f,
        backdropParallaxMultiplier = 0.40f,
        backdropScale = 1.14f,
        cardWidthFraction = 1f,
        cardCornerRadius = 0.dp,
        carouselTopPadding = 0.dp,
        carouselHorizontalPadding = 0.dp,
        carouselItemSpacing = 0.dp,
    )

@Composable
internal fun FeatureTab(m: PhoneModel, list: List<Anime>, verticalOffset: () -> Float) {
    var profile by remember { mutableStateOf(false) }
    val heroSizing = largeHero(LocalConfiguration.current.screenHeightDp.dp)
    Column {
        Box(Modifier.fillMaxWidth().height(if (list.isEmpty()) 100.dp else heroSizing.height)) {
            if (list.isNotEmpty()) {
                val start = 1000000 - 1000000 % list.size
                val featuredRowState = rememberLazyListState(start + m.heroIndex.mod(list.size))
                val featuredFlingBehavior = rememberSnapFlingBehavior(featuredRowState)
                LaunchedEffect(featuredRowState, list) {
                    snapshotFlow { featuredRowState.firstVisibleItemIndex }
                        .collect { m.heroIndex = it % list.size }
                }
                LaunchedEffect(featuredRowState.isScrollInProgress, list) {
                    while (!featuredRowState.isScrollInProgress && list.size > 1) {
                        delay(10000)
                        featuredRowState.animateScrollToItem(
                            featuredRowState.firstVisibleItemIndex + 1
                        )
                    }
                }
                LazyRow(
                    state = featuredRowState,
                    modifier = Modifier.fillMaxSize().testTag("highlight-pager"),
                    contentPadding =
                        PaddingValues(
                            start = heroSizing.carouselHorizontalPadding,
                            top = heroSizing.carouselTopPadding,
                            end = heroSizing.carouselHorizontalPadding,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(heroSizing.carouselItemSpacing),
                    flingBehavior = featuredFlingBehavior,
                ) {
                    items(count = Int.MAX_VALUE, key = { index -> index }) { index ->
                        val item = list[index % list.size]
                        val metadata = heroMetadata(item, m.media, m.en)
                        LaunchedEffect(item.url()) { m.prepareFeatured(item) }
                        val full = m.featuredInfo[item.url()] ?: item
                        Box(
                            Modifier.fillParentMaxWidth().fillMaxHeight().clipToBounds().clickable {
                                m.openDetail(item.url())
                            }
                        ) {
                            Artwork(
                                metadata?.backdrop()?.ifBlank { null }
                                    ?: item.portraitBackdrop().ifBlank {
                                        item.backdrop().ifBlank { item.poster() }
                                    },
                                null,
                                Modifier.fillMaxSize().graphicsLayer {
                                    translationY =
                                        verticalOffset() * heroSizing.backdropParallaxMultiplier
                                    scaleX = heroSizing.backdropScale
                                    scaleY = heroSizing.backdropScale
                                },
                                1080,
                            )
                            Box(
                                modifier =
                                    Modifier.fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colorStops =
                                                    arrayOf(
                                                        0.0f to Color.Black.copy(alpha = 0.18f),
                                                        0.50f to Color.Transparent,
                                                        0.78f to
                                                            Color.Black.copy(
                                                                alpha =
                                                                    heroSizing.lowerGradientAlpha
                                                            ),
                                                        1.0f to
                                                            Color.Black.copy(
                                                                alpha =
                                                                    heroSizing.bottomGradientAlpha
                                                            ),
                                                    )
                                            )
                                        )
                            )
                            Box(
                                modifier =
                                    Modifier.align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(heroSizing.bottomFadeHeight)
                                        .background(
                                            Brush.verticalGradient(
                                                colors =
                                                    listOf(
                                                        Color.Transparent,
                                                        Color.Black.copy(
                                                            alpha = heroSizing.bottomGradientAlpha
                                                        ),
                                                    )
                                            )
                                        )
                            )
                            Box(
                                modifier =
                                    Modifier.align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(heroSizing.bottomEdgeHeight)
                                        .background(
                                            Brush.verticalGradient(
                                                colorStops =
                                                    arrayOf(
                                                        0.0f to Color.Transparent,
                                                        0.45f to
                                                            Color.Black.copy(
                                                                alpha =
                                                                    heroSizing.bottomEdgeAlpha *
                                                                        0.22f
                                                            ),
                                                        0.78f to
                                                            Color.Black.copy(
                                                                alpha =
                                                                    heroSizing.bottomEdgeAlpha *
                                                                        0.62f
                                                            ),
                                                        1.0f to
                                                            Color.Black.copy(
                                                                alpha = heroSizing.bottomEdgeAlpha
                                                            ),
                                                    )
                                            )
                                        )
                            )
                            Box(
                                modifier =
                                    Modifier.fillMaxSize().drawWithCache {
                                        val radius = size.maxDimension * 0.72f
                                        val brush =
                                            Brush.radialGradient(
                                                colors =
                                                    listOf(
                                                        Color.Transparent,
                                                        Color.Black.copy(
                                                            alpha = heroSizing.vignetteAlpha
                                                        ),
                                                    ),
                                                center = Offset(size.width / 2f, size.height / 2f),
                                                radius = radius,
                                            )
                                        onDrawBehind { drawRect(brush) }
                                    }
                            )

                            Column(
                                modifier =
                                    Modifier.align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = heroSizing.contentHorizontalPadding,
                                            vertical = heroSizing.contentVerticalPadding,
                                        ),
                                verticalArrangement =
                                    Arrangement.spacedBy(heroSizing.contentSpacing),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                HeroTitle(item.title(), metadata?.logo().orEmpty())
                                Text(
                                    full.label().ifBlank { item.label() },
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .align(Alignment.TopStart),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryChipMenu(m, m.media, m::navigate)
                IconButton(
                    { profile = true },
                    Modifier.size(34.dp).background(Color.White.copy(.14f), CircleShape),
                ) {
                    Icon(Icons.Rounded.Person, m.tr("Profil", "Profile"), tint = Color.White)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
    if (profile) AccountOverview(m) { profile = false }
}

@Composable
private fun CategoryChipMenu(
    m: PhoneModel,
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val menuOptions =
        remember(selectedCategory) {
            listOf("anime", "movies", "series").filterNot { it == selectedCategory }
        }
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by
        animateFloatAsState(targetValue = if (expanded) 180f else 0f, label = "category_arrow")
    val pillShape = RoundedCornerShape(18.dp)
    val glassGradient =
        Brush.horizontalGradient(
            colors = listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.05f))
        )
    val glassBorder = Color.White.copy(alpha = 0.22f)

    Box(modifier = modifier) {
        Row(
            modifier =
                Modifier.clip(pillShape)
                    .background(glassGradient)
                    .border(1.dp, glassBorder, pillShape)
                    .testTag("categories")
                    .clickable { expanded = true }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher),
                contentDescription = "CINEKANO",
                modifier = Modifier.size(28.dp),
                contentScale = ContentScale.Fit,
            )
            Text(
                text = m.categoryTitle(selectedCategory),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp).graphicsLayer(rotationZ = arrowRotation),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color.Transparent,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            border = null,
            modifier = Modifier.background(Color.Transparent),
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                menuOptions.forEach { category ->
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(pillShape)
                                .background(glassGradient)
                                .border(1.dp, glassBorder, pillShape)
                                .testTag("category-" + category)
                                .clickable {
                                    expanded = false
                                    onCategorySelected(category)
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = m.categoryTitle(category),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(16.dp).graphicsLayer(rotationZ = -90f),
                        )
                    }
                }
            }
        }
    }
}

internal fun PhoneModel.categoryTitle(id: String) =
    when (id) {
        "movies" -> tr("Filme", "Movies")
        "series" -> tr("Serien", "Series")
        else -> "Anime"
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountOverview(m: PhoneModel, onDismiss: () -> Unit) {
    fun open(route: String) {
        onDismiss()
        m.navigate(route)
    }
    val menu: @Composable () -> Unit = {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .background(if (tvUi) TvBackground else Color.Black)
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "CINEKANO · " + m.categoryTitle(m.media),
                style = MaterialTheme.typography.titleLarge,
            )
            HorizontalDivider(color = Color.White.copy(.1f))
            AccountActionRow(Icons.Rounded.Person, m.tr("Konto", "Account"), Ocean) {
                open("account")
            }
            AccountActionRow(Icons.Rounded.Subscriptions, m.tr("Meine Liste", "My list"), Ocean) {
                open("library")
            }
            if (m.media != "movies")
                AccountActionRow(
                    Icons.Rounded.CollectionsBookmark,
                    m.tr("Öffentliche Sammlungen", "Public collections"),
                    Ocean,
                ) {
                    onDismiss()
                    m.browseCommunity()
                }
            if (m.media == "anime") {
                AccountActionRow(
                    Icons.Rounded.Notifications,
                    m.tr("Benachrichtigungen", "Notifications"),
                    Ocean,
                ) {
                    open("notifications")
                }
                AccountActionRow(Icons.Rounded.CalendarMonth, m.tr("Kalender", "Calendar"), Ocean) {
                    open("calendar")
                }
                if (m.signedIn)
                    AccountActionRow(Icons.Rounded.ExitToApp, m.tr("Abmelden", "Sign out"), Ocean) {
                        onDismiss()
                        m.logout()
                    }
            }
        }
    }
    if (tvUi) {
        androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
            Surface(color = TvBackground, shape = RoundedCornerShape(20.dp)) {
                Box(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) { menu() }
            }
        }
    } else {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.Black,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = 0.76f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.18f)) },
    ) {
        menu()
    }
    }
}

@Composable
internal fun AccountActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .tvFocus().clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else Color.White.copy(alpha = 0.34f),
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.34f),
            modifier = Modifier.weight(1f),
        )
    }
}
