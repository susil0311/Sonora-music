package com.mochyy.mochymusic.ui.player

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import com.mochyy.mochymusic.constants.SonoraTheme
import com.mochyy.mochymusic.ui.utils.resize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*
import kotlin.random.Random

private data class BackdropArt(
    val mesh: ArtworkMesh?,
    val blur: ImageBitmap?,
    val palette: List<Color>?,
)

private val artCache = LruCache<Pair<String, SonoraTheme>, BackdropArt>(8)

@Composable
internal fun SonoraBackdrop(
    url: String?,
    theme: SonoraTheme,
    reduced: Boolean,
    seam: () -> Float,
    panel: () -> Float,
    fullBleed: Boolean = false,
) {
    val context = LocalContext.current.applicationContext
    val (motion) = com.mochyy.mochymusic.utils.rememberPreference(
        com.mochyy.mochymusic.constants.SonoraMotionKey, defaultValue = true,
    )
    val still = !motion || !com.mochyy.mochymusic.ui.utils.AppMotion.enabled
    val cacheKey = url?.let { it to theme }
    val initial = remember(cacheKey) { cacheKey?.let(artCache::get) }
    val art by produceState<BackdropArt?>(initial, cacheKey) {
        if (url.isNullOrBlank() || cacheKey == null) {
            value = null
            return@produceState
        }
        artCache.get(cacheKey)?.let { value = it; return@produceState }
        val request = ImageRequest.Builder(context)
            .data(url.resize(256, 256)).size(120, 120)
            .precision(Precision.EXACT).allowHardware(false).build()
        val image = context.imageLoader.execute(request).image
        value = withContext(Dispatchers.Default) {
            val bitmap = image?.toBitmap()?.asImageBitmap() ?: return@withContext null
            BackdropArt(
                mesh = if (theme == SonoraTheme.DEFAULT) meshOf(bitmap, url.hashCode()) else null,
                blur = if (theme != SonoraTheme.LEGACY) bitmap.boxBlurred(3) else null,
                palette = if (theme == SonoraTheme.LEGACY) paletteOf(bitmap).map { it.tuned() } else null,
            )
        }?.also { artCache.put(cacheKey, it) }
    }
    Crossfade(art, Modifier.fillMaxSize().background(Color(0xFF18181B)),
        animationSpec = tween(if (still) 0 else if (reduced) 220 else if (theme == SonoraTheme.DEFAULT) 620 else 380), label = "Sonora cover") { frame ->
        if (frame == null) return@Crossfade
        frame.palette?.let { LegacyDrift(it, reduced || still) }
        frame.mesh?.let { mesh ->
            Canvas(Modifier.fillMaxSize()) {
                if (size.height > 1f && size.width > 0f) drawMesh(mesh, seam().coerceIn(0f, size.height - 1f), 1f)
                drawRect(if (fullBleed) mesh.controlsScrim else MeshArtworkScrim)
            }
        }
        frame.blur?.let { bitmap ->
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = if (frame.mesh == null) 1f else panel().coerceIn(0f, 1f)
            }) {
                Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(FullArtworkScrim))
            }
        }
    }
}

@Composable
private fun LegacyDrift(colors: List<Color>, reduced: Boolean) {
    val phase = remember { Animatable(0f) }
    LaunchedEffect(colors, reduced) {
        phase.snapTo(0f)
        if (!reduced) phase.animateTo((PI * 0.45).toFloat(), tween(8000))
    }
    val brushes = remember { Array(4) { BlobBrush() } }
    val scrim = remember { Brush.verticalGradient(listOf(Color.Black.copy(alpha = .10f), Color.Black.copy(alpha = .38f))) }
    Canvas(Modifier.fillMaxSize().clipToBounds().graphicsLayer {
        scaleX = 1.3f
        scaleY = 1.3f
    }.background(colors.first().dimmed()).blur(if (reduced) 0.dp else 64.dp)) {
        val drift = phase.value
        colors.forEachIndexed { index, color ->
            val anchor = meshAnchors[index]
            val center = Offset(
                (anchor.x + .16f * cos(drift * meshSpeeds[index] + index * 1.7f)) * size.width,
                (anchor.y + .16f * sin(drift * meshSpeeds[index] * .9f + index * 2.3f)) * size.height,
            )
            val radius = size.maxDimension * .62f
            if (radius > 0f) translate(center.x, center.y) {
                drawCircle(brushes[index].get(color, radius), radius, Offset.Zero)
            }
        }
        drawRect(scrim)
    }
}

