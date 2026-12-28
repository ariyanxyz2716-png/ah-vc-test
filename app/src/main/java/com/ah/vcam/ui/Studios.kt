package com.ah.vcam.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.ah.vcam.core.MediaType
import com.ah.vcam.core.formatDuration
import com.ah.vcam.core.formatSize
import com.ah.vcam.data.MediaFiles
import com.ah.vcam.isValidStreamUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun rememberImporter(model: AppViewModel, types: Array<String>, onDone: (List<String>) -> Unit = {}): () -> Unit {
    val launcher = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        model.import(uris) { added -> onDone(added.map { it.uri }) }
    }
    return { launcher.launch(types) }
}

@Composable
fun VideoScreen(model: AppViewModel, session: Session, fullscreen: Boolean, onFullscreen: () -> Unit) {
    val media by model.media.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val videos = media.filter { it.type == MediaType.VIDEO.name }
    val import = rememberImporter(model, arrayOf("video/*")) {
        if (it.isNotEmpty()) { session.profileId = 0; session.videoQueue = it; session.videoIndex = 0 }
    }
    // Resume positions come from the database, so wait for it before building the player.
    val ready = session.videoQueue.isNotEmpty() && videos.any { it.uri in session.videoQueue }
    val profile = profiles.firstOrNull { it.id == session.profileId }
    val defaults = if (profile != null) {
        PlayerDefaults(profile.speed, profile.volume, profile.loop, profile.aspect, profile.rotation)
    } else PlayerDefaults(settings.speed, settings.volume, settings.loop, if (settings.previewMode == "FILL") "ZOOM" else "FIT")

    Column(if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (ready) {
            MediaPlayer(
                queue = session.videoQueue,
                startIndex = session.videoIndex,
                defaults = defaults,
                live = false,
                fullscreen = fullscreen,
                onFullscreen = onFullscreen,
                modifier = if (fullscreen) Modifier.fillMaxSize() else Modifier,
                resumePosition = { uri -> videos.firstOrNull { it.uri == uri }?.positionMs ?: 0L },
                onPosition = { uri, pos -> model.savePosition(uri, pos) },
                onItem = { index ->
                    session.videoIndex = index
                    session.videoQueue.getOrNull(index)?.let { model.opened(it) }
                },
            )
        }
        if (!fullscreen) Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Button(import) { Text("Import videos") }
            val current = videos.firstOrNull { it.uri == session.videoQueue.getOrNull(session.videoIndex) }
            current?.let {
                SectionCard(it.name) {
                    InfoRow("Duration", formatDuration(it.durationMs))
                    InfoRow("Resolution", if (it.width > 0) "${it.width}×${it.height}" else "Unknown")
                    InfoRow("Size", formatSize(it.size))
                }
            }
            if (videos.isEmpty()) EmptyState(Icons.Outlined.Movie, "No videos yet", "Import videos to start a playlist.", "Import", import)
            else Text("Your videos", style = MaterialTheme.typography.titleMedium)
            videos.forEachIndexed { index, item ->
                ListItem(
                    headlineContent = { Text(item.name, maxLines = 1) },
                    supportingContent = { Text(formatDuration(item.durationMs)) },
                    leadingContent = { Thumbnail(item.uri, item.type, Modifier.size(64.dp)) },
                    trailingContent = {
                        IconButton({
                            session.profileId = 0
                            session.videoQueue = videos.map { it.uri }
                            session.videoIndex = index
                            model.opened(item.uri)
                        }) { Icon(Icons.Outlined.PlayArrow, "Play ${item.name}") }
                    },
                )
            }
        }
    }
}

