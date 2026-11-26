package com.example.montageyt.export

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.Closeable
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.max

/**
 * Décode la première piste audio d'un fichier (musique ou vidéo) en PCM 16 bits stéréo 48 kHz,
 * à la demande (flux, jamais le fichier entier en mémoire). Rééchantillonnage linéaire.
 */
class PcmReader(context: Context, uri: Uri) : Closeable {
    companion object { const val OUT_RATE = 48_000 }

    private val extractor = MediaExtractor()
    private var codec: MediaCodec? = null
    var hasAudio = false
        private set
    private var inRate = OUT_RATE
    private var inChannels = 2
    private var inputDone = false
    private var outputDone = false
    private val info = MediaCodec.BufferInfo()
    private var buf = ShortArray(16384 * 2)
    private var bufFrames = 0
    private var pos = 0.0

    init {
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    inRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    inChannels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    val c = MediaCodec.createDecoderByType(mime)
                    c.configure(f, null, null, 0)
                    c.start()
                    codec = c
                    hasAudio = true
                    break
                }
            }
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    /** Écrit jusqu'à [maxFrames] trames stéréo dans [out] à partir de [outOffsetFrames]. Retourne le nombre écrit (< demandé ⇒ fin du flux). */
    fun read(out: ShortArray, outOffsetFrames: Int, maxFrames: Int): Int {
        if (!hasAudio) return 0
        var produced = 0
        while (produced < maxFrames) {
            val step = inRate.toDouble() / OUT_RATE
            val i = pos.toInt()
            if (i + 1 >= bufFrames) {
                if (i > 0) {
                    System.arraycopy(buf, i * 2, buf, 0, (bufFrames - i) * 2)
                    bufFrames -= i
                    pos -= i
                }
                if (!fill()) break
                continue
            }
            val frac = (pos - i).toFloat()
            val l0 = buf[2 * i].toInt()
            val r0 = buf[2 * i + 1].toInt()
            val l1 = buf[2 * i + 2].toInt()
            val r1 = buf[2 * i + 3].toInt()
            val o = 2 * (outOffsetFrames + produced)
            out[o] = (l0 + (l1 - l0) * frac).toInt().toShort()
            out[o + 1] = (r0 + (r1 - r0) * frac).toInt().toShort()
            produced++
            pos += step
        }
        return produced
    }

    /** Décode un bloc et l'ajoute au tampon. false = plus rien à lire. */
    private fun fill(): Boolean {
        val c = codec ?: return false
        while (true) {
            if (outputDone) return false
            if (!inputDone) {
                val idx = c.dequeueInputBuffer(0)
                if (idx >= 0) {
                    val ib = c.getInputBuffer(idx)!!
                    val n = extractor.readSampleData(ib, 0)
                    if (n < 0) {
                        c.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        c.queueInputBuffer(idx, 0, n, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val oi = c.dequeueOutputBuffer(info, 10_000)
            when {
                oi >= 0 -> {
                    val ob = c.getOutputBuffer(oi)!!
                    ob.position(info.offset)
                    ob.limit(info.offset + info.size)
                    val appended = append(ob.order(ByteOrder.nativeOrder()).asShortBuffer())
                    c.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    if (appended > 0) return true
                }
                oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val f = c.outputFormat
                    inChannels = max(1, f.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                    inRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                }
            }
        }
    }

    private fun append(sb: ShortBuffer): Int {
        val ch = inChannels
        val n = sb.remaining()
        val tmp = ShortArray(n)
        sb.get(tmp)
        val frames = n / ch
        if ((bufFrames + frames) * 2 > buf.size) buf = buf.copyOf(max(buf.size * 2, (bufFrames + frames) * 2))
        var o = bufFrames * 2
        for (f in 0 until frames) {
            val l = tmp[f * ch]
            val r = if (ch >= 2) tmp[f * ch + 1] else l
            buf[o++] = l
            buf[o++] = r
        }
        bufFrames += frames
        return frames
    }

    override fun close() {
        try { codec?.stop() } catch (_: Exception) { }
        try { codec?.release() } catch (_: Exception) { }
        codec = null
        try { extractor.release() } catch (_: Exception) { }
    }
}
