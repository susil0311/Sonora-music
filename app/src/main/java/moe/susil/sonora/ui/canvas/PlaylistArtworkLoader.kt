package moe.susil.sonora.ui.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.LruCache
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import moe.susil.sonora.data.model.CARD_ART_PX
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.artworkAt
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Bounded, lifecycle-safe bitmap loader & pixel processor for Sonora Canvas.
 *
 * Covers decode downsampled (`720px` max) and track thumbnails decode at [CARD_ART_PX],
 * reusing Coil's existing disk/memory cache without extra network churn during styling.
 */
internal object PlaylistArtworkLoader {
    private const val COVER_PX = 720
    private const val BLUR_SOURCE_MAX_PX = 200
    private val artworkPermits = Semaphore(4)

    private val bitmapCache = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private val blurredCache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    suspend fun loadArtworks(
        context: Context,
        coverUrl: String?,
        tracks: List<Song>,
    ): Map<String, Bitmap?> = coroutineScope {
        val urls = buildList {
            if (!coverUrl.isNullOrBlank()) add(coverUrl to COVER_PX)
            tracks.mapNotNull { it.thumbnailUrl?.takeIf(String::isNotBlank) }
                .distinct()
                .forEach { url ->
                    if (url != coverUrl) add(url to CARD_ART_PX)
                }
        }
        urls.associate { (url, sizePx) ->
            url to async(Dispatchers.IO) { artworkPermits.withPermit { loadSingle(context, url, sizePx) } }
        }.mapValues { (_, deferred) -> deferred.await() }
    }

