package moe.susil.sonora.ui.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import moe.susil.sonora.R
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.ui.replay.Fonts
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Unified software-canvas renderer shared between live preview (`scale < 1f`)
 * and full-resolution export (`scale = 1f`), guaranteeing identical layout,
 * Tamil/Unicode text shaping, and contrast across API 26+.
 */
internal object PlaylistPosterRenderer {

    @Volatile
    private var grainShaderTile: Bitmap? = null

    fun trackCapacity(context: Context, data: PlaylistPosterData, config: PlaylistPosterConfig, shareUrl: String?): Int {
        if (!config.visibility.showTracklist || data.tracks.isEmpty()) return 0
        return PlaylistPosterLayoutEngine.layout(
            data = data,
            config = config,
            selectedTracks = data.tracks.take(1),
            hasValidQrUrl = !shareUrl.isNullOrBlank(),
            accurateDurationText = data.accurateDurationMillis()?.let { formatPosterDuration(context, it) },
            metaTrackCountText = formatPosterTrackCountLabel(context, data),
            ownerDisplayText = data.author?.let { context.getString(R.string.playlist_share_byline, it) },
            measurer = StaticLayoutTextHeightMeasurer(Fonts(context)),
        ).maxFittingTracks
    }

    fun render(
        context: Context,
        data: PlaylistPosterData,
        config: PlaylistPosterConfig,
        selectedTracks: List<Song>,
        artworks: Map<String, Bitmap?>,
        palette: PlaylistPosterPalette,
        shareUrl: String?,
        scale: Float = 1f,
    ): Pair<Bitmap, PosterLayoutPlan> {
        val fonts = Fonts(context)
        val measurer = StaticLayoutTextHeightMeasurer(fonts)
        val ownerText = data.author?.let { context.getString(R.string.playlist_share_byline, it) }
        val metaCountText = formatPosterTrackCountLabel(context, data)
        val accurateDuration = data.accurateDurationMillis()?.let { formatPosterDuration(context, it) }

        val plan = PlaylistPosterLayoutEngine.layout(
            data = data,
            config = config,
            selectedTracks = selectedTracks,
            hasValidQrUrl = !shareUrl.isNullOrBlank(),
            accurateDurationText = accurateDuration,
            metaTrackCountText = metaCountText,
            ownerDisplayText = ownerText,
            measurer = measurer,
        )

        val outW = (plan.width * scale).roundToInt().coerceAtLeast(1)
        val outH = (plan.height * scale).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (scale != 1f) {
            canvas.scale(scale, scale)
        }

        val resolvedCover = PlaylistArtworkLoader.resolveOrBuildCover(
            coverUrl = data.coverUrl,
            tracks = data.tracks,
            artworks = artworks,
        )

        drawBackground(canvas, plan, palette, resolvedCover, data.coverUrl ?: data.browseId)
        drawHeader(canvas, fonts, plan, palette, resolvedCover, data.title)
        drawDescription(canvas, fonts, plan, palette)
        drawTracklist(canvas, context, fonts, plan, palette, artworks)
        drawFooterAndQr(canvas, context, fonts, plan, palette, config, shareUrl)

        return bitmap to plan
    }

