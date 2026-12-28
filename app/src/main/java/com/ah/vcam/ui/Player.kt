package com.ah.vcam.ui

import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.ah.vcam.R
import com.ah.vcam.core.AppLog
import com.ah.vcam.core.PLAYBACK_SPEEDS
import com.ah.vcam.core.formatDuration
import kotlinx.coroutines.delay

data class PlayerDefaults(
    val speed: Float = 1f,
    val volume: Float = 1f,
    val loop: Boolean = false,
    val aspect: String = "FIT",
    val rotation: Int = 0,
)

private const val MAX_RECONNECTS = 3

/**
 * Plays a queue of URIs. The video surface stays the first child in every
 * layout state so toggling fullscreen never recreates the player.
 */
@OptIn(UnstableApi::class)
@Composable
fun MediaPlayer(
    queue: List<String>,
    startIndex: Int,
    defaults: PlayerDefaults,
    live: Boolean,
    fullscreen: Boolean,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    resumePosition: (String) -> Long = { 0L },
    onPosition: (String, Long) -> Unit = { _, _ -> },
    onItem: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context.applicationContext).build().apply { setSeekParameters(SeekParameters.EXACT) }
    }
    var error by remember { mutableStateOf<String?>(null) }
    var state by remember { mutableIntStateOf(Player.STATE_IDLE) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var info by remember { mutableStateOf("") }
    var reconnects by remember { mutableIntStateOf(0) }
    var reconnecting by remember { mutableStateOf(false) }
    var repeat by rememberSaveable(defaults) { mutableIntStateOf(if (defaults.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF) }
    var speed by rememberSaveable(defaults) { mutableFloatStateOf(defaults.speed) }
    var volume by rememberSaveable(defaults) { mutableFloatStateOf(defaults.volume) }
    var muted by rememberSaveable { mutableStateOf(false) }
    var aspect by rememberSaveable(defaults) { mutableStateOf(defaults.aspect) }
    var rotation by rememberSaveable(defaults) { mutableIntStateOf(defaults.rotation) }

    fun savePosition() {
        val uri = player.currentMediaItem?.mediaId ?: return
        if (live) return
        val ended = player.playbackState == Player.STATE_ENDED
        onPosition(uri, if (ended) 0L else player.currentPosition)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                AppLog.add("Playback error ${e.errorCodeName}")
                val network = e.errorCode in 2000..2999
                if (live && network && reconnects < MAX_RECONNECTS) reconnecting = true
                error = "Cannot play this media: ${e.errorCodeName}"
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                state = playbackState
                if (playbackState == Player.STATE_READY) { error = null; reconnects = 0 }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { onItem(player.currentMediaItemIndex) }
        }
        player.addListener(listener)
        onDispose { savePosition(); player.removeListener(listener); player.release() }
    }
    LaunchedEffect(queue) {
        if (queue.isEmpty()) return@LaunchedEffect
        error = null
        reconnects = 0
        val index = startIndex.coerceIn(queue.indices)
        player.setMediaItems(
            queue.map { MediaItem.Builder().setUri(it).setMediaId(it).build() },
            index,
            if (live) C.TIME_UNSET else resumePosition(queue[index]),
        )
        player.prepare()
    }
    LaunchedEffect(reconnecting) {
        if (reconnecting) {
            reconnects++
            delay(2000L * reconnects)
            player.prepare()
            reconnecting = false
        }
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
            info = player.videoFormat?.let { f ->
                listOfNotNull(
                    "${f.width}×${f.height}".takeIf { f.width > 0 },
                    f.sampleMimeType?.substringAfter('/'),
                    f.codecs,
                    "%.0f fps".format(f.frameRate).takeIf { f.frameRate > 0 },
                ).joinToString(" · ")
            }.orEmpty()
            delay(300)
        }
    }
    SideEffect {
        player.repeatMode = repeat
        player.setPlaybackSpeed(speed)
        player.volume = if (muted) 0f else volume
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { savePosition(); player.pause() }

    fun step(direction: Int) {
        val fps = player.videoFormat?.frameRate?.takeIf { it > 0 } ?: 30f
        player.pause()
        player.seekTo((player.currentPosition + direction * (1000f / fps).toLong().coerceAtLeast(1)).coerceAtLeast(0))
    }

    Column(modifier) {
        BoxWithConstraints(
            (if (fullscreen) Modifier.weight(1f) else Modifier.height(240.dp))
                .fillMaxWidth().clipToBounds().background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            val turned = rotation % 180 != 0
            val fit = if (turned && maxWidth > 0.dp) minOf(maxHeight / maxWidth, maxWidth / maxHeight) else 1f
            AndroidView(
                factory = {
                    (LayoutInflater.from(it).inflate(R.layout.player, null) as PlayerView).apply { this.player = player }
                },
                update = {
                    it.resizeMode = when (aspect) {
                        "STRETCH" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        "ZOOM" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    it.keepScreenOn = playing
                },
                modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation.toFloat(); scaleX = fit; scaleY = fit },
            )
            if (state == Player.STATE_BUFFERING) CircularProgressIndicator()
        }
        Column(Modifier.padding(horizontal = Spacing.s)) {
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                Text(
                    if (reconnecting) "Reconnecting, attempt $reconnects of $MAX_RECONNECTS…"
                    else if (live) "Check the address and your connection." else "The file may be moved, deleted or unsupported.",
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton({ error = null; reconnects = 0; player.prepare() }) { Text("Retry") }
            }
            if (duration > 0) {
                Slider(
                    value = dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = { dragging?.let { player.seekTo((it * duration).toLong()) }; dragging = null },
                )
                Text("${formatDuration(position)} / ${formatDuration(duration)}", style = MaterialTheme.typography.labelMedium)
            } else if (live) StatusBadge(if (playing) "Live" else if (error != null) "Offline" else "Connecting", playing)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                IconButton({ player.seekToPreviousMediaItem() }, enabled = queue.size > 1) { Icon(Icons.Outlined.SkipPrevious, "Previous") }
                IconButton({ step(-1) }, enabled = !live) { Icon(Icons.Outlined.ChevronLeft, "Step back one frame") }
                FilledIconButton({
                    if (player.isPlaying) player.pause() else {
                        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        player.play()
                    }
                }) { Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (playing) "Pause" else "Play") }
                IconButton({ step(1) }, enabled = !live) { Icon(Icons.Outlined.ChevronRight, "Step forward one frame") }
                IconButton({ player.seekToNextMediaItem() }, enabled = queue.size > 1) { Icon(Icons.Outlined.SkipNext, "Next") }
                IconButton(onFullscreen) {
                    Icon(if (fullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, "Fullscreen")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ muted = !muted }) {
                    Icon(if (muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp, "Mute")
                }
                Slider(volume, { volume = it; muted = false }, Modifier.weight(1f))
            }
            if (!fullscreen) {
                if (!live) ChipRow {
                    PLAYBACK_SPEEDS.forEach { FilterChip(speed == it, { speed = it }, { Text("${it}x") }) }
                }
                ChipRow {
                    if (!live) {
                        FilterChip(repeat == Player.REPEAT_MODE_ONE, {
                            repeat = if (repeat == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
                        }, { Text("Repeat one") })
                        FilterChip(repeat == Player.REPEAT_MODE_ALL, {
                            repeat = if (repeat == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ALL
                        }, { Text("Repeat all") })
                    }
                    listOf("FIT" to "Fit", "ZOOM" to "Zoom", "STRETCH" to "Stretch").forEach { (key, label) ->
                        FilterChip(aspect == key, { aspect = key }, { Text(label) })
                    }
                    AssistChip({ rotation = (rotation + 90) % 360 }, { Text("Rotate") })
                }
                if (info.isNotEmpty()) Text(info, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
