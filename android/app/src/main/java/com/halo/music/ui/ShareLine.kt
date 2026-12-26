package com.halo.music.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.halo.music.library.Song
import java.io.File

/** Draws one line of a song as a story-sized picture and offers it to other apps. */
fun shareLine(context: Context, song: Song, line: String, translation: String?) {
    val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 1080f, 1920f, 0xFF5B0E2D.toInt(), 0xFF120A2E.toInt(), Shader.TileMode.CLAMP) })
    fun block(text: String, size: Float, color: Int, bold: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).let { p ->
        p.textSize = size; p.color = color; p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        StaticLayout.Builder.obtain(text, 0, text.length, p, 900).build()
    }
    val parts = listOfNotNull(
        block(line, 72f, -1, true),
        translation?.takeIf { it.isNotBlank() }?.let { block(it, 48f, 0xCCFFFFFF.toInt(), false) },
        block("${song.title}\n${song.artist}", 36f, 0x99FFFFFF.toInt(), false),
    )
    var y = (1920 - parts.sumOf { it.height + 70 }) / 2f
    parts.forEach { layout ->
        canvas.save(); canvas.translate(90f, y); layout.draw(canvas); canvas.restore()
        y += layout.height + 70
    }
    val file = File(File(context.cacheDir, "share").apply { mkdirs() }, "line.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri("", uri)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
