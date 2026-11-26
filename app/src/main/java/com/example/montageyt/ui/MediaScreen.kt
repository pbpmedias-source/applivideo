package com.example.montageyt.ui

import android.net.Uri
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.montageyt.EditorViewModel
import com.example.montageyt.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MediaScreen(vm: EditorViewModel, padding: PaddingValues) {
    val media by vm.media.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) vm.addMedia(uris)
    }
    Column(Modifier.padding(padding).padding(16.dp).fillMaxSize()) {
        Text("Médias", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Ordre de lecture entre les deux génériques. Les photos durent 4 s. " +
                "Une vidéo est une « illustration » (musique conservée) ou une « interview » (musique coupée).",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Button(onClick = {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        }) { Text("Ajouter photos / vidéos") }

        if (media.isEmpty()) {
            Text("Aucun média pour l'instant.", modifier = Modifier.padding(top = 24.dp))
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 12.dp),
        ) {
            itemsIndexed(media, key = { _, m -> m.id }) { index, m ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}", modifier = Modifier.padding(end = 8.dp))
                        Thumb(m.uri)
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(m.name, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                            if (m.kind == MediaKind.PHOTO) {
                                Text("Photo • 4 s", style = MaterialTheme.typography.labelMedium)
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = m.kind == MediaKind.ILLUSTRATION,
                                        onClick = { vm.setKind(m.id, MediaKind.ILLUSTRATION) },
                                        label = { Text("Illustration") },
                                    )
                                    FilterChip(
                                        selected = m.kind == MediaKind.INTERVIEW,
                                        onClick = { vm.setKind(m.id, MediaKind.INTERVIEW) },
                                        label = { Text("Interview") },
                                    )
                                }
                            }
                        }
                        Column {
                            IconButton(onClick = { vm.move(m.id, -1) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.KeyboardArrowUp, "Monter")
                            }
                            IconButton(onClick = { vm.move(m.id, +1) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.KeyboardArrowDown, "Descendre")
                            }
                        }
                        IconButton(onClick = { vm.remove(m.id) }) { Icon(Icons.Default.Delete, "Supprimer") }
                    }
                }
            }
        }
    }
}

@Composable
fun Thumb(uri: Uri, modifier: Modifier = Modifier.size(64.dp)) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            try {
                ctx.contentResolver.loadThumbnail(uri, Size(192, 192), null).asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
    }
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
