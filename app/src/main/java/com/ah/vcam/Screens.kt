package com.ah.vcam

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun ImageScreen() {
    var uri by rememberSaveable { mutableStateOf<String?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var angle by rememberSaveable { mutableFloatStateOf(0f) }
    var flipX by rememberSaveable { mutableStateOf(false) }
    var flipY by rememberSaveable { mutableStateOf(false) }
    var fill by rememberSaveable { mutableStateOf(false) }
    fun reset() { zoom = 1f; pan = Offset.Zero; angle = 0f; flipX = false; flipY = false; fill = false }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { r: Uri? -> if (r != null) { reset(); uri = r.toString() } }

    Column(Modifier.padding(16.dp)) {
        Button({ pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) { Text("Import image") }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton({ angle -= 90f }) { Text("Left") }
            TextButton({ angle += 90f }) { Text("Right") }
            TextButton({ flipX = !flipX }) { Text("Flip H") }
            TextButton({ flipY = !flipY }) { Text("Flip V") }
            TextButton({ fill = !fill }) { Text(if (fill) "Fit" else "Fill") }
            TextButton({ reset() }) { Text("Reset") }
        }
        Box(Modifier.fillMaxSize().clipToBounds().pointerInput(Unit) {
            detectTransformGestures { _, p, z, _ -> zoom = (zoom * z).coerceIn(1f, 8f); pan += p }
        }) {
            if (uri == null) Text("No image selected") else AsyncImage(
                model = uri, contentDescription = "Selected image",
                contentScale = if (fill) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = if (flipX) -zoom else zoom
                    scaleY = if (flipY) -zoom else zoom
                    rotationZ = angle
                    translationX = pan.x
                    translationY = pan.y
                })
        }
    }
}

@Composable
fun DiagnosticsScreen() {
    val clipboard = LocalClipboardManager.current
    val report = """
        App: 1.0.0
        Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})
        Device: ${Build.MANUFACTURER} ${Build.MODEL}
        ABI: ${Build.SUPPORTED_ABIS.joinToString()}
        Root status: Unknown (not checked)
    """.trimIndent()
    Column(Modifier.padding(16.dp)) {
        Text(report)
        Text("Virtual Camera integration is not enabled in Phase 1. Media Studio works independently without root.", Modifier.padding(vertical = 16.dp))
        Button({ clipboard.setText(AnnotatedString(report)) }) { Text("Copy diagnostics") }
    }
}
