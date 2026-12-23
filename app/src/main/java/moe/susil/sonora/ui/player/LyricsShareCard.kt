package moe.susil.sonora.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.icu.lang.UCharacter
import android.icu.text.BreakIterator
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.res.ResourcesCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.susil.sonora.R
import moe.susil.sonora.data.lyrics.CharGrowth
import moe.susil.sonora.data.lyrics.GrowingWord
import moe.susil.sonora.data.lyrics.LyricLine
import moe.susil.sonora.ui.canvas.PlaylistArtworkLoader
import moe.susil.sonora.ui.canvas.PlaylistColorMode
import moe.susil.sonora.ui.canvas.PlaylistPosterPalette
import moe.susil.sonora.ui.canvas.buildPosterPalette
import moe.susil.sonora.ui.canvas.extractArtworkColors
import moe.susil.sonora.ui.canvas.withAlpha
import moe.susil.sonora.ui.replay.Fonts
import moe.susil.sonora.ui.replay.drawArtwork
import moe.susil.sonora.ui.replay.loadBitmap
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The picked lines as one picture, drawn to a bitmap you can send.
 *
 * ## Why this is drawn rather than screenshotted
 *
 * The same reason the Replay is. A screenshot of the lyrics panel carries the
 * scrubber, the glow falloff, whichever lines happened to be on screen and the
 * status bar of that particular phone, so two people sharing the same verse
 * would send two different-looking pictures. A card laid out here is the verse,
 * the sleeve and this app's mark, and nothing else — and it is only as tall as
 * that verse needs, which holds it inside 1080×1920 (9:16): the shape a story
 * or a chat head expects. Keeping it there is the player's job, by refusing
 * more words at the pick rather than by shrinking them here.
 *
 * ## Why it isn't Compose
 *
 * `Bitmap` + `android.graphics.Canvas`, exactly as
 * [moe.susil.sonora.ui.replay.ReplayPoster] does it, and for the same
 * reasons written up there: Compose offscreen on minSdk 26 is a cascade of
 * hardware bitmaps and layers that fails differently per device, while a
 * software canvas draws identically from API 26 up. The backdrop, the logo, the
 * fonts and the sleeve are shared with the Replay by importing them rather than
 * by copying, so the two cards cannot drift apart.
 *
 * ## Fitting the type
 *
 * A passage can be one line or twenty, so both the size and the height are
 * chosen rather than fixed: the layout is retried down a fixed ladder of sizes
 * until the rows stop overflowing, and the card is then grown to exactly the
 * room those rows take. The bottom rung of that ladder is a floor rather than a
 * last resort — no card ever sets type smaller than it to squeeze a passage
 * in, so a passage too long for the frame lengthens the card instead of being
 * cut, or made small enough to hold a phone at arm's length to read.
 */
internal suspend fun renderLyricsShareCard(
    context: Context,
    card: LyricsShareRequest,
    story: Boolean = false,
    showLogo: Boolean = true,
    transparent: Boolean = false,
): Bitmap = lyricsCardPainter(context, card, story, showLogo, transparent).render(null)

internal suspend fun renderLyricsShareCard(
    context: Context,
    card: LyricsShareRequest,
    config: LyricsCardConfig,
    transparent: Boolean = false,
    appDarkTheme: Boolean = true,
): Bitmap = lyricsCardPainter(context, card, config, transparent, appDarkTheme).render(null)

/**
 * The card laid out once, ready to be drawn at any moment of the song.
 */
internal suspend fun lyricsCardPainter(
    context: Context,
    card: LyricsShareRequest,
    story: Boolean = false,
    showLogo: Boolean = true,
    transparent: Boolean = false,
): LyricsCardPainter {
    val config = LyricsCardConfig(
        style = if (story) LyricsCardStyle.LIQUID_GLASS else LyricsCardStyle.AMBIENT,
        ratio = if (story) LyricsCardRatio.STORY else LyricsCardRatio.FIT,
        visibility = LyricsCardVisibility(showSonoraLogo = showLogo),
    )
    return lyricsCardPainter(context, card, config, transparent, appDarkTheme = true)
}

internal suspend fun lyricsCardPainter(
    context: Context,
    card: LyricsShareRequest,
    config: LyricsCardConfig,
    transparent: Boolean = false,
    appDarkTheme: Boolean = true,
): LyricsCardPainter = withContext(Dispatchers.Default) {
    val type = Fonts(context)
    val cover = card.artworkUrl?.let { loadBitmap(context, it) }
    val displayLines = if (config.visibility.showTranslation) {
        card.lines
    } else {
        card.lines.map { it.copy(subText = null) }
    }
    val palette = resolveLyricsPalette(cover, config, transparent, appDarkTheme)
    val shareUrl = ShareableTrackLinkResolver.resolve(card.song)
    val layout = layoutConfiguredCard(
        context = context,
        type = type,
        card = card,
        displayLines = displayLines,
        cover = cover,
        config = config,
        palette = palette,
        transparent = transparent,
        shareUrl = shareUrl,
    )
    LyricsCardPainter(layout, displayLines, extractArtworkColors(cover).displaySwatches)
}

private fun resolveLyricsPalette(
    cover: Bitmap?,
    config: LyricsCardConfig,
    transparent: Boolean,
    appDarkTheme: Boolean,
): PlaylistPosterPalette {
    val extracted = extractArtworkColors(cover)
    if (transparent) {
        return buildPosterPalette(
            extracted = extracted,
            style = config.style.toPosterStyle(),
            colorMode = PlaylistColorMode.DARK,
            appDarkTheme = true,
            customColorArgb = config.customColorArgb,
        )
    }
    return buildPosterPalette(
        extracted = extracted,
        style = config.style.toPosterStyle(),
        colorMode = config.colorMode,
        appDarkTheme = appDarkTheme,
        customColorArgb = config.customColorArgb,
    )
}

/** A row of the passage, and where it sits on the card. */
internal class PlacedRow internal constructor(val row: Row, val x: Float, val baseline: Float)

internal class CardLayout internal constructor(val width: Int, val height: Int, val base: Bitmap, val rows: List<PlacedRow>)

/** Places [plan]'s rows from [top] down inside [contentWidth]. */
private fun place(
    plan: Plan,
    x: Float,
    top: Float,
    contentWidth: Float = CARD_CONTENT_W,
    alignment: LyricsTextAlignment = LyricsTextAlignment.LEFT,
): List<PlacedRow> {
    var y = top
    return plan.rows.map { row ->
        val baseline = y + row.gapBefore - row.paint.ascent() +
            if (row.isGap) row.paint.textSize * GAP_MARKER_OFFSET else 0f
        y += row.gapBefore + row.height
        val rowX = if (alignment == LyricsTextAlignment.CENTERED || row.centered) {
            val rowW = row.clusterAdvances.lastOrNull() ?: row.paint.measureText(row.text)
            x + ((contentWidth - rowW) * 0.5f).coerceAtLeast(0f)
        } else if (row.rtl) {
            x + (contentWidth - row.paint.measureText(row.text)).coerceAtLeast(0f)
        } else {
            x
        }
        PlacedRow(row, rowX, baseline)
    }
}

