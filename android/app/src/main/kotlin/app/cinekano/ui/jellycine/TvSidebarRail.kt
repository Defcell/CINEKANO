// Adapted from JellyCine TV TvSidebarRail.kt. Copyright JellyCine contributors. GPL-3.0.
package app.cinekano

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class TvDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector = selectedIcon,
)

internal val TvHeaderHeight = 64.dp

@Composable
internal fun TvDashboardContainer(m: PhoneModel, content: @Composable BoxScope.() -> Unit) {
    val focusManager = LocalFocusManager.current
    val rail = remember { FocusRequester() }
    val route = LocalPageRoute.current ?: m.route
    val focusPage = "${m.activeProfileId}:${m.media}:$route" + if (route == "listAll") ":${m.kind}" else ""
    val page = remember(focusPage) { FocusRequester() }
    val memory = LocalTvFocusMemory.current
    val current =
        when (route) {
            "movies",
            "series" -> "home"
            else -> route
        }
    val destinations =
        listOf(
            TvDestination("home", m.tr("Start", "Home"), Icons.Rounded.Home),
            TvDestination("discover", m.tr("Entdecken", "Discover"), Icons.Rounded.Explore),
            TvDestination("search", m.tr("Suche", "Search"), Icons.Rounded.Search),
            TvDestination(
                "library",
                m.tr("Favoriten", "Favorites"),
                Icons.Rounded.Favorite,
                Icons.Rounded.FavoriteBorder,
            ),
            TvDestination("account", m.tr("Einstellungen", "Settings"), Icons.Rounded.Settings),
        )
    val showRail = destinations.any { it.route == current }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            if (showRail) {
                TvSidebarRail(
                    destinations,
                    current,
                    rail,
                    onMoveRight = { focusManager.moveFocus(FocusDirection.Right) },
                    onDestinationSelected = { m.navigateFromTvRail(it.route) },
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .focusProperties {
                        onExit = {
                            if (showRail && requestedFocusDirection == FocusDirection.Left && rail.requestFocus()) {
                                cancelFocusChange()
                            }
                        }
                    }
                    .focusRequester(page).focusRestorer().focusGroup(),
            ) {
                CompositionLocalProvider(LocalTvFocusPage provides focusPage) {
                    when (current) {
                        "discover", "library" -> TvHeaderActions(m, showCategories = false)
                        "search", "account" -> Spacer(Modifier.height(TvHeaderHeight))
                    }
                    Box(Modifier.fillMaxWidth().weight(1f), content = content)
                }
            }
        }
        if (showRail && current != "home") TvHeaderLogo(Modifier.align(Alignment.TopStart))
    }
    LaunchedEffect(current, showRail) {
        withFrameNanos { }
        if (m.tvReturnFocus) {
            memory?.restore(focusPage)
            if (!runCatching { page.requestFocus() }.getOrDefault(false) && showRail) rail.requestFocus()
            m.tvReturnFocus = false
        } else if (showRail && m.tvEntryTarget == null) rail.requestFocus()
    }
}

