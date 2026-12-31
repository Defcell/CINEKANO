// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import app.cinekano.core.Models.Anime
import kotlinx.coroutines.delay
import kotlin.math.floor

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

private data class HeroCrossfadeSlot(
    val index: Int,
    val backdropZ: Float,
    val backdropAlpha: Float,
    val captionZ: Float,
    val captionAlpha: Float,
)

@Composable
internal fun FeatureTab(m: PhoneModel, list: List<Anime>, verticalOffset: () -> Float) {
    val heroSizing = largeHero(LocalConfiguration.current.screenHeightDp.dp)
    Column {
        Box(Modifier.fillMaxWidth().height(if (list.isEmpty()) 124.dp else heroSizing.height)) {
            if (list.isNotEmpty()) {
                key(m.media, list.map { it.url }) {
                    val start = if (list.size <= 1) 0 else 1000000 - 1000000 % list.size
                    val pagerState = rememberPagerState(
                        initialPage = start + m.heroIndex.mod(list.size),
                        pageCount = { if (list.size <= 1) 1 else Int.MAX_VALUE },
                    )
                    LaunchedEffect(pagerState, list) {
                        snapshotFlow { pagerState.currentPage }
                            .collect { m.heroIndex = it % list.size }
                    }
                    LaunchedEffect(pagerState.isScrollInProgress, list, m.route) {
                        if (m.route == "detail") return@LaunchedEffect
                        while (!pagerState.isScrollInProgress && list.size > 1) {
                            delay(10000)
                            pagerState.animateScrollToPage(
                                pagerState.currentPage + 1,
                                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                            )
                        }
                    }

                    // Keep sub-page precision even at the middle of the looping pager.
                    val exactPosition = (pagerState.currentPage.toDouble() + pagerState.currentPageOffsetFraction).coerceAtLeast(0.0)
                    val leftPage = floor(exactPosition).toInt()
                    val rightPage = leftPage + 1
                    val fraction = (exactPosition - leftPage).toFloat().coerceIn(0f, 1f)
                    val smooth = fraction * fraction * (3f - 2f * fraction)
                    val leftIdx = Math.floorMod(leftPage, list.size)
                    val rightIdx = Math.floorMod(rightPage, list.size)
                    val preloadIdx = Math.floorMod(rightPage + 1, list.size)

                    val anchor = rememberCover(list[pagerState.currentPage % list.size].url)
                    val slots = buildList {
                        add(
                            HeroCrossfadeSlot(
                                index = leftIdx,
                                backdropZ = 1f,
                                backdropAlpha = 1f,
                                captionZ = 5f,
                                captionAlpha = if (list.size <= 1) 1f else (1f - smooth * 1.4f).coerceIn(0f, 1f),
                            )
                        )
                        if (rightIdx != leftIdx) {
                            add(
                                HeroCrossfadeSlot(
                                    index = rightIdx,
                                    backdropZ = 2f,
                                    backdropAlpha = smooth,
                                    captionZ = 6f,
                                    captionAlpha = ((smooth - 0.15f) / 0.85f).coerceIn(0f, 1f),
                                )
                            )
                        }
                        if (preloadIdx != leftIdx && preloadIdx != rightIdx) {
                            add(
                                HeroCrossfadeSlot(
                                    index = preloadIdx,
                                    backdropZ = 0f,
                                    backdropAlpha = 0f,
                                    captionZ = 4f,
                                    captionAlpha = 0f,
                                )
                            )
                        }
                    }

                    Box(Modifier.fillMaxSize().clipToBounds()) {
                        slots.forEach { slot ->
                            key(slot.index) {
                                val item = list[slot.index]
                                val custom = m.customTitle(item.url)
                                val metadata = heroMetadata(item, m.media, m.en, custom)
                                LaunchedEffect(item.url) { m.prepareFeatured(item) }
                                val full = m.featuredInfo[item.url] ?: item

                                Box(
                                    Modifier.fillMaxSize()
                                        .zIndex(slot.backdropZ)
                                        .graphicsLayer { alpha = slot.backdropAlpha }
                                ) {
                                    Artwork(
                                        metadata?.backdrop?.ifBlank { metadata.poster }.orEmpty().ifBlank {
                                            item.portraitBackdrop.ifBlank {
                                                item.backdrop.ifBlank { item.poster }
                                            }
                                        },
                                        null,
                                        Modifier.fillMaxSize().graphicsLayer {
                                            translationY =
                                                verticalOffset() * heroSizing.backdropParallaxMultiplier
                                            scaleX = heroSizing.backdropScale
                                            scaleY = heroSizing.backdropScale
                                        },
                                        1920,
                                        anime = item, anchor = anchor.takeIf { slot.index == pagerState.currentPage % list.size },
                                        site = m.site,
                                        source = m.artworkSource(),
                                        fallbackUrl = item.portraitBackdrop.ifBlank { item.backdrop.ifBlank { item.poster } },
                                        media = m.media,
                                        en = m.en,
                                    )
                                }

                                if (slot.captionAlpha > 0.005f) {
                                    Column(
                                        modifier =
                                            Modifier.align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .zIndex(slot.captionZ)
                                                .graphicsLayer { alpha = slot.captionAlpha }
                                                .padding(
                                                    horizontal = heroSizing.contentHorizontalPadding,
                                                    vertical = heroSizing.contentVerticalPadding,
                                                ),
                                        verticalArrangement =
                                            Arrangement.spacedBy(heroSizing.contentSpacing),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        HeroTitle(
                                            custom.ifBlank { metadata?.title.orEmpty().ifBlank { item.title } },
                                            metadata?.logo.orEmpty(),
                                        )
                                        Text(
                                            heroMetadataLabel(
                                                m.mediaBadgeLabel(),
                                                metadata,
                                                full.label.ifBlank { item.label },
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            fontSize = 13.sp,
                                            maxLines = 2,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }

                        Box(
                            modifier =
                                Modifier.fillMaxSize()
                                    .zIndex(3f)
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops =
                                                arrayOf(
                                                    0.0f to Color.Black.copy(alpha = 0.18f),
                                                    0.50f to Color.Transparent,
                                                    0.78f to
                                                        Color.Black.copy(
                                                            alpha = heroSizing.lowerGradientAlpha
                                                        ),
                                                    1.0f to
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
                                    .height(heroSizing.bottomFadeHeight)
                                    .zIndex(3f)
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
                                    .zIndex(3f)
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops =
                                                arrayOf(
                                                    0.0f to Color.Transparent,
                                                    0.45f to
                                                        Color.Black.copy(
                                                            alpha = heroSizing.bottomEdgeAlpha * 0.22f
                                                        ),
                                                    0.78f to
                                                        Color.Black.copy(
                                                            alpha = heroSizing.bottomEdgeAlpha * 0.62f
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
                                Modifier.fillMaxSize()
                                    .zIndex(3f)
                                    .drawWithCache {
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

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize().zIndex(10f).testTag("highlight-pager"),
                        ) { page ->
                            val item = list[page % list.size]
                            Box(
                                Modifier.fillMaxSize().clickable {
                                    anchor.open(m, item.url)
                                }
                            )
                        }
                    }
                }
            }

        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
internal fun PinnedTopBar(
    m: PhoneModel,
    onOpenProfileMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colorStops =
                            arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.92f),
                                0.65f to Color.Black.copy(alpha = 0.68f),
                                0.88f to Color.Black.copy(alpha = 0.25f),
                                1.0f to Color.Transparent,
                            )
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        // Equal side slots keep the logo centered regardless of the category label.
        val logoWidth = (maxWidth - 216.dp).coerceIn(48.dp, 94.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                CategoryChipMenu(m, m.media, m::navigate)
            }
            Box(
                modifier = Modifier.width(logoWidth).height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { m.navigate(m.rootRoute) }
                    .padding(horizontal = 4.dp)
                    .testTag("top_bar_logo"),
                contentAlignment = Alignment.Center,
            ) {
                PhoneBrandLogo(wide = true, modifier = Modifier.fillMaxWidth().height(24.dp))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                HeaderProfileAndNotificationButtons(
                    m = m,
                    onOpenProfileMenu = onOpenProfileMenu,
                    pillStyle = true,
                )
            }
        }
    }
}

@Composable
internal fun CategoryChipMenu(
    m: PhoneModel,
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val menuOptions = listOf("anime", "series", "movies").filterNot { it == selectedCategory }
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by
        animateFloatAsState(targetValue = if (expanded) 180f else 0f, label = "category_arrow")
    val pillShape = RoundedCornerShape(18.dp)
    val glassGradient =
        Brush.horizontalGradient(
            colors = listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.05f))
        )
    val glassBorder = Turquoise.copy(alpha = 0.22f)

    Box(modifier = modifier) {
        Row(
            modifier =
                Modifier.minimumInteractiveComponentSize()
                    .clip(pillShape)
                    .background(glassGradient)
                    .border(1.dp, glassBorder, pillShape)
                    .testTag("categories")
                    .clickable { expanded = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = m.categoryTitle(selectedCategory),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Turquoise,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = Turquoise,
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
                            color = Turquoise,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Turquoise.copy(alpha = 0.55f),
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
    val active = m.activeProfile
    val television = tvUi
    fun open(route: String) {
        onDismiss()
        m.navigate(route)
    }
    val menu: @Composable () -> Unit = {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .background(dialogSurface)
                    .padding(horizontal = if (television) 14.dp else 20.dp, vertical = if (television) 14.dp else 8.dp)
                    .padding(bottom = if (television) 0.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            ) {
                ProfileAvatarImage(
                    avatar = active?.avatar,
                    en = m.en,
                    modifier =
                        Modifier.size(42.dp)
                            .border(1.5.dp, Ocean.copy(alpha = 0.65f), CircleShape),
                    shape = CircleShape,
                )
                Text(
                    text = active?.name ?: "CINEKANO",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f).testTag("profile_menu_title"),
                )
            }
            HorizontalDivider(color = Color.White.copy(.1f))
            AccountActionRow(
                icon = Icons.Rounded.Edit,
                label = m.tr("Mein Profil bearbeiten", "Edit profile"),
                tint = Ocean,
                modifier = Modifier.testTag("menu_edit_profile_button"),
            ) {
                onDismiss()
                m.openEditProfile(fromMenu = television)
            }
            AccountActionRow(
                icon = Icons.Rounded.Group,
                label = m.tr("Profile", "Profiles"),
                tint = Ocean,
                modifier = Modifier.testTag("menu_profiles_button"),
            ) {
                onDismiss()
                m.openProfiles(fromMenu = television)
            }
            AccountActionRow(
                icon = Icons.Rounded.Settings,
                label = m.tr("Einstellungen", "Settings"),
                tint = Ocean,
                modifier = Modifier.testTag("menu_settings_button"),
            ) {
                open("account")
            }
        }
    }
    if (tvUi) {
        Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.padding(16.dp).widthIn(max = 370.dp).fillMaxWidth()
                    .onPreviewKeyEvent { TvHeldConfirmKey.consume(it) },
                color = dialogSurface, shape = dialogShape,
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(.25f)),
            ) {
                Box(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) { menu() }
            }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            containerColor = dialogSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            scrimColor = Color.Black.copy(alpha = 0.76f),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.18f)) },
        ) {
            menu()
        }
    }
}

@Composable
internal fun AccountActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (tvUi && enabled) Modifier.tvFocus(shape).tvFocusAction(onClick)
                    else Modifier.clip(shape).clickable(enabled = enabled, onClick = onClick))
                .padding(horizontal = if (tvUi) 10.dp else 4.dp, vertical = if (tvUi) 9.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else Color.White.copy(alpha = 0.34f),
            modifier = Modifier.size(if (tvUi) 17.dp else 20.dp),
        )
        Text(
            text = label,
            style = if (tvUi) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.34f),
            modifier = Modifier.weight(1f),
        )
    }
}
