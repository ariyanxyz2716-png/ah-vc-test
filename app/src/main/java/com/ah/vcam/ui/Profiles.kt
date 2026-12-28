package com.ah.vcam.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ah.vcam.core.MediaType
import com.ah.vcam.core.PLAYBACK_SPEEDS
import com.ah.vcam.core.ProfileCodec
import com.ah.vcam.data.MediaEntity
import com.ah.vcam.data.ProfileEntity
import com.ah.vcam.isValidStreamUrl
import java.text.DateFormat
import java.util.Date

fun openProfile(p: ProfileEntity, session: Session, go: (Screen) -> Unit): Boolean {
    when {
        p.mediaType == MediaType.VIDEO.name && p.videoUri.isNotEmpty() -> {
            session.videoQueue = listOf(p.videoUri); session.videoIndex = 0
            session.profileId = p.id; go(Screen.VIDEO)
        }
        p.mediaType == MediaType.IMAGE.name && p.imageUri.isNotEmpty() -> {
            session.images = listOf(p.imageUri); session.imageIndex = 0
            session.profileId = p.id; go(Screen.IMAGE)
        }
        p.mediaType == MediaType.STREAM.name && isValidStreamUrl(p.streamUrl) -> {
            session.streamUrl = p.streamUrl
            session.profileId = p.id; go(Screen.STREAM)
        }
        else -> return false
    }
    return true
}

@Composable
fun ProfilesScreen(model: AppViewModel, session: Session, go: (Screen) -> Unit) {
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val media by model.media.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<ProfileEntity?>(null) }
    var deleting by remember { mutableStateOf<ProfileEntity?>(null) }
    var exporting by remember { mutableStateOf<ProfileEntity?>(null) }
    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { target: Uri? ->
        val profile = exporting
        if (target != null && profile != null) model.exportProfile(profile, target)
        exporting = null
    }
    val import = rememberLauncherForActivityResult(OpenDocument()) { source: Uri? ->
        if (source != null) model.importProfile(source)
    }

    ScreenColumn {
        ChipRow {
            Button({ editing = ProfileEntity(name = "") }) { Text("New profile") }
            OutlinedButton({ import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Import") }
        }
        if (profiles.isEmpty()) EmptyState(Icons.Outlined.People, "No profiles", "A profile remembers a source and how to play it.")
        profiles.forEach { p ->
            SectionCard(p.name) {
                if (p.active) StatusBadge("Active", true)
                if (p.description.isNotBlank()) Text(p.description)
                InfoRow("Source", p.mediaType.lowercase().replaceFirstChar { it.uppercase() })
                InfoRow("Created", DateFormat.getDateInstance().format(Date(p.createdAt)))
                InfoRow("Last used", if (p.lastUsedAt == 0L) "Never" else DateFormat.getDateTimeInstance().format(Date(p.lastUsedAt)))
                ChipRow {
                    if (p.active) AssistChip({ model.deactivate() }, { Text("Deactivate") })
                    else AssistChip({ model.activate(p.id) }, { Text("Activate") })
                    AssistChip({
                        if (openProfile(p, session, go)) model.activate(p.id)
                        else model.message.value = "Choose a source for this profile first"
                    }, { Text("Open") })
                    AssistChip({ editing = p }, { Text("Edit") })
                    AssistChip({ model.duplicate(p) }, { Text("Duplicate") })
                    AssistChip({ exporting = p; export.launch("profile.json") }, { Text("Export") })
                    AssistChip({ deleting = p }, { Text("Delete") })
                }
            }
        }
    }
    editing?.let { ProfileEditor(it, media, { editing = null }) { saved -> model.saveProfile(saved) } }
    deleting?.let { p ->
        ConfirmDialog("Delete profile?", "${p.name} will be removed. Media files are not affected.", "Delete", { deleting = null }) {
            model.deleteProfile(p.id)
        }
    }
}

@Composable
private fun ProfileEditor(initial: ProfileEntity, media: List<MediaEntity>, onDismiss: () -> Unit, onSave: (ProfileEntity) -> Unit) {
    var p by remember { mutableStateOf(initial) }
    val urlOk = p.streamUrl.isBlank() || isValidStreamUrl(p.streamUrl)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New profile" else "Edit profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                OutlinedTextField(p.name, { p = p.copy(name = it.take(80)) }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(p.description, { p = p.copy(description = it.take(500)) }, label = { Text("Description") })
                Text("Source type")
                ChipRow {
                    MediaType.entries.forEach {
                        FilterChip(p.mediaType == it.name, { p = p.copy(mediaType = it.name) },
                            { Text(it.name.lowercase().replaceFirstChar { c -> c.uppercase() }) })
                    }
                }
                if (p.mediaType == MediaType.STREAM.name) OutlinedTextField(
                    p.streamUrl, { p = p.copy(streamUrl = it) }, label = { Text("HTTPS stream URL") },
                    isError = !urlOk, singleLine = true,
                ) else {
                    val choices = media.filter { it.type == p.mediaType }
                    val current = if (p.mediaType == MediaType.VIDEO.name) p.videoUri else p.imageUri
                    if (choices.isEmpty()) Text("Import media in the library first.")
                    choices.forEach {
                        FilterChip(current == it.uri, {
                            p = if (p.mediaType == MediaType.VIDEO.name) p.copy(videoUri = it.uri) else p.copy(imageUri = it.uri)
                        }, { Text(it.name, maxLines = 1) })
                    }
                }
                if (p.mediaType == MediaType.VIDEO.name) {
                    Text("Speed")
                    ChipRow { PLAYBACK_SPEEDS.forEach { s -> FilterChip(p.speed == s, { p = p.copy(speed = s) }, { Text("${s}x") }) } }
                    ChipRow { FilterChip(p.loop, { p = p.copy(loop = !p.loop) }, { Text("Loop") }) }
                }
                if (p.mediaType != MediaType.IMAGE.name) {
                    Text("Volume")
                    Slider(p.volume, { p = p.copy(volume = it) })
                    Text("Aspect ratio")
                    ChipRow { ProfileCodec.ASPECTS.forEach { a -> FilterChip(p.aspect == a, { p = p.copy(aspect = a) }, { Text(a) }) } }
                }
                Text("Rotation")
                ChipRow { listOf(0, 90, 180, 270).forEach { r -> FilterChip(p.rotation == r, { p = p.copy(rotation = r) }, { Text("$r°") }) } }
                if (p.mediaType == MediaType.IMAGE.name) {
                    Text("Zoom mode")
                    ChipRow { listOf("FIT", "FILL").forEach { z -> FilterChip(p.zoomMode == z, { p = p.copy(zoomMode = z) }, { Text(z) }) } }
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(p.copy(name = p.name.trim(), streamUrl = p.streamUrl.trim())); onDismiss() },
                enabled = p.name.isNotBlank() && urlOk) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
