@file:OptIn(UnstableApi::class)

package com.example.montageyt.export

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.montageyt.MediaKind
import com.example.montageyt.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

/**
 * Pipeline d'export :
 *  1. génériques -> images 1920x1080 ; photos -> JPEG réduits ;
 *  2. piste audio maîtresse (musique + voix des interviews + fondus) -> WAV ;
 *  3. Media3 Transformer : séquence vidéo (sans audio d'origine) + séquence audio (WAV) -> MP4 H.264 + AAC ;
 *  4. copie dans la galerie (MediaStore, Movies/MontageYT).
 */
class ExportManager(private val context: Context) {

    data class Result(val uri: Uri, val displayName: String)

    private enum class Kind { CARD, PHOTO, ILLUSTRATION, INTERVIEW }
    private class Part(val kind: Kind, val uri: Uri, val durationMs: Long)

    companion object {
        const val W = 1920
        const val H = 1080
        const val FPS = 30
        const val CARD_MS = 5_000L
        const val PHOTO_MS = 4_000L
        const val VIDEO_BITRATE = 10_000_000
        const val AUDIO_BITRATE = 192_000
    }

    suspend fun export(project: Project, onProgress: (Float, String) -> Unit): Result =
        withContext(Dispatchers.IO) {
            val work = File(context.cacheDir, "export_work")
            work.deleteRecursively()
            work.mkdirs()
            try {
                // ---- 1. Préparation ----
                onProgress(0.01f, "Création des génériques")
                val introFile = File(work, "intro.jpg")
                val outroFile = File(work, "outro.jpg")
                CardRenderer.render(context, project.intro, introFile, W, H)
                CardRenderer.render(context, project.outro, outroFile, W, H)

                val parts = ArrayList<Part>()
                parts += Part(Kind.CARD, Uri.fromFile(introFile), CARD_MS)
                val n = project.media.size
                project.media.forEachIndexed { i, m ->
                    ensureActive()
                    onProgress(0.02f + 0.08f * i / max(1, n), "Préparation du média ${i + 1}/$n")
                    when (m.kind) {
                        MediaKind.PHOTO -> {
                            val f = File(work, "photo_$i.jpg")
                            PhotoPreparer.prepare(context, m.uri, f)
                            parts += Part(Kind.PHOTO, Uri.fromFile(f), PHOTO_MS)
                        }
                        MediaKind.ILLUSTRATION, MediaKind.INTERVIEW -> {
                            val d = MediaUtils.durationMs(context, m.uri)
                            require(d > 0) { "Vidéo illisible : ${m.name}" }
                            val k = if (m.kind == MediaKind.INTERVIEW) Kind.INTERVIEW else Kind.ILLUSTRATION
                            parts += Part(k, m.uri, d)
                        }
                    }
                }
                parts += Part(Kind.CARD, Uri.fromFile(outroFile), CARD_MS)

                // Contrôle d'espace disque (~ WAV + MP4 temporaire + copie galerie)
                val totalSec = parts.sumOf { it.durationMs } / 1000
                val needed = totalSec * (192_000L + 3_000_000L) + 100_000_000L
                require(context.cacheDir.usableSpace > needed) {
                    "Espace de stockage insuffisant (environ ${needed / 1_000_000} Mo nécessaires)."
                }

                // ---- 2. Audio maître ----
                val wav = File(work, "master.wav")
                val segs = parts.map {
                    MasterAudioMixer.Seg(
                        frames = it.durationMs * PcmReader.OUT_RATE / 1000,
                        voiceUri = if (it.kind == Kind.INTERVIEW) it.uri else null,
                    )
                }
                MasterAudioMixer(context).mix(segs, project.music?.uri, project.musicVolume, wav) {
                    onProgress(0.10f + 0.15f * it, "Montage de l'audio")
                }

                // ---- 3. Composition Media3 ----
                ensureActive()
                val videoItems = parts.map { p -> buildVideoItem(p) }
                val videoSeq = EditedMediaItemSequence.Builder(*videoItems.toTypedArray()).build()
                val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(wav))).build()
                val audioSeq = EditedMediaItemSequence.Builder(audioItem).build()
                val composition = Composition.Builder(videoSeq, audioSeq)
                    .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                    .build()

                val mp4 = File(work, "output.mp4")
                runTransformer(composition, mp4) { p -> onProgress(0.25f + 0.72f * p, "Encodage H.264 / AAC") }

                // ---- 4. Galerie ----
                onProgress(0.98f, "Enregistrement dans la galerie")
                val name = "Montage_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
                val uri = saveToGallery(mp4, name)
                onProgress(1f, "Terminé")
                Result(uri, name)
            } finally {
                work.deleteRecursively()
            }
        }

    private fun presentation() =
        Presentation.createForWidthAndHeight(W, H, Presentation.LAYOUT_SCALE_TO_FIT)

    private fun buildVideoItem(p: Part): EditedMediaItem = when (p.kind) {
        Kind.CARD, Kind.PHOTO -> {
            val mi = MediaItem.Builder().setUri(p.uri).setImageDurationMs(p.durationMs).build()
            EditedMediaItem.Builder(mi)
                .setDurationUs(p.durationMs * 1000)
                .setFrameRate(FPS)
                .setEffects(Effects(emptyList(), listOf<Effect>(presentation())))
                .build()
        }
        Kind.ILLUSTRATION, Kind.INTERVIEW -> {
            val mi = MediaItem.Builder()
                .setUri(p.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setEndPositionMs(p.durationMs).build()
                )
                .build()
            EditedMediaItem.Builder(mi)
                .setRemoveAudio(true) // tout l'audio vient du WAV maître
                .setEffects(
                    Effects(
                        emptyList(),
                        listOf<Effect>(FrameDropEffect.createDefaultFrameDropEffect(FPS.toFloat()), presentation()),
                    )
                )
                .build()
        }
    }

    private suspend fun runTransformer(
        composition: Composition,
        output: File,
        onProgress: (Float) -> Unit,
    ) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<Unit> { cont ->
            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(VIDEO_BITRATE).build())
                .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(AUDIO_BITRATE).build())
                .build()
            val handler = Handler(Looper.getMainLooper())
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                .build()
            transformer.start(composition, output.absolutePath)

            val holder = ProgressHolder()
            val poll = object : Runnable {
                override fun run() {
                    if (!cont.isActive) return
                    if (transformer.getProgress(holder) != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        onProgress(holder.progress / 100f)
                    }
                    handler.postDelayed(this, 300)
                }
            }
            handler.post(poll)
            cont.invokeOnCancellation { handler.post { transformer.cancel() } }
        }
    }

    private fun saveToGallery(src: File, name: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/MontageYT")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Impossible de créer le fichier dans la galerie.")
        try {
            resolver.openOutputStream(uri)!!.use { out -> src.inputStream().use { it.copyTo(out, 1 shl 16) } }
        } catch (e: Throwable) {
            resolver.delete(uri, null, null)
            throw e
        }
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }
}
