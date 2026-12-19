// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.Canvas
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

// ControlsOverlay.kt from JellyCine phone. The activity owns the Media3 session.
object JellyPlayerOverlay {
    @JvmStatic
    fun comments(host: PlayerActivity, series: Long, episode: Long, en: Boolean, login: Runnable) =
        ComposeView(host).apply {
            val model = ViewModelProvider(host)[PhoneModel::class.java]
            setContent {
                CinekanoTheme(PhoneBrand.read(host)) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        PagePadding { CommentSection(model, series, episode, en) { login.run() } }
                    }
                }
            }
        }

    @JvmStatic
    fun create(host: PlayerActivity, en: Boolean) =
        ComposeView(host).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                CinekanoTheme(PhoneBrand.read(host)) {
                    CompositionLocalProvider(
                        LocalContentColor provides MaterialTheme.colorScheme.onBackground
                    ) {
                        if (tvUi) TvPlayerControls(host)
                        else ControlsOverlay(host, en)
                        host.trackPicker.Content(en)
                    }
                }
            }
        }
}

@Composable
private fun ControlsOverlay(host: PlayerActivity, en: Boolean) {
    fun tr(de: String, english: String) = if (en) english else de
    var tick by remember { mutableLongStateOf(0) }
    var interaction by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var shown by remember { mutableStateOf(true) }
    var introVisible by remember { mutableStateOf(false) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    fun touch() {
        interaction = SystemClock.elapsedRealtime()
    }
    LaunchedEffect(Unit) {
        while (true) {
            tick = SystemClock.elapsedRealtime()
            introVisible = host.showIntroSkip(shown && !host.trackPicker.isOpen)
            if (tick - interaction > 3000 && scrub == null && !introVisible && host.engine()?.isPlaying == true) {
                shown = false
            }
            delay(250)
        }
    }
    val modifier =
        Modifier.clickable {
            touch()
            shown = !shown
        }
    if (!shown) {
        Box(modifier.fillMaxSize())
        return
    }
    val player = remember(tick) { host.engine() }
    val isPlaying = player?.isPlaying == true
    val duration = player?.duration?.coerceAtLeast(0) ?: 0L
    val currentPosition = player?.currentPosition ?: 0L
    val bufferedPosition = player?.bufferedPosition ?: 0L
    val displayedPosition = scrub?.let { (it * duration).toLong() } ?: currentPosition
    val canPlayPreviousEpisode = host.hasPrevious()
    val canPlayNextEpisode = host.hasNext() || host.retryNavigation()
    val compact = !host.expanded()

    val onSeekBackward: () -> Unit = {
        touch()
        player?.seekTo((currentPosition - 10000).coerceAtLeast(0))
    }
    val onSeekForward: () -> Unit = {
        touch()
        player?.seekTo((currentPosition + 10000L).coerceAtMost(duration))
    }
    val onPlayPause: () -> Unit = {
        touch()
        if (isPlaying) player?.pause() else player?.play()
    }
    val onPlayPreviousEpisode = {
        touch()
        host.previous()
    }
    val onPlayNextEpisode = {
        touch()
        host.next()
    }
    val onSeek: (Float) -> Unit = {
        touch()
        player?.seekTo((duration * it).toLong())
    }
    val size = if (compact) 40.dp else 58.dp
    val overlayGradient = remember {
        Brush.verticalGradient(
            listOf(
                Color.Black.copy(alpha = 0.7f),
                Color.Transparent,
                Color.Transparent,
                Color.Black.copy(alpha = 0.8f),
            )
        )
    }
    Box(modifier = modifier.fillMaxSize().background(overlayGradient)) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .then(
                        if (compact) Modifier
                        else
                            Modifier.windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                                )
                            )
                    )
                    .padding(
                        start = if (compact) 0.dp else 8.dp,
                        end = if (compact) 0.dp else 8.dp,
                        top = 0.dp,
                        bottom = 8.dp,
                    )
                    .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = host::goBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = tr("Zurück", "Back"),
                        tint = Turquoise,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Column(
                    Modifier.clickable { host.openTitle() }.padding(end = 8.dp),
                ) {
                    Text(
                        host.currentMainTitle(),
                        color = Turquoise,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val episodeSubtitle = host.currentEpisodeSubtitle()
                    if (episodeSubtitle.isNotBlank()) {
                        Text(
                            episodeSubtitle,
                            color = Turquoise.copy(alpha = 0.82f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!compact) {
                    IconButton(onClick = host::toggleResize) {
                        Icon(
                            imageVector = Icons.Outlined.AspectRatio,
                            contentDescription =
                                host.resizeModeLabel((host.resizeModeIndex() + 1) % 3),
                            tint = Turquoise,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                if (!compact) {
                    IconButton(onClick = host::chooseQuality) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = tr("Qualität", "Quality"),
                            tint = Turquoise,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                IconButton(onClick = host::chooseSource) {
                    Icon(
                        imageVector = Icons.Outlined.Audiotrack,
                        contentDescription = tr("Sprache", "Language"),
                        tint = Turquoise,
                        modifier = Modifier.size(24.dp),
                    )
                }

                if (compact) {
                    IconButton(onClick = host::chooseQuality) {
                        Icon(Icons.Outlined.Settings, tr("Qualität", "Quality"))
                    }
                }
                if (host.pipAvailable()) {
                    IconButton(onClick = host::enterPip) {
                        Icon(
                            Icons.Outlined.PictureInPictureAlt,
                            tr("Bild-in-Bild", "Picture in picture"),
                        )
                    }
                }
                IconButton(onClick = host::expand) {
                    Icon(
                        if (compact) Icons.Outlined.Fullscreen else Icons.Outlined.FullscreenExit,
                        if (compact) tr("Vollbild", "Fullscreen")
                        else tr("Vollbild verlassen", "Exit fullscreen"),
                    )
                }
            }
        }
        Row(
            modifier =
                Modifier.align(Alignment.Center).padding(horizontal = if (compact) 0.dp else 32.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canPlayPreviousEpisode) {
                IconButton(onClick = onPlayPreviousEpisode, modifier = Modifier.size(size)) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = tr("Vorherige Folge", "Previous episode"),
                        tint = Turquoise,
                        modifier = Modifier.size(42.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(size))
            }

            IconButton(onClick = onSeekBackward, modifier = Modifier.size(size)) {
                Icon(
                    imageVector = Icons.Filled.Replay10,
                    contentDescription = tr("10 Sekunden zurück", "Back 10 seconds"),
                    tint = Turquoise,
                    modifier = Modifier.size(44.dp),
                )
            }

            IconButton(
                onClick = onPlayPause,
                modifier =
                    Modifier.size(if (compact) 52.dp else 74.dp).semantics {
                        if (isPlaying) contentDescription = tr("Pausieren", "Pause")
                    },
            ) {
                if (isPlaying) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier =
                                Modifier.width(10.dp)
                                    .height(42.dp)
                                    .background(Color.White, RoundedCornerShape(7.dp))
                        )
                        Box(
                            modifier =
                                Modifier.width(10.dp)
                                    .height(42.dp)
                                    .background(Color.White, RoundedCornerShape(7.dp))
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = tr("Abspielen", "Play"),
                        tint = Turquoise,
                        modifier = Modifier.size(64.dp),
                    )
                }
            }

            IconButton(onClick = onSeekForward, modifier = Modifier.size(size)) {
                Icon(
                    imageVector = Icons.Filled.Forward10,
                    contentDescription = tr("10 Sekunden vor", "Forward 10 seconds"),
                    tint = Turquoise,
                    modifier = Modifier.size(44.dp),
                )
            }

            if (canPlayNextEpisode) {
                IconButton(onClick = onPlayNextEpisode, modifier = Modifier.size(size)) {
                    Icon(
                        imageVector =
                            if (host.retryNavigation()) Icons.Filled.Refresh
                            else Icons.Filled.SkipNext,
                        contentDescription =
                            if (host.retryNavigation()) tr("Erneut versuchen", "Retry")
                            else tr("Nächste Folge", "Next episode"),
                        tint = Turquoise,
                        modifier = Modifier.size(42.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(size))
            }
        }
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .then(if (compact) Modifier else Modifier.navigationBarsPadding())
                    .padding(horizontal = 24.dp, vertical = if (compact) 6.dp else 16.dp)
                    .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.Bottom,
        ) {
            if (introVisible && !host.trackPicker.isOpen) {
                IntroSkipButton(host, Modifier.align(Alignment.End).padding(bottom = 6.dp)) {
                    host.skipIntro()
                    introVisible = false
                    touch()
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text =
                        "${formatTime(displayedPosition)} - ${formatTime(if (duration > 0) duration else 0L)}",
                    color = Turquoise,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            SeekBar(
                progress =
                    if (duration > 0 && currentPosition >= 0) {
                        (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    } else 0f,
                bufferedProgress =
                    if (duration > 0 && bufferedPosition >= 0) {
                        (bufferedPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    } else 0f,
                duration = duration,
                onSeek = onSeek,
                onScrubProgressChange = {
                    scrub = it
                    touch()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun IntroSkipButton(host: PlayerActivity, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = if (tvUi) 48.dp else 36.dp).tvFocus(shape),
        shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = Ocean, contentColor = Color.Black),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Text(
            host.tr("Intro überspringen", "Skip intro"),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SeekBar(
    progress: Float,
    bufferedProgress: Float = 0f,
    duration: Long,
    onSeek: (Float) -> Unit,
    onScrubProgressChange: (Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scrubProgress by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    var dragActive by remember { mutableStateOf(false) }
    var widthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val trackHeightFraction by
        animateFloatAsState(
            targetValue = if (dragActive) 0.95f else 0.55f,
            label = "seekTrackHeight",
        )
    val thumbRadiusFraction by
        animateFloatAsState(
            targetValue = if (dragActive) 0.52f else 0.36f,
            label = "seekThumbRadius",
        )
    val bubbleYOffsetPx = with(density) { (-42).dp.roundToPx() }

    LaunchedEffect(progress) {
        if (!dragActive) {
            scrubProgress = progress.coerceIn(0f, 1f)
        }
    }

    Box(
        modifier =
            modifier
                .height(12.dp)
                .onSizeChanged { widthPx = it.width }
                .pointerInteropFilter { event ->
                    if (widthPx <= 0) return@pointerInteropFilter false

                    val newProgress = (event.x / widthPx.toFloat()).coerceIn(0f, 1f)
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            dragActive = true
                            scrubProgress = newProgress
                            onScrubProgressChange(scrubProgress)
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            scrubProgress = newProgress
                            onScrubProgressChange(scrubProgress)
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            scrubProgress = newProgress
                            dragActive = false
                            onSeek(scrubProgress)
                            onScrubProgressChange(null)
                            true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            dragActive = false
                            scrubProgress = progress.coerceIn(0f, 1f)
                            onScrubProgressChange(null)
                            true
                        }
                        else -> false
                    }
                }
    ) {
        val renderedProgress = scrubProgress.coerceIn(0f, 1f)

        val playedColor = Ocean
        val thumbColor = Turquoise
        val remainingColor = Panel
        Canvas(modifier = Modifier.fillMaxWidth().height(12.dp).align(Alignment.BottomCenter)) {
            val yOffset = size.height / 2
            val trackInset = 2.dp.toPx()
            val trackStart = Offset(trackInset, yOffset)
            val trackEnd = Offset(size.width - trackInset, yOffset)
            val trackHeight = size.height * trackHeightFraction

            var progressX: Float? = null

            drawLine(
                color = remainingColor.copy(alpha = .8f),
                start = trackStart,
                end = trackEnd,
                strokeWidth = trackHeight,
                cap = StrokeCap.Round,
            )

            val clampedBufferedProgress = bufferedProgress.coerceIn(0f, 1f)
            if (clampedBufferedProgress > 0f) {
                val bufferedX = trackStart.x + (trackEnd.x - trackStart.x) * clampedBufferedProgress
                drawLine(
                    color = thumbColor.copy(alpha = .55f),
                    start = trackStart,
                    end = Offset(bufferedX, yOffset),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round,
                )
            }

            if (renderedProgress > 0f) {
                progressX = trackStart.x + (trackEnd.x - trackStart.x) * renderedProgress
                drawLine(
                    color = playedColor,
                    start = trackStart,
                    end = Offset(progressX, yOffset),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round,
                )
            }

            progressX?.let { thumbX ->
                drawCircle(
                    color = thumbColor,
                    radius = size.height * thumbRadiusFraction,
                    center = Offset(thumbX, yOffset),
                )
            }
        }

        AnimatedVisibility(
            visible = dragActive && duration > 0L && widthPx > 0,
            modifier =
                Modifier.align(Alignment.TopStart)
                    .wrapContentSize(unbounded = true)
                    .zIndex(1f)
                    .offset {
                        val thumbCenterX = (widthPx * renderedProgress).roundToInt()
                        IntOffset(thumbCenterX - 32.dp.roundToPx(), bubbleYOffsetPx)
                    },
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.92f),
                shape = RoundedCornerShape(14.dp),
                tonalElevation = 4.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            ) {
                Text(
                    text = formatTime((duration * renderedProgress).toLong()),
                    color = Turquoise,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

private fun formatTime(timeMs: Long): String {
    val totalSeconds = timeMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
