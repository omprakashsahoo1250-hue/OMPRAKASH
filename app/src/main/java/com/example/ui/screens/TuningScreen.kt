package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwipeUp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DeviceTelemetry
import com.example.data.PillDoubleTapAction
import com.example.data.RecorderSettings
import com.example.data.ResolutionPreset
import com.example.data.VideoCodec
import com.example.ui.components.EsportsBadge
import com.example.ui.components.FloatingPillPreview
import com.example.ui.components.TacticalCard
import com.example.ui.components.TurboSectionHeader
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonOutline
import com.example.ui.theme.CryoCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.TurboOrange
import com.example.ui.theme.TurboOrangeBright
import com.example.ui.theme.VoltLime
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TuningScreen(
    settings: RecorderSettings,
    telemetry: DeviceTelemetry?,
    hasOverlayPermission: Boolean,
    hasMicPermission: Boolean,
    hasNotificationPermission: Boolean,
    onSetResolution: (ResolutionPreset) -> Unit,
    onSetFps: (Int) -> Unit,
    onSetBitrate: (Int) -> Unit,
    onSetCodec: (VideoCodec) -> Unit,
    onSetInternalGain: (Float) -> Unit,
    onSetMicGain: (Float) -> Unit,
    onSetLowRamMode: (Boolean) -> Unit,
    onSetStealthOnRecord: (Boolean) -> Unit,
    onSetStealthAlpha: (Float) -> Unit,
    onSetHidePillDuringRecord: (Boolean) -> Unit,
    onSetPillSizeDp: (Int) -> Unit,
    onSetShakeToRecord: (Boolean) -> Unit,
    onSetShakeSensitivity: (Float) -> Unit,
    onSetPillDoubleTapAction: (PillDoubleTapAction) -> Unit,
    onSetSwipeUpLaunchesPill: (Boolean) -> Unit,
    onSetVibrateFeedback: (Boolean) -> Unit,
    onSetOptOutSingleApp: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Encoder & Gestures",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
                Text(
                    text = "Fine-tune zero-lag recording for BGMI on 6GB RAM phones",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        // 1. Video Encoder Settings
        item {
            TacticalCard {
                TurboSectionHeader(
                    title = "Video Quality",
                    subtitle = "Est. ${String.format(Locale.US, "%.0f", settings.estimatedMbPerMinute)} MB/min",
                    trailing = {
                        EsportsBadge(text = settings.codec.badge, color = VoltLime)
                    },
                )
                Spacer(modifier = Modifier.height(14.dp))

                Text("Resolution", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ResolutionPreset.entries.forEach { preset ->
                        SelectableChip(
                            label = preset.shortLabel,
                            selected = settings.resolution == preset,
                            accent = TurboOrange,
                            onClick = { onSetResolution(preset) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("res_${preset.shortLabel}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = settings.resolution.detailLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text("Frame Rate (auto-capped to display Hz)", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60, 90).forEach { fps ->
                        SelectableChip(
                            label = "$fps FPS",
                            selected = settings.fps == fps,
                            accent = VoltLime,
                            onClick = { onSetFps(fps) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fps_$fps"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text("Hardware Codec", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoCodec.entries.forEach { codec ->
                        val note = if (codec == VideoCodec.H265 && telemetry?.supportsHevcEncoder == false) " (fallback)" else ""
                        SelectableChip(
                            label = codec.label + note,
                            selected = settings.codec == codec,
                            accent = CryoCyan,
                            onClick = { onSetCodec(codec) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Bitrate", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Text(
                        text = "${settings.bitrateMbps} Mbps",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TurboOrangeBright,
                    )
                }
                Slider(
                    value = settings.bitrateMbps.toFloat(),
                    onValueChange = { onSetBitrate(it.roundToInt()) },
                    valueRange = 4f..40f,
                    steps = 17,
                    colors = SliderDefaults.colors(
                        thumbColor = TurboOrange,
                        activeTrackColor = TurboOrange,
                        inactiveTrackColor = CarbonOutline,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(6, 10, 16, 24, 32).forEach { mbps ->
                        SelectableChip(
                            label = "${mbps}M",
                            selected = settings.bitrateMbps == mbps,
                            accent = TurboOrange,
                            onClick = { onSetBitrate(mbps) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 2. Dual Audio Mixer Gains
        item {
            TacticalCard {
                TurboSectionHeader(
                    title = "Audio Mixer Gain",
                    subtitle = "Stereo internal footsteps + centered voice comms",
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Internal Game Audio", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Text("${(settings.internalGain * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = CryoCyan)
                }
                Slider(
                    value = settings.internalGain,
                    onValueChange = onSetInternalGain,
                    valueRange = 0f..1.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = CryoCyan,
                        activeTrackColor = CryoCyan,
                        inactiveTrackColor = CarbonOutline,
                    ),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Microphone Boost", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Text("${(settings.micGain * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = TurboOrangeBright)
                }
                Slider(
                    value = settings.micGain,
                    onValueChange = onSetMicGain,
                    valueRange = 0f..2.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = TurboOrange,
                        activeTrackColor = TurboOrange,
                        inactiveTrackColor = CarbonOutline,
                    ),
                )
            }
        }

        // 3. 6GB RAM Safe Mode & Performance
        item {
            TacticalCard(highlighted = settings.lowRamMode, accentColor = VoltLime) {
                ToggleRow(
                    icon = Icons.Default.Memory,
                    iconTint = VoltLime,
                    title = "6GB RAM Safe Mode",
                    subtitle = "Zero-copy surface pipeline, smaller audio buffers, pauses UI pulse animations while capturing",
                    checked = settings.lowRamMode,
                    onCheckedChange = onSetLowRamMode,
                    testTag = "switch_low_ram",
                )
                Spacer(modifier = Modifier.height(10.dp))
                ToggleRow(
                    icon = Icons.Default.Security,
                    iconTint = CryoCyan,
                    title = "Full-Screen Capture Default",
                    subtitle = "Skip single-app picker on Android 14+ so BGMI captures immediately",
                    checked = settings.optOutSingleAppShare,
                    onCheckedChange = onSetOptOutSingleApp,
                    testTag = "switch_full_screen",
                )
            }
        }

        // 4. Floating Pill & Stealth Customization
        item {
            TacticalCard {
                TurboSectionHeader(
                    title = "Floating Pill & Stealth",
                    subtitle = "Feels like you're not even recording during claw gameplay",
                )
                Spacer(modifier = Modifier.height(12.dp))
                FloatingPillPreview(
                    stealthAlpha = if (settings.stealthOnRecord) settings.stealthAlpha else 0.9f,
                    pillSizeDp = settings.floatingPillSizeDp,
                    hiddenOnRecord = settings.hidePillDuringRecord,
                )
                Spacer(modifier = Modifier.height(12.dp))
                ToggleRow(
                    icon = Icons.Default.SwipeUp,
                    iconTint = CryoCyan,
                    title = "Auto-Fade While Recording",
                    subtitle = "Lowers pill opacity automatically after 2 seconds",
                    checked = settings.stealthOnRecord,
                    onCheckedChange = onSetStealthOnRecord,
                    testTag = "switch_stealth_fade",
                )
                if (settings.stealthOnRecord && !settings.hidePillDuringRecord) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Stealth Opacity", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Text("${(settings.stealthAlpha * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = CryoCyan)
                    }
                    Slider(
                        value = settings.stealthAlpha,
                        onValueChange = onSetStealthAlpha,
                        valueRange = 0.15f..0.9f,
                        colors = SliderDefaults.colors(
                            thumbColor = CryoCyan,
                            activeTrackColor = CryoCyan,
                            inactiveTrackColor = CarbonOutline,
                        ),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    icon = Icons.Default.Security,
                    iconTint = TurboOrange,
                    title = "Hide Pill During Match",
                    subtitle = "Completely invisible once recording starts — stop via shade or shake",
                    checked = settings.hidePillDuringRecord,
                    onCheckedChange = onSetHidePillDuringRecord,
                    testTag = "switch_hide_pill",
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Pill Size", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Text("${settings.floatingPillSizeDp} dp", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }
                Slider(
                    value = settings.floatingPillSizeDp.toFloat(),
                    onValueChange = { onSetPillSizeDp(it.roundToInt()) },
                    valueRange = 38f..60f,
                    colors = SliderDefaults.colors(
                        thumbColor = TurboOrange,
                        activeTrackColor = TurboOrange,
                        inactiveTrackColor = CarbonOutline,
                    ),
                )
            }
        }

        // 5. Gesture Shortcuts
        item {
            TacticalCard {
                TurboSectionHeader(
                    title = "Gesture Shortcuts",
                    subtitle = "Hardware-backed quick controls & Quick Settings Tile",
                )
                Spacer(modifier = Modifier.height(12.dp))
                ToggleRow(
                    icon = Icons.Default.Vibration,
                    iconTint = TurboOrange,
                    title = "Double-Shake to Start / Stop",
                    subtitle = "Uses real accelerometer while pill is active",
                    checked = settings.shakeToRecord,
                    onCheckedChange = onSetShakeToRecord,
                    testTag = "switch_shake_gesture",
                )
                if (settings.shakeToRecord) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Shake Sensitivity", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Text(
                            text = when {
                                settings.shakeSensitivity < 0.85f -> "Firm"
                                settings.shakeSensitivity > 1.25f -> "Light"
                                else -> "Balanced"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TurboOrangeBright,
                        )
                    }
                    Slider(
                        value = settings.shakeSensitivity,
                        onValueChange = onSetShakeSensitivity,
                        valueRange = 0.6f..1.6f,
                        colors = SliderDefaults.colors(
                            thumbColor = TurboOrange,
                            activeTrackColor = TurboOrange,
                            inactiveTrackColor = CarbonOutline,
                        ),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                ToggleRow(
                    icon = Icons.Default.SwipeUp,
                    iconTint = VoltLime,
                    title = "Swipe Up on REC Button",
                    subtitle = "Spawns floating pill and jumps straight back to BGMI",
                    checked = settings.swipeUpRecordLaunchesPill,
                    onCheckedChange = onSetSwipeUpLaunchesPill,
                    testTag = "switch_swipe_up",
                )
                Spacer(modifier = Modifier.height(10.dp))
                ToggleRow(
                    icon = Icons.Default.Vibration,
                    iconTint = CryoCyan,
                    title = "Subtle Haptic Confirmations",
                    subtitle = "Short tick on start, stop, pause, and highlight bookmark",
                    checked = settings.vibrateFeedback,
                    onCheckedChange = onSetVibrateFeedback,
                    testTag = "switch_haptics",
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text("Floating Pill Double-Tap Action", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillDoubleTapAction.entries.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { action ->
                                SelectableChip(
                                    label = action.label,
                                    selected = settings.pillDoubleTapAction == action,
                                    accent = CryoCyan,
                                    onClick = { onSetPillDoubleTapAction(action) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Permissions & Realme UI Quick Tile Guide
        item {
            TacticalCard {
                TurboSectionHeader(
                    title = "System Permissions",
                    subtitle = "Zero storage permission required (MediaStore)",
                )
                Spacer(modifier = Modifier.height(10.dp))
                PermissionRow(
                    label = "Display Over Other Apps",
                    detail = "Needed for Realme-style floating control pill",
                    granted = hasOverlayPermission,
                    onGrant = onRequestOverlayPermission,
                )
                Spacer(modifier = Modifier.height(8.dp))
                PermissionRow(
                    label = "Audio / Microphone",
                    detail = "Needed for Internal Game Audio + Mic comms",
                    granted = hasMicPermission,
                    onGrant = onRequestMicPermission,
                )
                Spacer(modifier = Modifier.height(8.dp))
                PermissionRow(
                    label = "Notifications",
                    detail = "Shows live Pause, Mark & Stop shade controls",
                    granted = hasNotificationPermission,
                    onGrant = onRequestNotificationPermission,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Tip: Pull down your Realme UI Control Center → Edit tiles → drag 'TurboRec' into your quick panel to start recording from inside BGMI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                )
            }
        }
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else CarbonElevated,
        border = BorderStroke(
            1.dp,
            if (selected) accent else CarbonOutline.copy(alpha = 0.65f),
        ),
        modifier = modifier.height(48.dp),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = iconTint,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = CarbonElevated,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun PermissionRow(
    label: String,
    detail: String,
    granted: Boolean,
    onGrant: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CarbonElevated)
            .clickable(enabled = !granted) { onGrant() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (granted) VoltLime else TurboOrange,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(text = label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(text = detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (granted) "Ready" else "Grant",
            style = MaterialTheme.typography.labelLarge,
            color = if (granted) VoltLime else TurboOrange,
        )
    }
}
