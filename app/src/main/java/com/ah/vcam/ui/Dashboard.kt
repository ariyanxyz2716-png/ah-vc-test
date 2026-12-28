package com.ah.vcam.ui

import android.os.Build
import android.os.StatFs
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ah.vcam.R
import com.ah.vcam.core.MediaType
import com.ah.vcam.core.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

fun folderSize(dir: File): Long = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

@Composable
fun DashboardScreen(model: AppViewModel, session: Session, go: (Screen) -> Unit) {
    val context = LocalContext.current
    val media by model.media.collectAsStateWithLifecycle()
    val streams by model.streams.collectAsStateWithLifecycle()
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val activity by model.activity.collectAsStateWithLifecycle()
    val storage by produceState("Calculating…") {
        value = withContext(Dispatchers.IO) {
            "Cache ${formatSize(folderSize(context.cacheDir))} · Free ${formatSize(StatFs(context.filesDir.path).availableBytes)}"
        }
    }
    val videos = media.count { it.type == MediaType.VIDEO.name }
    val images = media.count { it.type == MediaType.IMAGE.name }
    val active = profiles.firstOrNull { it.active }

    ScreenColumn {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(72.dp))
            Column {
                Text("Welcome", style = MaterialTheme.typography.headlineSmall)
                Text("AH Virtual Camera Live · Media Studio", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SectionCard("Quick actions") {
            ChipRow {
                listOf(Screen.VIDEO, Screen.IMAGE, Screen.STREAM, Screen.LIBRARY, Screen.PROFILES, Screen.DIAGNOSTICS).forEach {
                    AssistChip({ go(it) }, { Text(it.title) }, leadingIcon = { Icon(it.icon, null, Modifier.size(18.dp)) })
                }
            }
        }
        SectionCard("Active profile") {
            if (active == null) {
                Text("No profile is active.")
                TextButton({ go(Screen.PROFILES) }) { Text("Choose a profile") }
            } else {
                Text(active.name)
                Button({
                    if (openProfile(active, session, go)) model.activate(active.id) else go(Screen.PROFILES)
                }) { Text("Open") }
            }
        }
        SectionCard("Status") {
            StatusBadge(if (videos > 0) "Video Studio: $videos video(s)" else "Video Studio: no videos", videos > 0)
            StatusBadge(if (images > 0) "Image Studio: $images image(s)" else "Image Studio: no images", images > 0)
            StatusBadge(if (streams.isNotEmpty()) "Streams: ${streams.size} saved" else "Streams: none", streams.isNotEmpty())
            StatusBadge("Virtual Camera Engine: not included", false)
        }
        SectionCard("Recent media") {
            val recent = media.filter { it.lastOpenedAt > 0 }.sortedByDescending { it.lastOpenedAt }.take(8)
            if (recent.isEmpty()) Text("Media you open appears here.")
            else ChipRow {
                recent.forEach { item ->
                    Thumbnail(item.uri, item.type, Modifier.size(96.dp).clickable { openMedia(item, recent, session, go) })
                }
            }
        }
        SectionCard("Device") {
            InfoRow("Model", "${Build.MANUFACTURER} ${Build.MODEL}")
            InfoRow("Android", "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            InfoRow("Storage", storage)
        }
        SectionCard("Recent activity") {
            if (activity.isEmpty()) Text("Nothing yet. Import media to get started.")
            activity.take(5).forEach { Text("• ${it.text}") }
        }
    }
}
