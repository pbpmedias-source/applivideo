package com.example.montageyt

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.montageyt.export.ExportManager
import com.example.montageyt.export.MediaUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class EditorViewModel(app: Application) : AndroidViewModel(app) {

    private var nextId = 1L

    private val _media = MutableStateFlow<List<MediaEntry>>(emptyList())
    val media: StateFlow<List<MediaEntry>> = _media.asStateFlow()

    private val _intro = MutableStateFlow(
        CardInfo(
            title = "Titre de la vidéo",
            subtitle = "Sous-titre",
            line3 = "Auteur : Votre nom",
            line4 = SimpleDateFormat("d MMMM yyyy", Locale.FRANCE).format(Date()),
        )
    )
    val intro: StateFlow<CardInfo> = _intro.asStateFlow()

    private val _outro = MutableStateFlow(
        CardInfo(title = "Merci d'avoir regardé !", subtitle = "Abonnez-vous pour ne rien manquer")
    )
    val outro: StateFlow<CardInfo> = _outro.asStateFlow()

    private val _music = MutableStateFlow<MusicInfo?>(null)
    val music: StateFlow<MusicInfo?> = _music.asStateFlow()

    private val _musicVolume = MutableStateFlow(0.5f)
    val musicVolume: StateFlow<Float> = _musicVolume.asStateFlow()

    private val _export = MutableStateFlow<ExportState>(ExportState.Idle)
    val export: StateFlow<ExportState> = _export.asStateFlow()

    private var exportJob: Job? = null

    // ---------- Médias ----------
    fun addMedia(uris: List<Uri>) {
        val ctx = getApplication<Application>()
        val added = uris.map { uri ->
            val type = ctx.contentResolver.getType(uri).orEmpty()
            val kind = if (type.startsWith("video")) MediaKind.ILLUSTRATION else MediaKind.PHOTO
            MediaEntry(nextId++, uri, kind, MediaUtils.displayName(ctx, uri))
        }
        _media.update { it + added }
    }

    fun move(id: Long, delta: Int) = _media.update { list ->
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) list
        else list.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
    }

    fun remove(id: Long) = _media.update { l -> l.filterNot { it.id == id } }

    fun setKind(id: Long, kind: MediaKind) =
        _media.update { l -> l.map { if (it.id == id) it.copy(kind = kind) else it } }

    // ---------- Génériques ----------
    fun updateIntro(f: (CardInfo) -> CardInfo) = _intro.update(f)
    fun updateOutro(f: (CardInfo) -> CardInfo) = _outro.update(f)

    // ---------- Musique ----------
    fun setMusic(uri: Uri?) {
        if (uri == null) { _music.value = null; return }
        val ctx = getApplication<Application>()
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) { }
        _music.value = MusicInfo(uri, MediaUtils.displayName(ctx, uri))
    }

    fun setMusicVolume(v: Float) { _musicVolume.value = v }

    // ---------- Export ----------
    fun startExport() {
        if (_export.value is ExportState.Running) return
        val project = Project(_media.value, _intro.value, _outro.value, _music.value, _musicVolume.value)
        _export.value = ExportState.Running(0f, "Démarrage…")
        exportJob = viewModelScope.launch {
            try {
                val r = ExportManager(getApplication()).export(project) { p, step ->
                    _export.value = ExportState.Running(p.coerceIn(0f, 1f), step)
                }
                _export.value = ExportState.Done(r.uri, r.displayName)
            } catch (e: CancellationException) {
                _export.value = ExportState.Idle
                throw e
            } catch (e: Throwable) {
                Log.e("MontageYT", "Export échoué", e)
                _export.value = ExportState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun cancelExport() { exportJob?.cancel() }
    fun dismissResult() { if (_export.value !is ExportState.Running) _export.value = ExportState.Idle }
}
