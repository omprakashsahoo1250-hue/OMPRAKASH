package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.RecordedClip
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
import com.example.util.Formatters
import com.example.viewmodel.ClipFilter

@Composable
fun ClipsScreen(
    clips: List<RecordedClip>,
    totalClipsCount: Int,
    totalBytes: Long,
    activeFilter: ClipFilter,
    isLoading: Boolean,
    loadThumbnail: (Uri, (Bitmap?) -> Unit) -> Unit,
    onSelectFilter: (ClipFilter) -> Unit,
    onRefresh: () -> Unit,
    onImportVideo: () -> Unit,
    onEditClip: (RecordedClip) -> Unit,
    onShareClip: (RecordedClip) -> Unit,
    onRenameClip: (RecordedClip, String) -> Unit,
    onDeleteClip: (RecordedClip) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<RecordedClip?>(null) }
    var pendingRename by remember { mutableStateOf<RecordedClip?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Clips Vault",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
                Text(
                    text = "$totalClipsCount videos • ${Formatters.fileSize(totalBytes)} in Movies/TurboRec",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_clips_button"),
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Refresh clips",
                        tint = TextSecondary,
                    )
                }
                Button(
                    onClick = onImportVideo,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TurboOrange,
                        contentColor = VoidBlack,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("import_video_button"),
                ) {
                    Icon(
                        Icons.Default.VideoFile,
                        contentDescription = stringResource(R.string.cd_import_video),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ClipFilter.entries.forEach { filter ->
                val selected = activeFilter == filter
                Surface(
                    onClick = { onSelectFilter(filter) },
                    shape = RoundedCornerShape(99.dp),
                    color = if (selected) TurboOrange.copy(alpha = 0.2f) else CarbonCard,
                    border = BorderStroke(
                        1.dp,
                        if (selected) TurboOrange else CarbonOutline.copy(alpha = 0.7f),
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("filter_${filter.name.lowercase()}"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) TurboOrange else TextSecondary,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            isLoading && clips.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = TurboOrange)
                }
            }

            clips.isEmpty() -> {
                EmptyClipsView(
                    isFiltered = activeFilter != ClipFilter.ALL,
                    onImportVideo = onImportVideo,
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(clips, key = { it.uri.toString() }) { clip ->
                        ClipCard(
                            clip = clip,
                            loadThumbnail = loadThumbnail,
                            onEdit = { onEditClip(clip) },
                            onShare = { onShareClip(clip) },
                            onRename = { pendingRename = clip },
                            onDelete = { pendingDelete = clip },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { clip ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = CarbonElevated,
            title = { Text("Delete Recording?", color = TextPrimary) },
            text = {
                Text(
                    text = "Remove ${clip.displayName} (${Formatters.fileSize(clip.sizeBytes)}) permanently from your device?",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteClip(clip)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RecCrimson, contentColor = Color.White),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

    pendingRename?.let { clip ->
        var text by remember(clip.id) {
            mutableStateOf(clip.displayName.removeSuffix(".mp4"))
        }
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            containerColor = CarbonElevated,
            title = { Text("Rename Clip", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("File name") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameClip(clip, text)
                        pendingRename = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TurboOrange, contentColor = VoidBlack),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRename = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun ClipCard(
    clip: RecordedClip,
    loadThumbnail: (Uri, (Bitmap?) -> Unit) -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var thumb by remember(clip.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(clip.uri) {
        loadThumbnail(clip.uri) { bmp -> thumb = bmp }
    }

    TacticalCard(modifier = Modifier.clickable { onEdit() }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Thumbnail preview
            Box(
                modifier = Modifier
                    .width(106.dp)
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CarbonElevated)
                    .border(1.dp, CarbonOutline, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumb
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = clip.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Default.VideoLibrary,
                        contentDescription = null,
                        tint = TextTertiary,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(VoidBlack.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Play and edit",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(VoidBlack.copy(alpha = 0.85f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = Formatters.duration(clip.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }

            // Metadata
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = clip.displayName.removeSuffix(".mp4"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EsportsBadge(text = clip.resolutionLabel, color = CryoCyan)
                    if (clip.isTrimmed) {
                        EsportsBadge(text = "TRIM", color = TurboOrange)
                    }
                    if (clip.bookmarksMs.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                Icons.Default.Bookmark,
                                contentDescription = "Bookmarks",
                                tint = GoldBookmark,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "${clip.bookmarksMs.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBookmark,
                            )
                        }
                    }
                }
                Text(
                    text = Formatters.fileSize(clip.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onEdit,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TurboOrange.copy(alpha = 0.16f),
                    contentColor = TurboOrange,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("trim_clip_${clip.id}"),
            ) {
                Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Trim & Edit", style = MaterialTheme.typography.labelLarge)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRename) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Rename clip",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = stringResource(R.string.cd_share_clip),
                        tint = CryoCyan,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.cd_delete_clip),
                        tint = TextTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyClipsView(
    isFiltered: Boolean,
    onImportVideo: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_clips_1798719377942)
    } else {
        null
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AsyncImage(
            model = R.drawable.img_empty_clips_1798719377942,
            contentDescription = stringResource(R.string.cd_empty_clips),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, CarbonOutline.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = if (isFiltered) "No matching clips" else "Ready for your first clutch",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isFiltered) {
                "Tap the star button on the floating pill during BGMI to mark highlights."
            } else {
                "Record a match with the floating pill or import any video from your gallery to trim losslessly."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(
            onClick = onImportVideo,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CarbonElevated,
                contentColor = TurboOrange,
            ),
            modifier = Modifier.height(48.dp),
        ) {
            Icon(Icons.Default.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Pick Video to Trim")
        }
    }
}
