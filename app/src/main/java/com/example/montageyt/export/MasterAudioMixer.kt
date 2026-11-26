package com.example.montageyt.export

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Construit la piste audio complète du film dans un WAV (48 kHz, stéréo, 16 bits), en flux :
 *  - segments « illustration » (génériques, photos, vidéos d'illustration) : musique de fond ;
 *  - segments « interview » : voix de la vidéo seule, musique à zéro ;
 *  - fondus doux (courbe smoothstep, 700 ms) au début et à la fin de chaque plage musicale :
 *    la musique s'éteint avant l'interview et revient après (elle reprend là où elle s'était arrêtée).
 */
class MasterAudioMixer(private val context: Context) {

    /** frames = durée du segment en trames audio ; voiceUri != null ⇒ segment d'interview. */
    class Seg(val frames: Long, val voiceUri: Uri?)

    companion object {
        private const val RATE = PcmReader.OUT_RATE
        private const val CHUNK = 16384
        const val FADE_MS = 700L
    }

    private class LoopingReader(private val ctx: Context, private val uri: Uri) {
        private var reader = PcmReader(ctx, uri)
        init { require(reader.hasAudio) { "Le fichier de musique ne contient pas de piste audio." } }

        fun read(out: ShortArray, n: Int): Int {
            var got = 0
            var empty = 0
            while (got < n) {
                val r = reader.read(out, got, n - got)
                got += r
                if (got < n) {
                    if (r == 0) { if (++empty >= 2) return got } else empty = 0
                    reader.close()
                    reader = PcmReader(ctx, uri)
                }
            }
            return got
        }

        fun close() = reader.close()
    }

    suspend fun mix(
        segs: List<Seg>,
        musicUri: Uri?,
        musicVolume: Float,
        outFile: File,
        onProgress: (Float) -> Unit,
    ) {
        val n = segs.size
        val starts = LongArray(n)
        var acc = 0L
        segs.forEachIndexed { i, s -> starts[i] = acc; acc += s.frames }
        val total = acc

        // Plages musicales contiguës (entre deux interviews)
        val runStart = LongArray(n)
        val runEnd = LongArray(n)
        var i = 0
        while (i < n) {
            if (segs[i].voiceUri != null) { i++; continue }
            var j = i
            while (j + 1 < n && segs[j + 1].voiceUri == null) j++
            val rs = starts[i]
            val re = starts[j] + segs[j].frames
            for (k in i..j) { runStart[k] = rs; runEnd[k] = re }
            i = j + 1
        }
        val fade = FADE_MS * RATE / 1000

        val music = musicUri?.let { LoopingReader(context, it) }
        val mbuf = ShortArray(CHUNK * 2)
        val vbuf = ShortArray(CHUNK * 2)
        val bb = ByteBuffer.allocate(CHUNK * 4).order(ByteOrder.LITTLE_ENDIAN)
        var written = 0L

        try {
            BufferedOutputStream(FileOutputStream(outFile), 1 shl 16).use { out ->
                out.write(wavHeader(total * 4))
                for ((idx, seg) in segs.withIndex()) {
                    val voice = seg.voiceUri?.let { PcmReader(context, it) }
                    try {
                        var done = 0L
                        while (done < seg.frames) {
                            currentCoroutineContext().ensureActive()
                            val len = min(CHUNK.toLong(), seg.frames - done).toInt()
                            bb.clear()
                            if (voice != null) {
                                val got = voice.read(vbuf, 0, len)
                                for (k in 0 until len * 2) bb.putShort(if (k < got * 2) vbuf[k] else 0)
                            } else {
                                val got = music?.read(mbuf, len) ?: 0
                                for (f in 0 until len) {
                                    if (f < got) {
                                        val g = fadeGain(starts[idx] + done + f, runStart[idx], runEnd[idx], fade) * musicVolume
                                        bb.putShort((mbuf[2 * f] * g).toInt().toShort())
                                        bb.putShort((mbuf[2 * f + 1] * g).toInt().toShort())
                                    } else {
                                        bb.putShort(0); bb.putShort(0)
                                    }
                                }
                            }
                            out.write(bb.array(), 0, len * 4)
                            done += len
                            written += len
                            onProgress(written.toFloat() / total)
                        }
                    } finally {
                        voice?.close()
                    }
                }
            }
        } finally {
            music?.close()
        }
    }

    /** 0..1 : rampe lissée selon la distance au bord le plus proche de la plage musicale. */
    private fun fadeGain(f: Long, runStart: Long, runEnd: Long, fade: Long): Float {
        val d = min(f - runStart, runEnd - 1 - f).toFloat() / fade
        val x = d.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun wavHeader(dataBytes: Long): ByteArray =
        ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt((36 + dataBytes).toInt())
            put("WAVE".toByteArray()); put("fmt ".toByteArray()); putInt(16)
            putShort(1); putShort(2); putInt(RATE); putInt(RATE * 4); putShort(4); putShort(16)
            put("data".toByteArray()); putInt(dataBytes.toInt())
        }.array()
}
