// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.function.IntConsumer

private data class TrackDisplayInfo(
    val title: String,
    val subtitle: String = "",
    val description: String = "",
)

internal class TrackPicker {
    enum class Kind { AUDIO, VIDEO, SUBTITLES }

    private data class Options(
        val kind: Kind,
        val labels: List<String>,
        val selected: Int,
        val select: IntConsumer,
    )

    private var options by mutableStateOf<Options?>(null)
    val isOpen
        get() = options != null

    fun show(kind: Kind, labels: List<String>, selected: Int, select: IntConsumer) {
        if (labels.isNotEmpty()) options = Options(kind, labels, selected, select)
    }

    @Composable
    fun Content(en: Boolean) {
        val value = options ?: return
        TrackSelectionDialog(
            title = when (value.kind) {
                Kind.AUDIO -> if (en) "Language" else "Sprache"
                Kind.VIDEO -> if (en) "Video quality" else "Videoqualität"
                Kind.SUBTITLES -> if (en) "Subtitles" else "Untertitel"
            },
            helperText = "",
            itemCountLabel = if (en) "options" else "Optionen",
            closeLabel = if (en) "Close" else "Schließen",
            icon = when (value.kind) {
                Kind.AUDIO -> Icons.Outlined.Audiotrack
                Kind.VIDEO -> Icons.Outlined.HighQuality
                Kind.SUBTITLES -> Icons.Outlined.Subtitles
            },
            accentColor = Ocean,
            tracks = value.labels.indices.toList(),
            currentTrack = value.selected,
            onTrackSelected = { id ->
                options = null
                value.select.accept(id.toInt())
            },
            onDismiss = { options = null },
            trackKey = { it.toString() },
            isTrackSelected = { i, selected -> i == selected },
            trackDisplayInfo = { TrackDisplayInfo(value.labels[it]) },
        )
    }
}

@Composable
private fun <T> TrackSelectionDialog(
    title: String,
    helperText: String,
    itemCountLabel: String,
    icon: ImageVector,
    accentColor: Color,
    tracks: List<T>,
    currentTrack: T?,
    closeLabel: String,
    onTrackSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    trackKey: (T) -> String,
    isTrackSelected: (T, T?) -> Boolean,
    trackDisplayInfo: (T) -> TrackDisplayInfo,
) where T : Any {
    val tv = tvUi
    val optionFocus = remember { FocusRequester() }
    val initialIndex = tracks.indexOf(currentTrack).coerceAtLeast(0)
    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        HideSystemBarsForDialogWindow()

        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.64f))
                    .then(if (tv) Modifier else Modifier.clickable(onClick = onDismiss)),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints {
                val isLandscape = maxWidth > maxHeight
                val dialogWidthFraction = if (isLandscape) 0.68f else 0.84f
                val dialogMaxWidth: Dp = if (isLandscape) 380.dp else 460.dp
                val listMaxHeight: Dp = if (isLandscape) 220.dp else 300.dp

                Surface(
                    modifier =
                        Modifier.fillMaxWidth(dialogWidthFraction)
                            .widthIn(max = dialogMaxWidth)
                            .then(if (tv) Modifier else Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            )),
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 12.dp,
                    shadowElevation = 22.dp,
                    color = MaterialTheme.colorScheme.surface,
                    border =
                        BorderStroke(
                            width = 1.dp,
                            color = accentColor.copy(alpha = 0.25f),
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DialogHeader(
                            title = title,
                            helperText = helperText,
                            itemCountLabel = itemCountLabel,
                            icon = icon,
                            accentColor = accentColor,
                            trackCount = tracks.size,
                        )

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                        )

                        if (tracks.isNotEmpty()) {
                            LazyColumn(
                                state = rememberLazyListState(initialFirstVisibleItemIndex = if (tv) initialIndex else 0),
                                modifier = Modifier.weight(1f, fill = false).heightIn(max = listMaxHeight),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(
                                    items = tracks,
                                    key = { _, track -> trackKey(track) },
                                ) { index, track ->
                                    val displayInfo = trackDisplayInfo(track)
                                    val isSelected = isTrackSelected(track, currentTrack)
                                    val trackId = trackKey(track)

                                    TrackRow(
                                        indexLabel = (index + 1).toString(),
                                        title = displayInfo.title,
                                        subtitle = displayInfo.subtitle,
                                        description = displayInfo.description,
                                        isSelected = isSelected,
                                        accentColor = accentColor,
                                        modifier = if (tv && index == initialIndex) Modifier.focusRequester(optionFocus)
                                        else Modifier,
                                        onSelected = { onTrackSelected(trackId) },
                                    )
                                    if (tv && index == initialIndex) {
                                        LaunchedEffect(Unit) { optionFocus.requestFocus() }
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            ModernDialogSecondaryButton(closeLabel, onClick = onDismiss)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HideSystemBarsForDialogWindow() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        window?.let { dialogWindow ->
            val controller = WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose {}
    }
}

@Composable
private fun DialogHeader(
    title: String,
    helperText: String,
    itemCountLabel: String,
    icon: ImageVector,
    accentColor: Color,
    trackCount: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(36.dp)
                .background(accentColor.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                .border(1.dp, accentColor.copy(alpha = 0.34f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val count = "$trackCount $itemCountLabel"
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (helperText.isBlank()) count else "$count · $helperText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TrackRow(
    indexLabel: String,
    title: String,
    subtitle: String,
    description: String,
    isSelected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onSelected: () -> Unit,
) {
    val containerColor =
        if (isSelected) {
            accentColor.copy(alpha = 0.11f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.46f)
        }

    val borderColor =
        if (isSelected) {
            accentColor.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        }

    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier.fillMaxWidth().tvFocus(shape).then(
            if (tvUi) Modifier.tvFocusAction(onSelected)
            else Modifier.clip(shape).clickable(onClick = onSelected)
        ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border =
                    BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.24f),
                    ),
            ) {
                Text(
                    text = indexLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (title.isNotEmpty()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (tvUi) 1 else Int.MAX_VALUE,
                        overflow = if (tvUi) TextOverflow.Ellipsis else TextOverflow.Clip,
                    )
                }

                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (tvUi) 1 else Int.MAX_VALUE,
                        overflow = if (tvUi) TextOverflow.Ellipsis else TextOverflow.Clip,
                    )
                }

                if (description.isNotEmpty()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                        maxLines = if (tvUi) 1 else Int.MAX_VALUE,
                        overflow = if (tvUi) TextOverflow.Ellipsis else TextOverflow.Clip,
                    )
                }
            }

            SelectionIndicator(isSelected = isSelected, accentColor = accentColor)
        }
    }
}

@Composable
private fun SelectionIndicator(isSelected: Boolean, accentColor: Color) {
    Box(
        modifier =
            Modifier.size(22.dp)
                .background(
                    color = if (isSelected) accentColor else Color.Transparent,
                    shape = CircleShape,
                )
                .border(
                    width = 1.5.dp,
                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.outline,
                    shape = CircleShape,
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = Color.White,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}
