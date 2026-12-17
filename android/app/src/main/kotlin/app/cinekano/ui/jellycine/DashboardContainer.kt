// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

private data class DashboardDestination(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

@Composable
internal fun DashboardContainer(m: PhoneModel, content: @Composable BoxScope.() -> Unit) {
    val currentRoute = LocalPageRoute.current ?: m.route
    val sideDestinations =
        listOf(
            DashboardDestination(
                m.rootRoute,
                m.tr("Start", "Home"),
                Icons.Filled.Home,
                Icons.Outlined.Home,
            ),
            DashboardDestination(
                "discover",
                m.tr("Entdecken", "Discover"),
                Icons.Filled.Explore,
                Icons.Outlined.Explore,
            ),
            DashboardDestination(
                "library",
                m.tr("Listen", "Lists"),
                Icons.Filled.Subscriptions,
                Icons.Outlined.Subscriptions,
            ),
            DashboardDestination(
                "account",
                m.tr("Optionen", "Settings"),
                Icons.Filled.Settings,
                Icons.Outlined.Settings,
            ),
        )
    fun navigateToDestination(destination: DashboardDestination) = m.navigate(destination.route)
    val density = LocalDensity.current
    val navigationAccent = Ocean
    val navigationSurface = Color.Black
    val configuration = LocalConfiguration.current
    val bottomBarHeight = 68.dp
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isTablet = configuration.screenWidthDp >= 600
    val shouldUseMobileBarWidth = isLandscape || isTablet
    val mobileLikeBarWidth =
        (min(configuration.screenWidthDp, configuration.screenHeightDp) - 32)
            .dp
            .coerceIn(320.dp, 390.dp)
    val barOuterHorizontalPadding = if (shouldUseMobileBarWidth) 0.dp else 16.dp
    val barInnerHorizontalPadding = if (shouldUseMobileBarWidth) 10.dp else 16.dp
    val navGroupSpacing = if (shouldUseMobileBarWidth) 12.dp else 20.dp
    val innerItemOffset = if (shouldUseMobileBarWidth) 16.dp else 22.dp
    val outerItemOffset = if (shouldUseMobileBarWidth) 0.dp else 10.dp
    val navigationBarInsetPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val bottomBarHideDistancePx =
        with(density) { (bottomBarHeight + 36.dp).toPx() } + navigationBarInsetPx
    val hideThresholdPx = with(density) { 22.dp.toPx() }
    val showThresholdPx = with(density) { 14.dp.toPx() }
    var isBottomBarVisible by remember { mutableStateOf(true) }
    var accumulatedScrollPx by remember { mutableFloatStateOf(0f) }
    val keepBottomBarVisible = remember { mutableStateOf(false) }

    val bottomBarScrollConnection =
        remember(hideThresholdPx, showThresholdPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (keepBottomBarVisible.value) return Offset.Zero
                    if (source != NestedScrollSource.UserInput) return Offset.Zero

                    val deltaY = available.y
                    if (deltaY == 0f) return Offset.Zero

                    if (abs(available.y) < abs(available.x)) return Offset.Zero

                    if (deltaY < 0f) {
                        accumulatedScrollPx = min(0f, accumulatedScrollPx + deltaY)
                        if (isBottomBarVisible && -accumulatedScrollPx >= hideThresholdPx) {
                            isBottomBarVisible = false
                            accumulatedScrollPx = 0f
                        }
                    } else {
                        accumulatedScrollPx = max(0f, accumulatedScrollPx + deltaY)
                        if (!isBottomBarVisible && accumulatedScrollPx >= showThresholdPx) {
                            isBottomBarVisible = true
                            accumulatedScrollPx = 0f
                        }
                    }

                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (keepBottomBarVisible.value) return Velocity.Zero
                    if (available.y < -500f) {
                        isBottomBarVisible = false
                    } else if (available.y > 500f) {
                        isBottomBarVisible = true
                    }
                    accumulatedScrollPx = 0f
                    return Velocity.Zero
                }
            }
        }

    LaunchedEffect(currentRoute) {
        isBottomBarVisible = true
        accumulatedScrollPx = 0f
        keepBottomBarVisible.value = currentRoute == "library"
    }
    val bottomBarTransition =
        updateTransition(targetState = isBottomBarVisible, label = "bottom_bar_visibility")
    val bottomBarTranslationPx by
        bottomBarTransition.animateFloat(
            transitionSpec = {
                tween(durationMillis = if (targetState) 440 else 320, easing = FastOutSlowInEasing)
            },
            label = "bottom_bar_translation",
        ) { visible ->
            if (visible) 0f else bottomBarHideDistancePx
        }
    val bottomBarAlpha by
        bottomBarTransition.animateFloat(
            transitionSpec = {
                tween(
                    durationMillis = if (targetState) 420 else 260,
                    easing = LinearOutSlowInEasing,
                )
            },
            label = "bottom_bar_alpha",
        ) { visible ->
            if (visible) 1f else 0f
        }

    Box(Modifier.fillMaxSize().nestedScroll(bottomBarScrollConnection)) {
        content()
        if (currentRoute in sideDestinations.map { it.route } || currentRoute == "search") {
            Box(
                modifier =
                    Modifier.then(
                        if (shouldUseMobileBarWidth) {
                            Modifier.width(mobileLikeBarWidth)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    )
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = barOuterHorizontalPadding, vertical = 10.dp)
                        .graphicsLayer {
                            translationY = bottomBarTranslationPx
                            alpha = bottomBarAlpha
                            clip = false
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(bottomBarHeight)
                            .shadow(
                                elevation = 18.dp,
                                shape = RoundedCornerShape(30.dp),
                                clip = false,
                            )
                            .graphicsLayer(
                                rotationX = -3f,
                                transformOrigin = TransformOrigin(0.5f, 1f),
                                scaleY = 1f,
                                cameraDistance = 8f * density.density,
                            )
                            .drawBehind {
                                draw3DCurvedNavigationBar(
                                    size.width,
                                    size.height,
                                    navigationAccent,
                                    navigationSurface,
                                )
                            }
                )

                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(bottomBarHeight)
                            .padding(horizontal = barInnerHorizontalPadding),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(navGroupSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        sideDestinations.take(2).forEach { destination ->
                            val isSelected = currentRoute == destination.route
                            NavigationItem(
                                modifier =
                                    when (destination.route) {
                                        "discover" -> Modifier.offset(x = -innerItemOffset)
                                        else -> Modifier.offset(x = -outerItemOffset)
                                    },
                                destination = destination,
                                title = destination.title,
                                selectedIcon = destination.selectedIcon,
                                unselectedIcon = destination.unselectedIcon,
                                isSelected = isSelected,
                                onClick = { navigateToDestination(destination) },
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(navGroupSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        sideDestinations.drop(2).forEach { destination ->
                            val isSelected = currentRoute == destination.route
                            NavigationItem(
                                modifier =
                                    when (destination.route) {
                                        "library" -> Modifier.offset(x = innerItemOffset)
                                        else -> Modifier.offset(x = outerItemOffset)
                                    },
                                destination = destination,
                                title = destination.title,
                                selectedIcon = destination.selectedIcon,
                                unselectedIcon = destination.unselectedIcon,
                                isSelected = isSelected,
                                onClick = { navigateToDestination(destination) },
                            )
                        }
                    }
                }

                Box(
                    modifier =
                        Modifier.fillMaxWidth().align(Alignment.TopCenter).offset(y = (-22).dp),
                    contentAlignment = Alignment.Center,
                ) {
                    FloatingSearchButton(
                        searchLabel = m.tr("Suche", "Search"),
                        isSelected = currentRoute == "search",
                        onClick = { m.navigate("search") },
                    )
                }
            }
        }
    }
}

private fun DrawScope.draw3DCurvedNavigationBar(
    width: Float,
    height: Float,
    accent: Color,
    surface: Color,
) {
    val centerWidth = width / 2f
    val topCornerRadius = 24.dp.toPx()
    val bottomCornerRadius = 26.dp.toPx()

    val fabRadius = 28.dp.toPx()
    val curveDepth = fabRadius + (fabRadius / 3f)
    val targetCurveWidth = (fabRadius * 2) + (fabRadius * 1.5f)
    val sideInset = topCornerRadius + 6.dp.toPx()
    val targetHalfWidth = targetCurveWidth / 2f
    fun snapX(value: Float): Float = round(value * 2f) / 2f
    val notchCenterX = snapX(centerWidth)
    val availableHalfWidth =
        min(notchCenterX - sideInset, (width - sideInset) - notchCenterX).coerceAtLeast(0f)
    val curveHalfWidth = min(targetHalfWidth, availableHalfWidth)
    var curveStartX = snapX(notchCenterX - curveHalfWidth)
    var curveEndX = snapX(notchCenterX + (notchCenterX - curveStartX))
    val maxRightX = width - sideInset
    if (curveEndX > maxRightX) {
        curveEndX = maxRightX
        curveStartX = snapX(notchCenterX - (curveEndX - notchCenterX))
    }
    val adjustedCurveWidth = curveEndX - curveStartX

    val controlPoint1X = snapX(curveStartX + adjustedCurveWidth * 0.12f)
    val controlPoint2X = snapX(notchCenterX - adjustedCurveWidth * 0.35f)
    val controlPoint3X = snapX(notchCenterX + (notchCenterX - controlPoint2X))
    val controlPoint4X = snapX(notchCenterX + (notchCenterX - controlPoint1X))

    val backgroundPath =
        Path().apply {
            moveTo(0f, topCornerRadius)
            quadraticTo(0f, 0f, topCornerRadius, 0f)
            lineTo(curveStartX, 0f)

            cubicTo(
                x1 = controlPoint1X,
                y1 = 0f,
                x2 = controlPoint2X,
                y2 = curveDepth,
                x3 = notchCenterX,
                y3 = curveDepth,
            )

            cubicTo(
                x1 = controlPoint3X,
                y1 = curveDepth,
                x2 = controlPoint4X,
                y2 = 0f,
                x3 = curveEndX,
                y3 = 0f,
            )

            lineTo(width - topCornerRadius, 0f)
            quadraticTo(width, 0f, width, topCornerRadius)
            lineTo(width, height - bottomCornerRadius)
            quadraticTo(width, height, width - bottomCornerRadius, height)
            lineTo(bottomCornerRadius, height)
            quadraticTo(0f, height, 0f, height - bottomCornerRadius)
            close()
        }

    drawPath(path = backgroundPath, color = surface)

    drawPath(
        path = backgroundPath,
        color = Color.White.copy(alpha = 0.05f),
        style = Stroke(width = 1.dp.toPx()),
    )

    val notchGlowPath =
        Path().apply {
            moveTo(curveStartX, 0f)
            cubicTo(
                x1 = controlPoint1X,
                y1 = 0f,
                x2 = controlPoint2X,
                y2 = curveDepth,
                x3 = notchCenterX,
                y3 = curveDepth,
            )
            cubicTo(
                x1 = controlPoint3X,
                y1 = curveDepth,
                x2 = controlPoint4X,
                y2 = 0f,
                x3 = curveEndX,
                y3 = 0f,
            )
        }

    val glowCenterColor = accent
    val glowBrush =
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, glowCenterColor.copy(alpha = 0.14f), Color.Transparent),
            startX = curveStartX,
            endX = curveEndX,
        )
    val glowCoreBrush =
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, glowCenterColor.copy(alpha = 0.28f), Color.Transparent),
            startX = curveStartX,
            endX = curveEndX,
        )

    drawPath(
        path = notchGlowPath,
        brush = glowBrush,
        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
    )
    drawPath(
        path = notchGlowPath,
        brush = glowCoreBrush,
        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round),
    )
}