private fun layoutConfiguredCard(
    context: Context,
    type: Fonts,
    card: LyricsShareRequest,
    displayLines: List<LyricsShareLine>,
    cover: Bitmap?,
    config: LyricsCardConfig,
    palette: PlaylistPosterPalette,
    transparent: Boolean,
    shareUrl: String?,
): CardLayout {
    val v = config.visibility
    val qrActive = v.showQrCode && !shareUrl.isNullOrBlank()
    val useGlassCard = config.style == LyricsCardStyle.LIQUID_GLASS && config.ratio.isFullFrame

    if (useGlassCard) {
        return layoutGlassPanelFrame(
            context = context,
            type = type,
            card = card,
            displayLines = displayLines,
            cover = cover,
            config = config,
            palette = palette,
            transparent = transparent,
            shareUrl = shareUrl.takeIf { qrActive },
        )
    }

    val isStory = config.ratio == LyricsCardRatio.STORY
    val marginH = if (isStory) 80f else CARD_MARGIN
    val padTop = when {
        isStory -> 148f
        config.ratio == LyricsCardRatio.PORTRAIT -> 84f
        else -> 72f
    }
    val padBottom = when {
        isStory -> 136f
        config.ratio == LyricsCardRatio.PORTRAIT -> 78f
        else -> 68f
    }
    val contentW = CARD_W - marginH * 2f

    val hasHeaderLogo = v.showSonoraLogo
    val headerReserve = if (hasHeaderLogo) 74f else 0f

    val qrSize = if (qrActive) 124f else 0f
    val footerArtSize = if (v.showArtwork) {
        when (config.ratio) {
            LyricsCardRatio.SQUARE -> 124f
            LyricsCardRatio.FIT -> 140f
            else -> 146f
        }
    } else 0f
    val footerContentH = maxOf(
        footerArtSize,
        if (qrActive) qrSize + 24f else 0f,
        if (v.showAlbum && !card.song.albumName.isNullOrBlank()) 136f else 98f,
    )
    val taglineH = if (v.showTagline) 42f else 0f
    val footerBlockH = footerContentH + taglineH

    val targetFrameH = config.ratio.fixedHeight?.toFloat()
    val maxLyricRoom = ((targetFrameH ?: MAX_CARD_H) - padTop - headerReserve - padBottom - footerBlockH - 56f)
        .coerceAtLeast(220f)
    val quoteReserve = if (v.showQuoteMark) 68f else 0f

    val plan = fittestPlan(
        type = type,
        lines = displayLines,
        room = (maxLyricRoom - quoteReserve).coerceAtLeast(180f),
        width = contentW,
        ladder = when (config.ratio) {
            LyricsCardRatio.SQUARE -> SQUARE_LADDER
            LyricsCardRatio.PORTRAIT -> PORTRAIT_LADDER
            else -> FIT_LADDER
        },
        primaryColor = palette.primaryText,
        secondaryColor = withAlpha(palette.secondaryText, 224),
        gapColor = withAlpha(palette.mutedText, 165),
    )

    val requiredHeight = padTop + headerReserve + quoteReserve + plan.content + 56f + footerBlockH + padBottom
    val cardH = targetFrameH ?: requiredHeight.coerceAtMost(MAX_CARD_H)
    requireLyricsCardFit(requiredHeight, cardH)

    val bitmap = Bitmap.createBitmap(CARD_W, cardH.roundToInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (!transparent) {
        drawStyledLyricsBackdrop(canvas, context, card, cover, config, palette, cardH)
    }

    if (config.style == LyricsCardStyle.LINER_NOTES && !transparent) {
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.divider
        }
        val inset = 28f
        val topInset = if (isStory) 104f else inset
        val botInset = if (isStory) cardH - 104f else cardH - inset
        canvas.drawRect(inset, topInset, CARD_W - inset, botInset, framePaint)
    }

    // Header brand + editorial divider if Editorial style
    if (hasHeaderLogo) {
        drawLyricsBrandMark(
            canvas = canvas,
            context = context,
            type = type,
            rightX = CARD_W - marginH,
            baselineY = padTop + 40f,
            palette = palette,
        )
    }
    if (config.style == LyricsCardStyle.EDITORIAL) {
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.divider
            strokeWidth = 2f
        }
        val ruleY = padTop + if (hasHeaderLogo) 62f else 4f
        canvas.drawLine(marginH, ruleY, CARD_W - marginH, ruleY, rulePaint)
    }

    val footerTop = cardH - padBottom - footerBlockH
    val lyricAreaTop = padTop + headerReserve + 22f
    val lyricAreaBottom = footerTop - 28f
    val totalPassageH = quoteReserve + plan.content
    val bodyStartY = if (targetFrameH != null && lyricAreaBottom - lyricAreaTop > totalPassageH) {
        lyricAreaTop + (lyricAreaBottom - lyricAreaTop - totalPassageH) * 0.44f
    } else {
        lyricAreaTop
    }

    if (v.showQuoteMark) {
        val quotePaint = type.heading(110f, withAlpha(palette.accent, 190)).apply {
            if (config.alignment == LyricsTextAlignment.CENTERED) textAlign = Paint.Align.CENTER
        }
        val qx = if (config.alignment == LyricsTextAlignment.CENTERED) CARD_W * 0.5f else marginH - 4f
        canvas.drawText("“", qx, bodyStartY + 62f, quotePaint)
    }

    val wordsTop = bodyStartY + quoteReserve

    if (config.style == LyricsCardStyle.EDITORIAL) {
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.divider
            strokeWidth = 2f
        }
        canvas.drawLine(marginH, footerTop - 22f, CARD_W - marginH, footerTop - 22f, rulePaint)
    }

    // Footer metadata, artwork, vinyl disc, QR, tagline
    drawSongFooter(
        canvas = canvas,
        context = context,
        type = type,
        card = card,
        cover = cover,
        config = config,
        palette = palette,
        leftX = marginH,
        rightX = CARD_W - marginH,
        topY = footerTop,
        artSize = footerArtSize,
        qrSize = qrSize,
        shareUrl = shareUrl.takeIf { qrActive },
    )

    return CardLayout(
        width = bitmap.width,
        height = bitmap.height,
        base = bitmap,
        rows = place(plan, marginH, wordsTop, contentW, config.alignment),
    )
}

