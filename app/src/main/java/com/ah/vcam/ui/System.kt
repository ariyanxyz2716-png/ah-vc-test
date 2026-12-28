package com.ah.vcam.ui

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaCodecList
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.ah.vcam.BuildConfig
import com.ah.vcam.core.*
import com.ah.vcam.data.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun deviceFacts() = DeviceFacts(
    Build.VERSION.RELEASE.orEmpty(), Build.VERSION.SDK_INT,
    Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty(), Build.SUPPORTED_ABIS.toList(),
)

@Composable
fun CameraScreen(go: (Screen) -> Unit) {
    val facts = remember { deviceFacts() }
    val report = remember { evaluateCameraEngine(facts) }
    ScreenColumn {
        SectionCard("Engine status") {
            StatusBadge(report.status, report.integrationAvailable)
            InfoRow("Root status", report.rootStatus)
            InfoRow("Integration", "Not available")
            InfoRow("Compatibility", report.compatibility)
        }
        SectionCard("This device") {
            InfoRow("Android", "${facts.androidRelease} (SDK ${facts.sdk})")
            InfoRow("Manufacturer", facts.manufacturer)
            InfoRow("Model", facts.model)
            InfoRow("CPU ABI", facts.abis.joinToString())
        }
        SectionCard("Why it is not available") { report.missing.forEach { Text("• $it") } }
        SectionCard("What you can do") {
            Text("Use the Media Studio to prepare and preview video, images and streams inside this app. Other apps keep using the real camera.")
            TextButton({ go(Screen.DIAGNOSTICS) }) { Text("Open diagnostics") }
        }
    }
}

private fun decoders(): String = runCatching {
    val wanted = mapOf("video/avc" to "H.264", "video/hevc" to "H.265", "video/x-vnd.on2.vp9" to "VP9", "video/av01" to "AV1")
    val supported = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .filter { !it.isEncoder }.flatMap { it.supportedTypes.toList() }.map { it.lowercase() }.toSet()
    wanted.entries.joinToString { "${it.value} ${if (it.key in supported) "yes" else "no"}" }
}.getOrDefault("Unavailable")

private fun permissions(context: Context): String = runCatching {
    @Suppress("DEPRECATION")
    val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    info.requestedPermissions?.joinToString { it.substringAfterLast('.') } ?: "None"
}.getOrDefault("Unavailable")

fun buildReport(context: Context, mediaCount: Int, streamCount: Int): String {
    val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    val facts = deviceFacts()
    val camera = evaluateCameraEngine(facts)
    return """
        App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE})
        Android: ${facts.androidRelease} (SDK ${facts.sdk})
        Device: ${facts.manufacturer} ${facts.model}
        ABI: ${facts.abis.joinToString()}
        Memory: ${formatSize(memory.availMem)} free of ${formatSize(memory.totalMem)}
        Media engine: AndroidX Media3 (player is created when a studio opens)
        Decoders: ${decoders()}
        Library items: $mediaCount
        Saved streams: $streamCount
        Permissions: ${permissions(context)}
        Root status: ${camera.rootStatus}
        Virtual camera integration: ${camera.status}
    """.trimIndent()
}

@Composable
fun DiagnosticsScreen(model: AppViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val media by model.media.collectAsStateWithLifecycle()
    val streams by model.streams.collectAsStateWithLifecycle()
    var run by remember { mutableIntStateOf(0) }
    var log by remember { mutableStateOf(AppLog.dump()) }
    val report = remember(run, media.size, streams.size) { buildReport(context, media.size, streams.size) }
    val full = report + "\n\nLog:\n" + log.ifEmpty { "(empty)" }
    val export = rememberLauncherForActivityResult(CreateDocument("text/plain")) { target: Uri? ->
        if (target != null) model.message.value =
            if (MediaFiles.writeText(context, target, full)) "Report exported" else "Export failed"
    }
    ScreenColumn {
        ChipRow {
            Button({ run++; log = AppLog.dump(); model.message.value = "Diagnostics updated" }) { Text("Run diagnostics") }
            OutlinedButton({ clipboard.setText(AnnotatedString(full)); model.message.value = "Copied" }) { Text("Copy") }
            OutlinedButton({ export.launch("ah-diagnostics.txt") }) { Text("Export") }
            OutlinedButton({ AppLog.clear(); log = "" }) { Text("Clear logs") }
        }
        SectionCard("Report") { Text(report) }
        SectionCard("Log") { Text(log.ifEmpty { "No entries. URLs and file addresses are never recorded." }) }
    }
}

@OptIn(ExperimentalCoilApi::class)
@Composable
fun SettingsScreen(model: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by model.settings.collectAsStateWithLifecycle()
    var confirm by rememberSaveable { mutableStateOf(false) }
    ScreenColumn {
        SectionCard("Theme") {
            ChipRow {
                listOf("SYSTEM" to "System", "DARK" to "Dark", "LIGHT" to "Light").forEach { (key, label) ->
                    FilterChip(s.theme == key, { model.saveSettings(s.copy(theme = key)) }, { Text(label) })
                }
            }
        }
        SectionCard("Playback defaults") {
            Text("Speed")
            ChipRow { PLAYBACK_SPEEDS.forEach { v -> FilterChip(s.speed == v, { model.saveSettings(s.copy(speed = v)) }, { Text("${v}x") }) } }
            var volume by remember(s.volume) { mutableFloatStateOf(s.volume) }
            Text("Volume")
            Slider(volume, { volume = it }, onValueChangeFinished = { model.saveSettings(s.copy(volume = volume)) })
            ChipRow {
                FilterChip(s.loop, { model.saveSettings(s.copy(loop = !s.loop)) }, { Text("Loop") })
                FilterChip(s.previewMode == "FIT", { model.saveSettings(s.copy(previewMode = "FIT")) }, { Text("Preview: Fit") })
                FilterChip(s.previewMode == "FILL", { model.saveSettings(s.copy(previewMode = "FILL")) }, { Text("Preview: Fill") })
            }
        }
        SectionCard("Storage and history") {
            OutlinedButton({
                scope.launch {
                    context.imageLoader.memoryCache?.clear()
                    withContext(Dispatchers.IO) {
                        context.imageLoader.diskCache?.clear()
                        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                    }
                    model.message.value = "Cache cleared"
                }
            }) { Text("Clear cache") }
            OutlinedButton({ confirm = true }) { Text("Clear recent history") }
        }
        SectionCard("Privacy") {
            Text("Your library, profiles and history stay on this device. There is no account, analytics or advertising. The network is used only to play streams you load.")
            Text("Internet: needed for streams. Network state: added by the video player library. Files are reachable only after you pick them.")
        }
        SectionCard("Open-source licenses") {
            Text("Kotlin, AndroidX (Compose, Material 3, Media3, Room, DataStore) and Coil are used under the Apache License 2.0.")
        }
        SectionCard("Version") { Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") }
    }
    if (confirm) ConfirmDialog("Clear history?", "Recent media, activity and non-favorite streams will be cleared.", "Clear",
        { confirm = false }) { model.clearHistory() }
}

@Composable
fun AboutScreen() {
    ScreenColumn {
        SectionCard("AH Virtual Camera Live") {
            Text("Version ${BuildConfig.VERSION_NAME}")
            Text("A media studio for video, images and HTTPS streams. No root needed. Android 8.0 or newer.")
            Text("It does not replace the camera in other apps.")
        }
    }
}
