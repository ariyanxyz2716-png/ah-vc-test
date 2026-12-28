package com.ah.vcam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { App() } }
    }
}

@Composable
private fun App() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Video", "Images", "Streams", "Diagnostics")
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            Text("AH Virtual Camera Live", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
            ScrollableTabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { i, name -> Tab(tab == i, { tab = i }, text = { Text(name) }) }
            }
            when (tab) {
                0 -> VideoScreen()
                1 -> ImageScreen()
                2 -> StreamScreen()
                else -> DiagnosticsScreen()
            }
        }
    }
}
