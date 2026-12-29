package com.raju.filemanager.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.raju.filemanager.FileManagerApp
import com.raju.filemanager.data.fs.FileItem
import com.raju.filemanager.service.media.VaultDataSource
import com.raju.filemanager.ui.vault.EnforceFlagSecureEffect
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.abs

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    playlist: List<FileItem>,
    initialIndex: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val app = context.applicationContext as FileManagerApp
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, (playlist.size - 1).coerceAtLeast(0))) }
    val currentItem = playlist.getOrNull(currentIndex) ?: return

    if (currentItem.vaultId != null) {
        EnforceFlagSecureEffect()
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var rotationLocked by remember { mutableStateOf(false) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }

    val exoPlayer = remember {
        val dsFactory = VaultDataSource.HybridFactory(context, app.vaultCrypto)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
            .build()
    }

    LaunchedEffect(currentIndex) {
        val item = playlist[currentIndex]
        val uri = if (item.vaultBlobPath != null) {
            VaultDataSource.buildVaultUri(item.vaultBlobPath, item.isVaultEncrypted)
        } else {
            Uri.fromFile(File(item.path))
        }
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.playbackParameters = PlaybackParameters(speed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            isPlaying = exoPlayer.isPlaying
            delay(300L)
        }
    }

    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(900L)
            gestureHudText = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { viewSize = it }
            .pointerInput(currentIndex) {
                detectTapGestures(
                    onTap = { controlsVisible = !controlsVisible },
                    onDoubleTap = { pos ->
                        val width = viewSize.width.coerceAtLeast(1)
                        if (pos.x < width * 0.4f) {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            gestureHudText = "-10s"
                        } else if (pos.x > width * 0.6f) {
                            exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L)))
                            gestureHudText = "+10s"
                        } else {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        }
                    }
                )
            }
            .pointerInput(currentIndex) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val w = viewSize.width.coerceAtLeast(1)
                    val h = viewSize.height.coerceAtLeast(1)
                    if (abs(dragAmount.x) > abs(dragAmount.y)) {
                        val deltaMs = (dragAmount.x / w * 60_000f).toLong()
                        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, exoPlayer.duration.coerceAtLeast(0L))
                        exoPlayer.seekTo(target)
                        gestureHudText = "Seek ${formatDuration(target)}"
                    } else if (change.position.x < w / 2f) {
                        val win = activity?.window ?: return@detectDragGestures
                        val attrs = win.attributes
                        val cur = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                        val next = (cur - dragAmount.y / h).coerceIn(0.05f, 1.0f)
                        attrs.screenBrightness = next
                        win.attributes = attrs
                        gestureHudText = "Brightness ${(next * 100).toInt()}%"
                    } else {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val step = if (dragAmount.y < -12f) 1 else if (dragAmount.y > 12f) -1 else 0
                        if (step != 0) {
                            val nextVol = (curVol + step).coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                            gestureHudText = "Volume ${(nextVol * 100 / maxVol)}%"
                        }
                    }
                }
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    this.resizeMode = resizeMode
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { pv -> pv.resizeMode = resizeMode }
        )

        gestureHudText?.let { hud ->
            Surface(
                color = Color(0xAA000000),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(hud, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
            }
        }

        if (controlsVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x99000000))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    currentItem.name,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    val speeds = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
                    speed = speeds[(speeds.indexOf(speed) + 1) % speeds.size]
                    exoPlayer.playbackParameters = PlaybackParameters(speed)
                    gestureHudText = "Speed ${speed}x"
                }) {
                    Text("${speed}x", color = Color(0xFF4FC3F7), fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { showTracksDialog = true }) {
                    Icon(Icons.Filled.Subtitles, contentDescription = "Tracks", tint = Color.White)
                }
                IconButton(onClick = {
                    rotationLocked = !rotationLocked
                    activity?.requestedOrientation = if (rotationLocked) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                    gestureHudText = if (rotationLocked) "Landscape Locked" else "Auto Rotate"
                }) {
                    Icon(
                        if (rotationLocked) Icons.Filled.ScreenLockRotation else Icons.Filled.ScreenRotation,
                        contentDescription = "Rotation",
                        tint = Color.White
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xAA000000))
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .align(Alignment.BottomCenter)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDuration(positionMs), color = Color.White, fontSize = 12.sp)
                    Slider(
                        value = if (durationMs > 0L) positionMs.toFloat() / durationMs.toFloat() else 0f,
                        onValueChange = { frac ->
                            val target = (frac * durationMs).toLong()
                            positionMs = target
                            exoPlayer.seekTo(target)
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    Text(formatDuration(durationMs), color = Color.White, fontSize = 12.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        resizeMode = when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        gestureHudText = when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Aspect: Fill"
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Aspect: Zoom"
                            else -> "Aspect: Fit"
                        }
                    }) {
                        Icon(Icons.Filled.AspectRatio, contentDescription = "Aspect Ratio", tint = Color.White)
                    }
                    IconButton(enabled = currentIndex > 0, onClick = { currentIndex-- }) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = if (currentIndex > 0) Color.White else Color.Gray)
                    }
                    IconButton(onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() }) {
                        Icon(
                            if (isPlaying) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    IconButton(enabled = currentIndex < playlist.lastIndex, onClick = { currentIndex++ }) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = if (currentIndex < playlist.lastIndex) Color.White else Color.Gray)
                    }
                    Text("${currentIndex + 1}/${playlist.size}", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                }
            }
        }
    }

    if (showTracksDialog) {
        val groups = exoPlayer.currentTracks.groups
        AlertDialog(
            onDismissRequest = { showTracksDialog = false },
            title = { Text("Audio & Subtitle Tracks", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val audioCount = groups.count { it.type == C.TRACK_TYPE_AUDIO }
                    val textCount = groups.count { it.type == C.TRACK_TYPE_TEXT }
                    Text("Audio streams: $audioCount", fontSize = 13.sp)
                    Text("Subtitle streams: $textCount", fontSize = 13.sp)
                    groups.filter { it.type == C.TRACK_TYPE_AUDIO || it.type == C.TRACK_TYPE_TEXT }.forEachIndexed { i, g ->
                        val fmt = g.getTrackFormat(0)
                        val typeLabel = if (g.type == C.TRACK_TYPE_AUDIO) "Audio" else "Subtitle"
                        Text(
                            "$typeLabel #${i + 1}: ${fmt.label ?: fmt.language ?: fmt.sampleMimeType ?: "Default"} ${if (g.isSelected) "(Active)" else ""}",
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = { Button(onClick = { showTracksDialog = false }) { Text("Close") } }
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}
