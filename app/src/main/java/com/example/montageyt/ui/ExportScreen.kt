package com.example.montageyt.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.montageyt.EditorViewModel
import com.example.montageyt.ExportState
import com.example.montageyt.MediaKind
import kotlin.math.roundToInt

@Composable
fun ExportScreen(vm: EditorViewModel, padding: PaddingValues) {
    val state by vm.export.collectAsStateWithLifecycle()
    val media by vm.media.collectAsStateWithLifecycle()
    val music by vm.music.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val view = LocalView.current
    val running = state is ExportState.Running

    // Garde l'écran allumé pendant l'export (évite la mise en veille / le gel du processus)
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }

    Column(
        Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Export YouTube", style = MaterialTheme.typography.headlineSmall)
        Text(
            "MP4 1920×1080, 30 i/s, H.264 10 Mb/s + AAC 192 kb/s stéréo. " +
                "Enregistré dans Films/MontageYT.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Projet : ${media.count { it.kind == MediaKind.PHOTO }} photo(s), " +
                "${media.count { it.kind == MediaKind.ILLUSTRATION }} illustration(s), " +
                "${media.count { it.kind == MediaKind.INTERVIEW }} interview(s) • " +
                "musique : ${music?.name ?: "aucune"}"
        )

        when (val s = state) {
            is ExportState.Running -> {
                LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                Text("${(s.progress * 100).roundToInt()} % — ${s.step}")
                Text("Gardez l'application ouverte pendant l'export.", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(onClick = { vm.cancelExport() }) { Text("Annuler") }
            }
            is ExportState.Done -> {
                Text("Export terminé : ${s.name}", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val i = Intent(Intent.ACTION_VIEW).setDataAndType(s.uri, "video/mp4")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        try { ctx.startActivity(i) } catch (_: ActivityNotFoundException) { }
                    }) { Text("Ouvrir") }
                    Button(onClick = {
                        val i = Intent(Intent.ACTION_SEND).setType("video/mp4")
                            .putExtra(Intent.EXTRA_STREAM, s.uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        ctx.startActivity(Intent.createChooser(i, "Envoyer vers YouTube…"))
                    }) { Text("Partager") }
                }
                OutlinedButton(onClick = { vm.dismissResult() }) { Text("Nouvel export") }
            }
            is ExportState.Failed -> {
                Text("Échec : ${s.message}", color = MaterialTheme.colorScheme.error)
                Button(onClick = { vm.startExport() }) { Text("Réessayer") }
            }
            ExportState.Idle -> {
                Button(onClick = { vm.startExport() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Exporter en MP4")
                }
            }
        }
    }
}
