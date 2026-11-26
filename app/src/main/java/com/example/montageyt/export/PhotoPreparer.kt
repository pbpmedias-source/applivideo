package com.example.montageyt.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Réduit chaque photo à 1920 px max (orientation EXIF appliquée) avant l'export :
 * une photo 50 Mpx n'est jamais décodée en pleine taille par le pipeline vidéo.
 */
object PhotoPreparer {
    fun prepare(context: Context, uri: Uri, out: File, maxDim: Int = 1920) {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { dec, info, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val s = maxDim.toFloat() / max(w, h)
            if (s < 1f) dec.setTargetSize((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1))
        }
        try {
            FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        } finally {
            bmp.recycle()
        }
    }
}
