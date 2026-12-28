package com.ah.vcam

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

@Composable
fun VideoScreen() {
    var uri by rememberSaveable { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { r: Uri? -> if (r != null) uri = r.toString() }
    Column(Modifier.padding(16.dp)) {
        Button({ pick.launch(PickVisualMediaRequest(PickVisualMedia.VideoOnly)) }) { Text("Import video") }
        uri?.let { MediaPlayer(it) } ?: Text("No video selected")
    }
}

@Composable
fun StreamScreen() {
    var input by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.padding(16.dp)) {
        OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), label = { Text("HTTPS stream URL") }, singleLine = true)
        Button({ url = input.trim() }, enabled = isValidStreamUrl(input)) { Text("Load") }
        url?.let { MediaPlayer(it) }
    }
}

@Composable
private fun MediaPlayer(source: String) {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context.applicationContext).build() }
    var error by remember { mutableStateOf<String?>(null) }
    var buffering by remember { mutableStateOf(false) }
    var loop by rememberSaveable { mutableStateOf(false) }
    var muted by rememberSaveable { mutableStateOf(false) }
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var volume by rememberSaveable { mutableFloatStateOf(1f) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) { error = "Cannot play this media: ${e.errorCodeName}" }
            override fun onPlaybackStateChanged(state: Int) { buffering = state == Player.STATE_BUFFERING }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    LaunchedEffect(source) {
        error = null
        player.setMediaItem(MediaItem.fromUri(source))
        player.prepare()
    }
    SideEffect {
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.setPlaybackSpeed(speed)
        player.volume = if (muted) 0f else volume
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }

    AndroidView({ PlayerView(it).apply { this.player = player } }, Modifier.fillMaxWidth().height(240.dp))
    if (buffering) LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let {
        Text(it, color = MaterialTheme.colorScheme.error)
        Button({ error = null; player.prepare() }) { Text("Retry") }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach {
            FilterChip(speed == it, { speed = it }, { Text("${it}x") })
        }
    }
    Row {
        FilterChip(loop, { loop = !loop }, { Text("Loop") })
        FilterChip(muted, { muted = !muted }, { Text("Mute") })
    }
    Slider(volume, { volume = it })
}