    private fun drawBackground(
        canvas: Canvas,
        plan: PosterLayoutPlan,
        palette: PlaylistPosterPalette,
        coverBitmap: Bitmap?,
        coverKey: String,
    ) {
        val w = plan.width.toFloat()
        val h = plan.height.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (plan.style) {
            PlaylistPosterStyle.CINEMATIC -> {
                paint.shader = LinearGradient(
                    0f, 0f, w * 0.35f, h,
                    intArrayOf(palette.ambientTop, palette.ambientMid, palette.ambientBottom),
                    floatArrayOf(0f, 0.50f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null

                // Soft atmospheric radial lighting anchored behind artwork / header.
                val glowCx = plan.artworkRect?.centerX ?: (w * 0.30f)
                val glowCy = plan.artworkRect?.centerY ?: (h * 0.24f)
                val radius = max(w, h) * 0.72f
                paint.shader = RadialGradient(
                    glowCx, glowCy, radius,
                    intArrayOf(
                        withAlpha(palette.radialGlow, if (palette.isDarkBackground) 138 else 96),
                        withAlpha(palette.radialGlow, 0),
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null

                drawSubtleGrain(canvas, w, h, alpha = if (palette.isDarkBackground) 14 else 10)
            }

            PlaylistPosterStyle.MINIMAL -> {
                paint.shader = LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf(palette.ambientTop, palette.ambientBottom),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
            }

            PlaylistPosterStyle.LIQUID_GLASS -> {
                canvas.drawColor(palette.ambientBottom)
                if (coverBitmap != null && !coverBitmap.isRecycled) {
                    val blurred = PlaylistArtworkLoader.getOrCreateBlurredBackdrop(coverBitmap, coverKey)
                    drawFullBleedCover(canvas, blurred, w, h, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                } else {
                    paint.shader = RadialGradient(
                        w * 0.3f, h * 0.25f, max(w, h) * 0.85f,
                        intArrayOf(palette.radialGlow, palette.ambientBottom),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, w, h, paint)
                    paint.shader = null
                }

                // Tonal readability veil over the blurred artwork.
                val veilTop = withAlpha(palette.ambientTop, if (palette.isDarkBackground) 156 else 184)
                val veilBot = withAlpha(palette.ambientBottom, if (palette.isDarkBackground) 216 else 226)
                paint.shader = LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf(veilTop, veilBot),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null

                // Restrained translucent glass surface for the tracklist/header container.
                plan.glassPanelRect?.let { rect ->
                    val r = 28f
                    val bounds = RectF(rect.left, rect.top, rect.right, rect.bottom)
                    val glassFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = palette.surface
                    }
                    canvas.drawRoundRect(bounds, r, r, glassFill)

                    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 2f
                        shader = LinearGradient(
                            bounds.left, bounds.top, bounds.left, bounds.bottom,
                            intArrayOf(palette.border, withAlpha(palette.border, 12)),
                            floatArrayOf(0f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawRoundRect(bounds, r, r, rim)
                }
            }

            PlaylistPosterStyle.RETRO_VINYL -> {
                paint.shader = LinearGradient(
                    0f, 0f, w, h,
                    intArrayOf(palette.ambientTop, palette.ambientMid, palette.ambientBottom),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
                drawSubtleGrain(canvas, w, h, alpha = if (palette.isDarkBackground) 16 else 18)

                // Subtle editorial frame rule
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    color = palette.divider
                }
                val inset = if (plan.ratio == PlaylistPosterRatio.STORY) 36f else 28f
                val topInset = if (plan.ratio == PlaylistPosterRatio.STORY) 96f else inset
                val botInset = if (plan.ratio == PlaylistPosterRatio.STORY) h - 96f else h - inset
                canvas.drawRect(inset, topInset, w - inset, botInset, framePaint)
            }
        }
    }

    private fun drawHeader(
        canvas: Canvas,
        fonts: Fonts,
        plan: PosterLayoutPlan,
        palette: PlaylistPosterPalette,
        coverBitmap: Bitmap?,
        title: String,
    ) {
        // Draw vinyl disc BEFORE cover sleeve so the sleeve overlaps naturally.
        plan.vinylDiscRect?.let { disc ->
            drawVinylDisc(canvas, disc, palette.vinylLabel)
        }

        plan.artworkRect?.let { rect ->
            val cornerRadius = when (plan.style) {
                PlaylistPosterStyle.MINIMAL -> 14f
                PlaylistPosterStyle.RETRO_VINYL -> 10f
                else -> 24f
            }
            if (plan.style != PlaylistPosterStyle.MINIMAL) {
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.TRANSPARENT
                    setShadowLayer(
                        if (plan.style == PlaylistPosterStyle.CINEMATIC) 44f else 28f,
                        0f,
                        18f,
                        if (palette.isDarkBackground) 0x7A000000 else 0x3D000000,
                    )
                }
                canvas.drawRoundRect(
                    RectF(rect.left, rect.top, rect.right, rect.bottom),
                    cornerRadius, cornerRadius, shadowPaint,
                )
            }

            if (coverBitmap != null && !coverBitmap.isRecycled) {
                drawRoundedBitmap(
                    canvas = canvas,
                    bitmap = coverBitmap,
                    left = rect.left,
                    top = rect.top,
                    size = rect.width,
                    cornerRadius = cornerRadius,
                )
            } else {
                drawMonogramCover(canvas, fonts, rect, cornerRadius, title, palette)
            }

            // Crisp hairline rim around foreground cover art
            val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = palette.border
            }
            canvas.drawRoundRect(RectF(rect.left, rect.top, rect.right, rect.bottom), cornerRadius, cornerRadius, rim)
        }

        val align = if (plan.centeredHeader) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL
        drawMultilineText(
            canvas = canvas,
            text = plan.titleText,
            paint = fonts.heading(plan.titleFontSize, palette.primaryText),
            rect = plan.titleRect,
            maxLines = plan.titleMaxLines,
            alignment = align,
            lineSpacingMult = 1.10f,
        )

        plan.ownerRect?.let { rect ->
            plan.ownerText?.let { owner ->
                drawMultilineText(
                    canvas = canvas,
                    text = owner,
                    paint = fonts.body(plan.ownerFontSize, palette.secondaryText),
                    rect = rect,
                    maxLines = 1,
                    alignment = align,
                )
            }
        }

        plan.metaRect?.let { rect ->
            plan.metaText?.let { meta ->
                drawMultilineText(
                    canvas = canvas,
                    text = meta,
                    paint = fonts.label(plan.metaFontSize, palette.accent, tracking = 0.03f),
                    rect = rect,
                    maxLines = 2,
                    alignment = align,
                )
            }
        }

        plan.headerRuleY?.let { ruleY ->
            if (plan.style == PlaylistPosterStyle.MINIMAL || plan.style == PlaylistPosterStyle.RETRO_VINYL) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.divider
                    strokeWidth = 2f
                }
                val startX = plan.titleRect.left.coerceAtMost(plan.artworkRect?.left ?: plan.titleRect.left)
                val endX = plan.width - startX
                canvas.drawLine(startX, ruleY, endX, ruleY, p)
            }
        }
    }

    private fun drawDescription(
        canvas: Canvas,
        fonts: Fonts,
        plan: PosterLayoutPlan,
        palette: PlaylistPosterPalette,
    ) {
        val rect = plan.descriptionRect ?: return
        val desc = plan.descriptionText ?: return
        val align = if (plan.centeredHeader) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL
        drawMultilineText(
            canvas = canvas,
            text = desc,
            paint = fonts.body(plan.descriptionFontSize, palette.secondaryText),
            rect = rect,
            maxLines = plan.descriptionMaxLines,
            alignment = align,
            lineSpacingMult = 1.26f,
        )
    }

    private fun drawTracklist(
        canvas: Canvas,
        context: Context,
        fonts: Fonts,
        plan: PosterLayoutPlan,
        palette: PlaylistPosterPalette,
        artworks: Map<String, Bitmap?>,
    ) {
        if (plan.placedTracks.isEmpty()) return

        for (row in plan.placedTracks) {
            row.numberX?.let { numX ->
                val label = if (plan.style == PlaylistPosterStyle.RETRO_VINYL) {
                    "%02d".format(row.displayNumber)
                } else {
                    row.displayNumber.toString()
                }
                val numPaint = fonts.label(
                    size = if (plan.style == PlaylistPosterStyle.RETRO_VINYL) 24f else 25f,
                    color = palette.mutedText,
                    tracking = 0.04f,
                )
                canvas.drawText(label, numX, row.rowRect.centerY + 9f, numPaint)
            }

            row.thumbRect?.let { tRect ->
                val bmp = row.song.thumbnailUrl?.let { artworks[it] }?.takeIf { !it.isRecycled }
                val thumbCorner = if (plan.style == PlaylistPosterStyle.RETRO_VINYL) 8f else 14f
                if (bmp != null) {
                    drawRoundedBitmap(canvas, bmp, tRect.left, tRect.top, tRect.width, thumbCorner)
                } else {
                    drawMonogramCover(canvas, fonts, tRect, thumbCorner, row.song.title, palette, small = true)
                }
            }

            val titlePaint = fonts.body(row.titleFontSize, palette.primaryText, bold = true)
            drawSingleLineEllipsized(
                canvas = canvas,
                text = row.song.title,
                paint = titlePaint,
                x = row.textStartX,
                baselineY = row.titleY,
                maxWidth = row.textWidth,
            )

            row.artistY?.let { ay ->
                if (row.song.artist.isNotBlank()) {
                    val artistPaint = fonts.body(row.artistFontSize, palette.secondaryText)
                    drawSingleLineEllipsized(
                        canvas = canvas,
                        text = row.song.artist,
                        paint = artistPaint,
                        x = row.textStartX,
                        baselineY = ay,
                        maxWidth = row.textWidth,
                    )
                }
            }

            row.durationRightX?.let { rightX ->
                row.song.durationText?.takeIf { it.isNotBlank() }?.let { dur ->
                    val durPaint = fonts.label(row.durationFontSize, palette.mutedText, tracking = 0.02f).apply {
                        textAlign = Paint.Align.RIGHT
                    }
                    canvas.drawText(dur, rightX, row.rowRect.centerY + 8f, durPaint)
                }
            }
        }

        plan.remainingRect?.let { rect ->
            formatRemainingTracksLabel(context, plan.remainingCount)?.let { label ->
                val morePaint = fonts.label(25f, palette.accent, tracking = 0.03f)
                drawSingleLineEllipsized(
                    canvas = canvas,
                    text = label,
                    paint = morePaint,
                    x = rect.left,
                    baselineY = rect.top + 26f,
                    maxWidth = rect.width,
                )
            }
        }
    }

    private fun drawFooterAndQr(
        canvas: Canvas,
        context: Context,
        fonts: Fonts,
        plan: PosterLayoutPlan,
        palette: PlaylistPosterPalette,
        config: PlaylistPosterConfig,
        shareUrl: String?,
    ) {
        plan.footerRuleY?.let { ruleY ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.divider
                strokeWidth = 2f
            }
            canvas.drawLine(plan.footerRect.left, ruleY, plan.footerRect.right, ruleY, p)
        }

        val footer = plan.footerRect
        val logoTint = if (palette.useLightLogo) 0xF2FFFFFF.toInt() else 0xEB121216.toInt()
        val markSize = 44f
        val markY = if (config.visibility.showTagline) footer.top + 10f else footer.centerY - markSize * 0.5f

        val logo = runCatching {
            ResourcesCompat.getDrawable(context.resources, R.drawable.ic_logo, null)
        }.getOrNull()

        var textStartX = footer.left
        if (logo != null) {
            logo.mutate().setTint(logoTint)
            logo.setBounds(
                footer.left.toInt(),
                markY.toInt(),
                (footer.left + markSize).toInt(),
                (markY + markSize).toInt(),
            )
            logo.draw(canvas)
            textStartX = footer.left + markSize + 14f
        }

        val wordmarkPaint = fonts.heading(32f, logoTint)
        canvas.drawText(context.getString(R.string.app_name), textStartX, markY + 34f, wordmarkPaint)

        if (config.visibility.showTagline) {
            val tagPaint = fonts.body(23f, palette.mutedText)
            val taglineY = markY + markSize + 22f
            canvas.drawText(context.getString(R.string.sonora_canvas_tagline), footer.left, taglineY, tagPaint)
        }

        val qrRect = plan.qrRect
        if (qrRect != null && !shareUrl.isNullOrBlank()) {
            drawQrBlock(
                canvas = canvas,
                context = context,
                fonts = fonts,
                url = shareUrl,
                qrRect = qrRect,
                captionRect = plan.qrCaptionRect,
                palette = palette,
            )
        }
    }

    private fun drawQrBlock(
        canvas: Canvas,
        context: Context,
        fonts: Fonts,
        url: String,
        qrRect: PosterRect,
        captionRect: PosterRect?,
        palette: PlaylistPosterPalette,
    ) {
        val matrix = runCatching {
            QRCodeWriter().encode(
                url,
                BarcodeFormat.QR_CODE,
                160,
                160,
                mapOf(
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                    EncodeHintType.MARGIN to 0,
                    EncodeHintType.CHARACTER_SET to "UTF-8",
                ),
            )
        }.getOrNull() ?: return

        val modules = matrix.width
        if (modules <= 0) return

        val bgColor = 0xFFFDFDFD.toInt()
        val fgColor = 0xFF111116.toInt()
        val cardBounds = RectF(qrRect.left, qrRect.top, qrRect.right, qrRect.bottom)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRoundRect(cardBounds, 18f, 18f, bgPaint)

        val quietZone = qrRect.width * 0.11f
        val innerSize = (qrRect.width - quietZone * 2f).coerceAtLeast(16f)
        val cell = innerSize / modules
        val dot = cell * 0.88f
        val dotRadius = dot * 0.28f
        val inset = (cell - dot) * 0.5f
        val originX = qrRect.left + quietZone
        val originY = qrRect.top + quietZone

        val modPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fgColor }
        val r = RectF()
        for (my in 0 until modules) {
            for (mx in 0 until modules) {
                if (!matrix.get(mx, my)) continue
                val l = originX + mx * cell + inset
                val t = originY + my * cell + inset
                r.set(l, t, l + dot, t + dot)
                canvas.drawRoundRect(r, dotRadius, dotRadius, modPaint)
            }
        }

        captionRect?.let { capRect ->
            val capPaint = fonts.label(19f, palette.mutedText, tracking = 0.04f).apply {
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                context.getString(R.string.sonora_canvas_scan_to_listen),
                qrRect.centerX,
                capRect.top + 18f,
                capPaint,
            )
        }
    }

