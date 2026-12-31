package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonOutline
import com.example.ui.theme.CryoCyan
import com.example.ui.theme.GoldBookmark
import com.example.ui.theme.RecCrimson
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.TurboOrange
import com.example.ui.theme.VoltLime

@Composable
fun TacticalCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentColor: Color = TurboOrange,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CarbonCard,
        border = BorderStroke(
            width = if (highlighted) 1.25.dp else 1.dp,
            color = if (highlighted) accentColor.copy(alpha = 0.65f) else CarbonOutline.copy(alpha = 0.7f),
        ),
        tonalElevation = if (highlighted) 4.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier
                .background(
                    if (highlighted) {
                        Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.11f), Color.Transparent),
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.025f), Color.Transparent),
                        )
                    }
                )
                .padding(16.dp),
            content = content,
        )
    }
}

@Composable
fun EsportsBadge(
    text: String,
    color: Color = TurboOrange,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .border(0.75.dp, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
            ),
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
fun TurboSectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(TurboOrange),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(start = 11.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun RamTelemetryBar(
    usedFraction: Float,
    modifier: Modifier = Modifier,
) {
    val barColor = when {
        usedFraction >= 0.85f -> RecCrimson
        usedFraction >= 0.68f -> TurboOrange
        else -> VoltLime
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp)),
    ) {
        drawRoundRect(
            color = CarbonOutline,
            size = size,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
        )
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(barColor.copy(alpha = 0.75f), barColor)),
            size = Size(size.width * usedFraction.coerceIn(0.04f, 1f), size.height),
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
        )
    }
}

@Composable
fun AudioPulseMeter(
    level: Float,
    isMuted: Boolean,
    modifier: Modifier = Modifier,
) {
    val bars = 14
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp),
    ) {
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(2f)
        for (i in 0 until bars) {
            val threshold = (i + 1).toFloat() / bars.toFloat()
            val active = !isMuted && level >= threshold * 0.75f
            val color = when {
                !active -> CarbonOutline
                i > 10 -> RecCrimson
                i > 7 -> TurboOrange
                else -> CryoCyan
            }
            val barH = if (active) size.height * (0.45f + (i % 3) * 0.18f).coerceAtMost(1f) else size.height * 0.28f
            val top = (size.height - barH) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barWidth + gap), top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
fun FloatingPillPreview(
    stealthAlpha: Float,
    pillSizeDp: Int,
    hiddenOnRecord: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF0A101A), Color(0xFF121A28), Color(0xFF0A101A)),
                )
            )
            .border(1.dp, CarbonOutline, RoundedCornerShape(16.dp)),
    ) {
        // Subtle simulated gameplay horizon lines
        Canvas(modifier = Modifier.matchParentSize()) {
            val step = 24.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(
                    color = Color.White.copy(alpha = 0.03f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f,
                )
                x += step
            }
        }

        Text(
            text = if (hiddenOnRecord) "Hidden during match • Shake or shade to stop" else "In-game stealth preview",
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        )

        // Expanded Idle preview on left
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(Color(0xE6101520))
                .border(1.dp, TurboOrange.copy(alpha = 0.55f), RoundedCornerShape(99.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(RecCrimson),
            )
            Text(
                text = "02:14",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
            Icon(Icons.Default.Pause, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = CryoCyan, modifier = Modifier.size(14.dp))
            Icon(Icons.Default.Bookmark, contentDescription = null, tint = GoldBookmark, modifier = Modifier.size(14.dp))
        }

        // Docked stealth pill preview on right edge
        if (!hiddenOnRecord) {
            val previewHeight = (pillSizeDp - 12).coerceIn(24, 42).dp
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .alpha(stealthAlpha.coerceIn(0.15f, 1f))
                    .height(previewHeight)
                    .clip(RoundedCornerShape(99.dp))
                    .background(CarbonElevated)
                    .border(1.dp, RecCrimson.copy(alpha = 0.7f), RoundedCornerShape(99.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(RecCrimson),
                )
                Text(
                    text = "02:14",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
        }
    }
}