private fun layoutGlassPanelFrame(
    context: Context,
    type: Fonts,
    card: LyricsShareRequest,
    displayLines: List<LyricsShareLine>,
    cover: Bitmap?,
    config: LyricsCardConfig,
    palette: PlaylistPosterPalette,
    transparent: Boolean,
    shareUrl: String?,
): CardLayout {
    val v = config.visibility
    val frameH = (config.ratio.fixedHeight ?: MAX_CARD_H.toInt()).toFloat()
    val panelW = when (config.ratio) {
        LyricsCardRatio.SQUARE -> 900f
        LyricsCardRatio.PORTRAIT -> 860f
        else -> STORY_PANEL_W
    }
    val panelPad = when (config.ratio) {
        LyricsCardRatio.SQUARE -> 46f
        else -> STORY_PAD
    }
    val left = (CARD_W - panelW) * 0.5f
    val contentW = panelW - panelPad * 2f

    val bandThumb = if (v.showArtwork) {
        if (config.ratio == LyricsCardRatio.SQUARE) 112f else STORY_THUMB
    } else 0f
    val qrActive = v.showQrCode && !shareUrl.isNullOrBlank()
    val qrSize = if (qrActive) 108f else 0f
    val bandContentH = maxOf(bandThumb, qrSize, 94f)
    val bandH = STORY_BAND_PAD * 1.7f + bandContentH
    val maxPanelH = when (config.ratio) {
        LyricsCardRatio.SQUARE -> 920f
        LyricsCardRatio.PORTRAIT -> 1140f
        else -> STORY_PANEL_MAX_H
    }
    val quoteReserve = if (v.showQuoteMark) 52f else 0f
    val lyricRoom = (maxPanelH - panelPad * 2f - bandH - quoteReserve).coerceAtLeast(180f)

    val plan = fittestPlan(
        type = type,
        lines = displayLines,
        room = lyricRoom,
        width = contentW,
        ladder = if (config.ratio == LyricsCardRatio.SQUARE) GLASS_SQUARE_LADDER else STORY_LADDER,
        primaryColor = palette.primaryText,
        secondaryColor = withAlpha(palette.secondaryText, 224),
        gapColor = withAlpha(palette.mutedText, 165),
    )

    val panelH = panelPad + quoteReserve + plan.content + panelPad + bandH
    requireLyricsCardFit(panelH, maxPanelH)
    val top = (frameH - panelH) * 0.5f
    val panel = RectF(left, top, left + panelW, top + panelH)

    val bitmap = Bitmap.createBitmap(CARD_W, frameH.roundToInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (!transparent) {
        drawStyledLyricsBackdrop(canvas, context, card, cover, config, palette, frameH)
    }

    // Translucent frosted panel
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    fill.color = if (transparent || palette.isDarkBackground) 0x26000000 else withAlpha(palette.surface, 220)
    canvas.drawRoundRect(panel, STORY_RADIUS, STORY_RADIUS, fill)
    if (transparent || palette.isDarkBackground) {
        fill.color = 0x22FFFFFF
        canvas.drawRoundRect(panel, STORY_RADIUS, STORY_RADIUS, fill)
    }
    val bandTop = panel.bottom - bandH
    canvas.save()
    canvas.clipPath(Path().apply { addRoundRect(panel, STORY_RADIUS, STORY_RADIUS, Path.Direction.CW) })
    fill.color = if (transparent || palette.isDarkBackground) 0x1AFFFFFF else withAlpha(palette.primaryText, 12)
    canvas.drawRect(panel.left, bandTop, panel.right, panel.bottom, fill)
    canvas.restore()

    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = if (transparent) 0x33FFFFFF else palette.border
    }
    canvas.drawRoundRect(panel, STORY_RADIUS, STORY_RADIUS, rim)

    val x = left + panelPad
    if (v.showQuoteMark) {
        val quotePaint = type.heading(86f, withAlpha(palette.accent, 200)).apply {
            if (config.alignment == LyricsTextAlignment.CENTERED) textAlign = Paint.Align.CENTER
        }
        val qx = if (config.alignment == LyricsTextAlignment.CENTERED) panel.centerX() else x - 2f
        canvas.drawText("“", qx, top + panelPad + 50f, quotePaint)
    }

    val thumbY = bandTop + (bandH - bandContentH) * 0.5f
    var textX = x
    if (v.showArtwork) {
        drawArtwork(canvas, cover, card.song.title, x, thumbY, bandThumb, false)
        textX = x + bandThumb + 24f
    }
    val rightEdge = left + panelW - panelPad
    if (qrActive && !shareUrl.isNullOrBlank()) {
        drawLyricsQr(canvas, shareUrl, rightEdge - qrSize, bandTop + (bandH - qrSize) * 0.5f, qrSize)
    }
    val qrReserve = if (qrActive) qrSize + 20f else 0f
    val room = (rightEdge - qrReserve - textX).coerceAtLeast(140f)

    val showArtist = v.showArtist && card.song.artist.isNotBlank()
    val albumText = card.song.albumName?.takeIf { v.showAlbum && it.isNotBlank() }
    val subCredit = listOfNotNull(
        card.song.artist.takeIf { showArtist },
        albumText,
    ).joinToString(" · ")
    val showSubCredit = subCredit.isNotEmpty()
    val linesCount = 1 + (if (showSubCredit) 1 else 0) + (if (v.showSonoraLogo) 1 else 0)
    val lineH = 40f
    var baseline = bandTop + (bandH - lineH * linesCount) * 0.5f + lineH - 8f

    val titlePaint = type.body(34f, palette.primaryText, bold = true)
    drawSingleLineFitted(canvas, card.song.title, titlePaint, textX, baseline, room)

    if (showSubCredit) {
        baseline += lineH
        val subPaint = type.body(30f, palette.secondaryText)
        drawSingleLineFitted(canvas, subCredit, subPaint, textX, baseline, room)
    }
    if (v.showSonoraLogo) {
        baseline += lineH
        drawLyricsBrandInline(
            canvas = canvas,
            context = context,
            type = type,
            x = textX,
            baselineY = baseline,
            tint = withAlpha(palette.primaryText, 185),
            tagline = if (v.showTagline) context.getString(R.string.sonora_canvas_tagline) else null,
            taglineColor = palette.mutedText,
            maxWidth = room,
        )
    }

    return CardLayout(
        width = bitmap.width,
        height = bitmap.height,
        base = bitmap,
        rows = place(plan, x, top + panelPad + quoteReserve, contentW, config.alignment),
    )
}

private fun drawSongFooter(
    canvas: Canvas,
    context: Context,
    type: Fonts,
    card: LyricsShareRequest,
    cover: Bitmap?,
    config: LyricsCardConfig,
    palette: PlaylistPosterPalette,
    leftX: Float,
    rightX: Float,
    topY: Float,
    artSize: Float,
    qrSize: Float,
    shareUrl: String?,
) {
    val v = config.visibility
    val discOffset = if (config.style == LyricsCardStyle.LINER_NOTES && v.showArtwork) artSize * 0.30f else 0f

    if (v.showArtwork && artSize > 0f) {
        if (config.style == LyricsCardStyle.LINER_NOTES) {
            drawCompactVinylDisc(
                canvas = canvas,
                cx = leftX + artSize * 0.30f + artSize * 0.45f,
                cy = topY + artSize * 0.5f,
                radius = artSize * 0.45f,
                labelColor = palette.vinylLabel,
            )
        }
        drawArtwork(canvas, cover, card.song.title, leftX, topY, artSize, false)
    }

    if (!shareUrl.isNullOrBlank() && qrSize > 0f) {
        val qrLeft = rightX - qrSize
        drawLyricsQr(canvas, shareUrl, qrLeft, topY, qrSize)
        val capPaint = type.label(18f, palette.mutedText, tracking = 0.03f).apply {
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            context.getString(R.string.sonora_canvas_scan_to_listen),
            qrLeft + qrSize * 0.5f,
            topY + qrSize + 20f,
            capPaint,
        )
    }

    val textX = if (v.showArtwork && artSize > 0f) leftX + artSize + discOffset + 30f else leftX
    val qrReserve = if (!shareUrl.isNullOrBlank() && qrSize > 0f) qrSize + 26f else 0f
    val maxTextW = (rightX - qrReserve - textX).coerceAtLeast(160f)

    val artistText = card.song.artist.takeIf { v.showArtist && it.isNotBlank() }
    val albumText = card.song.albumName?.takeIf { v.showAlbum && it.isNotBlank() }
    val showTagline = v.showTagline

    val titlePaint = type.body(44f, palette.primaryText, bold = true)
    val subPaint = type.body(36f, palette.secondaryText)
    val albumPaint = type.body(30f, palette.mutedText)

    val totalTextLines = 1 + (if (artistText != null) 1 else 0) + (if (albumText != null) 1 else 0)
    val lineStep = 48f
    var baseline = if (artSize > 0f) {
        topY + (artSize - totalTextLines * lineStep).coerceAtLeast(0f) * 0.5f + 40f
    } else {
        topY + 42f
    }

    drawSingleLineFitted(canvas, card.song.title, titlePaint, textX, baseline, maxTextW)
    if (artistText != null) {
        baseline += lineStep
        drawSingleLineFitted(canvas, artistText, subPaint, textX, baseline, maxTextW)
    }
    if (albumText != null) {
        baseline += 40f
        drawSingleLineFitted(canvas, albumText, albumPaint, textX, baseline, maxTextW)
    }
    if (showTagline) {
        val tagPaint = type.body(24f, palette.mutedText)
        val tagY = topY + maxOf(artSize, 96f) + 34f
        canvas.drawText(context.getString(R.string.sonora_canvas_tagline), leftX, tagY, tagPaint)
    }
}