@Composable
internal fun TvHeaderLogo(modifier: Modifier = Modifier) {
    Box(
        modifier.padding(start = 16.dp).height(TvHeaderHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        Image(
            painterResource(R.drawable.brand_wordmark),
            contentDescription = "CINEKANO",
            modifier = Modifier.width(116.dp).height(28.dp).testTag("tv_top_bar_logo"),
        )
    }
}

@Composable
internal fun TvSidebarRail(
    destinations: List<TvDestination>,
    currentRoute: String,
    entryFocusRequester: FocusRequester? = null,
    onMoveRight: () -> Boolean,
    onDestinationSelected: (TvDestination) -> Unit,
    onRailFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var railHasFocus by remember { mutableStateOf(false) }
    val railWidth by
        animateDpAsState(
            targetValue = if (railHasFocus) 120.dp else 30.dp,
            label = "tv_sidebar_width",
        )
    val itemSlotHeight = 36.dp
    val itemSpacing = 12.dp
    val frameVerticalPadding = 22.dp
    val railHeight =
        (itemSlotHeight * destinations.size) +
            (itemSpacing * destinations.lastIndex.coerceAtLeast(0)) +
            frameVerticalPadding

    Box(modifier = modifier.width(railWidth).height(railHeight)) {
        Column(
            modifier =
                Modifier.align(Alignment.CenterStart)
                    .width(railWidth)
                    .height(railHeight)
                    .onFocusChanged {
                        railHasFocus = it.hasFocus
                        onRailFocusChanged(it.hasFocus)
                    }
                    .focusGroup()
                    .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                destinations.forEach { destination ->
                    TvSidebarItem(
                        destination = destination,
                        isSelected = currentRoute == destination.route,
                        entryFocusRequester =
                            if (currentRoute == destination.route) {
                                entryFocusRequester
                            } else {
                                null
                            },
                        showLabel = railHasFocus,
                        onMoveRight = onMoveRight,
                        onClick = { onDestinationSelected(destination) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSidebarItem(
    destination: TvDestination,
    isSelected: Boolean,
    entryFocusRequester: FocusRequester?,
    showLabel: Boolean,
    onMoveRight: () -> Boolean,
    onClick: () -> Unit,
) {
    val selectedColor = Ocean
    var isFocused by remember(destination.route) { mutableStateOf(false) }

    Row(
        modifier =
            Modifier.then(
                if (entryFocusRequester != null) {
                    Modifier.focusRequester(entryFocusRequester)
                } else {
                    Modifier
                }
            )
                .fillMaxWidth()
                .testTag("nav-" + destination.route)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) false
                    else when (event.key) {
                        Key.DirectionRight -> onMoveRight()
                        else -> false
                    }
                }
                .onFocusChanged { state -> isFocused = state.isFocused }
                .tvFocus(RoundedCornerShape(8.dp))
                .background(Color.Black, RoundedCornerShape(8.dp))
                .tvFocusAction(onClick)
                .padding(horizontal = if (showLabel) 6.dp else 2.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (showLabel) Arrangement.Start else Arrangement.Center,
    ) {
        if (showLabel) {
            Box(
                modifier =
                    Modifier.width(if (isSelected && !isFocused) 2.dp else 0.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (isSelected || isFocused) {
                                selectedColor.copy(alpha = if (isFocused) 0.95f else 0.72f)
                            } else {
                                Color.Transparent
                            }
                        )
            )
        }
        Icon(
            imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
            contentDescription = destination.label,
            tint =
                when {
                    isSelected -> selectedColor
                    isFocused -> Color.White
                    else -> Color.White.copy(alpha = 0.62f)
                },
            modifier = Modifier.padding(start = if (showLabel) 8.dp else 0.dp).size(18.dp),
        )
        if (showLabel) {
            Text(
                text = destination.label,
                color =
                    if (isSelected || isFocused) Color.White else Color.White.copy(alpha = 0.54f),
                style = MaterialTheme.typography.labelSmall,
                fontWeight =
                    if (isSelected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 11.sp,
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/**
 * After a long press has opened something, the rest of that press (key repeats and the release) belongs to it and
 * must not confirm whatever now has the focus, such as a button in the dialog the long press opened.
 */
internal object TvHeldConfirmKey {
    private var swallow = false

    fun start() {
        swallow = true
    }

    fun consume(event: KeyEvent): Boolean {
        if (!swallow || !event.key.isTvConfirmKey) return false
        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
            // A new press: the held one ended without its release reaching us.
            swallow = false
            return false
        }
        // When the dialog takes the window focus, the screen behind it gets a cancelled release. The real
        // release still follows in the dialog, so only that one ends the held press.
        if (event.type == KeyEventType.KeyUp && !event.nativeKeyEvent.isCanceled) swallow = false
        return true
    }
}

internal fun Modifier.tvFocusAction(action: () -> Unit): Modifier =
    tvFocusAction(action, null)

internal fun Modifier.tvFocusAction(
    action: () -> Unit,
    onLongClick: (() -> Unit)?,
    confirmationDelay: Long = 0L,
): Modifier = composed {
    val latestAction by rememberUpdatedState(action)
    val latestLongClick by rememberUpdatedState(onLongClick)
    val scope = rememberCoroutineScope()
    var pendingAction by remember { mutableStateOf<Job?>(null) }
    var confirmedDown by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    this.onFocusChanged {
        if (!it.isFocused) {
            pendingAction?.cancel()
            confirmedDown = false
            longPressTriggered = false
        }
    }.onPreviewKeyEvent { event ->
        val longClick = latestLongClick
        if (TvHeldConfirmKey.consume(event)) return@onPreviewKeyEvent true
        when {
            event.key == Key.Menu && longClick != null -> {
                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) longClick()
                true
            }
            event.key.isTvConfirmKey -> {
                val native = event.nativeKeyEvent
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        if (native.repeatCount == 0) {
                            confirmedDown = true
                            longPressTriggered = false
                        }
                        val held = native.isLongPress || (
                            native.repeatCount > 0 &&
                                native.eventTime - native.downTime >= android.view.ViewConfiguration.getLongPressTimeout()
                            )
                        if (longClick != null && confirmedDown && held && !longPressTriggered) {
                            longPressTriggered = true
                            TvHeldConfirmKey.start()
                            longClick()
                        }
                        true
                    }
                    KeyEventType.KeyUp -> {
                        val activate = confirmedDown && !longPressTriggered && !native.isCanceled
                        confirmedDown = false
                        longPressTriggered = false
                        if (activate && confirmationDelay == 0L) latestAction()
                        else if (activate && pendingAction?.isActive != true) {
                            pendingAction = scope.launch {
                                delay(confirmationDelay)
                                latestAction()
                            }
                        }
                        true
                    }
                    else -> false
                }
            }
            else -> false
        }
    }.focusable().semantics {
        role = Role.Button
        onClick { latestAction(); true }
        if (latestLongClick != null) {
            onLongClick {
                latestLongClick?.invoke()
                true
            }
        }
    }.pointerInput(onLongClick != null) {
        detectTapGestures(
            onTap = { latestAction() },
            onLongPress =
                if (onLongClick != null) {
                    { latestLongClick?.invoke() }
                } else {
                    null
                },
        )
    }
}

/** A deliberate sidebar selection targets the first available content, independently of Back restoration. */
@Composable
internal fun FocusTvEntry(m: PhoneModel, target: String, requester: FocusRequester, enabled: Boolean = true) {
    val requested = tvUi && enabled && m.tvEntryTarget == target
    LaunchedEffect(requested, m.tvEntryGeneration, requester) {
        if (requested) {
            repeat(3) {
                withFrameNanos { }
                if (m.tvEntryTarget != target) return@LaunchedEffect
                if (runCatching { requester.requestFocus() }.getOrDefault(false)) {
                    m.completeTvEntry()
                    return@LaunchedEffect
                }
            }
        }
    }
}
