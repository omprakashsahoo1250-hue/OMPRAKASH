package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwipeUp
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AudioSourceMode
import com.example.data.CountdownOption
import com.example.data.DeviceTelemetry
import com.example.data.EsportsProfile
import com.example.data.RecorderSettings
import com.example.data.RecordingPhase
import com.example.data.RecordingSessionState
import com.example.ui.components.AudioPulseMeter
import com.example.ui.components.EsportsBadge
import com.example.ui.components.RamTelemetryBar
import com.example.ui.components.TacticalCard
import com.example.ui.components.TurboSectionHeader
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
import com.example.ui.theme.TurboOrangeBright
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.VoltLime
import com.example.util.Formatters
import java.util.Locale

@Composable
fun RecordScreen(
    settings: RecorderSettings,
    session: RecordingSessionState,
    telemetry: DeviceTelemetry?,
    hasOverlayPermission: Boolean,
    hasMicPermission: Boolean,
    onStartRecord: () -> Unit,
    onStopRecord: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleMic: () -> Unit,
    onBookmark: () -> Unit,
    onToggleFloatingPill: () -> Unit,
    onLaunchPillAndMinimize: () -> Unit,
    onApplyProfile: (EsportsProfile) -> Unit,
    onSelectAudioMode: (AudioSourceMode) -> Unit,
    onSelectCountdown: (CountdownOption) -> Unit,
    onOpenTuning: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Hero Esports Banner with real hardware telemetry
        item {
            HeroBanner(
                telemetry = telemetry,
                settings = settings,
                session = session,
            )
        }

        // Error banner if capture returned an issue
        if (session.phase is RecordingPhase.Error) {
            item {
                Surface(
                    color = RecCrimson.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RecCrimson.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = session.phase.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Dismiss",
                            style = MaterialTheme.typography.labelLarge,
                            color = RecCrimson,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onDismissError() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // 2. Primary Recorder Deck OR Active Live Capture HUD
        item {
            CaptureControlDeck(
                session = session,
                settings = settings,
                onStartRecord = onStartRecord,
                onStopRecord = onStopRecord,
                onTogglePause = onTogglePause,
                onToggleMic = onToggleMic,
                onBookmark = onBookmark,
                onLaunchPillAndMinimize = onLaunchPillAndMinimize,
            )
        }

        // 3. Realme-style Floating Edge Pill launcher
        item {
            FloatingPillCard(
                isActive = session.isFloatingPillActive,
                hasOverlayPermission = hasOverlayPermission,
                stealthEnabled = settings.stealthOnRecord,
                stealthAlpha = settings.stealthAlpha,
                onToggle = onToggleFloatingPill,
                onOpenTuning = onOpenTuning,
            )
        }

        // 4. One-tap Esports Profiles
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TurboSectionHeader(
                    title = "Esports Profiles",
                    subtitle = "Tuned for Dimensity 7300 & 6GB RAM phones",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EsportsProfile.entries.forEach { profile ->
                        ProfileChipCard(
                            profile = profile,
                            selected = settings.profile == profile,
                            onClick = { onApplyProfile(profile) },
                        )
                    }
                }
            }
        }

        // 5. Audio Source Quick Selector
        item {
            TacticalCard {
                TurboSectionHeader(
                    title = "Audio Capture",
                    subtitle = if (settings.audioMode.supportsInternal && !hasMicPermission) {
                        "Mic permission required for game audio + voice"
                    } else {
                        settings.audioMode.description
                    },
                    trailing = {
                        if (!hasMicPermission && settings.audioMode != AudioSourceMode.NONE) {
                            Text(
                                text = "Grant",
                                style = MaterialTheme.typography.labelLarge,
                                color = TurboOrange,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TurboOrange.copy(alpha = 0.14f))
                                    .clickable { onRequestMicPermission() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    },
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AudioSourceMode.entries.forEach { mode ->
                        val selected = settings.audioMode == mode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("audio_mode_${mode.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) TurboOrange.copy(alpha = 0.18f) else CarbonElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) TurboOrange else CarbonOutline.copy(alpha = 0.7f),
                            ),
                            onClick = { onSelectAudioMode(mode) },
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = mode.shortLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                    color = if (selected) TurboOrangeBright else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Countdown & Active Encoder Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TacticalCard(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            tint = CryoCyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Countdown",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CountdownOption.entries.forEach { opt ->
                            val selected = settings.countdown == opt
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("countdown_${opt.seconds}"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) CryoCyan.copy(alpha = 0.18f) else CarbonElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) CryoCyan else CarbonOutline.copy(alpha = 0.6f),
                                ),
                                onClick = { onSelectCountdown(opt) },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = opt.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) CryoCyan else TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Quick Specs Summary Bar (tap to tune)
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_tuning_summary"),
                shape = RoundedCornerShape(16.dp),
                color = CarbonCard,
                border = BorderStroke(1.dp, CarbonOutline.copy(alpha = 0.7f)),
                onClick = onOpenTuning,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SpecMini(label = "RES", value = settings.resolution.shortLabel, color = TextPrimary)
                    SpecMini(label = "FPS", value = "${settings.fps}", color = VoltLime)
                    SpecMini(label = "BITRATE", value = "${settings.bitrateMbps}M", color = TurboOrangeBright)
                    SpecMini(
                        label = "EST/MIN",
                        value = "${String.format(Locale.US, "%.0f", settings.estimatedMbPerMinute)}MB",
                        color = CryoCyan,
                    )
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = "Open tuning",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroBanner(
    telemetry: DeviceTelemetry?,
    settings: RecorderSettings,
    session: RecordingSessionState,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_turbo_hero_1798719377874)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, CarbonOutline.copy(alpha = 0.8f), RoundedCornerShape(22.dp)),
    ) {
        AsyncImage(
            model = R.drawable.img_turbo_hero_1798719377874,
            contentDescription = stringResource(R.string.cd_hero_banner),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            VoidBlack.copy(alpha = 0.94f),
                            VoidBlack.copy(alpha = 0.72f),
                            VoidBlack.copy(alpha = 0.35f),
                        )
                    )
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "TURBO",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            letterSpacing = 1.2.sp,
                        ),
                        color = TextPrimary,
                    )
                    Text(
                        text = "REC",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            letterSpacing = 1.2.sp,
                        ),
                        color = TurboOrange,
                    )
                }
                EsportsBadge(
                    text = when {
                        session.isCapturing -> "LIVE CAPTURE"
                        settings.lowRamMode -> "ZERO-COPY • LITE"
                        else -> "HARDWARE ENC"
                    },
                    color = if (session.isCapturing) RecCrimson else VoltLime,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.Speed,
                        contentDescription = null,
                        tint = TurboOrangeBright,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = telemetry?.hardwareBadge ?: "Esports Tuned",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    if (telemetry != null) {
                        Text(
                            text = "• ${telemetry.displayRefreshHz}Hz",
                            style = MaterialTheme.typography.labelMedium,
                            color = CryoCyan,
                        )
                    }
                }

                // Real RAM Monitor for 6GB RAM phones
                if (telemetry != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Memory,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "RAM ${String.format(Locale.US, "%.1f", telemetry.availableRamGb)} GB free / ${String.format(Locale.US, "%.1f", telemetry.totalRamGb)} GB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                            Text(
                                text = "${String.format(Locale.US, "%.0f", telemetry.freeStorageGb)} GB disk",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary,
                            )
                        }
                        RamTelemetryBar(usedFraction = telemetry.ramUsedFraction)
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptureControlDeck(
    session: RecordingSessionState,
    settings: RecorderSettings,
    onStartRecord: () -> Unit,
    onStopRecord: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleMic: () -> Unit,
    onBookmark: () -> Unit,
    onLaunchPillAndMinimize: () -> Unit,
) {
    val phase = session.phase
    val isRecording = phase is RecordingPhase.Recording
    val isPaused = phase is RecordingPhase.Paused
    val isCountdown = phase is RecordingPhase.Countdown
    val isActive = isRecording || isPaused

    var dragAccum by remember { mutableFloatStateOf(0f) }

    val pulseScale = if (isRecording && !settings.lowRamMode) {
        val transition = rememberInfiniteTransition(label = "rec_pulse")
        val anim by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "scale",
        )
        anim
    } else {
        1f
    }

    TacticalCard(
        highlighted = isActive || isCountdown,
        accentColor = if (isActive) RecCrimson else TurboOrange,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (phase) {
                is RecordingPhase.Countdown -> {
                    EsportsBadge(text = "GET READY FOR BGMI", color = TurboOrangeBright)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "${phase.secondsRemaining}",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 54.sp,
                            color = TurboOrangeBright,
                        ),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onStopRecord,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CarbonElevated,
                            contentColor = TextPrimary,
                        ),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Cancel")
                    }
                }

                is RecordingPhase.Finalizing -> {
                    EsportsBadge(text = "SAVING TO MOVIES/TURBOREC", color = CryoCyan)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.status_saving),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                is RecordingPhase.Recording, is RecordingPhase.Paused -> {
                    val elapsed = if (phase is RecordingPhase.Recording) phase.elapsedMs else (phase as RecordingPhase.Paused).elapsedMs
                    val written = if (phase is RecordingPhase.Recording) phase.bytesWritten else (phase as RecordingPhase.Paused).bytesWritten
                    val micMuted = if (phase is RecordingPhase.Recording) phase.isMicMuted else (phase as RecordingPhase.Paused).isMicMuted
                    val bookmarks = if (phase is RecordingPhase.Recording) phase.bookmarksMs else (phase as RecordingPhase.Paused).bookmarksMs
                    val audioLvl = if (phase is RecordingPhase.Recording) phase.audioLevel else 0f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (isPaused) GoldBookmark else RecCrimson),
                            )
                            Text(
                                text = if (isPaused) "PAUSED" else "CAPTURING",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isPaused) GoldBookmark else RecCrimson,
                            )
                        }
                        Text(
                            text = "${Formatters.fileSize(written)} • ${bookmarks.size} marks",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = Formatters.duration(elapsed),
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp),
                        color = TextPrimary,
                    )

                    if (settings.audioMode != AudioSourceMode.NONE) {
                        Spacer(modifier = Modifier.height(10.dp))
                        AudioPulseMeter(level = audioLvl, isMuted = micMuted && !settings.audioMode.supportsInternal)
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = onTogglePause,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = CarbonElevated,
                                contentColor = TextPrimary,
                            ),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("live_pause_button"),
                        ) {
                            Icon(
                                if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = stringResource(if (isPaused) R.string.cd_resume_button else R.string.cd_pause_button),
                            )
                        }

                        // Primary STOP button
                        Surface(
                            onClick = onStopRecord,
                            shape = CircleShape,
                            color = RecCrimson,
                            modifier = Modifier
                                .size(68.dp)
                                .scale(pulseScale)
                                .testTag("stop_record_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Stop,
                                    contentDescription = stringResource(R.string.cd_stop_button),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        if (settings.audioMode.supportsMic) {
                            FilledTonalIconButton(
                                onClick = onToggleMic,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (micMuted) RecCrimson.copy(alpha = 0.22f) else CarbonElevated,
                                    contentColor = if (micMuted) RecCrimson else CryoCyan,
                                ),
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("live_mic_button"),
                            ) {
                                Icon(
                                    if (micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = "Toggle microphone",
                                )
                            }
                        }

                        FilledTonalIconButton(
                            onClick = onBookmark,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = GoldBookmark.copy(alpha = 0.16f),
                                contentColor = GoldBookmark,
                            ),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("live_bookmark_button"),
                        ) {
                            Icon(
                                Icons.Default.Bookmark,
                                contentDescription = stringResource(R.string.cd_bookmark),
                            )
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Ready to Record",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = "${settings.audioMode.label} • ${settings.codec.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        if (settings.stealthOnRecord) {
                            EsportsBadge(text = "GHOST PILL", color = CryoCyan)
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Primary glowing REC Orb with Swipe-up-to-Float gesture shortcut
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        TurboOrange.copy(alpha = 0.32f),
                                        TurboOrange.copy(alpha = 0.08f),
                                        Color.Transparent,
                                    )
                                )
                            )
                            .border(1.5.dp, TurboOrange.copy(alpha = 0.45f), CircleShape)
                            .pointerInput(settings.swipeUpRecordLaunchesPill) {
                                if (!settings.swipeUpRecordLaunchesPill) return@pointerInput
                                detectVerticalDragGestures(
                                    onDragStart = { dragAccum = 0f },
                                    onVerticalDrag = { _, dragAmount ->
                                        dragAccum += dragAmount
                                        if (dragAccum < -95f) {
                                            dragAccum = 0f
                                            onLaunchPillAndMinimize()
                                        }
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            onClick = onStartRecord,
                            shape = CircleShape,
                            color = TurboOrange,
                            shadowElevation = 10.dp,
                            modifier = Modifier
                                .size(84.dp)
                                .testTag("start_record_button"),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    Icons.Default.FiberManualRecord,
                                    contentDescription = stringResource(R.string.cd_record_button),
                                    tint = VoidBlack,
                                    modifier = Modifier.size(30.dp),
                                )
                                Text(
                                    text = "REC",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.sp,
                                    ),
                                    color = VoidBlack,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = settings.swipeUpRecordLaunchesPill) {
                        Row(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                Icons.Default.SwipeUp,
                                contentDescription = null,
                                tint = TextTertiary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Swipe up on REC to launch pill & jump to BGMI",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingPillCard(
    isActive: Boolean,
    hasOverlayPermission: Boolean,
    stealthEnabled: Boolean,
    stealthAlpha: Float,
    onToggle: () -> Unit,
    onOpenTuning: () -> Unit,
) {
    val accentColor by animateColorAsState(
        targetValue = if (isActive) VoltLime else CryoCyan,
        label = "pill_accent",
    )
    TacticalCard(highlighted = isActive, accentColor = accentColor) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.14f))
                        .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isActive) Icons.Default.Layers else Icons.Outlined.Layers,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Floating Control Pill",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        if (stealthEnabled) {
                            Icon(
                                Icons.Default.VisibilityOff,
                                contentDescription = "Stealth fade enabled",
                                tint = TextTertiary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    Text(
                        text = when {
                            !hasOverlayPermission -> "Tap Enable to allow floating pill over BGMI"
                            isActive -> "Active • Auto-fades to ${(stealthAlpha * 100).toInt()}% in game"
                            else -> "Realme-style edge pill • < 2 MB RAM"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Button(
                onClick = onToggle,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isActive) CarbonElevated else accentColor,
                    contentColor = if (isActive) accentColor else VoidBlack,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("toggle_floating_pill_button"),
            ) {
                Text(
                    text = when {
                        !hasOverlayPermission -> "Enable"
                        isActive -> "Hide"
                        else -> "Float"
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ProfileChipCard(
    profile: EsportsProfile,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) TurboOrange.copy(alpha = 0.16f) else CarbonCard,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) TurboOrange else CarbonOutline.copy(alpha = 0.7f),
        ),
        modifier = Modifier
            .width(164.dp)
            .testTag("profile_${profile.name.lowercase()}"),
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EsportsBadge(
                    text = profile.tag,
                    color = if (selected) TurboOrangeBright else TextSecondary,
                )
                if (selected) {
                    Icon(
                        Icons.Default.Bolt,
                        contentDescription = "Active profile",
                        tint = TurboOrangeBright,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = profile.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = profile.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = TextSecondary,
                maxLines = 2,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun SpecMini(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
    }
}