private fun drawLyricsBrandMark(
    canvas: Canvas,
    context: Context,
    type: Fonts,
    rightX: Float,
    baselineY: Float,
    palette: PlaylistPosterPalette,
) {
    val tint = if (palette.useLightLogo) 0xEBFFFFFF.toInt() else 0xEB141418.toInt()
    val brand = type.heading(40f, tint).apply { textAlign = Paint.Align.RIGHT }
    canvas.drawText(BRAND, rightX, baselineY, brand)
    val wordW = brand.measureText(BRAND)
    val mark = runCatching { ResourcesCompat.getDrawable(context.resources, R.drawable.ic_logo, null) }.getOrNull()
        ?: return
    val size = 42f
    val markLeft = rightX - wordW - 14f - size
    val markTop = baselineY - 36f
    mark.mutate().setTint(tint)
    mark.setBounds(markLeft.toInt(), markTop.toInt(), (markLeft + size).toInt(), (markTop + size).toInt())
    mark.draw(canvas)
}

private fun drawLyricsBrandInline(
    canvas: Canvas,
    context: Context,
    type: Fonts,
    x: Float,
    baselineY: Float,
    tint: Int,
    tagline: String?,
    taglineColor: Int,
    maxWidth: Float,
) {
    val brand = type.body(28f, tint, bold = true)
    val mark = runCatching { ResourcesCompat.getDrawable(context.resources, R.drawable.ic_logo, null) }.getOrNull()
    var cursorX = x
    if (mark != null) {
        val markH = 22f
        val markW = markH * mark.intrinsicWidth / mark.intrinsicHeight.coerceAtLeast(1)
        mark.mutate().setTint(tint)
        mark.setBounds(
            cursorX.toInt(), (baselineY - markH).toInt(),
            (cursorX + markW).toInt(), baselineY.toInt(),
        )
        mark.draw(canvas)
        cursorX += markW + 8f
    }
    val brandText = if (tagline != null) "$BRAND · $tagline" else BRAND
    drawSingleLineFitted(
        canvas = canvas,
        text = brandText,
        paint = if (tagline != null) type.body(26f, taglineColor, bold = true) else brand,
        x = cursorX,
        baselineY = baselineY,
        maxWidth = (maxWidth - (cursorX - x)).coerceAtLeast(60f),
    )
}

private fun drawLyricsQr(
    canvas: Canvas,
    url: String,
    left: Float,
    top: Float,
    size: Float,
) {
    val matrix = runCatching {
        QRCodeWriter().encode(
            url,
            BarcodeFormat.QR_CODE,
            128,
            128,
            mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 0,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            ),
        )
    }.getOrNull() ?: return

    val modules = matrix.width
    if (modules <= 0) return
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFDFDFD.toInt() }
    canvas.drawRoundRect(RectF(left, top, left + size, top + size), 16f, 16f, bgPaint)

    val pad = size * 0.11f
    val inner = (size - pad * 2f).coerceAtLeast(16f)
    val cell = inner / modules
    val dot = cell * 0.88f
    val radius = dot * 0.28f
    val inset = (cell - dot) * 0.5f
    val ox = left + pad
    val oy = top + pad
    val modPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111116.toInt() }
    val r = RectF()
    for (y in 0 until modules) {
        for (x in 0 until modules) {
            if (!matrix.get(x, y)) continue
            val l = ox + x * cell + inset
            val t = oy + y * cell + inset
            r.set(l, t, l + dot, t + dot)
            canvas.drawRoundRect(r, radius, radius, modPaint)
        }
    }
}

private fun drawCompactVinylDisc(canvas: Canvas, cx: Float, cy: Float, radius: Float, labelColor: Int) {
    val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF151519.toInt() }
    canvas.drawCircle(cx, cy, radius, disc)
    val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = 0x26FFFFFF
    }
    canvas.drawCircle(cx, cy, radius * 0.78f, groove)
    canvas.drawCircle(cx, cy, radius * 0.56f, groove)
    val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = labelColor }
    canvas.drawCircle(cx, cy, radius * 0.34f, label)
    val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEAEAEA.toInt() }
    canvas.drawCircle(cx, cy, radius * 0.08f, hole)
}

private fun drawSingleLineFitted(
    canvas: Canvas,
    text: String,
    paint: Paint,
    x: Float,
    baselineY: Float,
    maxWidth: Float,
) {
    if (text.isEmpty() || maxWidth <= 1f) return
    val fitted = TextUtils.ellipsize(text, TextPaint(paint), maxWidth, TextUtils.TruncateAt.END)
    canvas.drawText(fitted, 0, fitted.length, x, baselineY, paint)
}

/**
 * Draws the card at a moment of the song, the way the player's lyrics panel
 * draws the same lines at that moment.
 *
 * Not a lookalike: the arithmetic is the panel's own, read off the same
 * [LyricLine] — [LyricLine.revealedChars] for how far the sweep has got,
 * syllable by syllable; [LyricLine.wordLift] for the word rising as it is sung
 * and settling once it is past; [GrowingWord] for a held word swelling letter
 * by letter, with its bloom. The panel's distances become ratios of the type
 * size here, so they hold at whatever size the card's ladder landed on: the
 * 30dp feather, the 2dp rise and the 6dp glow, all against its 34sp headline.
 * On the active line, unsung words sit at [UNSUNG_ALPHA] until the sweep
 * reaches them. Surrounding lines use a gentler fade over the backdrop.
 *
 * With no position — the still card — every line is drawn lit.
 *
 * Not thread-safe: it reuses its paints. One instance per thread that draws.
 */
