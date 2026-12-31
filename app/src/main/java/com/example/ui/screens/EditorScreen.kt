package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.components.EsportsBadge
import com.example.ui.components.TacticalCard
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonOutline
import com.example.ui.theme.CryoCyan
import com.example.ui.theme.GoldBookmark
import com.example.ui.theme.RecCrimson
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.TurboOrange
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.VoltLime
import com.example.util.Formatters
import com.example.viewmodel.EditorUiState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    state: EditorUiState,
    onBack: () -> Unit,
    onUpdateTrimRange: (startMs: Long, endMs: Long) -> Unit,
    onQuickTrimTail: (seconds: Int) -> Unit,
    onExportTrim: () -> Unit,
    onShareOriginal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }

    val clip = state.clip
    val durationMs = clip.durationMs.coerceAtLeast(1L)

    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var playheadMs by remember { mutableLongStateOf(0L) }

    // Loop playback smoothly inside selected trim region
    LaunchedEffect(isPlaying, state.startMs, state.endMs) {
        while (isPlaying) {
            val vv = videoViewRef
            if (vv != null) {
                val pos = vv.currentPosition.toLong()
                playheadMs = pos
                if (pos >= state.endMs) {
                    vv.seekTo(state.startMs.toInt())
                    playheadMs = state.startMs
                }
            }
            delay(80L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    fun seekTo(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, durationMs)
        playheadMs = clamped
        runCatching { videoViewRef?.seekTo(clamped.toInt()) }
    }

    fun applySpeed(speed: Float) {
        playbackSpeed = speed
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                mediaPlayerRef?.let { mp ->
                    val params = PlaybackParams().setSpeed(speed)
                    mp.playbackParams = params
                }
            }
        }
    }

    fun applyMute(muted: Boolean) {
        isMuted = muted
        runCatching {
            val vol = if (muted) 0f else 1f
            mediaPlayerRef?.setVolume(vol, vol)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("editor_back_button"),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = TextPrimary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = clip.displayName.removeSuffix(".mp4"),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Lossless Trim • Zero Quality Loss",
                    style = MaterialTheme.typography.labelSmall,
                    color = CryoCyan,
                )
            }
            IconButton(
                onClick = onShareOriginal,
                modifier = Modifier.testTag("editor_share_button"),
            ) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = stringResource(R.string.cd_share_clip),
                    tint = TurboOrange,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Video Player Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black)
                    .border(1.dp, CarbonOutline, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(clip.uri)
                            setOnPreparedListener { mp ->
                                mediaPlayerRef = mp
                                mp.isLooping = false
                                val vol = if (isMuted) 0f else 1f
                                mp.setVolume(vol, vol)
                                seekTo(state.startMs)
                            }
                            setOnCompletionListener {
                                isPlaying = false
                                seekTo(state.startMs)
                            }
                            videoViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Tap overlay to toggle play/pause
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            val vv = videoViewRef ?: return@clickable
                            if (isPlaying) {
                                vv.pause()
                                isPlaying = false
                            } else {
                                if (playheadMs < state.startMs || playheadMs >= state.endMs) {
                                    vv.seekTo(state.startMs.toInt())
                                }
                                vv.start()
                                isPlaying = true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (!isPlaying) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(VoidBlack.copy(alpha = 0.72f))
                                .border(1.5.dp, TurboOrange, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = TurboOrange,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }

                // Time readout badge
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(VoidBlack.copy(alpha = 0.8f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "${Formatters.durationWithTenths(playheadMs)} / ${Formatters.durationWithTenths(durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }

            // Playback Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { seekTo(playheadMs - 1000L) }) {
                        Icon(Icons.Default.FastRewind, contentDescription = "Back 1 second", tint = TextPrimary)
                    }
                    Surface(
                        onClick = {
                            val vv = videoViewRef ?: return@Surface
                            if (isPlaying) {
                                vv.pause()
                                isPlaying = false
                            } else {
                                if (playheadMs < state.startMs || playheadMs >= state.endMs) {
                                    vv.seekTo(state.startMs.toInt())
                                }
                                vv.start()
                                isPlaying = true
                            }
                        },
                        shape = CircleShape,
                        color = TurboOrange,
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("editor_play_pause_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = VoidBlack,
                            )
                        }
                    }
                    IconButton(onClick = { seekTo(playheadMs + 1000L) }) {
                        Icon(Icons.Default.FastForward, contentDescription = "Forward 1 second", tint = TextPrimary)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5f, 1f, 1.5f, 2f).forEach { speed ->
                        val active = playbackSpeed == speed
                        Surface(
                            onClick = { applySpeed(speed) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) CryoCyan.copy(alpha = 0.2f) else CarbonCard,
                            border = BorderStroke(1.dp, if (active) CryoCyan else CarbonOutline.copy(alpha = 0.6f)),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (speed == 1f) "1x" else "${speed}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) CryoCyan else TextSecondary,
                                )
                            }
                        }
                    }
                    IconButton(onClick = { applyMute(!isMuted) }) {
                        Icon(
                            if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Mute preview",
                            tint = if (isMuted) RecCrimson else TextSecondary,
                        )
                    }
                }
            }

            // Dual-Handle Filmstrip Trim Timeline
            TacticalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Trim Timeline",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    EsportsBadge(
                        text = "${Formatters.durationWithTenths(state.trimmedDurationMs)} • ~${Formatters.fileSize(state.estimatedTrimmedBytes)}",
                        color = VoltLime,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                FilmstripTrimTimeline(
                    frames = state.filmstripFrames,
                    durationMs = durationMs,
                    startMs = state.startMs,
                    endMs = state.endMs,
                    playheadMs = playheadMs,
                    bookmarksMs = clip.bookmarksMs,
                    onChangeRange = { s, e ->
                        onUpdateTrimRange(s, e)
                    },
                    onScrub = { target -> seekTo(target) },
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "IN ${Formatters.durationWithTenths(state.startMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TurboOrange,
                    )
                    Text(
                        text = "OUT ${Formatters.durationWithTenths(state.endMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TurboOrange,
                    )
                }

                // Quick BGMI Highlight Bookmarks Jump Row
                if (clip.bookmarksMs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Highlight Bookmarks (tap to jump)",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldBookmark,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        clip.bookmarksMs.take(6).forEach { markMs ->
                            Surface(
                                onClick = {
                                    val start = (markMs - 8000L).coerceAtLeast(0L)
                                    val end = (markMs + 8000L).coerceAtMost(durationMs)
                                    onUpdateTrimRange(start, end)
                                    seekTo(markMs)
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = GoldBookmark.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, GoldBookmark.copy(alpha = 0.5f)),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = GoldBookmark, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = Formatters.duration(markMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldBookmark,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Clutch Trim Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "Last 15s" to 15,
                    "Last 30s" to 30,
                    "Last 60s" to 60,
                ).forEach { (label, secs) ->
                    Surface(
                        onClick = { onQuickTrimTail(secs) },
                        shape = RoundedCornerShape(10.dp),
                        color = CarbonCard,
                        border = BorderStroke(1.dp, CarbonOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        }
                    }
                }
                Surface(
                    onClick = { onUpdateTrimRange(0L, durationMs) },
                    shape = RoundedCornerShape(10.dp),
                    color = CarbonCard,
                    border = BorderStroke(1.dp, CarbonOutline),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Full", style = MaterialTheme.typography.labelLarge, color = CryoCyan)
                    }
                }
            }

            // Status / Progress Feedback
            if (state.isTrimming) {
                TacticalCard(highlighted = true, accentColor = CryoCyan) {
                    Text(
                        text = "Trimming losslessly… ${(state.trimProgress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = CryoCyan,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { state.trimProgress },
                        color = CryoCyan,
                        trackColor = CarbonOutline,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                }
            }

            state.statusMessage?.let { msg ->
                Surface(
                    color = VoltLime.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, VoltLime.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = VoltLime, modifier = Modifier.size(18.dp))
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                }
            }

            state.errorMessage?.let { err ->
                Surface(
                    color = RecCrimson.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RecCrimson.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Primary Action CTA
            Button(
                onClick = onExportTrim,
                enabled = !state.isTrimming && state.trimmedDurationMs >= 300L,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TurboOrange,
                    contentColor = VoidBlack,
                ),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("export_trimmed_button"),
            ) {
                Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.isTrimming) "Saving…" else "Save Trimmed Copy",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FilmstripTrimTimeline(
    frames: List<Bitmap>,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long,
    bookmarksMs: List<Long>,
    onChangeRange: (Long, Long) -> Unit,
    onScrub: (Long) -> Unit,
) {
    val handleWidthDp = 22.dp
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp),
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val handleWidthPx = with(density) { handleWidthDp.toPx() }
        val trackWidthPx = (totalWidthPx - handleWidthPx * 2).coerceAtLeast(1f)

        val startFrac = (startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val endFrac = (endMs.toFloat() / durationMs.toFloat()).coerceIn(startFrac, 1f)
        val playFrac = (playheadMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

        val startOffsetPx = startFrac * trackWidthPx
        val endOffsetPx = handleWidthPx + endFrac * trackWidthPx

        // Underlying video frame strip
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = handleWidthDp)
                .clip(RoundedCornerShape(8.dp))
                .background(CarbonElevated)
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures { change, _ ->
                        val localX = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                        onScrub((localX * durationMs).toLong())
                    }
                },
        ) {
            if (frames.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Generating frames…", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                }
            } else {
                frames.forEach { bmp ->
                    if (!bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }

        // Dimmed excluded regions + playhead + bookmark dots
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = handleWidthDp),
        ) {
            val leftW = size.width * startFrac
            val rightX = size.width * endFrac
            if (leftW > 0f) {
                drawRect(Color.Black.copy(alpha = 0.68f), Offset.Zero, Size(leftW, size.height))
            }
            if (rightX < size.width) {
                drawRect(Color.Black.copy(alpha = 0.68f), Offset(rightX, 0f), Size(size.width - rightX, size.height))
            }
            // Active top/bottom amber border lines
            drawRect(TurboOrange, Offset(leftW, 0f), Size((rightX - leftW).coerceAtLeast(0f), 3.dp.toPx()))
            drawRect(TurboOrange, Offset(leftW, size.height - 3.dp.toPx()), Size((rightX - leftW).coerceAtLeast(0f), 3.dp.toPx()))

            // Bookmark pins
            bookmarksMs.forEach { mark ->
                val f = (mark.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val cx = size.width * f
                drawCircle(GoldBookmark, radius = 5.dp.toPx(), center = Offset(cx, size.height / 2f))
            }

            // White playhead
            val px = size.width * playFrac
            drawLine(
                color = Color.White,
                start = Offset(px, 0f),
                end = Offset(px, size.height),
                strokeWidth = 2.5.dp.toPx(),
            )
        }

        // Left Trim Handle
        Box(
            modifier = Modifier
                .offset { IntOffset(startOffsetPx.roundToInt(), 0) }
                .width(handleWidthDp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                .background(TurboOrange)
                .pointerInput(durationMs, startMs, endMs) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaMs = ((dragAmount / trackWidthPx) * durationMs).toLong()
                        val nextStart = (startMs + deltaMs).coerceIn(0L, (endMs - 300L).coerceAtLeast(0L))
                        onChangeRange(nextStart, endMs)
                        onScrub(nextStart)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(VoidBlack.copy(alpha = 0.7f)),
            )
        }

        // Right Trim Handle
        Box(
            modifier = Modifier
                .offset { IntOffset(endOffsetPx.roundToInt(), 0) }
                .width(handleWidthDp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                .background(TurboOrange)
                .pointerInput(durationMs, startMs, endMs) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaMs = ((dragAmount / trackWidthPx) * durationMs).toLong()
                        val nextEnd = (endMs + deltaMs).coerceIn((startMs + 300L).coerceAtMost(durationMs), durationMs)
                        onChangeRange(startMs, nextEnd)
                        onScrub(nextEnd)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(VoidBlack.copy(alpha = 0.7f)),
            )
        }
    }
}