// Artwork texture routines adapted from Sonora ArtworkMeshBackdrop and MeshGradient.
private data class ArtworkMesh(val image: ImageBitmap, val controlsScrim: Brush)
private fun imageBitmapOf(pixels: IntArray, width: Int, height: Int) =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

private fun ImageBitmap.argbPixels() = IntArray(width * height).also { readPixels(it) }

private fun DrawScope.drawMesh(mesh: ArtworkMesh, seamY: Float, alpha: Float) {
    if (alpha <= 0.001f) return
    val image = mesh.image
    val width = size.width.roundToInt()

    // Above the seam: the sleeve's bottom edge, held. Skipped when the seam is
    // at the very top, where there is no such stretch to fill.
    if (seamY > 0.5f) {
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, 1),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(width, seamY.roundToInt()),
            alpha = alpha,
            filterQuality = FilterQuality.Low,
        )
    }

    // From the seam down: the mesh itself, stretched over whatever is left.
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(0, seamY.roundToInt()),
        dstSize = IntSize(width, (size.height - seamY).roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Low,
    )
}

/** Keep the top of the mesh bright and shade the controls at the foot. */
private val MeshArtworkScrim = Brush.verticalGradient(
    listOf(Color.Black.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.30f)),
)

private val FullArtworkScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.34f),
    0.55f to Color.Black.copy(alpha = 0.48f),
    1f to Color.Black.copy(alpha = 0.64f),
)

private fun ImageBitmap.boxBlurred(passes: Int): ImageBitmap {
    val width = width
    val height = height
    if (width < 2 || height < 2) return this
    var source = argbPixels()
    var target = IntArray(source.size)
    val radius = (minOf(width, height) / 12).coerceAtLeast(2)

    repeat(passes) {
        boxBlurPass(source, target, width, height, radius, horizontal = true)
        boxBlurPass(target, source, width, height, radius, horizontal = false)
    }
    return imageBitmapOf(source, width, height)
}

private fun boxBlurPass(
    source: IntArray,
    target: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val major = if (horizontal) width else height
    val minor = if (horizontal) height else width
    val window = radius * 2 + 1
    repeat(minor) { fixed ->
        var red = 0
        var green = 0
        var blue = 0
        fun pixel(at: Int): Int {
            val position = at.coerceIn(0, major - 1)
            return if (horizontal) source[fixed * width + position]
            else source[position * width + fixed]
        }
        for (offset in -radius..radius) {
            val color = pixel(offset)
            red += color shr 16 and 0xFF
            green += color shr 8 and 0xFF
            blue += color and 0xFF
        }
        repeat(major) { moving ->
            val index = if (horizontal) fixed * width + moving else moving * width + fixed
            target[index] = argb(
                (red + window / 2) / window,
                (green + window / 2) / window,
                (blue + window / 2) / window,
            )
            val leaving = pixel(moving - radius)
            val entering = pixel(moving + radius + 1)
            red += (entering shr 16 and 0xFF) - (leaving shr 16 and 0xFF)
            green += (entering shr 8 and 0xFF) - (leaving shr 8 and 0xFF)
            blue += (entering and 0xFF) - (leaving and 0xFF)
        }
    }
}
private const val MESH_GRID = 6
private const val MESH_TEX = 32
private const val MESH_BLUR_RADIUS = 1
private const val MESH_BLUR_PASSES = 3
private const val MESH_SAMPLE = 128
private fun meshOf(source: ImageBitmap, seed: Int): ArtworkMesh? {
    val width = source.width
    val height = source.height
    if (width < 1 || height < 1) return null

    // A cell nothing lands in would come out black, so the grid never asks for
    // more cells than the artwork has pixels.
    val cols = MESH_GRID.coerceAtMost(width)
    val rows = MESH_GRID.coerceAtMost(height)
    val rowStep = (height / MESH_SAMPLE).coerceAtLeast(1)
    val colStep = (width / MESH_SAMPLE).coerceAtLeast(1)

    val cells = rows * cols
    val red = LongArray(cells)
    val green = LongArray(cells)
    val blue = LongArray(cells)
    val count = IntArray(cells)

    // One row at a time, so the scratch buffer is the width of the artwork
    // rather than the whole of it. A clip frame read whole is megabytes.
    val line = IntArray(width)
    var y = 0
    while (y < height) {
        source.readPixels(line, startX = 0, startY = y, width = width, height = 1)
        // Flipped as it is read — see the note above.
        val rowBase = ((height - 1 - y) * rows / height) * cols
        var x = 0
        while (x < width) {
            val cell = rowBase + x * cols / width
            val pixel = line[x]
            red[cell] += (pixel shr 16) and 0xFF
            green[cell] += (pixel shr 8) and 0xFF
            blue[cell] += pixel and 0xFF
            count[cell]++
            x += colStep
        }
        y += rowStep
    }

    val grid = IntArray(cells) { cell ->
        val n = count[cell].coerceAtLeast(1)
        argb((red[cell] / n).toInt(), (green[cell] / n).toInt(), (blue[cell] / n).toInt()).lifted()
    }
    val texels = grid.rotatedBelowSeam(cols, rows, seed).resampled(cols, rows, MESH_TEX)
    val scratch = IntArray(texels.size)
    repeat(MESH_BLUR_PASSES) {
        boxBlurPass(texels, scratch, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, horizontal = true)
        boxBlurPass(scratch, texels, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, horizontal = false)
    }
    // The first row is the cover edge stretched behind the title. Sample it
    // once while preparing the mesh, never during a swipe or animation.
    val light = (0 until cols).map { ColorUtils.calculateLuminance(grid[it]) }.average().toFloat()
    val shade = ((light - .18f) / .62f).coerceIn(0f, 1f)
    val scrim = if (shade == 0f) MeshArtworkScrim else Brush.verticalGradient(
        0f to Color.Black.copy(alpha = .06f),
        .48f to Color.Black.copy(alpha = .18f + .32f * shade),
        .72f to Color.Black.copy(alpha = .23f + .20f * shade),
        1f to Color.Black.copy(alpha = .30f + .08f * shade),
    )
    return ArtworkMesh(imageBitmapOf(texels, MESH_TEX, MESH_TEX), scrim)
}