internal class LyricsCardPainter internal constructor(
    private val layout: CardLayout,
    private val lines: List<LyricsShareLine>,
    val artworkSwatches: List<Int> = emptyList(),
) {
    val width: Int get() = layout.width
    val height: Int get() = layout.height

    private val basePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val scratch = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fade = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val growth = CharGrowth()
    private val glowFilters = mutableMapOf<Float, BlurMaskFilter>()

    /** Each line's place among the sung lines (gaps don't count), for the falloff. */
    private val rank = IntArray(lines.size).also { ranks ->
        var next = 0
        lines.forEachIndexed { index, line -> ranks[index] = if (line.isGap) -1 else next++ }
    }

    /** The card at [positionMs] (track time; null for the still card), into [into] when given. */
    fun render(positionMs: Long?, into: Bitmap? = null): Bitmap {
        val bitmap = into ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width.toFloat() / width, bitmap.height.toFloat() / height)
        drawOn(canvas, positionMs)
        return bitmap
    }

    fun previewBitmap(maxSide: Int = 720): Bitmap {
        val scale = (maxSide.toFloat() / maxOf(width, height)).coerceAtMost(1f)
        return Bitmap.createBitmap(
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
    }

    /** Draws the card onto [canvas] at the card's own pixel size. */
    fun drawOn(canvas: Canvas, positionMs: Long?) {
        canvas.drawBitmap(layout.base, 0f, 0f, basePaint)
        val active = positionMs?.let(::activeLine) ?: -1
        val activeRank = if (active >= 0 && positionMs != null) {
            val start = lines[active].startMs ?: lines[active].timing?.timeMs ?: positionMs
            val current = rank[active].toFloat()
            val fraction = ((positionMs - start) / HANDOFF_MS).coerceIn(0f, 1f)
            if (current == 0f) current else current - 1f + fraction * fraction * (3f - 2f * fraction)
        } else -1f
        for (placed in layout.rows) drawRow(canvas, placed, positionMs, active, activeRank)
    }

    /** The line being sung at [positionMs]: the last one to have started, or the first. */
    private fun activeLine(positionMs: Long): Int {
        var first = -1
        var last = -1
        lines.forEachIndexed { index, line ->
            if (line.isGap) return@forEachIndexed
            val start = line.startMs ?: line.timing?.timeMs ?: return@forEachIndexed
            if (first < 0) first = index
            if (positionMs >= start) last = index
        }
        return if (last >= 0) last else first
    }

    private fun drawRow(canvas: Canvas, placed: PlacedRow, positionMs: Long?, active: Int, activeRank: Float) {
        val row = placed.row
        val line = lines.getOrNull(row.line)
        if (positionMs == null || line == null || active < 0) {
            canvas.drawText(row.text, placed.x, placed.baseline, row.paint)
            return
        }
        if (row.isGap) {
            val start = line.startMs
            val end = line.endMs
            if (start == null || end == null || positionMs !in start..end) {
                canvas.drawText(row.text, placed.x, placed.baseline, row.paint)
                return
            }
            val fill = (positionMs - start).toFloat() / (end - start).coerceAtLeast(1L)
            val radius = row.paint.textSize * 0.12f
            scratch.set(row.paint)
            repeat(3) { dot ->
                val lit = (fill * 3f - dot).coerceIn(0f, 1f)
                scratch.alpha = (row.paint.alpha * (0.35f + 0.65f * lit)).roundToInt()
                canvas.drawCircle(placed.x + radius * (1f + 3f * dot), placed.baseline - radius, radius, scratch)
            }
            return
        }
        val timing = line.timing
        val distance = kotlin.math.abs(rank[row.line] - activeRank).coerceAtMost(LINE_FALLOFF.lastIndex.toFloat())
        val step = distance.toInt()
        val blend = distance - step
        val dimmed = LINE_FALLOFF[step] + (LINE_FALLOFF[minOf(step + 1, LINE_FALLOFF.lastIndex)] - LINE_FALLOFF[step]) * blend
        val alpha = (row.paint.alpha * dimmed).roundToInt()
        if (row.line != active) {
            scratch.set(row.paint)
            scratch.alpha = alpha
            canvas.drawText(row.text, placed.x, placed.baseline, scratch)
            return
        }
        val start = line.startMs ?: timing?.timeMs ?: 0L
        val swept = timing != null && timing.isWordSynced && !row.rtl

        if (!swept) {
            // No word timings (or a script the sweep can't follow): the line
            // lights whole the moment it starts, as the panel's does.
            val lit = if (positionMs >= start) 1f else UNSUNG_ALPHA
            scratch.set(row.paint)
            scratch.alpha = (alpha * lit).roundToInt()
            canvas.drawText(row.text, placed.x, placed.baseline, scratch)
            return
        }
        timing!!
        // How far the sweep has got, in this row's own characters.
        val revealedInLine = if (row.isSub) {
            val lead = timing.text.length.coerceAtLeast(1)
            (timing.revealedChars(positionMs) / lead).coerceIn(0f, 1f) * (line.subText?.length ?: 0)
        } else {
            timing.revealedChars(positionMs)
        }
        val revealed = (revealedInLine - row.start).coerceIn(0f, row.text.length.toFloat())
        val sung = positionMs >= timing.endMs
        val dim = if (sung) 1f else UNSUNG_ALPHA
        val lifts = !row.isSub

        // The unsung copy underneath, then the lit one over it up to the sweep.
        scratch.set(row.paint)
        scratch.alpha = (alpha * dim).roundToInt()
        drawPieces(canvas, placed, scratch, positionMs, timing, lifts, bloom = false)
        if (revealed <= 0f || (sung && revealed >= row.text.length)) return

        scratch.alpha = alpha
        if (revealed >= row.text.length) {
            drawPieces(canvas, placed, scratch, positionMs, timing, lifts, bloom = true)
            return
        }
        val size = row.paint.textSize
        val edge = placed.x + sweepX(row, revealed, if (row.isSub) emptyList() else timing.sweepSpans)
        // The feather runs ahead of the sweep, into what is still to come, and
        // grows in over the first stretch of each row — the panel's own wipe.
        val feather = minOf(size * FEATHER_RATIO, edge - placed.x)
        val top = placed.baseline + row.paint.ascent() - size * HEADROOM_RATIO
        val bottom = placed.baseline + row.paint.descent() + size * 0.1f
        val save = canvas.saveLayer(0f, top, layout.width.toFloat(), bottom, null)
        canvas.clipRect(0f, top, edge + feather, bottom)
        drawPieces(canvas, placed, scratch, positionMs, timing, lifts, bloom = true)
        if (feather > 0.5f) {
            fade.shader = LinearGradient(
                edge, 0f, edge + feather, 0f,
                Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, top, layout.width.toFloat(), bottom, fade)
        }
        canvas.restoreToCount(save)
    }

    /**
     * The row's text with each word at its lift. A held word swells and glows
     * one complete text cluster at a time.
     */
    private fun drawPieces(
        canvas: Canvas,
        placed: PlacedRow,
        paint: Paint,
        positionMs: Long,
        timing: LyricLine,
        lifts: Boolean,
        bloom: Boolean,
    ) {
        val row = placed.row
        val text = row.text
        if (!lifts) {
            canvas.drawText(text, placed.x, placed.baseline, paint)
            return
        }
        val size = paint.textSize
        val rise = size * RISE_RATIO
        val rowStart = row.start
        val rowEnd = rowStart + text.length
        val boundaries = row.clusterBoundaries
        val advances = row.clusterAdvances
        val hasMotion = timing.wordSpans.indices.any { index ->
            val span = timing.wordSpans[index]
            span.last >= rowStart && span.first < rowEnd &&
                (timing.wordLift(index, positionMs) != 0f ||
                    timing.growingAt(index)?.let { positionMs in it.startMs..it.restsAtMs } == true)
        }
        if (!hasMotion) {
            canvas.drawText(text, placed.x, placed.baseline, paint)
            return
        }
        fun run(from: Int, to: Int, dy: Float) {
            if (to <= from) return
            canvas.drawTextRun(text, boundaries[from], boundaries[to], 0, text.length,
                placed.x + advances[from], placed.baseline + dy, false, paint)
        }
        var cursor = 0
        timing.wordSpans.forEachIndexed { index, span ->
            // A cluster belongs to the timed span containing its first code unit.
            // Both ends round up so a timing split cannot draw the cluster twice.
            val from = maxOf(cursor, boundaries.boundaryAtOrAfter((span.first - rowStart).coerceAtLeast(0)))
            val to = boundaries.boundaryAtOrAfter(minOf(span.last + 1, rowEnd) - rowStart)
            if (to <= from) return@forEachIndexed
            run(cursor, from, 0f)
            val grow = timing.growingAt(index)
            if (grow != null && positionMs >= grow.startMs && positionMs <= grow.restsAtMs) {
                for (k in from until to) {
                    val clusterStart = boundaries[k]
                    val clusterEnd = boundaries[k + 1]
                    grow.sampleInto(rowStart + clusterStart - span.first, positionMs, growth)
                    val left = placed.x + advances[k]
                    val w = advances[k + 1] - advances[k]
                    val x = left + growth.shift * size
                    val cx = x + w / 2f
                    val y = placed.baseline - growth.rise * rise
                    canvas.save()
                    canvas.scale(growth.scale, growth.scale, cx, y)
                    if (bloom && growth.bloom > 0.01f) {
                        glow.set(paint)
                        glow.alpha = (paint.alpha * growth.bloom.coerceAtMost(1f)).roundToInt()
                        glow.maskFilter = glowFilters.getOrPut(size) { BlurMaskFilter(size * GLOW_RATIO, BlurMaskFilter.Blur.NORMAL) }
                        canvas.drawTextRun(text, clusterStart, clusterEnd, 0, text.length, x, y, false, glow)
                    }
                    canvas.drawTextRun(text, clusterStart, clusterEnd, 0, text.length, x, y, false, paint)
                    canvas.restore()
                }
            } else {
                run(from, to, -timing.wordLift(index, positionMs) * rise)
            }
            cursor = to
        }
        run(cursor, boundaries.lastIndex, 0f)
    }

    /** Where [chars] characters into [row] falls, from the row's left edge. */
    private fun sweepX(row: Row, chars: Float, spans: List<IntRange>): Float {
        val at = row.start + chars
        // Within a timed piece the edge crosses its width at a steady pace.
        val piece = spans.firstOrNull { at >= it.first && at < it.last + 1 }
        if (piece != null && piece.first >= row.start && piece.last + 1 <= row.start + row.text.length) {
            val from = row.advanceAt((piece.first - row.start).toFloat())
            val to = row.advanceAt((piece.last + 1 - row.start).toFloat())
            return from + (to - from) * (at - piece.first) / (piece.last + 1 - piece.first)
        }
        return row.advanceAt(chars)
    }
}

