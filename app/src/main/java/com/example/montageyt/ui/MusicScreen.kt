package com.example.montageyt.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.montageyt.EditorViewModel
import kotlin.math.roundToInt

@Composable
fun MusicScreen(vm: EditorViewModel, padding: PaddingValues) {
    val music by vm.music.collectAsStateWithLifecycle()
    val volume by vm.musicVolume.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.setMusic(uri)
    }
    Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Musique de fond", style = MaterialTheme.typography.headlineSmall)
        Text(
            "La musique accompagne les génériques, les photos et les vidéos d'illustration. " +
                "Elle s'éteint en fondu (0,7 s) avant chaque interview, la voix reste seule, " +
                "puis la musique revient en fondu après et reprend là où elle s'était arrêtée. " +
                "Elle boucle si elle est plus courte que le film.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = { picker.launch(arrayOf("audio/*")) }) {
            Text(if (music == null) "Importer une musique" else "Changer de musique")
        }
        music?.let {
            Text("Fichier : ${it.name}")
            OutlinedButton(onClick = { vm.setMusic(null) }) { Text("Retirer la musique") }
        }
        Text("Volume de la musique : ${(volume * 100).roundToInt()} %")
        Slider(value = volume, onValueChange = vm::setMusicVolume, valueRange = 0f..1f)
    }
}