@Composable
private fun FloatingSearchButton(searchLabel: String, isSelected: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current

    val scale by
        animateFloatAsState(
            targetValue = if (isSelected) 1.05f else 1f,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            label = "search_fab_scale",
        )

    val elevation by
        animateDpAsState(
            targetValue = if (isSelected) 16.dp else 8.dp,
            animationSpec = tween(300),
            label = "search_fab_elev",
        )

    val backgroundColor by
        animateColorAsState(
            targetValue = if (isSelected) Ocean else Turquoise,
            animationSpec = tween(300),
            label = "search_fab_bg",
        )

    Box(
        modifier =
            Modifier.size(56.dp)
                .testTag("nav-search")
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    transformOrigin = TransformOrigin.Center,
                )
                .shadow(elevation = elevation, shape = CircleShape, clip = false)
                .background(color = backgroundColor, shape = CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isSelected) Icons.Filled.Search else Icons.Outlined.Search,
            contentDescription = searchLabel,
            tint = Color.Black,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun NavigationItem(
    modifier: Modifier = Modifier,
    destination: DashboardDestination,
    title: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    isSelected: Boolean,
    itemWidth: Dp = 44.dp,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val iconTint by
        animateColorAsState(
            targetValue = if (isSelected) Ocean else Turquoise.copy(alpha = .8f),
            animationSpec = tween(durationMillis = 220),
            label = "nav_icon_tint",
        )
    val labelAlpha by
        animateFloatAsState(
            targetValue = if (isSelected) 1f else 0.55f,
            animationSpec = tween(durationMillis = 220),
            label = "nav_label_alpha",
        )
    val textTint by
        animateColorAsState(
            targetValue = if (isSelected) Ocean else Turquoise.copy(alpha = .8f),
            animationSpec = tween(durationMillis = 220),
            label = "nav_text_tint",
        )

    Column(
        modifier =
            modifier
                .testTag("nav-" + destination.route)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClick()
                    },
                )
                .height(64.dp)
                .padding(horizontal = 8.dp)
                .width(itemWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isSelected) Ocean.copy(alpha = 0.16f) else Color.Transparent,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isSelected) selectedIcon else unselectedIcon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Text(
            text = title,
            color = textTint,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.alpha(labelAlpha),
        )
    }
}
