package com.raju.filemanager.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.raju.filemanager.service.media.AudioPlayerController
import com.raju.filemanager.service.media.AudioPlayerState
import com.raju.filemanager.ui.theme.LocalFmColors

@Composable
fun PersistentAudioMiniPlayer(
    state: AudioPlayerState,
    onExpandFullPlayer: () -> Unit
) {
    val item = state.currentItem ?: return
    val context = LocalContext.current
    val fm = LocalFmColors.current

    Surface(
        color = fm.topBarBg,
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            val prog = if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(
                progress = { prog },
                color = Color(0xFF4CAF50),
                trackColor = Color(0xFF333333),
                modifier = Modifier.fillMaxWidth().height(2.5.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpandFullPlayer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF2E7D32)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name.substringBeforeLast('.'), color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${formatDuration(state.positionMs)} / ${formatDuration(state.durationMs)}",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = { AudioPlayerController.togglePlayPause() }) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White
                    )
                }
                IconButton(onClick = { AudioPlayerController.next() }) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = Color.White)
                }
                IconButton(onClick = { AudioPlayerController.stopAndClear(context) }) {
                    Icon(Icons.Filled.Close, contentDescription = "Stop", tint = Color.White.copy(alpha = 0.75f))
                }
            }
        }
    }
}

@Composable
fun FullAudioPlayerSheet(
    state: AudioPlayerState,
    onDismiss: () -> Unit
) {
    val item = state.currentItem ?: return
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.MusicNote, null, tint = Color(0xFF4CAF50))
                Spacer(Modifier.width(8.dp))
                Text(item.name.substringBeforeLast('.'), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Track ${state.currentIndex + 1} of ${state.queue.size}" + if (state.isVaultSession) " • Private Vault" else "",
                    fontSize = 12.sp
                )
                Slider(
                    value = if (state.durationMs > 0L) state.positionMs.toFloat() / state.durationMs.toFloat() else 0f,
                    onValueChange = { frac -> AudioPlayerController.seekTo((frac * state.durationMs).toLong()) }
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(state.positionMs), fontSize = 12.sp)
                    Text(formatDuration(state.durationMs), fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { AudioPlayerController.toggleShuffle() }) {
                        Icon(
                            Icons.Filled.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { AudioPlayerController.previous() }) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous")
                    }
                    IconButton(onClick = { AudioPlayerController.togglePlayPause() }) {
                        Icon(
                            if (state.isPlaying) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                            contentDescription = "Play/Pause",
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { AudioPlayerController.next() }) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "Next")
                    }
                    IconButton(onClick = { AudioPlayerController.cycleRepeat() }) {
                        Icon(
                            if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            contentDescription = "Repeat",
                            tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = {
                    val next = speeds[(speeds.indexOf(state.speed) + 1) % speeds.size]
                    AudioPlayerController.setSpeed(next)
                }) {
                    Text("Playback Speed: ${state.speed}x")
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Minimize") } }
    )
}
