package moe.susil.sonora.ui.soundprint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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
import java.text.NumberFormat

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
        canvas.textBlock("Sonora", 172f, 88f, 430, 51f, paper, bold = true, center = false)
        canvas.textBlock(context.getString(R.string.soundprint_signature_label), 100f, 192f, 880, 39f, secondary)
        canvas.textBlock(model.displayName, 90f, 254f, 900, 90f, paper, bold = true, maxLines = 2)

        val stats = model.stats
        val waveCenter = if (stats == null) 740f else 647f
        val waveHeight = if (stats == null) 465f else 350f
        drawWaveform(canvas, model.waveform, waveCenter, waveHeight, paper, secondary)

        if (stats != null) {
            val locale = context.resources.configuration.locales[0]
            val numbers = NumberFormat.getIntegerInstance(locale)
            paint.color = border
            paint.strokeWidth = 2f
            canvas.drawLine(105f, 866f, 975f, 866f, paint)
            val highlights = listOfNotNull(
                stats.topArtist?.let { context.getString(R.string.top_artist) to it },
                stats.topGenre?.let { context.getString(R.string.top_genre) to it },
            )
            highlights.forEachIndexed { index, (label, value) ->
                val x = if (highlights.size == 1) 105f else 105f + index * 450f
                val width = if (highlights.size == 1) 870 else 420
                canvas.textBlock(label, x, 897f, width, 33f, secondary)
                canvas.textBlock(value, x, 942f, width, 47f, paper, bold = true, maxLines = 2)
            }
            val valueTop = if (highlights.isEmpty()) 948f else 1061f
            val minutes = if (stats.hasPartialMinute) context.getString(R.string.soundprint_card_under_minute)
                else numbers.format(stats.minutesListened)
            canvas.textBlock(minutes, 100f, valueTop, 430, 65f, paper, bold = true)
            canvas.textBlock(context.getString(R.string.soundprint_card_minutes), 100f, valueTop + 76f, 430, 33f, secondary)
            canvas.textBlock(numbers.format(stats.totalPlays), 550f, valueTop, 430, 65f, paper, bold = true)
            canvas.textBlock(context.getString(R.string.soundprint_card_plays), 550f, valueTop + 76f, 430, 33f, secondary)
            canvas.textBlock(context.getString(R.string.soundprint_card_period_source, stats.period.localizedChip(context)), 100f, 1219f, 880, 30f, secondary)
        }
        bitmap
    } catch (error: Exception) {
        bitmap.recycle()
        throw error
    }
}

private fun drawWaveform(canvas: Canvas, samples: List<Float>, centerY: Float, height: Float, primary: Int, secondary: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    val cx = SOUNDPRINT_CARD_WIDTH / 2f
    val radius = height * 0.42f
    paint.strokeWidth = 2f
    paint.color = 0x2FFFFFFF
    canvas.drawCircle(cx, centerY, radius, paint)
    paint.color = 0x3AFFFFFF
    canvas.drawCircle(cx, centerY, radius * 0.79f, paint)
    val width = 854f
    val spacing = width / (samples.size + 1)
    val left = cx - width / 2f
    paint.strokeWidth = spacing * 0.46f
    samples.forEachIndexed { index, level ->
        val fraction = index.toFloat() / samples.lastIndex
        paint.color = androidx.core.graphics.ColorUtils.blendARGB(primary, secondary, fraction)
        val x = left + spacing * (index + 1)
        val length = level * height * 0.43f
        canvas.drawLine(x, centerY - length, x, centerY + length, paint)
    }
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
