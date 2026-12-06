package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.LoadedClipPlayback
import com.example.data.RecordedClipEntity
import com.example.ui.components.ArenaCanvas
import com.example.ui.theme.ArenaCardBorder
import com.example.ui.theme.ArenaMidnight
import com.example.ui.theme.ArenaSurface
import com.example.ui.theme.ArenaSurfaceVariant
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.HyperMagenta
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.ResetEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.ExportState
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun GalleryScreen(
    clips: List<RecordedClipEntity>,
    activePlayback: LoadedClipPlayback?,
    exportState: ExportState,
    onOpenClip: (RecordedClipEntity) -> Unit,
    onClosePlayback: () -> Unit,
    onExportMp4: () -> Unit,
    onDeleteClip: (RecordedClipEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    if (activePlayback != null) {
        BackHandler { onClosePlayback() }
        ReplayShowcasePlayer(
            playback = activePlayback,
            exportState = exportState,
            onBack = onClosePlayback,
            onExportMp4 = onExportMp4,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ArenaMidnight),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(165.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, ArenaCardBorder, RoundedCornerShape(20.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_arena_banner_1796564574506),
                    contentDescription = stringResource(R.string.gallery_title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    ArenaMidnight.copy(alpha = 0.92f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.gallery_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${clips.size} لقطات استعراضية جاهزة للمشاهدة والتصدير",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeonCyan
                    )
                }
            }
        }

        if (clips.isEmpty()) {
            item {
                Surface(
                    color = ArenaSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ArenaCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = stringResource(R.string.gallery_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.gallery_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(clips, key = { it.id }) { clip ->
                ClipCard(
                    clip = clip,
                    onOpen = { onOpenClip(clip) },
                    onDelete = { onDeleteClip(clip) }
                )
            }
        }
    }
}

@Composable
private fun ClipCard(
    clip: RecordedClipEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = ArenaSurface,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ArenaCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("clip_card_${clip.id}")
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(NeonCyan.copy(alpha = 0.25f), HyperMagenta.copy(alpha = 0.25f))
                            )
                        )
                        .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "تشغيل اللقطة",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = clip.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = clip.tricksSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ResetEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "SCORE ${clip.score}",
                            fontFamily = OrbitronFontFamily,
                            fontSize = 11.sp,
                            color = GoldAmber
                        )
                        Text(
                            text = String.format("%.1fs", clip.durationSec),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_clip_${clip.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "حذف اللقطة",
                    tint = ErrorCoral
                )
            }
        }
    }
}

@Composable
private fun ReplayShowcasePlayer(
    playback: LoadedClipPlayback,
    exportState: ExportState,
    onBack: () -> Unit,
    onExportMp4: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    if (playback.clip.framesFilePath == "SCREEN_MP4" && playback.clip.mp4FilePath != null) {
        val mp4File = File(playback.clip.mp4FilePath)
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(ArenaMidnight)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("replay_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "رجوع",
                            tint = TextPrimary
                        )
                    }
                    Text(
                        text = playback.clip.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.5.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        android.widget.VideoView(ctx).apply {
                            val controller = android.widget.MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoPath(mp4File.absolutePath)
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                start()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Button(
                onClick = { shareMp4File(context, mp4File) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("share_screen_mp4_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ResetEmerald,
                    contentColor = ArenaMidnight
                )
            ) {
                Icon(imageVector = Icons.Rounded.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.share_clip),
                    fontWeight = FontWeight.Bold
                )
            }
        }
        return
    }

    val frames = playback.frames
    var frameIndex by remember(playback.clip.id) { mutableIntStateOf(0) }
    var isPlaying by remember(playback.clip.id) { mutableStateOf(true) }
    var speedMultiplier by remember(playback.clip.id) { mutableFloatStateOf(1.0f) }

    LaunchedEffect(playback.clip.id, isPlaying, speedMultiplier, frames.size) {
        if (frames.isEmpty()) return@LaunchedEffect
        while (isPlaying) {
            val stepDelay = (16f / speedMultiplier).toLong().coerceIn(8L, 80L)
            delay(stepDelay)
            frameIndex = if (frameIndex + 1 >= frames.size) 0 else frameIndex + 1
        }
    }

    val currentFrame = frames.getOrNull(frameIndex) ?: return

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ArenaMidnight)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("replay_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "رجوع",
                        tint = TextPrimary
                    )
                }
                Text(
                    text = playback.clip.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${playback.clip.resetsCount}x RESET",
                fontFamily = OrbitronFontFamily,
                fontSize = 12.sp,
                color = HyperMagenta
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .aspectRatio(16f / 9f)
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(18.dp))
                .border(1.5.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
        ) {
            ArenaCanvas(frame = currentFrame)
        }

        // Scrubber + Play/Pause + Speed Controls (0.25x, 0.5x, 1.0x)
        Surface(
            color = ArenaSurface,
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ArenaCardBorder)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Slider(
                    value = frameIndex.toFloat(),
                    onValueChange = {
                        isPlaying = false
                        frameIndex = it.toInt().coerceIn(0, (frames.size - 1).coerceAtLeast(0))
                    },
                    valueRange = 0f..(frames.size - 1).coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = ArenaSurfaceVariant
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { isPlaying = !isPlaying },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("replay_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "إيقاف مؤقت" else "تشغيل",
                            tint = NeonCyan,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.25f to "0.25x", 0.5f to "0.5x", 1.0f to "1x").forEach { (spd, label) ->
                            val selected = speedMultiplier == spd
                            FilterChip(
                                selected = selected,
                                onClick = { speedMultiplier = spd },
                                label = {
                                    Text(
                                        text = label,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = HyperMagenta.copy(alpha = 0.25f),
                                    selectedLabelColor = HyperMagenta
                                )
                            )
                        }
                    }
                }
            }
        }

        // Export & Share MP4
        when (exportState) {
            is ExportState.Idle, is ExportState.Error -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onExportMp4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("export_mp4_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = ArenaMidnight
                        )
                    ) {
                        Icon(imageVector = Icons.Rounded.Movie, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.export_mp4),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (exportState is ExportState.Error) {
                        Text(
                            text = exportState.message,
                            color = ErrorCoral,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            is ExportState.Exporting -> {
                Surface(
                    color = ArenaSurface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "جاري تصدير الفيديو بدقة HD (${(exportState.progress * 100).toInt()}%)...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeonCyan
                        )
                        LinearProgressIndicator(
                            progress = { exportState.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = HyperMagenta,
                            trackColor = ArenaSurfaceVariant
                        )
                    }
                }
            }

            is ExportState.Ready -> {
                Button(
                    onClick = { shareMp4File(context, exportState.mp4File) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("share_mp4_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ResetEmerald,
                        contentColor = ArenaMidnight
                    )
                ) {
                    Icon(imageVector = Icons.Rounded.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.share_clip),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun shareMp4File(context: android.content.Context, file: File) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "مشاركة لقطة SideStyle AI"))
}
