package com.example.montageyt

import android.net.Uri

enum class MediaKind { PHOTO, ILLUSTRATION, INTERVIEW }

data class MediaEntry(val id: Long, val uri: Uri, val kind: MediaKind, val name: String)

/** Contenu d'un générique : 4 lignes de texte libre + logo optionnel. */
data class CardInfo(
    val title: String = "",
    val subtitle: String = "",
    val line3: String = "",
    val line4: String = "",
    val logo: Uri? = null,
)

data class MusicInfo(val uri: Uri, val name: String)

data class Project(
    val media: List<MediaEntry>,
    val intro: CardInfo,
    val outro: CardInfo,
    val music: MusicInfo?,
    val musicVolume: Float,
)

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val progress: Float, val step: String) : ExportState
    data class Done(val uri: Uri, val name: String) : ExportState
    data class Failed(val message: String) : ExportState
}