    private fun drawVinylDisc(canvas: Canvas, rect: PosterRect, labelColor: Int) {
        val cx = rect.centerX
        val cy = rect.centerY
        val radius = rect.width * 0.5f

        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF141418.toInt()
            setShadowLayer(26f, 8f, 12f, 0x55000000)
        }
        canvas.drawCircle(cx, cy, radius, shadow)

        // Concentric subtle vinyl grooves
        val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val steps = 8
        for (i in 1..steps) {
            val r = radius * (0.46f + 0.50f * (i.toFloat() / steps))
            groovePaint.color = if (i % 2 == 0) 0x26FFFFFF else 0x33000000
            canvas.drawCircle(cx, cy, r, groovePaint)
        }

        // Subtle diagonal sheen on vinyl surface
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                intArrayOf(0x00FFFFFF, 0x1EFFFFFF, 0x00FFFFFF),
                floatArrayOf(0.25f, 0.50f, 0.75f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, radius * 0.98f, sheenPaint)

        // Center record label tinted from artwork accent
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = labelColor }
        canvas.drawCircle(cx, cy, radius * 0.34f, labelPaint)

        // Inner label ring & spindle hole
        val innerRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0x33FFFFFF
        }
        canvas.drawCircle(cx, cy, radius * 0.30f, innerRing)

        val spindlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEAEAEA.toInt() }
        canvas.drawCircle(cx, cy, radius * 0.06f, spindlePaint)
    }

    private fun drawRoundedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        left: Float,
        top: Float,
        size: Float,
        cornerRadius: Float,
    ) {
        val bounds = RectF(left, top, left + size, top + size)
        val scale = size / minOf(bitmap.width, bitmap.height).coerceAtLeast(1).toFloat()
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(
                left - (bitmap.width * scale - size) * 0.5f,
                top - (bitmap.height * scale - size) * 0.5f,
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(matrix)
            }
        }
        canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, paint)
    }

    private fun drawFullBleedCover(
        canvas: Canvas,
        bitmap: Bitmap,
        w: Float,
        h: Float,
        paint: Paint,
    ) {
        val scale = maxOf(w / bitmap.width.coerceAtLeast(1), h / bitmap.height.coerceAtLeast(1))
        val dx = (w - bitmap.width * scale) * 0.5f
        val dy = (h - bitmap.height * scale) * 0.5f
        val save = canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        canvas.restoreToCount(save)
    }

    private fun drawMonogramCover(
        canvas: Canvas,
        fonts: Fonts,
        rect: PosterRect,
        cornerRadius: Float,
        title: String,
        palette: PlaylistPosterPalette,
        small: Boolean = false,
    ) {
        val bounds = RectF(rect.left, rect.top, rect.right, rect.bottom)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                bounds.left, bounds.top, bounds.right, bounds.bottom,
                intArrayOf(
                    blendArgb(palette.accent, palette.ambientTop, 0.35f),
                    palette.ambientBottom,
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, fill)

        val initial = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "♪"
        val letterPaint = fonts.heading(rect.width * if (small) 0.44f else 0.38f, withAlpha(palette.primaryText, 220)).apply {
            textAlign = Paint.Align.CENTER
        }
        val metrics = letterPaint.fontMetrics
        val baseline = rect.centerY - (metrics.ascent + metrics.descent) * 0.5f
        canvas.drawText(initial, rect.centerX, baseline, letterPaint)
    }

    /**
     * Shapes and lays out multiline Unicode/Tamil text using [StaticLayout] so
     * complex script ligatures and combining vowels never get broken or clipped mid-glyph.
     */
    private fun drawMultilineText(
        canvas: Canvas,
        text: String,
        paint: Paint,
        rect: PosterRect,
        maxLines: Int,
        alignment: Layout.Alignment,
        lineSpacingMult: Float = 1.15f,
    ) {
        val widthPx = rect.width.roundToInt().coerceAtLeast(1)
        val tp = TextPaint(paint)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, widthPx)
            .setAlignment(alignment)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(false)
            .setMaxLines(maxLines.coerceAtLeast(1))
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        val save = canvas.save()
        canvas.clipRect(rect.left, rect.top, rect.right, rect.bottom + 8f)
        canvas.translate(rect.left, rect.top)
        layout.draw(canvas)
        canvas.restoreToCount(save)
    }

    /**
     * Grapheme-safe single-line ellipsis via [TextUtils.ellipsize] so multi-codepoint
     * Tamil characters, emojis, and combining marks are truncated cleanly at cluster boundaries.
     */
    private fun drawSingleLineEllipsized(
        canvas: Canvas,
        text: String,
        paint: Paint,
        x: Float,
        baselineY: Float,
        maxWidth: Float,
    ) {
        if (text.isEmpty() || maxWidth <= 1f) return
        val tp = TextPaint(paint)
        val fitted = TextUtils.ellipsize(text, tp, maxWidth, TextUtils.TruncateAt.END)
        canvas.drawText(fitted, 0, fitted.length, x, baselineY, paint)
    }

    private fun drawSubtleGrain(canvas: Canvas, w: Float, h: Float, alpha: Int) {
        val tile = getOrBuildGrainTile()
        val p = Paint().apply {
            this.alpha = alpha
            shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }
        canvas.drawRect(0f, 0f, w, h, p)
    }

    private fun getOrBuildGrainTile(): Bitmap {
        grainShaderTile?.takeIf { !it.isRecycled }?.let { return it }
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(20261209)
        for (i in pixels.indices) {
            val luma = rng.nextInt(256)
            pixels[i] = (0xFF shl 24) or (luma shl 16) or (luma shl 8) or luma
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        grainShaderTile = bmp
        return bmp
    }

    private class StaticLayoutTextHeightMeasurer(
        private val fonts: Fonts,
    ) : PosterTextHeightMeasurer {
        override fun measureHeight(
            text: String,
            fontSizePx: Float,
            bold: Boolean,
            maxWidth: Float,
            maxLines: Int,
        ): Float {
            if (text.isBlank() || maxWidth <= 1f || maxLines <= 0) return 0f
            val paint = TextPaint(fonts.body(fontSizePx, Color.WHITE, bold = bold))
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.roundToInt().coerceAtLeast(1))
                .setIncludePad(false)
                .setLineSpacing(0f, 1.15f)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            return layout.height.toFloat()
        }
    }
}

