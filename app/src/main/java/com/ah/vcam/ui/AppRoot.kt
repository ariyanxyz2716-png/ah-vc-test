package com.ah.vcam.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

enum class Screen(val title: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Outlined.Dashboard),
    VIDEO("Video Studio", Icons.Outlined.Movie),
    IMAGE("Image Studio", Icons.Outlined.Image),
    STREAM("Live Stream", Icons.Outlined.Sensors),
    LIBRARY("Media Library", Icons.Outlined.VideoLibrary),
    CAMERA("Virtual Camera", Icons.Outlined.Videocam),
    PROFILES("Profiles", Icons.Outlined.People),
    DIAGNOSTICS("Diagnostics", Icons.Outlined.MonitorHeart),
    SETTINGS("Settings", Icons.Outlined.Settings),
    ABOUT("About", Icons.Outlined.Info),
}

/** What the studios are currently showing. */
class Session(
    queue: List<String> = emptyList(),
    index: Int = 0,
    stream: String = "",
    images: List<String> = emptyList(),
    imageIndex: Int = 0,
    profileId: Long = 0,
) {
    var videoQueue by mutableStateOf(queue)
    var videoIndex by mutableIntStateOf(index)
    var streamUrl by mutableStateOf(stream)
    var images by mutableStateOf(images)
    var imageIndex by mutableIntStateOf(imageIndex)
    var profileId by mutableLongStateOf(profileId)

    companion object {
        @Suppress("UNCHECKED_CAST")
        val Saver = listSaver<Session, Any>(
            save = { listOf(ArrayList(it.videoQueue), it.videoIndex, it.streamUrl, ArrayList(it.images), it.imageIndex, it.profileId) },
            restore = { Session(it[0] as List<String>, it[1] as Int, it[2] as String, it[3] as List<String>, it[4] as Int, it[5] as Long) },
        )
    }
}

@Composable
private fun Immersive(active: Boolean) {
    val view = LocalView.current
    DisposableEffect(active) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (active) controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(model: AppViewModel) {
    val settings by model.settings.collectAsStateWithLifecycle()
    AhTheme(settings.theme) {
        var screenName by rememberSaveable { mutableStateOf(Screen.DASHBOARD.name) }
        val screen = Screen.valueOf(screenName)
        var fullscreen by rememberSaveable { mutableStateOf(false) }
        val session = rememberSaveable(saver = Session.Saver) { Session() }
        val drawer = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }
        val message by model.message.collectAsStateWithLifecycle()
        val go: (Screen) -> Unit = { fullscreen = false; screenName = it.name }

        LaunchedEffect(message) {
            message?.let { snackbar.showSnackbar(it); model.message.value = null }
        }
        Immersive(fullscreen)
        BackHandler(enabled = screen != Screen.DASHBOARD) { go(Screen.DASHBOARD) }
        BackHandler(enabled = fullscreen) { fullscreen = false }
        BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

        ModalNavigationDrawer(
            drawerState = drawer,
            gesturesEnabled = drawer.isOpen,
            drawerContent = {
                ModalDrawerSheet {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                        Text("AH Virtual Camera Live", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
                        Screen.entries.forEach {
                            NavigationDrawerItem(
                                label = { Text(it.title) },
                                icon = { Icon(it.icon, null) },
                                selected = it == screen,
                                onClick = { go(it); scope.launch { drawer.close() } },
                            )
                        }
                    }
                }
            },
        ) {
            Scaffold(
                topBar = {
                    if (!fullscreen) TopAppBar(
                        title = { Text(screen.title) },
                        navigationIcon = {
                            IconButton({ scope.launch { drawer.open() } }) { Icon(Icons.Outlined.Menu, "Open menu") }
                        },
                    )
                },
                bottomBar = {
                    if (!fullscreen) NavigationBar {
                        listOf(Screen.DASHBOARD, Screen.VIDEO, Screen.IMAGE, Screen.STREAM, Screen.LIBRARY).forEach {
                            NavigationBarItem(
                                selected = it == screen,
                                onClick = { go(it) },
                                icon = { Icon(it.icon, it.title) },
                                label = { Text(it.title.substringBefore(' ').let { w -> if (w == "Media") "Library" else w }, maxLines = 1) },
                            )
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) },
            ) { padding ->
                Box(Modifier.fillMaxSize().then(if (fullscreen) Modifier else Modifier.padding(padding))) {
                    val toggle = { fullscreen = !fullscreen }
                    when (screen) {
                        Screen.DASHBOARD -> DashboardScreen(model, session, go)
                        Screen.VIDEO -> VideoScreen(model, session, fullscreen, toggle)
                        Screen.IMAGE -> ImageScreen(model, session, fullscreen, toggle)
                        Screen.STREAM -> StreamScreen(model, session, fullscreen, toggle)
                        Screen.LIBRARY -> LibraryScreen(model, session, go)
                        Screen.CAMERA -> CameraScreen(go)
                        Screen.PROFILES -> ProfilesScreen(model, session, go)
                        Screen.DIAGNOSTICS -> DiagnosticsScreen(model)
                        Screen.SETTINGS -> SettingsScreen(model)
                        Screen.ABOUT -> AboutScreen()
                    }
                }
            }
        }
    }
}
