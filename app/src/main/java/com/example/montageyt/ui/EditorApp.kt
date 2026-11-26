package com.example.montageyt.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.montageyt.EditorViewModel

private data class Tab(val label: String, val icon: ImageVector)

@Composable
fun EditorApp(vm: EditorViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        Tab("Médias", Icons.Filled.Menu),
        Tab("Début", Icons.Filled.PlayArrow),
        Tab("Fin", Icons.Filled.Check),
        Tab("Musique", Icons.Filled.Star),
        Tab("Export", Icons.Filled.Share),
    )
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                    )
                }
            }
        }
    ) { pad ->
        when (tab) {
            0 -> MediaScreen(vm, pad)
            1 -> {
                val info by vm.intro.collectAsStateWithLifecycle()
                CardScreen(
                    title = "Générique de début",
                    labels = listOf("Titre", "Sous-titre", "Auteur", "Date"),
                    info = info,
                    onChange = { f -> vm.updateIntro(f) },
                    padding = pad,
                )
            }
            2 -> {
                val info by vm.outro.collectAsStateWithLifecycle()
                CardScreen(
                    title = "Générique de fin",
                    labels = listOf("Message final", "Sous-titre", "Contact / site web", "Mention (ex. © 2026)"),
                    info = info,
                    onChange = { f -> vm.updateOutro(f) },
                    padding = pad,
                )
            }
            3 -> MusicScreen(vm, pad)
            else -> ExportScreen(vm, pad)
        }
    }
}
