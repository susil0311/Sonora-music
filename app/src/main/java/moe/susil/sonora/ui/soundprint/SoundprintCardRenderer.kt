package moe.susil.sonora.ui.soundprint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.susil.sonora.R
import moe.susil.sonora.ui.replay.localizedChip

internal const val SOUNDPRINT_CARD_WIDTH = 1080
internal const val SOUNDPRINT_CARD_HEIGHT = 1350

/**
 * A deterministic, offline poster. The preview and share actions use this same bitmap;
 * it never contains a screenshot, account identifier, or music service credentials.
 */
internal suspend fun renderSoundprintCard(
    context: Context,
    model: SoundprintCardModel,
): Bitmap = withContext(Dispatchers.Default) {
    val bitmap = Bitmap.createBitmap(SOUNDPRINT_CARD_WIDTH, SOUNDPRINT_CARD_HEIGHT, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bitmap)
        val background = 0xFF111113.toInt()
        val paper = 0xFFF5F3EF.toInt()
        val secondary = 0xFFB9B7B4.toInt()
        val border = 0xFF38383B.toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(background)
        paint.color = border
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        canvas.drawRoundRect(46f, 46f, 1034f, 1304f, 40f, 40f, paint)
        paint.style = Paint.Style.FILL

        // The same Sonora mark used in the Android app, tinted for the monochrome card.
        ContextCompat.getDrawable(context, R.drawable.ic_sonora_logo)?.mutate()?.let { mark ->
            mark.setTint(paper)
            mark.setBounds(84, 84, 151, 151)
            mark.draw(canvas)
        }
        val palette = echoPalette(model.waveform)
        canvas.textBlock("Sonora Echo", 172f, 91f, 710, 48f, paper, bold = true, center = false)
        canvas.textBlock(model.displayName, 90f, 225f, 900, 65f, paper, bold = true, maxLines = 2)

        val stats = model.stats
        drawEcho(canvas, model.waveform, centerY = 650f, radius = 270f)
        canvas.textBlock(context.getString(model.persona.title), 90f, 928f, 900, 72f, paper, bold = true)
        canvas.textBlock(context.getString(model.persona.explanation), 120f, 1020f, 840, 35f, secondary, maxLines = 2)

        if (stats != null) {
            val highlights = listOfNotNull(
                stats.topArtist?.let { context.getString(R.string.top_artist) to it },
                stats.topGenre?.let { context.getString(R.string.top_genre) to it },
            )
            highlights.forEachIndexed { index, (label, value) ->
                val x = if (highlights.size == 1) 100f else 100f + index * 450f
                val width = if (highlights.size == 1) 880 else 430
                canvas.textBlock(label, x, 1135f, width, 29f, secondary)
                canvas.textBlock(value, x, 1173f, width, 36f, palette.light, bold = true)
            }
            canvas.textBlock(context.getString(R.string.soundprint_card_period_source, stats.period.localizedChip(context)), 100f, 1255f, 880, 26f, secondary)
        } else {
            canvas.textBlock(context.getString(R.string.echo_tagline), 100f, 1199f, 880, 35f, palette.light)
        }
        bitmap
    } catch (error: Exception) {
        bitmap.recycle()
        throw error
    }
}

private fun drawEcho(canvas: Canvas, samples: List<Float>, centerY: Float, radius: Float) {
    val cx = SOUNDPRINT_CARD_WIDTH / 2f
    val palette = echoPalette(samples)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = RadialGradient(cx, centerY, radius, intArrayOf(0xFF201820.toInt(), 0xFF17121C.toInt(), 0x0017121C), null, Shader.TileMode.CLAMP)
    canvas.drawCircle(cx, centerY, radius, paint)
    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeJoin = Paint.Join.ROUND
    paint.strokeWidth = 2.6f
    for (ring in 0 until ECHO_RINGS) {
        val path = Path()
        for (segment in 0..ECHO_SEGMENTS) {
            val point = echoPoint(samples, ring, segment)
            val x = cx + point.x * radius
            val y = centerY + point.y * radius
            if (segment == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        paint.color = androidx.core.graphics.ColorUtils.blendARGB(palette.deep, palette.light, ring.toFloat() / (ECHO_RINGS - 1))
        canvas.drawPath(path, paint)
    }
    paint.style = Paint.Style.FILL
    paint.color = palette.accent
    canvas.drawCircle(cx, centerY, radius * .022f, paint)
}

/** Use Android's text layout for Unicode, RTL, and safe truncation of long names. */
private fun Canvas.textBlock(
    text: String,
    x: Float,
    y: Float,
    width: Int,
    size: Float,
    color: Int,
    bold: Boolean = false,
    center: Boolean = true,
    maxLines: Int = 1,
) {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
        .setIncludePad(false)
        .setMaxLines(maxLines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .setEllipsizedWidth(width)
        .build()
    save()
    translate(x, y)
    layout.draw(this)
    restore()
}