@Composable
fun ImageScreen(model: AppViewModel, session: Session, fullscreen: Boolean, onFullscreen: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val media by model.media.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val library = media.filter { it.type == MediaType.IMAGE.name }.map { it.uri }
    val images = session.images.ifEmpty { library }
    val index = session.imageIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0))
    val uri = images.getOrNull(index)
    val item = media.firstOrNull { it.uri == uri }
    val profile = profiles.firstOrNull { it.id == session.profileId }

    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var pan by remember(uri) { mutableStateOf(Offset.Zero) }
    var angle by rememberSaveable(uri, profile?.rotation) { mutableFloatStateOf((profile?.rotation ?: 0).toFloat()) }
    var flipX by rememberSaveable(uri) { mutableStateOf(false) }
    var flipY by rememberSaveable(uri) { mutableStateOf(false) }
    var fill by rememberSaveable(uri, profile?.zoomMode, settings.previewMode) {
        mutableStateOf((profile?.zoomMode ?: settings.previewMode) == "FILL")
    }
    var background by rememberSaveable { mutableIntStateOf(0) }
    var slideshow by rememberSaveable { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }

    fun move(delta: Int) {
        if (images.isNotEmpty()) session.imageIndex = (index + delta + images.size) % images.size
    }
    fun reset() { zoom = 1f; pan = Offset.Zero; angle = 0f; flipX = false; flipY = false; fill = false }

    val import = rememberImporter(model, arrayOf("image/*")) {
        if (it.isNotEmpty()) { session.profileId = 0; session.images = it; session.imageIndex = 0 }
    }
    val save = rememberLauncherForActivityResult(CreateDocument("image/png")) { target: Uri? ->
        if (target != null && uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                MediaFiles.saveEditedCopy(context, Uri.parse(uri), target, angle, flipX, flipY)
            }
            model.message.value = if (ok) "Edited copy saved" else "Could not save the copy"
        }
    }
    LaunchedEffect(slideshow, index, images.size) {
        if (slideshow && images.size > 1) { delay(3000); move(1) }
    }
    LaunchedEffect(uri) { uri?.let { model.opened(it) } }

    val backgrounds = listOf(Color.Black, Color.DarkGray, Color.White)
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds().background(backgrounds[background])
                .pointerInput(uri) {
                    detectTransformGestures { _, p, z, _ ->
                        zoom = (zoom * z).coerceIn(1f, 8f)
                        pan = if (zoom == 1f) Offset.Zero else pan + p
                    }
                }
                .pointerInput(uri) {
                    detectTapGestures(onDoubleTap = { if (zoom > 1f) { zoom = 1f; pan = Offset.Zero } else zoom = 3f })
                },
            contentAlignment = Alignment.Center,
        ) {
            if (uri == null) Surface(Modifier.padding(Spacing.m)) {
                EmptyState(Icons.Outlined.Image, "No image selected", "Import one or more images.", "Import images", import)
            } else SubcomposeAsyncImage(
                model = uri,
                contentDescription = item?.name ?: "Selected image",
                contentScale = if (fill) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = if (flipX) -zoom else zoom
                    scaleY = if (flipY) -zoom else zoom
                    rotationZ = angle
                    translationX = pan.x
                    translationY = pan.y
                },
                loading = { Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() } },
                error = {
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Surface { Text("This image is no longer available.", Modifier.padding(Spacing.m)) }
                    }
                },
            )
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            IconButton({ move(-1) }, enabled = images.size > 1) { Icon(Icons.Outlined.ChevronLeft, "Previous image") }
            Text(if (images.isEmpty()) "0 / 0" else "${index + 1} / ${images.size}")
            IconButton({ move(1) }, enabled = images.size > 1) { Icon(Icons.Outlined.ChevronRight, "Next image") }
            IconButton({ slideshow = !slideshow }, enabled = images.size > 1) {
                Icon(if (slideshow) Icons.Outlined.Pause else Icons.Outlined.Slideshow, "Slideshow")
            }
            IconButton(onFullscreen) {
                Icon(if (fullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, "Fullscreen")
            }
        }
        if (!fullscreen) Column(Modifier.padding(horizontal = Spacing.m)) {
            ChipRow {
                AssistChip(import, { Text("Import") })
                AssistChip({ angle -= 90f }, { Text("Rotate left") })
                AssistChip({ angle += 90f }, { Text("Rotate right") })
                FilterChip(flipX, { flipX = !flipX }, { Text("Flip H") })
                FilterChip(flipY, { flipY = !flipY }, { Text("Flip V") })
            }
            ChipRow {
                FilterChip(fill, { fill = !fill }, { Text("Fill") })
                AssistChip({ reset() }, { Text("Reset") })
                AssistChip({ background = (background + 1) % backgrounds.size }, { Text("Background") })
                AssistChip({ details = true }, { Text("Details") }, enabled = item != null)
                AssistChip({ save.launch("edited-copy.png") }, { Text("Save copy") }, enabled = uri != null)
            }
        }
    }
    if (details && item != null) AlertDialog(
        onDismissRequest = { details = false },
        title = { Text(item.name) },
        text = {
            Column {
                InfoRow("Resolution", "${item.width}×${item.height}")
                InfoRow("Size", formatSize(item.size))
            }
        },
        confirmButton = { TextButton({ details = false }) { Text("Close") } },
    )
}

@Composable
fun StreamScreen(model: AppViewModel, session: Session, fullscreen: Boolean, onFullscreen: () -> Unit) {
    val streams by model.streams.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val profiles by model.profiles.collectAsStateWithLifecycle()
    var input by rememberSaveable(session.streamUrl) { mutableStateOf(session.streamUrl) }
    val profile = profiles.firstOrNull { it.id == session.profileId }
    val defaults = if (profile != null) {
        PlayerDefaults(1f, profile.volume, false, profile.aspect, profile.rotation)
    } else PlayerDefaults(volume = settings.volume)

    Column(if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (session.streamUrl.isNotEmpty()) MediaPlayer(
            queue = listOf(session.streamUrl),
            startIndex = 0,
            defaults = defaults,
            live = true,
            fullscreen = fullscreen,
            onFullscreen = onFullscreen,
            modifier = if (fullscreen) Modifier.fillMaxSize() else Modifier,
        )
        if (!fullscreen) Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            OutlinedTextField(
                input, { input = it }, Modifier.fillMaxWidth(),
                label = { Text("HTTPS stream URL") }, singleLine = true,
                isError = input.isNotBlank() && !isValidStreamUrl(input),
                supportingText = { Text("HLS, DASH or progressive media over HTTPS, without a user name or password.") },
            )
            Button({
                session.profileId = 0
                session.streamUrl = input.trim()
                model.useStream(input)
            }, enabled = isValidStreamUrl(input)) { Text("Load") }
            if (streams.isEmpty()) EmptyState(Icons.Outlined.Sensors, "No stream history", "Streams you load appear here.")
            streams.forEach { stream ->
                ListItem(
                    headlineContent = { Text(stream.url, maxLines = 2) },
                    leadingContent = {
                        IconButton({ model.toggleStreamFavorite(stream.url) }) {
                            Icon(if (stream.favorite) Icons.Outlined.Star else Icons.Outlined.StarOutline, "Favorite")
                        }
                    },
                    trailingContent = {
                        Row {
                            IconButton({
                                session.profileId = 0
                                session.streamUrl = stream.url
                                model.useStream(stream.url)
                            }) { Icon(Icons.Outlined.PlayArrow, "Play stream") }
                            IconButton({ model.deleteStream(stream.url) }) { Icon(Icons.Outlined.Delete, "Remove stream") }
                        }
                    },
                )
            }
        }
    }
}