// Keep the seam fixed and rotate the other rows together, preserving neighbours.
private fun IntArray.rotatedBelowSeam(cols: Int, rows: Int, seed: Int): IntArray {
    if (rows <= 1) return this
    val random = Random(seed)
    val mirror = random.nextBoolean()
    val shift = random.nextInt(cols)
    val out = copyOf()
    for (row in 1 until rows) {
        val base = row * cols
        for (x in 0 until cols) {
            val src = if (mirror) cols - 1 - x else x
            out[base + x] = this[base + (src + shift) % cols]
        }
    }
    return out
}

/**
 * Smoothly resamples a [cols] x [rows] grid of control points up to a
 * [size] x [size] texture — see [MESH_TEX] for why this happens at all.
 */
private fun IntArray.resampled(cols: Int, rows: Int, size: Int): IntArray {
    val out = IntArray(size * size)
    for (ty in 0 until size) {
        val fy = (ty + 0.5f) / size * rows - 0.5f
        val y0 = floor(fy).toInt().coerceIn(0, rows - 1)
        val y1 = (y0 + 1).coerceAtMost(rows - 1)
        val wy = smoothstep(fy - y0)
        for (tx in 0 until size) {
            val fx = (tx + 0.5f) / size * cols - 0.5f
            val x0 = floor(fx).toInt().coerceIn(0, cols - 1)
            val x1 = (x0 + 1).coerceAtMost(cols - 1)
            val wx = smoothstep(fx - x0)
            val top = lerpArgb(this[y0 * cols + x0], this[y0 * cols + x1], wx)
            val bottom = lerpArgb(this[y1 * cols + x0], this[y1 * cols + x1], wx)
            out[ty * size + tx] = lerpArgb(top, bottom, wy)
        }
    }
    return out
}

/** Flat at both ends, so no cell boundary shows up as a crease once magnified. */
private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun lerpArgb(from: Int, to: Int, t: Float): Int {
    if (t <= 0f) return from
    if (t >= 1f) return to
    fun channel(shift: Int): Int {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return (a + ((b - a) * t)).roundToInt().coerceIn(0, 255)
    }
    return argb(channel(16), channel(8), channel(0))
}

