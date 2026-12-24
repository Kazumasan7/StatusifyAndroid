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
        accentColorInt: Int
    ) {
        val size = 1080
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val darkBg = Color.rgb(14, 14, 20)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                intArrayOf(accentColorInt, darkBg),
                floatArrayOf(0f, 0.85f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        // Subtle card overlay
        val cardRect = RectF(64f, 64f, size - 64f, size - 64f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(145, 16, 16, 22) }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

        // Header: cover + song info
        val artRect = RectF(124f, 128f, 264f, 268f)
        if (coverBitmap != null) {
            val path = Path().apply { addRoundRect(artRect, 24f, 24f, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(path)
            canvas.drawBitmap(coverBitmap, null, artRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            val artBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColorInt }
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
        canvas.drawText(title.take(28), 300f, 188f, titlePaint)
        canvas.drawText(artist.take(32), 300f, 238f, artistPaint)

        // Lyric text block
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (lyric.length > 70) 58f else 72f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val layout = StaticLayout.Builder.obtain(lyric, 0, lyric.length, textPaint, size - 256)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(14f, 1.0f)
            .build()
        val textTop = ((size - layout.height) / 2f).coerceAtLeast(320f)
        canvas.save()
        canvas.translate(128f, textTop)
        layout.draw(canvas)
        canvas.restore()

        // Footer branding
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 255, 255, 255)
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Statusify Android", 128f, size - 122f, footerPaint)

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