/**
 * The player's backdrop alone, [height] tall at the card's width: what the
 * share video sits on when it has no animated cover to play under the words.
 */
internal fun renderLyricsShareBackdrop(card: LyricsShareRequest, height: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(CARD_W, height, Bitmap.Config.ARGB_8888)
    drawPlayerBackdrop(Canvas(bitmap), card.backdrop, height.toFloat())
    return bitmap
}

internal suspend fun renderLyricsShareBackdrop(
    context: Context,
    card: LyricsShareRequest,
    config: LyricsCardConfig,
    height: Int,
    appDarkTheme: Boolean = true,
): Bitmap {
    val cover = card.artworkUrl?.let { loadBitmap(context, it) }
    val palette = resolveLyricsPalette(cover, config, transparent = false, appDarkTheme = appDarkTheme)
    val bitmap = Bitmap.createBitmap(CARD_W, height, Bitmap.Config.ARGB_8888)
    drawStyledLyricsBackdrop(Canvas(bitmap), context, card, cover, config, palette, height.toFloat())
    return bitmap
}

private fun drawStyledLyricsBackdrop(
    canvas: Canvas,
    context: Context,
    card: LyricsShareRequest,
    cover: Bitmap?,
    config: LyricsCardConfig,
    palette: PlaylistPosterPalette,
    height: Float,
) {
    val w = CARD_W.toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    when (config.style) {
        LyricsCardStyle.LIQUID_GLASS -> {
            canvas.drawColor(palette.ambientBottom)
            if (cover != null && !cover.isRecycled) {
                val blurred = PlaylistArtworkLoader.getOrCreateBlurredBackdrop(
                    cover,
                    card.artworkUrl ?: card.song.videoId,
                )
                val scale = maxOf(w / blurred.width.coerceAtLeast(1), height / blurred.height.coerceAtLeast(1))
                val dx = (w - blurred.width * scale) * 0.5f
                val dy = (height - blurred.height * scale) * 0.5f
                val save = canvas.save()
                canvas.translate(dx, dy)
                canvas.scale(scale, scale)
                canvas.drawBitmap(blurred, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                canvas.restoreToCount(save)
            } else if (card.backdrop != null) {
                drawPlayerBackdrop(canvas, card.backdrop, height)
            }
            val veilTop = withAlpha(palette.ambientTop, if (palette.isDarkBackground) 140 else 176)
            val veilBot = withAlpha(palette.ambientBottom, if (palette.isDarkBackground) 196 else 214)
            paint.shader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(veilTop, veilBot),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, height, paint)
        }

        LyricsCardStyle.AMBIENT -> {
            if (config.colorMode == PlaylistColorMode.ARTWORK && card.backdrop != null) {
                drawPlayerBackdrop(canvas, card.backdrop, height)
                paint.shader = LinearGradient(
                    0f, 0f, 0f, height,
                    intArrayOf(withAlpha(palette.ambientTop, 92), withAlpha(palette.ambientBottom, 168)),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, height, paint)
            } else {
                paint.shader = LinearGradient(
                    0f, 0f, w * 0.35f, height,
                    intArrayOf(palette.ambientTop, palette.ambientMid, palette.ambientBottom),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, height, paint)
            }
            paint.shader = RadialGradient(
                w * 0.28f, height * 0.25f, maxOf(w, height) * 0.72f,
                intArrayOf(withAlpha(palette.radialGlow, if (palette.isDarkBackground) 128 else 90), 0),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, height, paint)
        }

        LyricsCardStyle.EDITORIAL -> {
            paint.shader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(palette.ambientTop, palette.ambientBottom),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, height, paint)
        }

        LyricsCardStyle.LINER_NOTES -> {
            paint.shader = LinearGradient(
                0f, 0f, w, height,
                intArrayOf(palette.ambientTop, palette.ambientMid, palette.ambientBottom),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, height, paint)
            paint.shader = null
            val tile = getOrBuildLyricsGrainTile()
            val grainPaint = Paint().apply {
                alpha = if (palette.isDarkBackground) 15 else 18
                shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            }
            canvas.drawRect(0f, 0f, w, height, grainPaint)
        }
    }
}

@Volatile
private var lyricsGrainTile: Bitmap? = null

