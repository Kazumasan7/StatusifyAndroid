package com.statusify.android

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object LyricCardGenerator {
    fun shareLyricCard(
        context: Context,
        lyric: String,
        title: String,
        artist: String,
        coverBitmap: Bitmap?,
        accentColorInt: Int,
        storyFormat: Boolean = false,
        bgMode: String = "cover"
    ) {
        val w = 1080
        val h = if (storyFormat) 1920 else 1080
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val topColor = when (bgMode) {
            "amoled" -> Color.rgb(6, 6, 8)
            "crimson" -> Color.rgb(138, 18, 36)
            else -> accentColorInt
        }
        val darkBg = when (bgMode) {
            "amoled" -> Color.BLACK
            "crimson" -> Color.rgb(18, 6, 10)
            else -> Color.rgb(14, 14, 20)
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(topColor, darkBg),
                floatArrayOf(0f, 0.85f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val padY = if (storyFormat) 180f else 64f
        val cardRect = RectF(64f, padY, w - 64f, h - padY)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (bgMode == "amoled") Color.argb(230, 14, 14, 18) else Color.argb(145, 16, 16, 22)
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

        val artTop = padY + 64f
        val artRect = RectF(124f, artTop, 264f, artTop + 140f)
        if (coverBitmap != null) {
            val path = Path().apply { addRoundRect(artRect, 24f, 24f, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(path)
            canvas.drawBitmap(coverBitmap, null, artRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            val artBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = topColor }
            canvas.drawRoundRect(artRect, 24f, 24f, artBg)
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 220, 220, 232)
            textSize = 34f
        }
        canvas.drawText(title.take(28), 300f, artTop + 60f, titlePaint)
        canvas.drawText(artist.take(32), 300f, artTop + 110f, artistPaint)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (lyric.length > 70) 58f else if (storyFormat) 82f else 72f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val layout = StaticLayout.Builder.obtain(lyric, 0, lyric.length, textPaint, w - 256)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(16f, 1.0f)
            .build()
        val textTop = ((h - layout.height) / 2f).coerceAtLeast(artTop + 200f)
        canvas.save()
        canvas.translate(128f, textTop)
        layout.draw(canvas)
        canvas.restore()

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 255, 255, 255)
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Statusify Android", 128f, h - padY - 58f, footerPaint)

        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        val file = File(dir, "statusify_lyric_card.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(share, "Share Lyric Card"))
    }
}
