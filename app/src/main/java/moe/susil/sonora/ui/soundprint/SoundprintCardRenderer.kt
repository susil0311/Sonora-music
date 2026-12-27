package moe.susil.sonora.ui.soundprint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Color
import android.graphics.Path
import moe.susil.sonora.data.MusicTaste
import moe.susil.sonora.ui.onboarding.soundprintSamples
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

internal const val SOUNDPRINT_CARD_WIDTH = 1512
internal const val SOUNDPRINT_CARD_HEIGHT = 800
internal const val AURA_ASPECT = 1.89f

/** Choices tint the local artwork. Never put account or channel identifiers on the card. */
internal fun auraSamples(base: List<Float>, taste: MusicTaste): List<Float> {
    if (taste.isEmpty) return base
    val seed = taste.languages.map { it.name }.sorted().joinToString("|") + "/" +
        taste.artists.map { it.id }.sorted().joinToString("|")
    val tint = soundprintSamples(seed)
    return base.mapIndexed { i, sample -> .62f * sample + .38f * tint[i] }
}

internal suspend fun renderSoundprintCard(context: Context, model: SoundprintCardModel): Bitmap =
    withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(SOUNDPRINT_CARD_WIDTH, SOUNDPRINT_CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val stats = model.stats
            val details = listOfNotNull(stats?.topArtist, stats?.topGenre).joinToString("  /  ")
            val edition = stats?.let {
                context.getString(R.string.soundprint_card_period_source, it.period.localizedChip(context))
            } ?: context.getString(R.string.echo_tagline)
            drawAuraPlate(canvas, context, model.displayName, context.getString(model.persona.title),
                details, edition, model.waveform, false, 0f)
            canvas.translate(1020f, 395f)
            AuraOrb(model.waveform).paint(canvas, 296f, 0f)
            bitmap
        } catch (error: Exception) {
            bitmap.recycle()
            throw error
        }
    }

// Coordinates are shared by the live pass and the exported bitmap.
internal fun drawAuraPlate(
    canvas: Canvas, context: Context, name: String, subtitle: String, details: String,
    edition: String, samples: List<Float>, silver: Boolean, marquee: Float?,
) {
    val ink = if (silver) 0xFF161621.toInt() else 0xFFF6F4FC.toInt()
    val muted = if (silver) 0xFF414052.toInt() else 0xFFC1BFD0.toInt()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val stops = if (silver) intArrayOf(0xFFAAAAB7.toInt(), 0xFFF3F3FA.toInt(), 0xFFBBBCCA.toInt(), 0xFFEEEEF5.toInt())
        else intArrayOf(0xFF282833.toInt(), 0xFF13131C.toInt(), 0xFF292437.toInt(), 0xFF171720.toInt())
    p.shader = LinearGradient(0f, 0f, 1450f, 750f, stops, null, Shader.TileMode.CLAMP)
    canvas.drawPaint(p)
    p.shader = null
    p.color = 0x0CFFFFFF
    p.strokeWidth = 1f
    for (y in 0..800 step 5) canvas.drawLine(0f, y.toFloat(), 1512f, y.toFloat(), p)
    ContextCompat.getDrawable(context, R.drawable.ic_sonora_logo)?.mutate()?.let {
        it.setTint(ink)
        it.setBounds(72, 74, 154, 156)
        it.draw(canvas)
    }
    canvas.textBlock("Sonora Aura", 180f, 80f, 540, 56f, ink, true, false)
    canvas.textBlock(name, 76f, 244f, 635, 82f, ink, true, false, 2)
    canvas.textBlock(subtitle, 80f, 454f, 635, 45f, ink, true, false)
    canvas.textBlock(details, 80f, 522f, 630, 39f, muted, center = false, maxLines = 2)
    p.color = muted
    p.strokeWidth = 2f
    canvas.drawLine(80f, 653f, 1270f, 653f, p)
    canvas.textBlock(edition, 80f, 687f, 860, 38f, muted, center = false)
    // A decorative serial derived from the artwork, not a user ID.
    val serial = (samples.hashCode() and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')
    canvas.textBlock("AU  /  $serial", 954f, 687f, 340, 38f, ink, bold = true)
    val edge = Path().apply {
        moveTo(1512f, 0f)
        lineTo(1370f, 0f)
        for (i in 0..15) {
            val y = i * 50f
            cubicTo(1338f, y + 8f, 1338f, y + 42f, 1370f, y + 50f)
        }
        lineTo(1512f, 800f)
        close()
    }
    p.color = if (silver) 0x24000000 else 0x18FFFFFF
    canvas.drawPath(edge, p)
    if (marquee != null) drawAuraStrip(canvas, auraStripPaint(silver), marquee)
}

internal fun auraStripPaint(silver: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (silver) 0xFF282836.toInt() else 0xFFE2DDEE.toInt()
        textSize = 54f
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = .09f
    }

internal fun drawAuraStrip(canvas: Canvas, p: Paint, progress: Float) {
    canvas.save()
    canvas.translate(1450f, 800f)
    canvas.rotate(-90f)
    for (i in -1..3) canvas.drawText("SONORA  ✦", (i + progress) * 400f, 0f, p)
    canvas.restore()
}

/** Cache gradients for the lifetime of one palette. Animation changes only transforms. */
internal class AuraOrb(private val samples: List<Float>) {
    private fun sample(i: Int) = samples.getOrElse(i) { .5f }
    private val hue = (sample(21) * 290f + sample(15) * 125f + 175f) % 360f
    private fun tint(offset: Float, saturation: Float) =
        Color.HSVToColor(floatArrayOf((hue + offset) % 360f, saturation, 1f))
    private fun glow(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, color, color and 0xFFFFFF, Shader.TileMode.CLAMP)
    }
    private val halo = glow(tint(20f, .85f))
    private val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(-.22f, -.28f, 1.32f,
            intArrayOf(tint(90f, .19f), tint(32f, .87f), 0xFF191333.toInt(), tint(8f, .62f)),
            floatArrayOf(0f, .45f, .86f, 1f), Shader.TileMode.CLAMP)
    }
    private val lights = listOf(glow(tint(110f, .88f)), glow(tint(285f, .75f)), glow(Color.WHITE))
    private val fleck = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val phase = sample(26) * 360f
    private val particles = samples.take(24)
    fun paint(canvas: Canvas, radius: Float, turn: Float) {
        canvas.save()
        canvas.scale(radius, radius)
        canvas.rotate(phase + turn)
        val swell = .045f * kotlin.math.sin(turn * kotlin.math.PI / 90.0).toFloat()
        canvas.scale(1f + swell, 1f - swell)
        canvas.drawCircle(0f, 0f, 1f, halo)
        canvas.scale(.76f, .76f)
        canvas.drawCircle(0f, 0f, 1f, core)
        for (i in lights.indices) {
            canvas.save()
            canvas.rotate(i * 119f + turn * (i + 1) * .5f)
            canvas.translate(.39f + swell, 0f)
            canvas.scale(.59f, if (i == 2) .26f else .74f)
            canvas.drawCircle(0f, 0f, 1f, lights[i])
            canvas.restore()
        }
        particles.forEach { amount ->
            canvas.rotate(137.5f)
            canvas.drawCircle(1.05f + .21f * amount, 0f, .006f + amount * .014f, fleck)
        }
        canvas.restore()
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
