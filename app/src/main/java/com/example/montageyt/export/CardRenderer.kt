package com.example.montageyt.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.montageyt.CardInfo
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/** Dessine un générique (fond dégradé, logo, 4 lignes de texte centrées) en image 1920x1080. */
object CardRenderer {

    fun render(context: Context, info: CardInfo, outFile: File, w: Int = 1920, h: Int = 1080) {
        val bmp = draw(context, info, w, h)
        try {
            FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        } finally {
            bmp.recycle()
        }
    }

    fun draw(context: Context, info: CardInfo, w: Int = 1920, h: Int = 1080): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), 0xFF0F172A.toInt(), 0xFF1E3A5F.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val maxTextWidth = (w * 0.8f).toInt()
        fun layout(text: String, size: Float, bold: Boolean, color: Int): StaticLayout? {
            val t = text.trim()
            if (t.isEmpty()) return null
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                this.color = color
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            return StaticLayout.Builder.obtain(t, 0, t.length, p, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        }

        val logo = info.logo?.let { loadLogo(context, it, 600, 280) }
        val blocks = listOfNotNull(
            layout(info.title, 92f, true, 0xFFFFFFFF.toInt()),
            layout(info.subtitle, 56f, false, 0xFFD6DEEA.toInt()),
            layout(info.line3, 44f, false, 0xFFB8C4D4.toInt()),
            layout(info.line4, 40f, false, 0xFFB8C4D4.toInt()),
        )
        val gap = 36f
        val logoGap = if (logo != null && blocks.isNotEmpty()) 60f else 0f
        val total = (logo?.height ?: 0) + logoGap +
            blocks.sumOf { it.height } + gap * (blocks.size - 1).coerceAtLeast(0)
        var y = (h - total) / 2f
        if (logo != null) {
            c.drawBitmap(logo, (w - logo.width) / 2f, y, null)
            y += logo.height + logoGap
        }
        for (b in blocks) {
            c.save()
            c.translate((w - b.width) / 2f, y)
            b.draw(c)
            c.restore()
            y += b.height + gap
        }
        logo?.recycle()
        return bmp
    }

    private fun loadLogo(ctx: Context, uri: Uri, maxW: Int, maxH: Int): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, inf, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val s = min(maxW.toFloat() / inf.size.width, maxH.toFloat() / inf.size.height).coerceAtMost(1f)
            dec.setTargetSize((inf.size.width * s).toInt().coerceAtLeast(1), (inf.size.height * s).toInt().coerceAtLeast(1))
        }
    } catch (_: Exception) {
        null
    }
}