private fun getOrBuildLyricsGrainTile(): Bitmap {
    lyricsGrainTile?.takeIf { !it.isRecycled }?.let { return it }
    val size = 128
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(size * size)
    val rng = Random(20261209)
    for (i in pixels.indices) {
        val luma = rng.nextInt(256)
        pixels[i] = (0xFF shl 24) or (luma shl 16) or (luma shl 8) or luma
    }
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    lyricsGrainTile = bmp
    return bmp
}

/**
 * The player's own backdrop — the one the lyrics were picked over — cropped to
 * fill the card from its middle, so the card is in the colours the player was.
 * Black where none was recorded (a full-screen Canvas video draws nothing a
 * layer can keep).
 */
private fun drawPlayerBackdrop(canvas: Canvas, backdrop: ImageBitmap?, height: Float) {
    canvas.drawColor(Color.BLACK)
    val source = backdrop?.asAndroidBitmap() ?: return
    // A software canvas can't draw a hardware bitmap, which is what a layer gives.
    val image = if (source.config == Bitmap.Config.HARDWARE) {
        source.copy(Bitmap.Config.ARGB_8888, false) ?: return
    } else {
        source
    }
    val scale = maxOf(CARD_W / image.width.toFloat(), height / image.height)
    val w = image.width * scale
    val h = image.height * scale
    val dst = RectF((CARD_W - w) / 2f, (height - h) / 2f, (CARD_W + w) / 2f, (height + h) / 2f)
    canvas.drawBitmap(image, null, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
}

// ── Fitting ────────────────────────────────────────────────────────────────

internal class Row internal constructor(
    val text: String,
    val paint: Paint,
    val height: Float,
    val gapBefore: Float,
    /** Drawn centred rather than off the left edge — the gap marker. */
    val centered: Boolean = false,
    val isGap: Boolean = false,
    /** Which of the request's lines this row belongs to. */
    val line: Int = -1,
    /** Where the row starts in its line's text (or in its sub-line's, for [isSub]). */
    val start: Int = 0,
    /** The translation or romanization under the line, rather than the line itself. */
    val isSub: Boolean = false,
    /** Right-to-left text, which lights whole rather than sweeping. */
    val rtl: Boolean = false,
) {
    val clusterBoundaries by lazy { lyricCardClusterBoundaries(text, paint, rtl) }
    val clusterAdvances by lazy {
        FloatArray(clusterBoundaries.size) { paint.measureText(text, 0, clusterBoundaries[it]) }
    }

    /** Sweep continuously between measured cluster edges. */
    fun advanceAt(offset: Float): Float {
        val end = clusterBoundaries.boundaryAtOrAfter(kotlin.math.ceil(offset).toInt())
        if (end == 0) return 0f
        val startOffset = clusterBoundaries[end - 1]
        val fraction = (offset - startOffset) / (clusterBoundaries[end] - startOffset)
        return clusterAdvances[end - 1] + (clusterAdvances[end] - clusterAdvances[end - 1]) * fraction
    }
}

/** The rows at one size, with everything needed to place them. */
private class Plan(val rows: List<Row>, val ascent: Float) {
    /** Distance from the top of the first line to the bottom of the last. */
    val content: Float
        get() = ascent + rows.fold(0f) { total, row -> total + row.gapBefore + row.height }
}

/**
 * The largest size on [FIT_LADDER] whose rows still fit in [room], or the
 * bottom rung when none of them do.
 *
 * The bottom rung is a floor rather than a last resort: under it the type stops
 * being worth sharing, so the frame grows to hold the words instead of the
 * words shrinking to hold the frame. That the player budgets characters at the
 * pick is what keeps this branch from ever being reached in practice.
 */
private fun fittestPlan(
    type: Fonts,
    lines: List<LyricsShareLine>,
    room: Float,
    width: Float = CARD_CONTENT_W,
    ladder: FloatArray = FIT_LADDER,
    primaryColor: Int = Color.WHITE,
    secondaryColor: Int = SUB_COLOR,
    gapColor: Int = 0x66FFFFFF.toInt(),
): Plan {
    for (size in ladder) {
        val plan = planAt(type, lines, size, width, primaryColor, secondaryColor, gapColor)
        if (plan.content <= room) return plan
    }
    return planAt(type, lines, ladder.last(), width, primaryColor, secondaryColor, gapColor)
}

/**
 * The rows at one [size], set in the face the lyrics panel draws with.
 */
private fun planAt(
    type: Fonts,
    lines: List<LyricsShareLine>,
    size: Float,
    width: Float,
    primaryColor: Int = Color.WHITE,
    secondaryColor: Int = SUB_COLOR,
    gapColor: Int = 0x66FFFFFF.toInt(),
): Plan {
    val primary = type.heading(size, primaryColor).apply { letterSpacing = TRACKING }
    val subSize = (size * SUB_RATIO).coerceAtLeast(SUB_FLOOR)
    val secondary = type.heading(subSize, secondaryColor).apply { letterSpacing = SUB_TRACKING }

    val rows = mutableListOf<Row>()
    lines.forEachIndexed { index, line ->
        if (line.isGap) {
            val marker = type.body(size * 0.65f, gapColor)
            val markerHeight = marker.descent() - marker.ascent()
            rows += Row("(...)", marker, markerHeight, 0f, isGap = true, line = index)
            return@forEachIndexed
        }
        var firstOfLine = true
        fun add(text: String, paint: Paint, height: Float, start: Int, isSub: Boolean, rtl: Boolean) {
            // One verse line is one paragraph: its first row carries the space
            // above it and its wraps sit tight underneath, so a phrase reads as
            // a block rather than as a list of separate sentences.
            val gap = when {
                rows.isEmpty() -> 0f
                firstOfLine && index > 0 -> size * 0.55f
                else -> 0f
            }
            rows += Row(text, paint, height, gap, line = index, start = start, isSub = isSub, rtl = rtl)
            firstOfLine = false
        }
        // Each row remembers where it starts in its line, so the sweep — which
        // counts characters of the whole line — can be found within it.
        fun rows(source: String, paint: Paint, height: Float, isSub: Boolean) {
            val rtl = isRtl(source)
            var cursor = 0
            wrapLyricsCardText(source, paint, width, rtl).forEach { piece ->
                val at = source.indexOf(piece, cursor).takeIf { it >= 0 } ?: cursor
                cursor = at + piece.length
                add(piece, paint, height, at, isSub, rtl)
            }
        }
        rows(line.text, primary, size * LEAD, isSub = false)
        val sub = line.subText
        if (!sub.isNullOrBlank() && sub != line.text) {
            rows(sub, secondary, subSize * SUB_LEAD, isSub = true)
        }
    }
    return Plan(rows, -primary.ascent())
}

// ── Text ───────────────────────────────────────────────────────────────────

/** Boundaries accepted by both Unicode segmentation and the card's text shaper. */
internal fun lyricCardClusterBoundaries(text: String, paint: Paint, rtl: Boolean = false): IntArray {
    val breaks = BreakIterator.getCharacterInstance(java.util.Locale.ROOT).apply { setText(text) }
    val chars = text.toCharArray()
    val boundaries = mutableListOf(0)
    var offset = breaks.next()
    while (offset in 1 until text.length) {
        if (paint.getTextRunCursor(chars, 0, chars.size, rtl, offset, Paint.CURSOR_AT) == offset &&
            !joinsIndicConjunct(text, offset)
        ) {
            boundaries += offset
        }
        offset = breaks.next()
    }
    if (text.isNotEmpty()) boundaries += text.length
    return boundaries.toIntArray()
}

/** Older Android releases may expose a cursor stop after a virama. */
private fun joinsIndicConjunct(text: String, offset: Int): Boolean {
    if (!Character.isLetter(text.codePointAt(offset))) return false
    val previous = text.codePointBefore(offset)
    val beforeJoiner = offset - Character.charCount(previous)
    val linker = if (previous == 0x200D && beforeJoiner > 0) text.codePointBefore(beforeJoiner) else previous
    return UCharacter.getCombiningClass(linker) == 9 // Virama
}

private fun IntArray.boundaryAtOrAfter(offset: Int): Int {
    val found = binarySearch(offset)
    return if (found >= 0) found else (-found - 1).coerceAtMost(lastIndex)
}

/** Prefer wrapping at spaces. When a word is too wide, wrap between clusters. */
internal fun wrapLyricsCardText(text: String, paint: Paint, width: Float, rtl: Boolean = false): List<String> {
    val boundaries = lyricCardClusterBoundaries(text, paint, rtl)
    val chars = text.toCharArray()
    val rows = mutableListOf<String>()
    fun isSpace(index: Int): Boolean =
        index < boundaries.lastIndex &&
            boundaries[index + 1] == boundaries[index] + 1 && text[boundaries[index]].isWhitespace()

    var start = 0
    while (start < boundaries.lastIndex) {
        while (isSpace(start)) start++
        if (start == boundaries.lastIndex) break
        val from = boundaries[start]
        val fit = from + paint.breakText(chars, from, chars.size - from, width, null)
        var end = boundaries.boundaryAtOrAfter(fit)
        if (boundaries[end] > fit) end--
        end = end.coerceAtLeast(start + 1)
        if (end < boundaries.lastIndex && !isSpace(end)) {
            val space = (end - 1 downTo start + 1).firstOrNull(::isSpace)
            if (space != null) end = space
        }
        var contentEnd = end
        while (isSpace(contentEnd - 1)) contentEnd--
        rows += text.substring(from, boundaries[contentEnd])
        start = end
    }
    return rows.ifEmpty { listOf("") }
}

// ── Card geometry ──────────────────────────────────────────────────────────

private const val CARD_W = 1080

/**
 * 9:16 — a ceiling on the height, not the height itself. The card is grown to
 * its passage and only ever comes out this tall when the passage demands it.
 */
private const val MAX_CARD_H = 1920f

private const val CARD_MARGIN = 72f
private const val CARD_CONTENT_W = CARD_W - CARD_MARGIN * 2

private const val LOGO_GAP = 20f
private const val BRAND = "Sonora"

/** Baseline of the mark at the top right, and just under it where the gap starts. */
private const val HEADER_BASELINE = 132f
private const val HEADER_BOTTOM = 170f

/** Air kept between the fixed furniture and the passage, both ends alike. */
private const val GAP_ABOVE_BODY = 20f
private const val GAP_BELOW_BODY = 20f

/** The sleeve square in the footer, and the air kept under it. */
private const val FOOTER_THUMB = 160f
private const val FOOTER_PAD = 96f

/** Smallest the translation line is allowed to get before it stops being legible. */
private const val SUB_FLOOR = 24f

// ── The panel's animation, as ratios of the type size ──────────────────────
// PlayerLyrics' own numbers, divided by the 34sp its headline is set at.

/** The words not yet sung: the panel's UNSUNG_ALPHA. */
private const val UNSUNG_ALPHA = 0.45f

/** Keep surrounding lyrics readable against artwork and moving footage. */
private val LINE_FALLOFF = floatArrayOf(1f, 0.78f, 0.70f, 0.64f, 0.60f)
private const val HANDOFF_MS = 450f

/** The sweep's soft leading edge: WIPE_FEATHER, 30dp. */
private const val FEATHER_RATIO = 30f / 34f

/** A sung word's lift: WORD_RISE, 2dp. */
private const val RISE_RATIO = 2f / 34f

/** Room above a row for a lifted, swelling letter: GROW_HEADROOM rises and the swell. */
private const val HEADROOM_RATIO = 0.35f

/** The bloom behind a held letter: GLOW_RADIUS, 6dp. */
private const val GLOW_RATIO = 6f / 34f

internal fun isRtl(text: String): Boolean =
    !java.text.Bidi(text, java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight()

/** Small visual correction so the omission marker sits below the line above. */
private const val GAP_MARKER_OFFSET = 0.18f

/**
 * The sizes tried, largest first.
 *
 * A ladder rather than a search: a dozen candidates is nothing to lay out, and
 * stepping by a visible amount keeps two cards with adjacent line counts from
 * coming out nearly the same size and reading as a mistake.
 *
 * The last rung doubles as the floor — see [fittestPlan] for why the frame is
 * what gives way under it rather than the type.
 */
private val FIT_LADDER = floatArrayOf(96f, 88f, 80f, 72f, 64f, 56f, 50f, 44f, 38f, 32f)

// ── The story ──────────────────────────────────────────────────────────────

/** The card in the middle of the story: about 70% of the frame's width. */
private const val STORY_PANEL_W = 760f

/** Tallest it grows, clear of a story app's header and reply bar. */
private const val STORY_PANEL_MAX_H = 1280f
private const val STORY_PAD = 52f
private const val STORY_RADIUS = 44f
private const val STORY_THUMB = 128f
/** Air above and below the sleeve inside the song's band. */
private const val STORY_BAND_PAD = 40f

/** Smaller than the card's: the story is a quote in a frame, not a poster of it. */
private val STORY_LADDER = floatArrayOf(60f, 56f, 52f, 48f, 44f, 40f, 36f, 32f)
private val PORTRAIT_LADDER = floatArrayOf(76f, 70f, 64f, 58f, 52f, 46f, 40f, 34f)
private val SQUARE_LADDER = floatArrayOf(66f, 60f, 54f, 48f, 42f, 36f, 32f)
private val GLASS_SQUARE_LADDER = floatArrayOf(54f, 50f, 46f, 42f, 38f, 34f, 30f)

// ── The panel's type, as ratios ────────────────────────────────────────────
// Every number here is one the lyrics panel uses, divided by the size it uses
// it at so it holds at whatever size the ladder lands on.

/** Tracking of the panel's headline: -0.7sp against its 34sp. */
private const val TRACKING = -0.7f / 34f

/** The same -0.7sp, against the 20sp it sets the line underneath in. */
private const val SUB_TRACKING = -0.7f / 20f

/** Line advance: 41sp over 34sp for the words, 25sp over 20sp for the sub. */
private const val LEAD = 41f / 34f
private const val SUB_LEAD = 25f / 20f

/** The sub-line against the words above it, and the white it is drawn in. */
private const val SUB_RATIO = 20f / 34f
private val SUB_COLOR = 0xD9FFFFFF.toInt()

internal class LyricsCardOverflowException : IllegalArgumentException("Lyrics do not fit the selected frame")
internal fun requireLyricsCardFit(required: Float, available: Float) {
    if (required > available + 0.5f) throw LyricsCardOverflowException()
}
