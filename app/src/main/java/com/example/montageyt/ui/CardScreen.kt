package com.example.montageyt.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.montageyt.CardInfo
import com.example.montageyt.export.CardRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CardScreen(
    title: String,
    labels: List<String>,
    info: CardInfo,
    onChange: ((CardInfo) -> CardInfo) -> Unit,
    padding: PaddingValues,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onChange { it.copy(logo = uri) }
    }

    Column(
        Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text("Écran de 5 secondes. Laissez un champ vide pour l'ignorer.", style = MaterialTheme.typography.bodyMedium)

        OutlinedTextField(info.title, { v -> onChange { it.copy(title = v) } }, Modifier.fillMaxWidth(), label = { Text(labels[0]) })
        OutlinedTextField(info.subtitle, { v -> onChange { it.copy(subtitle = v) } }, Modifier.fillMaxWidth(), label = { Text(labels[1]) })
        OutlinedTextField(info.line3, { v -> onChange { it.copy(line3 = v) } }, Modifier.fillMaxWidth(), label = { Text(labels[2]) })
        OutlinedTextField(info.line4, { v -> onChange { it.copy(line4 = v) } }, Modifier.fillMaxWidth(), label = { Text(labels[3]) })

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text(if (info.logo == null) "Choisir un logo" else "Changer le logo") }
            if (info.logo != null) {
                Thumb(info.logo, Modifier.size(48.dp))
                OutlinedButton(onClick = { onChange { it.copy(logo = null) } }) { Text("Retirer") }
            }
        }

        OutlinedButton(onClick = {
            scope.launch {
                preview = withContext(Dispatchers.IO) { CardRenderer.draw(ctx, info).asImageBitmap() }
            }
        }) { Text("Aperçu") }

        preview?.let {
            Image(it, "Aperçu du générique", Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        }
    }
}
