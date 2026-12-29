package com.raju.filemanager.service.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.raju.filemanager.FileManagerApp
import com.raju.filemanager.data.fs.FileItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class AudioPlayerState(
    val queue: List<FileItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1.0f,
    val isVaultSession: Boolean = false
) {
    val currentItem: FileItem? get() = queue.getOrNull(currentIndex)
    val isActive: Boolean get() = currentItem != null
}

object AudioPlayerController {
    val state = MutableStateFlow(AudioPlayerState())
    internal var playerRef: ExoPlayer? = null

    fun playQueue(context: Context, items: List<FileItem>, startIndex: Int) {
        if (items.isEmpty()) return
        val idx = startIndex.coerceIn(0, items.lastIndex)
        val isVault = items.any { it.vaultId != null }
        state.update {
            it.copy(queue = items, currentIndex = idx, isVaultSession = isVault)
        }
        val intent = Intent(context, AudioPlaybackService::class.java).apply {
            action = AudioPlaybackService.ACTION_LOAD_QUEUE
        }
        context.startForegroundService(intent)
    }

    fun togglePlayPause() {
        val p = playerRef ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun next() { playerRef?.seekToNextMediaItem() }
    fun previous() { playerRef?.seekToPreviousMediaItem() }
    fun seekTo(ms: Long) { playerRef?.seekTo(ms.coerceAtLeast(0L)) }

    fun toggleShuffle() {
        val p = playerRef ?: return
        p.shuffleModeEnabled = !p.shuffleModeEnabled
        state.update { it.copy(shuffleEnabled = p.shuffleModeEnabled) }
    }

    fun cycleRepeat() {
        val p = playerRef ?: return
        val next = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        p.repeatMode = next
        state.update { it.copy(repeatMode = next) }
    }

    fun setSpeed(speed: Float) {
        val p = playerRef ?: return
        p.playbackParameters = PlaybackParameters(speed)
        state.update { it.copy(speed = speed) }
    }

    fun stopAndClear(context: Context) {
        playerRef?.stop()
        playerRef?.clearMediaItems()
        state.value = AudioPlayerState()
        context.stopService(Intent(context, AudioPlaybackService::class.java))
    }

    fun stopIfVault(context: Context) {
        if (state.value.isVaultSession) stopAndClear(context)
    }
}

class AudioPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickerJob: Job? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val crypto = (application as FileManagerApp).vaultCrypto
        val dsFactory = VaultDataSource.HybridFactory(this, crypto)

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                AudioPlayerController.state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                AudioPlayerController.state.update {
                    it.copy(
                        currentIndex = player.currentMediaItemIndex,
                        durationMs = player.duration.coerceAtLeast(0L)
                    )
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                AudioPlayerController.state.update {
                    it.copy(durationMs = player.duration.coerceAtLeast(0L))
                }
            }
        })

        exoPlayer = player
        AudioPlayerController.playerRef = player
        mediaSession = MediaSession.Builder(this, player).build()

        tickerJob = uiScope.launch {
            while (isActive) {
                exoPlayer?.let { p ->
                    if (p.mediaItemCount > 0) {
                        AudioPlayerController.state.update {
                            it.copy(
                                positionMs = p.currentPosition.coerceAtLeast(0L),
                                durationMs = p.duration.coerceAtLeast(0L),
                                isPlaying = p.isPlaying
                            )
                        }
                    }
                }
                delay(400L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_LOAD_QUEUE) {
            loadCurrentQueueIntoPlayer()
        }
        return START_STICKY
    }

    private fun loadCurrentQueueIntoPlayer() {
        val p = exoPlayer ?: return
        val st = AudioPlayerController.state.value
        if (st.queue.isEmpty()) return

        val mediaItems = st.queue.map { item ->
            val uri = if (item.vaultBlobPath != null) {
                VaultDataSource.buildVaultUri(item.vaultBlobPath, item.isVaultEncrypted)
            } else {
                Uri.fromFile(File(item.path))
            }
            MediaItem.Builder()
                .setUri(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(item.name.substringBeforeLast('.'))
                        .setArtist(if (item.vaultId != null) "Private Vault" else File(item.path).parentFile?.name ?: "Audio")
                        .build()
                )
                .build()
        }
        p.setMediaItems(mediaItems, st.currentIndex.coerceIn(0, mediaItems.lastIndex), 0L)
        p.prepare()
        p.play()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        tickerJob?.cancel()
        AudioPlayerController.playerRef = null
        mediaSession?.release()
        mediaSession = null
        exoPlayer?.release()
        exoPlayer = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_LOAD_QUEUE = "com.raju.filemanager.audio.LOAD_QUEUE"
    }
}
