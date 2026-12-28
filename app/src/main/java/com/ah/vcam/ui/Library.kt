package com.ah.vcam.ui

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ah.vcam.core.MediaType
import com.ah.vcam.core.formatDuration
import com.ah.vcam.core.formatSize
import com.ah.vcam.data.MediaEntity
import com.ah.vcam.data.MediaFiles
import com.ah.vcam.data.ProfileEntity
import java.text.DateFormat
import java.util.Date

enum class LibraryFilter(val label: String) { ALL("All"), VIDEOS("Videos"), IMAGES("Images"), RECENT("Recent"), FAVORITES("Favorites") }
enum class LibrarySort(val label: String) { DATE("Newest"), NAME("Name"), SIZE("Largest") }

fun filterMedia(all: List<MediaEntity>, filter: LibraryFilter, query: String, sort: LibrarySort): List<MediaEntity> {
    val kept = all.filter {
        it.name.contains(query.trim(), ignoreCase = true) && when (filter) {
            LibraryFilter.ALL -> true
            LibraryFilter.VIDEOS -> it.type == MediaType.VIDEO.name
            LibraryFilter.IMAGES -> it.type == MediaType.IMAGE.name
            LibraryFilter.RECENT -> it.lastOpenedAt > 0
            LibraryFilter.FAVORITES -> it.favorite
        }
    }
    if (filter == LibraryFilter.RECENT) return kept.sortedByDescending { it.lastOpenedAt }
    return when (sort) {
        LibrarySort.DATE -> kept.sortedByDescending { it.addedAt }
        LibrarySort.NAME -> kept.sortedBy { it.name.lowercase() }
        LibrarySort.SIZE -> kept.sortedByDescending { it.size }
    }
}