    suspend fun loadSingle(context: Context, url: String, sizePx: Int): Bitmap? {
        val key = "$url@$sizePx"
        bitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }

        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url.artworkAt(sizePx))
                    .size(sizePx)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .allowHardware(false)
                    .build()
                (SingletonImageLoader.get(context).execute(request) as? SuccessResult)
                    ?.image?.toBitmap()
            }.onFailure { if (it is CancellationException) throw it }.getOrNull()
        }
        if (decoded != null && !decoded.isRecycled) {
            bitmapCache.put(key, decoded)
        }
        return decoded
    }

    /**
     * Produces a deterministic 2×2 or 3-tile collage cover bitmap when a playlist
     * has no explicit cover image, using distinct track artwork bitmaps.
     */
    fun resolveOrBuildCover(
        coverUrl: String?,
        tracks: List<Song>,
        artworks: Map<String, Bitmap?>,
    ): Bitmap? {
        val direct = coverUrl?.let { artworks[it] }?.takeIf { !it.isRecycled }
        if (direct != null) return direct

        val uniqueTrackBitmaps = tracks.asSequence().mapNotNull { track ->
            track.thumbnailUrl?.let { artworks[it] }?.takeIf { !it.isRecycled }
        }.distinct().take(4).toList()
        if (uniqueTrackBitmaps.isEmpty()) return null
        if (uniqueTrackBitmaps.size == 1) return uniqueTrackBitmaps.first()

        val size = 512
        val half = size / 2
        val collage = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(collage)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val tiles = when {
            uniqueTrackBitmaps.size >= 4 -> listOf(
                uniqueTrackBitmaps[0] to Rect(0, 0, half, half),
                uniqueTrackBitmaps[1] to Rect(half, 0, size, half),
                uniqueTrackBitmaps[2] to Rect(0, half, half, size),
                uniqueTrackBitmaps[3] to Rect(half, half, size, size),
            )
            uniqueTrackBitmaps.size == 2 -> listOf(
                uniqueTrackBitmaps[0] to Rect(0, 0, half, size),
                uniqueTrackBitmaps[1] to Rect(half, 0, size, size),
            )
            else -> listOf(
                uniqueTrackBitmaps[0] to Rect(0, 0, half, size),
                uniqueTrackBitmaps[1] to Rect(half, 0, size, half),
                uniqueTrackBitmaps[2] to Rect(half, half, size, size),
            )
        }
        for ((bmp, dst) in tiles) {
            drawCenterCropped(canvas, bmp, dst, paint)
        }
        return collage
    }

    /**
     * Generates a soft blurred backdrop on a small downsampled copy (`<= 200px`)
     * for [PlaylistPosterStyle.LIQUID_GLASS], keeping foreground artwork sharp.
     */
    fun getOrCreateBlurredBackdrop(source: Bitmap, cacheKey: String): Bitmap {
        val contentKey = "$cacheKey:${source.width}x${source.height}:${sampleSignature(source)}"
        blurredCache.get(contentKey)?.takeIf { !it.isRecycled }?.let { return it }
        val scale = BLUR_SOURCE_MAX_PX.toFloat() / max(source.width, source.height).coerceAtLeast(1)
        val w = (source.width * scale).toInt().coerceIn(32, BLUR_SOURCE_MAX_PX)
        val h = (source.height * scale).toInt().coerceIn(32, BLUR_SOURCE_MAX_PX)
        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        val blurred = stackBlur(scaled, radius = 14)
        // A same-size scale can return the caller's cached cover.
        if (scaled !== source && scaled !== blurred && !scaled.isRecycled) {
            scaled.recycle()
        }
        blurredCache.put(contentKey, blurred)
        return blurred
    }

    private fun drawCenterCropped(canvas: Canvas, bmp: Bitmap, dst: Rect, paint: Paint) {
        val srcRatio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
        val dstRatio = dst.width().toFloat() / dst.height().coerceAtLeast(1)
        val src = if (srcRatio > dstRatio) {
            val cropW = (bmp.height * dstRatio).toInt().coerceIn(1, bmp.width)
            val left = (bmp.width - cropW) / 2
            Rect(left, 0, left + cropW, bmp.height)
        } else {
            val cropH = (bmp.width / dstRatio).toInt().coerceIn(1, bmp.height)
            val top = (bmp.height - cropH) / 2
            Rect(0, top, bmp.width, top + cropH)
        }
        canvas.drawBitmap(bmp, src, dst, paint)
    }

    /**
     * Fast in-memory StackBlur algorithm working on API 26+ without deprecated RenderScript.
     */
    private fun stackBlur(sentBitmap: Bitmap, radius: Int): Bitmap {
        val bitmap = sentBitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (radius < 1) return bitmap

        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)

        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        var rsum: Int
        var gsum: Int
        var bsum: Int
        var x: Int
        var y: Int
        var i: Int
        var p: Int
        var yp: Int
        var yi: Int
        var yw: Int
        val vmin = IntArray(max(w, h))

        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        for (k in dv.indices) dv[k] = k / divsum

        yw = 0
        yi = 0

        val stack = Array(div) { IntArray(3) }
        var stackpointer: Int
        var stackstart: Int
        var sir: IntArray
        var rbs: Int
        val r1 = radius + 1
        var routsum: Int
        var goutsum: Int
        var boutsum: Int
        var rinsum: Int
        var ginsum: Int
        var binsum: Int

        y = 0
        while (y < h) {
            rinsum = 0
            ginsum = 0
            binsum = 0
            routsum = 0
            goutsum = 0
            boutsum = 0
            rsum = 0
            gsum = 0
            bsum = 0
            i = -radius
            while (i <= radius) {
                p = pix[yi + min(wm, max(i, 0))]
                sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rbs = r1 - abs(i)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                i++
            }
            stackpointer = radius
            x = 0
            while (x < w) {
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (y == 0) vmin[x] = min(x + radius + 1, wm)
                p = pix[yw + vmin[x]]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer % div]
                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]
                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]
                yi++
                x++
            }
            yw += w
            y++
        }

        x = 0
        while (x < w) {
            rinsum = 0
            ginsum = 0
            binsum = 0
            routsum = 0
            goutsum = 0
            boutsum = 0
            rsum = 0
            gsum = 0
            bsum = 0
            yp = -radius * w
            i = -radius
            while (i <= radius) {
                yi = max(0, yp) + x
                sir = stack[i + radius]
                sir[0] = r[yi]
                sir[1] = g[yi]
                sir[2] = b[yi]
                rbs = r1 - abs(i)
                rsum += r[yi] * rbs
                gsum += g[yi] * rbs
                bsum += b[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                if (i < hm) yp += w
                i++
            }
            yi = x
            stackpointer = radius
            y = 0
            while (y < h) {
                pix[yi] = (-0x1000000 and pix[yi]) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (x == 0) vmin[y] = min(y + r1, hm) * w
                p = x + vmin[y]
                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer]
                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]
                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]
                yi += w
                y++
            }
            x++
        }

        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
        return bitmap
    }
}
