package com.ah.vcam.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ah.vcam.core.AppLog
import com.ah.vcam.core.ProfileCodec
import com.ah.vcam.data.*
import com.ah.vcam.isValidStreamUrl
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(
    app: Application,
    private val db: AppDatabase,
    private val io: CoroutineDispatcher,
) : AndroidViewModel(app) {
    constructor(app: Application) : this(app, AppDatabase.get(app), Dispatchers.IO)

    private val store = SettingsStore(app)
    private fun <T> Flow<T>.state(initial: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial)

    val settings = store.settings.state(AppSettings())
    val media = db.media().all().state(emptyList())
    val playlists = db.playlists().all().state(emptyList())
    val playlistItems = db.playlists().items().state(emptyList())
    val streams = db.streams().all().state(emptyList())
    val profiles = db.profiles().all().state(emptyList())
    val activity = db.activity().recent().state(emptyList())

    /** One-line feedback for the snackbar. */
    val message = MutableStateFlow<String?>(null)

    private fun now() = System.currentTimeMillis()
    private fun log(text: String) = viewModelScope.launch { db.activity().insert(ActivityEntity(text = text, at = now())) }

    fun saveSettings(s: AppSettings) = viewModelScope.launch { store.save(s) }

    fun import(uris: List<Uri>, onDone: (List<MediaEntity>) -> Unit = {}) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        val context = getApplication<Application>()
        val added = withContext(io) {
            uris.mapNotNull { uri ->
                MediaFiles.persist(context, uri)
                MediaFiles.describe(context, uri, now())
            }
        }
        added.forEach { db.media().insert(it) }
        val failed = uris.size - added.size
        message.value = "Imported ${added.size}" + if (failed > 0) ", $failed could not be read" else ""
        if (added.isNotEmpty()) log("Imported ${added.size} item(s)")
        onDone(added)
    }

    fun opened(uri: String) = viewModelScope.launch { db.media().opened(uri, now()) }
    fun savePosition(uri: String, positionMs: Long) = viewModelScope.launch { db.media().savePosition(uri, positionMs) }
    fun toggleFavorite(uri: String) = viewModelScope.launch { db.media().toggleFavorite(uri) }

    fun removeFromLibrary(item: MediaEntity) = viewModelScope.launch {
        db.media().delete(item.uri)
        MediaFiles.release(getApplication(), Uri.parse(item.uri))
        log("Removed an item from the library")
    }

    fun deleteFile(item: MediaEntity) = viewModelScope.launch {
        val ok = withContext(io) { MediaFiles.delete(getApplication(), Uri.parse(item.uri)) }
        if (ok) { db.media().delete(item.uri); log("Deleted a media file") }
        message.value = if (ok) "File deleted" else "This file's provider does not allow deleting"
    }

    fun rename(item: MediaEntity, name: String) = viewModelScope.launch {
        val clean = name.trim()
        if (clean.isEmpty()) return@launch
        val context = getApplication<Application>()
        val renamed = withContext(io) { MediaFiles.rename(context, Uri.parse(item.uri), clean) }
        when {
            renamed == null -> message.value = "This file's provider does not allow renaming"
            renamed.toString() == item.uri -> db.media().rename(item.uri, clean)
            else -> {
                MediaFiles.persist(context, renamed)
                db.media().delete(item.uri)
                db.media().insert(item.copy(uri = renamed.toString(), name = clean))
            }
        }
    }

    fun createPlaylist(name: String, firstUri: String? = null) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        val id = db.playlists().insert(PlaylistEntity(name = name.trim().take(80)))
        if (firstUri != null) db.playlists().add(PlaylistItemEntity(id, firstUri, now()))
    }
    fun addToPlaylist(id: Long, uri: String) = viewModelScope.launch {
        db.playlists().add(PlaylistItemEntity(id, uri, now())); message.value = "Added to playlist"
    }
    fun removeFromPlaylist(id: Long, uri: String) = viewModelScope.launch { db.playlists().remove(id, uri) }
    fun deletePlaylist(id: Long) = viewModelScope.launch { db.playlists().delete(id) }

    fun useStream(url: String) = viewModelScope.launch {
        val clean = url.trim()
        if (!isValidStreamUrl(clean)) return@launch
        val favorite = db.streams().get(clean)?.favorite ?: false
        db.streams().put(StreamEntity(clean, favorite, now()))
        log("Opened a stream")
    }
    fun toggleStreamFavorite(url: String) = viewModelScope.launch { db.streams().toggleFavorite(url) }
    fun deleteStream(url: String) = viewModelScope.launch { db.streams().delete(url) }

    fun saveProfile(profile: ProfileEntity) = viewModelScope.launch {
        if (profile.name.isBlank()) return@launch
        if (profile.id == 0L) {
            db.profiles().insert(profile.copy(createdAt = now()))
            log("Created a profile")
        } else db.profiles().update(profile)
    }
    fun duplicate(profile: ProfileEntity) = viewModelScope.launch {
        db.profiles().insert(profile.copy(id = 0, name = "${profile.name} (copy)", active = false, createdAt = now(), lastUsedAt = 0))
    }
    fun activate(id: Long) = viewModelScope.launch { db.profiles().activate(id, now()); log("Activated a profile") }
    fun deactivate() = viewModelScope.launch { db.profiles().deactivateAll() }
    fun deleteProfile(id: Long) = viewModelScope.launch { db.profiles().delete(id) }

    fun exportProfile(profile: ProfileEntity, target: Uri) = viewModelScope.launch {
        val ok = withContext(io) { MediaFiles.writeText(getApplication(), target, ProfileCodec.encode(profile)) }
        message.value = if (ok) "Profile exported" else "Export failed"
    }
    fun importProfile(source: Uri) = viewModelScope.launch {
        val text = withContext(io) { MediaFiles.readText(getApplication(), source) }
        if (text == null) { message.value = "Could not read the file"; return@launch }
        ProfileCodec.decode(text, now()).fold(
            { db.profiles().insert(it); message.value = "Profile imported" },
            { AppLog.add("Profile import rejected"); message.value = it.message ?: "Invalid profile" },
        )
    }

    fun clearHistory() = viewModelScope.launch {
        db.media().clearRecent(); db.streams().clearHistory(); db.activity().clear()
        message.value = "Recent history cleared"
    }
}
