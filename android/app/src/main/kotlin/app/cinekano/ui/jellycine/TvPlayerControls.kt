// Adapted from JellyCine TV ControlsOverlay.kt. Copyright JellyCine contributors. GPL-3.0.
package app.cinekano

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.WidthFull
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun TvPlayerControls(host: PlayerActivity) {
    val playFocus = remember { FocusRequester() }
    val hiddenFocus = remember { FocusRequester() }
    val seekBarFocus = remember { FocusRequester() }
    var focusSeekBar by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var activity by remember { mutableLongStateOf(now) }
    var shown by remember { mutableStateOf(true) }
    var seasonOpen by remember { mutableStateOf(false) }
    val seasonFocus = remember { FocusRequester() }
    var returnToSeasonButton by remember { mutableStateOf(false) }
    // Which of the top buttons has the focus, for the caption below them.
    var topFocus by remember { mutableStateOf(-1) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            now = SystemClock.elapsedRealtime()
            if (
                host.engine()?.isPlaying == true &&
                    now - activity > 6000L &&
                    !host.trackPicker.isOpen && !seasonOpen
            ) {
                shown = false
            }
        }
    }
    val player = remember(now) { host.engine() }
    val isPlaying = player?.isPlaying == true
    val position = player?.currentPosition?.coerceAtLeast(0) ?: 0L
    val duration = player?.duration?.coerceAtLeast(0) ?: 0L
    fun seek(offset: Long): Boolean {
        val engine = host.engine() ?: return false
        val length = engine.duration
        if (length <= 0L) return false
        // Use the live position so repeated skips do not wait for the UI refresh.
        engine.seekTo((engine.currentPosition + offset).coerceIn(0L, length))
        return true
    }
    val pickerOpen = host.trackPicker.isOpen || seasonOpen
    LaunchedEffect(shown, pickerOpen) {
        if (!pickerOpen && !host.skipFocused()) {
            activity = SystemClock.elapsedRealtime()
            when {
                !shown -> hiddenFocus.requestFocus()
                returnToSeasonButton && host.playerSeason.isNotEmpty() -> seasonFocus.requestFocus()
                !focusSeekBar || !seekBarFocus.requestFocus() -> playFocus.requestFocus()
            }
            focusSeekBar = false
            returnToSeasonButton = false
        }
    }
    BackHandler(enabled = shown && !pickerOpen) { shown = false }
    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent {
            if (pickerOpen) return@onPreviewKeyEvent false
            if (it.key == Key.MediaPlayPause || it.key == Key.MediaPlay || it.key == Key.MediaPause) {
                if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) {
                    host.engine()?.let { engine ->
                        when (it.key) {
                            Key.MediaPlay -> engine.play()
                            Key.MediaPause -> engine.pause()
                            else -> if (engine.playWhenReady) engine.pause() else engine.play()
                        }
                    }
                    activity = SystemClock.elapsedRealtime()
                    now = activity
                    shown = true
                }
                return@onPreviewKeyEvent true
            }
            if (it.type != KeyEventType.KeyDown || it.key == Key.Back)
                return@onPreviewKeyEvent false
            activity = SystemClock.elapsedRealtime()
            if (!shown) {
                // Left and right skip 10 s right away and bring up the controls on the progress bar,
                // where further presses keep skipping.
                val skip = when (it.key) {
                    Key.DirectionLeft -> -10000L
                    Key.DirectionRight -> 10000L
                    else -> 0L
                }
                focusSeekBar = skip != 0L && seek(skip)
                shown = true
                true
            } else false
        }
    ) {
        if (!shown) {
            Box(Modifier.fillMaxSize().focusRequester(hiddenFocus).focusable())
            return@Box
        }
        Box(
            Modifier.fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = .65f),
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = .8f),
                        )
                    )
                )
        ) {
            Column(
                Modifier.align(Alignment.TopStart)
                    .padding(start = 48.dp, end = 300.dp, top = 32.dp),
            ) {
                Text(
                    host.currentMainTitle(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val episodeSubtitle = host.currentEpisodeSubtitle()
                if (episodeSubtitle.isNotBlank()) {
                    Text(
                        episodeSubtitle,
                        color = Color.White.copy(alpha = 0.82f),
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (host.hasPrevious()) {
                    TvPlaybackButton(
                        Icons.Filled.SkipPrevious,
                        host.tr("Vorherige Folge", "Previous episode"),
                    ) {
                        host.previous()
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
                TvPlaybackButton(
                    Icons.Filled.Replay10,
                    host.tr("10 Sekunden zurück", "Back 10 seconds"),
                ) {
                    seek(-10000)
                }
                TvPlaybackButton(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (isPlaying) host.tr("Pausieren", "Pause") else host.tr("Abspielen", "Play"),
                    Modifier.focusRequester(playFocus),
                    large = true,
                ) {
                    if (isPlaying) player?.pause() else player?.play()
                }
                TvPlaybackButton(
                    Icons.Filled.Forward10,
                    host.tr("10 Sekunden vor", "Forward 10 seconds"),
                ) {
                    seek(10000)
                }
                if (host.hasNext()) {
                    TvPlaybackButton(
                        Icons.Filled.SkipNext,
                        host.tr("Nächste Folge", "Next episode"),
                    ) {
                        host.next()
                    }
                } else if (host.retryNavigation()) {
                    TvPlaybackButton(Icons.Filled.Refresh, host.tr("Erneut versuchen", "Retry")) {
                        host.next()
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
            Column(
                Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 48.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val autoplayLabel = "Autoplay: " +
                    if (host.autoplayEnabled()) host.tr("An", "On") else host.tr("Aus", "Off")
                val resizeLabel = host.tr("Bildformat", "Aspect ratio") + ": " + host.resizeModeLabel()
                val qualityLabel = host.tr("Videoqualität", "Video quality")
                val languageLabel = host.tr("Sprache", "Language")
                val seasonLabel = host.tr("Staffelfolgen", "Season episodes")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                    TvPlaybackButton(
                        Icons.AutoMirrored.Outlined.PlaylistPlay,
                        autoplayLabel,
                        dimmed = !host.autoplayEnabled(),
                        onFocus = { if (it) topFocus = 0 else if (topFocus == 0) topFocus = -1 },
                        action = host::toggleAutoplay,
                    )
                    TvPlaybackButton(
                        when (host.resizeModeIndex()) {
                            1 -> Icons.Outlined.ZoomOutMap
                            2 -> Icons.Outlined.WidthFull
                            else -> Icons.Outlined.AspectRatio
                        },
                        resizeLabel,
                        onFocus = { if (it) topFocus = 1 else if (topFocus == 1) topFocus = -1 },
                        action = host::toggleResize,
                    )
                    TvPlaybackButton(
                        Icons.Outlined.HighQuality,
                        qualityLabel,
                        onFocus = { if (it) topFocus = 2 else if (topFocus == 2) topFocus = -1 },
                        action = host::chooseQuality,
                    )
                    TvPlaybackButton(
                        Icons.Outlined.Audiotrack,
                        languageLabel,
                        onFocus = { if (it) topFocus = 3 else if (topFocus == 3) topFocus = -1 },
                        action = host::chooseSource,
                    )
                    if (host.playerSeason.isNotEmpty()) {
                        TvPlaybackButton(
                            Icons.Outlined.VideoLibrary,
                            seasonLabel,
                            modifier = Modifier.focusRequester(seasonFocus),
                            onFocus = { if (it) topFocus = 4 else if (topFocus == 4) topFocus = -1 },
                        ) { seasonOpen = true }
                    }
                }
                // The buttons only show icons, so name the focused one and its current state.
                Text(
                    listOf(autoplayLabel, resizeLabel, qualityLabel, languageLabel, seasonLabel).getOrElse(topFocus) { "" },
                    color = TvLight,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 48.dp, end = 48.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .height(20.dp)
                        .focusRequester(seekBarFocus)
                        .tvFocus(CircleShape)
                        .onPreviewKeyEvent {
                            if (it.type != KeyEventType.KeyDown) false
                            else when (it.key) {
                                Key.DirectionLeft -> seek(-10000)
                                Key.DirectionRight -> seek(10000)
                                else -> false
                            }
                        }
                        .focusable(),
                    contentAlignment = Alignment.Center,
                ) {
                    LinearProgressIndicator(
                        progress = {
                            if (duration == 0L) 0f else (position.toFloat() / duration).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(4.dp),
                        color = Ocean,
                        trackColor = Muted,
                    )
                }
                Text("${tvTime(position)} / ${tvTime(duration)}", fontSize = 13.sp)
            }
        }
    }
    if (seasonOpen) SharedSeasonPicker(
        dialogKey = "player-season",
        title = host.playerSeasonTitle(),
        subtitle = host.currentMainTitle(),
        entries = host.playerSeason,
        watched = host::playerEpisodeWatched,
        toggle = host::togglePlayerEpisodeWatched,
        close = {
            returnToSeasonButton = true
            seasonOpen = false
        },
        fetchSummary = host::playerEpisodeSummary,
        play = { _, episode -> host.openPlayerEpisode(episode) },
    )
}

@Composable
private fun TvPlaybackButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    dimmed: Boolean = false,
    onFocus: (Boolean) -> Unit = {},
    action: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .size(if (large) 64.dp else 48.dp)
            .onFocusChanged {
                if (it.isFocused != focused) onFocus(it.isFocused)
                focused = it.isFocused
            }
            .background(Color.White.copy(alpha = if (focused) .25f else .10f), CircleShape)
            .tvFocus(CircleShape)
            .tvFocusAction(action),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            label,
            tint = if (dimmed) TvLight.copy(alpha = 0.45f) else TvLight,
            modifier = Modifier.size(if (large) 42.dp else 26.dp),
        )
    }
}

private fun tvTime(ms: Long): String {
    val seconds = ms / 1000
    return if (seconds >= 3600)
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    else String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
}