private fun argb(red: Int, green: Int, blue: Int): Int =
    (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

/**
 * The one liberty taken with the artwork's colours.
 *
 * Saturation is nudged because averaging a block of pixels greys it — the mean
 * of a red stripe and the black around it is a dull maroon, and this puts back
 * roughly what the averaging took, not more. Lightness is only floored, off
 * pure black, which is not so much a colour choice as somewhere for the blur to
 * find an edge. Neither touches the *proportions*, which is the whole point of
 * this backdrop: a sleeve that is mostly black stays mostly black.
 */
private fun Int.lifted(): Int {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(this, it) }
    hsl[1] = (hsl[1] * MESH_VIBRANCE).coerceAtMost(1f)
    hsl[2] = hsl[2].coerceAtLeast(MESH_FLOOR)
    return ColorUtils.HSLToColor(hsl)
}

private const val MESH_VIBRANCE = 1.12f
private const val MESH_FLOOR = 0.045f

private val FallbackColors = listOf(
    Color(0xFF3A1C71),
    Color(0xFFD76D77),
    Color(0xFF2B5876),
    Color(0xFFFFAF7B),
)
private val meshAnchors = arrayOf(Offset(.20f, .25f), Offset(.80f, .20f), Offset(.75f, .80f), Offset(.25f, .75f))
private val meshSpeeds = floatArrayOf(1f, -0.7f, 0.85f, -1.15f)

private class BlobBrush {
    private var lastColor = Color.Unspecified
    private var lastRadius = 0f
    private var cached: Brush? = null

    fun get(color: Color, radius: Float): Brush {
        cached?.let { if (lastColor == color && lastRadius == radius) return it }
        lastColor = color
        lastRadius = radius
        return Brush.radialGradient(
            colorStops = Array(FADE_CURVE_STOPS + 1) { i ->
                val t = i / FADE_CURVE_STOPS.toFloat()
                t to color.copy(alpha = BLOB_ALPHA * (1f - smootherStep(t)))
            },
            center = Offset.Zero,
            radius = radius,
        ).also { cached = it }
    }
}
private const val BLOB_ALPHA = 0.85f
private fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}
private const val FADE_CURVE_STOPS = 16
private fun paletteSwatches(image: ImageBitmap, count: Int, unfiltered: Boolean): List<Palette.Swatch> {
    val builder = Palette.from(image.asAndroidBitmap()).maximumColorCount(count)
    if (unfiltered) builder.clearFilters()
    return builder.generate().swatches
}

private fun paletteOf(bitmap: ImageBitmap): List<Color> {
    fun swatchesOf(clearFilters: Boolean): List<Color> =
        paletteSwatches(bitmap, 24, clearFilters)
            .sortedByDescending { it.population }
            .map { Color(it.rgb) }

    val found = swatchesOf(clearFilters = false).ifEmpty {
        // The default filter discards near-black and near-white, which on a
        // monochrome sleeve can be everything there is.
        swatchesOf(clearFilters = true)
    }

    val distinct = found.distinctEnough()
    return when {
        distinct.isEmpty() -> FallbackColors
        distinct.size >= 4 -> distinct.take(4)
        else -> distinct.expandedToFour()
    }
}

/** Drop near-duplicates, so the four blobs don't collapse into one wash. */
private fun List<Color>.distinctEnough(): List<Color> {
    val kept = mutableListOf<Color>()
    forEach { color -> if (kept.none { it.isCloseTo(color) }) kept += color }
    return kept
}

private fun Color.isCloseTo(other: Color): Boolean {
    val a = hsl()
    val b = other.hsl()
    val hueGap = abs(a[0] - b[0]).let { min(it, 360f - it) }
    return hueGap < 15f && abs(a[2] - b[2]) < 0.12f
}

/** Fill the empty slots off the art itself, fanning hue and lightness out. */
private fun List<Color>.expandedToFour(): List<Color> {
    val out = toMutableList()
    var step = 1
    while (out.size < 4) {
        out += this[(out.size - size) % size].shifted(24f * step, 0.12f * step)
        step++
    }
    return out
}

private fun Color.shifted(hue: Float, lightness: Float): Color {
    val hsl = hsl()
    hsl[0] = (hsl[0] + hue) % 360f
    hsl[2] = (hsl[2] + lightness).coerceIn(0.2f, 0.7f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun Color.hsl(): FloatArray =
    FloatArray(3).also { ColorUtils.colorToHSL(toArgb(), it) }

/** Boost saturation and clamp lightness so any artwork yields a rich, non-muddy mesh. */
private fun Color.tuned(): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[1] = (hsl[1] * 1.35f).coerceAtMost(1f)
    hsl[2] = hsl[2].coerceIn(0.28f, 0.58f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun Color.dimmed(): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[2] = 0.12f
    return Color(ColorUtils.HSLToColor(hsl))
}