fun openMedia(item: MediaEntity, list: List<MediaEntity>, session: Session, go: (Screen) -> Unit) {
    val same = list.filter { it.type == item.type }.map { it.uri }
    session.profileId = 0
    if (item.type == MediaType.VIDEO.name) {
        session.videoQueue = same
        session.videoIndex = same.indexOf(item.uri).coerceAtLeast(0)
        go(Screen.VIDEO)
    } else {
        session.images = same
        session.imageIndex = same.indexOf(item.uri).coerceAtLeast(0)
        go(Screen.IMAGE)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(model: AppViewModel, session: Session, go: (Screen) -> Unit) {
    val context = LocalContext.current
    val media by model.media.collectAsStateWithLifecycle()
    val playlists by model.playlists.collectAsStateWithLifecycle()
    val entries by model.playlistItems.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.DATE) }
    var query by rememberSaveable { mutableStateOf("") }
    var grid by rememberSaveable { mutableStateOf(true) }
    var playlistId by rememberSaveable { mutableLongStateOf(0L) }
    var selected by remember { mutableStateOf<MediaEntity?>(null) }
    var renaming by remember { mutableStateOf<MediaEntity?>(null) }
    var deleting by remember { mutableStateOf<MediaEntity?>(null) }
    var newPlaylist by remember { mutableStateOf(false) }
    val import = rememberImporter(model, arrayOf("video/*", "image/*"))

    val inPlaylist = entries.filter { it.playlistId == playlistId }.map { it.uri }
    val source = if (playlistId == 0L) media else inPlaylist.mapNotNull { uri -> media.firstOrNull { it.uri == uri } }
    val shown = filterMedia(source, filter, query, sort)

    Column(Modifier.fillMaxSize().padding(horizontal = Spacing.m)) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search") }, singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.Search, null) })
        ChipRow {
            LibraryFilter.entries.forEach { FilterChip(filter == it, { filter = it }, { Text(it.label) }) }
        }
        ChipRow {
            AssistChip({ sort = LibrarySort.entries[(sort.ordinal + 1) % LibrarySort.entries.size] }, { Text("Sort: ${sort.label}") })
            AssistChip({ grid = !grid }, { Text(if (grid) "List view" else "Grid view") })
            AssistChip(import, { Text("Import") })
        }
        ChipRow {
            Text("Playlists", style = MaterialTheme.typography.labelLarge)
            playlists.forEach {
                FilterChip(playlistId == it.id, { playlistId = if (playlistId == it.id) 0 else it.id }, { Text(it.name) })
            }
            AssistChip({ newPlaylist = true }, { Text("New") })
            if (playlists.any { it.id == playlistId }) AssistChip({ model.deletePlaylist(playlistId); playlistId = 0 }, { Text("Delete playlist") })
        }
        if (shown.isEmpty()) EmptyState(
            Icons.Outlined.VideoLibrary,
            if (media.isEmpty()) "Your library is empty" else "Nothing matches",
            if (media.isEmpty()) "Import videos and images to manage them here." else "Try another filter or search.",
            if (media.isEmpty()) "Import media" else null, import,
        ) else if (grid) LazyVerticalGrid(
            GridCells.Adaptive(110.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            items(shown, key = { it.uri }) { item ->
                Column(Modifier.clickable { openMedia(item, shown, session, go) }) {
                    Thumbnail(item.uri, item.type, Modifier.fillMaxWidth().aspectRatio(1f))
                    Text(item.name, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                    TextButton({ selected = item }) { Text(if (item.favorite) "★ Options" else "Options") }
                }
            }
        } else LazyColumn {
            items(shown, key = { it.uri }) { item ->
                ListItem(
                    headlineContent = { Text(item.name, maxLines = 1) },
                    supportingContent = { Text(formatSize(item.size) + if (item.favorite) " · Favorite" else "") },
                    leadingContent = { Thumbnail(item.uri, item.type, Modifier.size(64.dp)) },
                    trailingContent = { IconButton({ selected = item }) { Icon(Icons.Outlined.MoreVert, "Options") } },
                    modifier = Modifier.clickable { openMedia(item, shown, session, go) },
                )
            }
        }
    }

    selected?.let { item ->
        val available = remember(item.uri) { MediaFiles.isAvailable(context.contentResolver, item.uri) }
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            fun close(action: () -> Unit) { action(); selected = null }
            LazyColumn(contentPadding = PaddingValues(Spacing.m)) {
                item {
                    Text(item.name, style = MaterialTheme.typography.titleLarge)
                    if (!available) Text("This file is unavailable. It may have been moved or deleted.",
                        color = MaterialTheme.colorScheme.error)
                    InfoRow("Type", item.type.lowercase().replaceFirstChar { it.uppercase() })
                    InfoRow("Size", formatSize(item.size))
                    if (item.width > 0) InfoRow("Resolution", "${item.width}×${item.height}")
                    if (item.durationMs > 0) InfoRow("Duration", formatDuration(item.durationMs))
                    InfoRow("Added", DateFormat.getDateInstance().format(Date(item.addedAt)))
                    TextButton({ close { openMedia(item, shown, session, go) } }, enabled = available) { Text("Open") }
                    TextButton({ close { model.toggleFavorite(item.uri) } }) {
                        Text(if (item.favorite) "Remove favorite" else "Add to favorites")
                    }
                    TextButton({
                        close {
                            val video = item.type == MediaType.VIDEO.name
                            model.saveProfile(ProfileEntity(
                                name = item.name.take(80),
                                videoUri = if (video) item.uri else "",
                                imageUri = if (video) "" else item.uri,
                                mediaType = item.type,
                            ))
                            go(Screen.PROFILES)
                        }
                    }) { Text("Create profile from this") }
                    playlists.forEach { playlist ->
                        TextButton({ close { model.addToPlaylist(playlist.id, item.uri) } }) { Text("Add to ${playlist.name}") }
                    }
                    if (playlistId != 0L) TextButton({ close { model.removeFromPlaylist(playlistId, item.uri) } }) {
                        Text("Remove from this playlist")
                    }
                    TextButton({ close { renaming = item } }) { Text("Rename file") }
                    TextButton({ close { model.removeFromLibrary(item) } }) { Text("Remove from library") }
                    TextButton({ close { deleting = item } }) { Text("Delete file", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    renaming?.let { item -> NameDialog("Rename file", item.name, { renaming = null }) { model.rename(item, it) } }
    deleting?.let { item ->
        ConfirmDialog("Delete file?", "${item.name} will be permanently deleted from your device.", "Delete", { deleting = null }) {
            model.deleteFile(item)
        }
    }
    if (newPlaylist) NameDialog("New playlist", "", { newPlaylist = false }) { model.createPlaylist(it) }
}
