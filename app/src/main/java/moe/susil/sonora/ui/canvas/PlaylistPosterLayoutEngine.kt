package moe.susil.sonora.ui.canvas

import moe.susil.sonora.data.model.Song
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

data class PosterRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun isInside(canvasW: Float, canvasH: Float, tolerance: Float = 0.5f): Boolean =
        left >= -tolerance && top >= -tolerance && right <= canvasW + tolerance && bottom <= canvasH + tolerance

    fun overlaps(other: PosterRect, tolerance: Float = 0.5f): Boolean =
        left < other.right - tolerance &&
            right > other.left + tolerance &&
            top < other.bottom - tolerance &&
            bottom > other.top + tolerance
}

fun interface PosterTextHeightMeasurer {
    fun measureHeight(
        text: String,
        fontSizePx: Float,
        bold: Boolean,
        maxWidth: Float,
        maxLines: Int,
    ): Float
}

/**
 * Pure Kotlin fallback measurer used by JVM unit tests.
 */
object HeuristicTextHeightMeasurer : PosterTextHeightMeasurer {
    override fun measureHeight(
        text: String,
        fontSizePx: Float,
        bold: Boolean,
        maxWidth: Float,
        maxLines: Int,
    ): Float {
        if (text.isBlank() || maxWidth <= 1f || maxLines <= 0) return 0f
        val avgCharWidth = fontSizePx * if (bold) 0.54f else 0.50f
        val charsPerLine = (maxWidth / avgCharWidth).coerceAtLeast(1f)
        val estimatedLines = ceil(text.length / charsPerLine).toInt().coerceIn(1, maxLines)
        return estimatedLines * fontSizePx * 1.24f
    }
}

data class PlacedTrackRow(
    val displayNumber: Int,
    val song: Song,
    val rowRect: PosterRect,
    val thumbRect: PosterRect?,
    val numberX: Float?,
    val textStartX: Float,
    val textWidth: Float,
    val titleY: Float,
    val artistY: Float?,
    val durationRightX: Float?,
    val titleFontSize: Float,
    val artistFontSize: Float,
    val durationFontSize: Float,
)

data class PosterLayoutPlan(
    val width: Int,
    val height: Int,
    val style: PlaylistPosterStyle,
    val ratio: PlaylistPosterRatio,
    val isLandscapeSplit: Boolean,
    val artworkRect: PosterRect?,
    val vinylDiscRect: PosterRect?,
    val centeredHeader: Boolean,
    val titleText: String,
    val titleRect: PosterRect,
    val titleFontSize: Float,
    val titleMaxLines: Int,
    val ownerText: String?,
    val ownerRect: PosterRect?,
    val ownerFontSize: Float,
    val metaText: String?,
    val metaRect: PosterRect?,
    val metaFontSize: Float,
    val headerRuleY: Float?,
    val descriptionText: String?,
    val descriptionRect: PosterRect?,
    val descriptionFontSize: Float,
    val descriptionMaxLines: Int,
    val glassPanelRect: PosterRect?,
    val trackHeaderY: Float?,
    val placedTracks: List<PlacedTrackRow>,
    val remainingCount: Int,
    val remainingRect: PosterRect?,
    val footerRuleY: Float?,
    val footerRect: PosterRect,
    val qrRect: PosterRect?,
    val qrSize: Float,
    val qrCaptionRect: PosterRect?,
    val maxFittingTracks: Int,
)

object PlaylistPosterLayoutEngine {

    private const val MIN_TITLE_SIZE = 34f
    private const val MIN_BODY_SIZE = 24f
    private const val MIN_TRACK_TITLE_SIZE = 26f
    private const val MIN_TRACK_ARTIST_SIZE = 21f

    fun layout(
        data: PlaylistPosterData,
        config: PlaylistPosterConfig,
        selectedTracks: List<Song>,
        hasValidQrUrl: Boolean,
        accurateDurationText: String?,
        metaTrackCountText: String?,
        ownerDisplayText: String?,
        measurer: PosterTextHeightMeasurer = HeuristicTextHeightMeasurer,
    ): PosterLayoutPlan {
        val ratio = config.ratio
        val style = config.style
        val visibility = config.visibility
        val w = ratio.width.toFloat()
        val h = ratio.height.toFloat()

        val qrActive = visibility.showQrCode && hasValidQrUrl

        return if (ratio == PlaylistPosterRatio.LANDSCAPE) {
            layoutLandscape(
                w = w,
                h = h,
                data = data,
                config = config,
                style = style,
                selectedTracks = selectedTracks,
                qrActive = qrActive,
                accurateDurationText = accurateDurationText,
                metaTrackCountText = metaTrackCountText,
                ownerDisplayText = ownerDisplayText,
                measurer = measurer,
            )
        } else {
            layoutVertical(
                w = w,
                h = h,
                data = data,
                config = config,
                style = style,
                selectedTracks = selectedTracks,
                qrActive = qrActive,
                accurateDurationText = accurateDurationText,
                metaTrackCountText = metaTrackCountText,
                ownerDisplayText = ownerDisplayText,
                measurer = measurer,
            )
        }
    }

    /** Estimates how many tracks cleanly fit for the UI track-count selector. */
    fun maxFittingTrackCount(
        data: PlaylistPosterData,
        config: PlaylistPosterConfig,
        hasValidQrUrl: Boolean,
        accurateDurationText: String?,
        metaTrackCountText: String?,
        ownerDisplayText: String?,
    ): Int {
        val probe = config.copy(trackCountMode = PosterTrackCountMode.COUNT_10)
        val probeTracks = data.tracks.take(12)
        val plan = layout(
            data = data,
            config = probe,
            selectedTracks = probeTracks,
            hasValidQrUrl = hasValidQrUrl,
            accurateDurationText = accurateDurationText,
            metaTrackCountText = metaTrackCountText,
            ownerDisplayText = ownerDisplayText,
        )
        return plan.maxFittingTracks
    }

    private fun layoutVertical(
        w: Float,
        h: Float,
        data: PlaylistPosterData,
        config: PlaylistPosterConfig,
        style: PlaylistPosterStyle,
        selectedTracks: List<Song>,
        qrActive: Boolean,
        accurateDurationText: String?,
        metaTrackCountText: String?,
        ownerDisplayText: String?,
        measurer: PosterTextHeightMeasurer,
    ): PosterLayoutPlan {
        val ratio = config.ratio
        val v = config.visibility
        val padH = when (ratio) {
            PlaylistPosterRatio.SQUARE -> 64f
            PlaylistPosterRatio.PORTRAIT -> 68f
            PlaylistPosterRatio.STORY -> 76f
            PlaylistPosterRatio.LANDSCAPE -> 72f
        }
        val topMargin = when (ratio) {
            PlaylistPosterRatio.STORY -> 136f
            PlaylistPosterRatio.SQUARE -> 60f
            else -> 72f
        }
        val bottomMargin = when (ratio) {
            PlaylistPosterRatio.STORY -> 132f
            PlaylistPosterRatio.SQUARE -> 54f
            else -> 64f
        }
        val contentW = w - padH * 2f

        // Reserve Footer (+ optional QR block) first so nothing can ever overlap it.
        val qrSize = if (qrActive) {
            when (ratio) {
                PlaylistPosterRatio.SQUARE -> 112f
                PlaylistPosterRatio.STORY -> 144f
                else -> 128f
            }
        } else 0f
        val qrCaptionH = if (qrActive) 28f else 0f
        val footerContentH = if (qrActive) {
            maxOf(qrSize + qrCaptionH, 86f)
        } else {
            if (v.showTagline) 76f else 54f
        }
        val footerTop = h - bottomMargin - footerContentH
        val footerRect = PosterRect(padH, footerTop, w - padH, footerTop + footerContentH)
        val qrRect = if (qrActive) {
            val qrLeft = w - padH - qrSize
            val qrTop = footerRect.bottom - qrSize - qrCaptionH
            PosterRect(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
        } else null
        val qrCaptionRect = qrRect?.let {
            PosterRect(it.left - 16f, it.bottom + 6f, w - padH, it.bottom + qrCaptionH)
        }
        val footerRuleY = footerTop - 22f

        val tracksCandidate = if (v.showTracklist && selectedTracks.isNotEmpty()) selectedTracks else emptyList()
        val hasTracks = tracksCandidate.isNotEmpty()

        val ownerText = ownerDisplayText?.takeIf { v.showOwner && it.isNotBlank() }
        val metaParts = listOfNotNull(
            metaTrackCountText?.takeIf { v.showTrackCount && it.isNotBlank() },
            accurateDurationText?.takeIf { v.showTotalDuration && it.isNotBlank() },
        )
        val metaText = metaParts.joinToString(" · ").takeIf { it.isNotBlank() }

        val centeredHeader = !hasTracks || (ratio == PlaylistPosterRatio.STORY && style != PlaylistPosterStyle.MINIMAL)

        // Hero Artwork sizing based on ratio, style, and whether tracklist is active.
        val artworkRect: PosterRect?
        val vinylDiscRect: PosterRect?
        val titleStartX: Float
        val titleWidth: Float
        var headerBottomY: Float

        if (v.showArtwork) {
            val heroSize = when {
                !hasTracks && ratio == PlaylistPosterRatio.STORY -> 560f
                !hasTracks -> 480f
                ratio == PlaylistPosterRatio.SQUARE -> 276f
                ratio == PlaylistPosterRatio.PORTRAIT && style == PlaylistPosterStyle.RETRO_VINYL -> 300f
                ratio == PlaylistPosterRatio.PORTRAIT -> 336f
                ratio == PlaylistPosterRatio.STORY && centeredHeader && style == PlaylistPosterStyle.RETRO_VINYL -> 380f
                ratio == PlaylistPosterRatio.STORY && centeredHeader -> 440f
                else -> 320f
            }
            if (centeredHeader) {
                val discOffset = if (style == PlaylistPosterStyle.RETRO_VINYL) heroSize * 0.24f else 0f
                val left = ((w - heroSize - discOffset) * 0.5f).coerceAtLeast(padH)
                artworkRect = PosterRect(left, topMargin, left + heroSize, topMargin + heroSize)
                vinylDiscRect = if (style == PlaylistPosterStyle.RETRO_VINYL) {
                    val discSize = heroSize * 0.92f
                    val discLeft = left + heroSize * 0.34f
                    val discTop = topMargin + (heroSize - discSize) * 0.5f
                    PosterRect(discLeft, discTop, discLeft + discSize, discTop + discSize)
                } else null
                titleStartX = padH
                titleWidth = contentW
                headerBottomY = artworkRect.bottom + 32f
            } else {
                val artLeft = padH
                artworkRect = PosterRect(artLeft, topMargin, artLeft + heroSize, topMargin + heroSize)
                vinylDiscRect = if (style == PlaylistPosterStyle.RETRO_VINYL) {
                    val discSize = heroSize * 0.90f
                    val discLeft = artLeft + heroSize * 0.30f
                    val discTop = topMargin + (heroSize - discSize) * 0.5f
                    PosterRect(discLeft, discTop, discLeft + discSize, discTop + discSize)
                } else null
                val rightEdgeOfVisual = vinylDiscRect?.right ?: artworkRect.right
                val textGap = if (style == PlaylistPosterStyle.RETRO_VINYL) 30f else 36f
                titleStartX = rightEdgeOfVisual + textGap
                titleWidth = (w - padH - titleStartX).coerceAtLeast(240f)
                headerBottomY = artworkRect.bottom
            }
        } else {
            artworkRect = null
            vinylDiscRect = null
            titleStartX = padH
            titleWidth = contentW
            headerBottomY = topMargin
        }

        // Fit Title + Owner + Meta cleanly in header text column.
        val titleSizeStart = when {
            centeredHeader && ratio == PlaylistPosterRatio.STORY -> 62f
            centeredHeader -> 56f
            ratio == PlaylistPosterRatio.SQUARE -> 46f
            else -> 52f
        }
        val titleMaxLines = if (centeredHeader) 3 else 3
        var titleFontSize = titleSizeStart
        var titleHeight = measurer.measureHeight(data.title, titleFontSize, bold = true, maxWidth = titleWidth, maxLines = titleMaxLines)
        val ownerFontSize = if (centeredHeader) 31f else 28f
        val metaFontSize = 25f
        val ownerH = ownerText?.let { measurer.measureHeight(it, ownerFontSize, bold = false, maxWidth = titleWidth, maxLines = 1) } ?: 0f
        val metaH = metaText?.let { measurer.measureHeight(it, metaFontSize, bold = true, maxWidth = titleWidth, maxLines = 2) } ?: 0f

        if (!centeredHeader && artworkRect != null) {
            val targetMaxColH = artworkRect.height + 56f
            while (titleFontSize > MIN_TITLE_SIZE &&
                (titleHeight + (if (ownerH > 0f) ownerH + 12f else 0f) + (if (metaH > 0f) metaH + 12f else 0f)) > targetMaxColH
            ) {
                titleFontSize -= 3f
                titleHeight = measurer.measureHeight(data.title, titleFontSize, bold = true, maxWidth = titleWidth, maxLines = titleMaxLines)
            }
        }

        val blockContentH = titleHeight +
            (if (ownerH > 0f) ownerH + 12f else 0f) +
            (if (metaH > 0f) metaH + 12f else 0f)
        val textTop = if (!centeredHeader && artworkRect != null && blockContentH < artworkRect.height) {
            artworkRect.top + (artworkRect.height - blockContentH) * 0.5f
        } else if (centeredHeader) {
            headerBottomY
        } else {
            topMargin
        }

        val titleRect = PosterRect(titleStartX, textTop, titleStartX + titleWidth, textTop + titleHeight)
        var cursorY = titleRect.bottom
        val ownerRect = ownerText?.let {
            val top = cursorY + 12f
            val r = PosterRect(titleStartX, top, titleStartX + titleWidth, top + ownerH)
            cursorY = r.bottom
            r
        }
        val metaRect = metaText?.let {
            val top = cursorY + 12f
            val r = PosterRect(titleStartX, top, titleStartX + titleWidth, top + metaH)
            cursorY = r.bottom
            r
        }

        headerBottomY = maxOf(artworkRect?.bottom ?: 0f, cursorY)

        // Description placement & dynamic line budgeting
        val cleanDesc = data.description?.trim()?.takeIf { v.showDescription && it.isNotEmpty() }
        val descFontSize = when (ratio) {
            PlaylistPosterRatio.SQUARE -> 27f
            PlaylistPosterRatio.STORY -> 31f
            else -> 29f
        }
        val maxDescLines = when {
            !hasTracks -> 6
            ratio == PlaylistPosterRatio.SQUARE -> 2
            ratio == PlaylistPosterRatio.PORTRAIT -> 3
            else -> 4
        }

        val availableBelowHeader = (footerRuleY - headerBottomY).coerceAtLeast(0f)
        // Reserve minimum track space when tracklist is enabled so a huge description doesn't starve tracks.
        val minTrackReserve = if (hasTracks) {
            when (ratio) {
                PlaylistPosterRatio.SQUARE -> 340f
                PlaylistPosterRatio.PORTRAIT -> 460f
                else -> 580f
            }
        } else 0f

        var descriptionRect: PosterRect? = null
        var chosenDescLines = 0
        if (cleanDesc != null && availableBelowHeader - minTrackReserve >= MIN_BODY_SIZE * 1.4f) {
            val maxAllowedDescH = (availableBelowHeader - minTrackReserve - 24f).coerceAtLeast(MIN_BODY_SIZE * 1.3f)
            var lines = maxDescLines
            while (lines >= 1) {
                val measured = measurer.measureHeight(cleanDesc, descFontSize, bold = false, maxWidth = contentW, maxLines = lines)
                if (measured <= maxAllowedDescH || lines == 1) {
                    val top = headerBottomY + 26f
                    val clampedH = min(measured, maxAllowedDescH)
                    descriptionRect = PosterRect(padH, top, w - padH, top + clampedH)
                    chosenDescLines = lines
                    headerBottomY = descriptionRect.bottom
                    break
                }
                lines--
            }
        }

        val headerRuleY = if (hasTracks) headerBottomY + 24f else null
        val trackAreaTop = (headerRuleY ?: headerBottomY) + if (hasTracks) 26f else 0f
        val glassPanelPaddingTop = if (style == PlaylistPosterStyle.LIQUID_GLASS && hasTracks) 14f else 0f

        // Compute how many tracks fit cleanly between trackAreaTop and footerRuleY
        val trackAreaBottom = footerRuleY - 12f
        val tracksResult = layoutTracklistBlock(
            area = PosterRect(padH, trackAreaTop + glassPanelPaddingTop, w - padH, trackAreaBottom),
            tracks = tracksCandidate,
            totalTrackCount = data.trackCount,
            config = config,
            ratio = ratio,
            style = style,
        )

        val glassPanelRect = if (style == PlaylistPosterStyle.LIQUID_GLASS) {
            if (hasTracks && tracksResult.placedTracks.isNotEmpty()) {
                val lastBottom = (tracksResult.remainingRect?.bottom ?: tracksResult.placedTracks.last().rowRect.bottom)
                PosterRect(
                    padH - 18f,
                    trackAreaTop - 10f,
                    w - padH + 18f,
                    (lastBottom + 18f).coerceAtMost(footerRuleY - 6f),
                )
            } else {
                PosterRect(
                    padH - 18f,
                    topMargin - 18f,
                    w - padH + 18f,
                    headerBottomY + 24f,
                )
            }
        } else null

        return PosterLayoutPlan(
            width = ratio.width,
            height = ratio.height,
            style = style,
            ratio = ratio,
            isLandscapeSplit = false,
            artworkRect = artworkRect,
            vinylDiscRect = vinylDiscRect,
            centeredHeader = centeredHeader,
            titleText = data.title,
            titleRect = titleRect,
            titleFontSize = titleFontSize,
            titleMaxLines = titleMaxLines,
            ownerText = ownerText,
            ownerRect = ownerRect,
            ownerFontSize = ownerFontSize,
            metaText = metaText,
            metaRect = metaRect,
            metaFontSize = metaFontSize,
            headerRuleY = headerRuleY,
            descriptionText = cleanDesc?.takeIf { descriptionRect != null },
            descriptionRect = descriptionRect,
            descriptionFontSize = descFontSize,
            descriptionMaxLines = chosenDescLines,
            glassPanelRect = glassPanelRect,
            trackHeaderY = null,
            placedTracks = tracksResult.placedTracks,
            remainingCount = tracksResult.remainingCount,
            remainingRect = tracksResult.remainingRect,
            footerRuleY = if (style == PlaylistPosterStyle.MINIMAL) footerRuleY else null,
            footerRect = footerRect,
            qrRect = qrRect,
            qrSize = qrSize,
            qrCaptionRect = qrCaptionRect,
            maxFittingTracks = tracksResult.maxFittingTracks,
        )
    }

    private fun layoutLandscape(
        w: Float,
        h: Float,
        data: PlaylistPosterData,
        config: PlaylistPosterConfig,
        style: PlaylistPosterStyle,
        selectedTracks: List<Song>,
        qrActive: Boolean,
        accurateDurationText: String?,
        metaTrackCountText: String?,
        ownerDisplayText: String?,
        measurer: PosterTextHeightMeasurer,
    ): PosterLayoutPlan {
        val ratio = PlaylistPosterRatio.LANDSCAPE
        val v = config.visibility
        val padH = 80f
        val padV = 64f
        val tracksCandidate = if (v.showTracklist && selectedTracks.isNotEmpty()) selectedTracks else emptyList()
        val hasTracks = tracksCandidate.isNotEmpty()

        val ownerText = ownerDisplayText?.takeIf { v.showOwner && it.isNotBlank() }
        val metaParts = listOfNotNull(
            metaTrackCountText?.takeIf { v.showTrackCount && it.isNotBlank() },
            accurateDurationText?.takeIf { v.showTotalDuration && it.isNotBlank() },
        )
        val metaText = metaParts.joinToString(" · ").takeIf { it.isNotBlank() }

        // Horizontal split: left column showcases cover + identity + description + branding;
        // right column showcases tracklist + remaining + optional QR.
        val splitGap = 64f
        val leftColW = if (hasTracks) 760f else (w - padH * 2f)
        val leftX = padH
        val rightX = leftX + leftColW + splitGap
        val rightColW = w - padH - rightX

        val footerH = 74f
        val footerTop = h - padV - footerH
        val footerRect = PosterRect(leftX, footerTop, leftX + leftColW, h - padV)

        val qrSize = if (qrActive) 136f else 0f
        val qrCaptionH = if (qrActive) 28f else 0f
        val qrRect = if (qrActive) {
            val qrLeft = w - padH - qrSize
            val qrTop = h - padV - qrSize - qrCaptionH
            PosterRect(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
        } else null
        val qrCaptionRect = qrRect?.let {
            PosterRect(it.left - 16f, it.bottom + 6f, w - padH, it.bottom + qrCaptionH)
        }

        var cursorY = padV
        val artworkRect: PosterRect?
        val vinylDiscRect: PosterRect?

        if (hasTracks) {
            if (v.showArtwork) {
                val artSize = if (style == PlaylistPosterStyle.RETRO_VINYL) 310f else 356f
                artworkRect = PosterRect(leftX, cursorY, leftX + artSize, cursorY + artSize)
                vinylDiscRect = if (style == PlaylistPosterStyle.RETRO_VINYL) {
                    val discSize = artSize * 0.90f
                    val discLeft = leftX + artSize * 0.34f
                    val discTop = cursorY + (artSize - discSize) * 0.5f
                    PosterRect(discLeft, discTop, discLeft + discSize, discTop + discSize)
                } else null
                cursorY = artworkRect.bottom + 28f
            } else {
                artworkRect = null
                vinylDiscRect = null
            }

            var titleSize = 54f
            var titleH = measurer.measureHeight(data.title, titleSize, bold = true, maxWidth = leftColW, maxLines = 2)
            while (titleSize > MIN_TITLE_SIZE && titleH > 150f) {
                titleSize -= 3f
                titleH = measurer.measureHeight(data.title, titleSize, bold = true, maxWidth = leftColW, maxLines = 2)
            }
            val titleRect = PosterRect(leftX, cursorY, leftX + leftColW, cursorY + titleH)
            cursorY = titleRect.bottom

            val ownerFontSize = 29f
            val ownerRect = ownerText?.let {
                val hOwner = measurer.measureHeight(it, ownerFontSize, bold = false, maxWidth = leftColW, maxLines = 1)
                val r = PosterRect(leftX, cursorY + 10f, leftX + leftColW, cursorY + 10f + hOwner)
                cursorY = r.bottom
                r
            }

            val metaFontSize = 25f
            val metaRect = metaText?.let {
                val hMeta = measurer.measureHeight(it, metaFontSize, bold = true, maxWidth = leftColW, maxLines = 1)
                val r = PosterRect(leftX, cursorY + 10f, leftX + leftColW, cursorY + 10f + hMeta)
                cursorY = r.bottom
                r
            }

            val cleanDesc = data.description?.trim()?.takeIf { v.showDescription && it.isNotEmpty() }
            val descFontSize = 27f
            var descriptionRect: PosterRect? = null
            var descLines = 0
            val descBudget = (footerTop - 24f - (cursorY + 18f)).coerceAtLeast(0f)
            if (cleanDesc != null && descBudget >= descFontSize * 1.4f) {
                var lines = 3
                while (lines >= 1) {
                    val m = measurer.measureHeight(cleanDesc, descFontSize, bold = false, maxWidth = leftColW, maxLines = lines)
                    if (m <= descBudget || lines == 1) {
                        val top = cursorY + 18f
                        descriptionRect = PosterRect(leftX, top, leftX + leftColW, top + min(m, descBudget))
                        descLines = lines
                        break
                    }
                    lines--
                }
            }

            val rightBottom = if (qrRect != null) qrRect.top - 24f else h - padV
            val tracksArea = PosterRect(rightX, padV + 8f, rightX + rightColW, rightBottom)
            val tracksResult = layoutTracklistBlock(
                area = tracksArea,
                tracks = tracksCandidate,
                totalTrackCount = data.trackCount,
                config = config,
                ratio = ratio,
                style = style,
            )

            val glassPanelRect = if (style == PlaylistPosterStyle.LIQUID_GLASS) {
                PosterRect(rightX - 24f, padV - 8f, rightX + rightColW + 20f, tracksArea.bottom + 12f)
            } else null

            return PosterLayoutPlan(
                width = ratio.width,
                height = ratio.height,
                style = style,
                ratio = ratio,
                isLandscapeSplit = true,
                artworkRect = artworkRect,
                vinylDiscRect = vinylDiscRect,
                centeredHeader = false,
                titleText = data.title,
                titleRect = titleRect,
                titleFontSize = titleSize,
                titleMaxLines = 2,
                ownerText = ownerText,
                ownerRect = ownerRect,
                ownerFontSize = ownerFontSize,
                metaText = metaText,
                metaRect = metaRect,
                metaFontSize = metaFontSize,
                headerRuleY = null,
                descriptionText = cleanDesc?.takeIf { descriptionRect != null },
                descriptionRect = descriptionRect,
                descriptionFontSize = descFontSize,
                descriptionMaxLines = descLines,
                glassPanelRect = glassPanelRect,
                trackHeaderY = null,
                placedTracks = tracksResult.placedTracks,
                remainingCount = tracksResult.remainingCount,
                remainingRect = tracksResult.remainingRect,
                footerRuleY = null,
                footerRect = footerRect,
                qrRect = qrRect,
                qrSize = qrSize,
                qrCaptionRect = qrCaptionRect,
                maxFittingTracks = tracksResult.maxFittingTracks,
            )
        } else {
            // No tracklist on Landscape: balanced 2-column hero showcase (artwork left, details right)
            val artSize = if (v.showArtwork) 540f else 0f
            artworkRect = if (v.showArtwork) PosterRect(leftX, padV + 60f, leftX + artSize, padV + 60f + artSize) else null
            vinylDiscRect = if (artworkRect != null && style == PlaylistPosterStyle.RETRO_VINYL) {
                val discSize = artSize * 0.90f
                val discLeft = artworkRect.left + artSize * 0.34f
                val discTop = artworkRect.top + (artSize - discSize) * 0.5f
                PosterRect(discLeft, discTop, discLeft + discSize, discTop + discSize)
            } else null
            val infoX = if (artworkRect != null) (vinylDiscRect?.right ?: artworkRect.right) + 56f else leftX
            val infoW = (w - padH - infoX).coerceAtLeast(360f)
            var infoY = padV + 100f

            val titleSize = 64f
            val titleH = measurer.measureHeight(data.title, titleSize, bold = true, maxWidth = infoW, maxLines = 3)
            val titleRect = PosterRect(infoX, infoY, infoX + infoW, infoY + titleH)
            infoY = titleRect.bottom

            val ownerRect = ownerText?.let {
                val r = PosterRect(infoX, infoY + 14f, infoX + infoW, infoY + 52f)
                infoY = r.bottom
                r
            }
            val metaRect = metaText?.let {
                val r = PosterRect(infoX, infoY + 14f, infoX + infoW, infoY + 52f)
                infoY = r.bottom
                r
            }
            val cleanDesc = data.description?.trim()?.takeIf { v.showDescription && it.isNotEmpty() }
            val descriptionRect = cleanDesc?.let {
                val m = measurer.measureHeight(it, 31f, bold = false, maxWidth = infoW, maxLines = 5)
                PosterRect(infoX, infoY + 26f, infoX + infoW, min(infoY + 26f + m, footerTop - 24f))
            }

            return PosterLayoutPlan(
                width = ratio.width,
                height = ratio.height,
                style = style,
                ratio = ratio,
                isLandscapeSplit = true,
                artworkRect = artworkRect,
                vinylDiscRect = vinylDiscRect,
                centeredHeader = false,
                titleText = data.title,
                titleRect = titleRect,
                titleFontSize = titleSize,
                titleMaxLines = 3,
                ownerText = ownerText,
                ownerRect = ownerRect,
                ownerFontSize = 33f,
                metaText = metaText,
                metaRect = metaRect,
                metaFontSize = 28f,
                headerRuleY = null,
                descriptionText = cleanDesc?.takeIf { descriptionRect != null },
                descriptionRect = descriptionRect,
                descriptionFontSize = 31f,
                descriptionMaxLines = 5,
                glassPanelRect = null,
                trackHeaderY = null,
                placedTracks = emptyList(),
                remainingCount = 0,
                remainingRect = null,
                footerRuleY = null,
                footerRect = PosterRect(leftX, footerTop, w - padH, h - padV),
                qrRect = qrRect,
                qrSize = qrSize,
                qrCaptionRect = qrCaptionRect,
                maxFittingTracks = 0,
            )
        }
    }

    private data class TracklistLayoutResult(
        val placedTracks: List<PlacedTrackRow>,
        val remainingCount: Int,
        val remainingRect: PosterRect?,
        val maxFittingTracks: Int,
    )

    private fun layoutTracklistBlock(
        area: PosterRect,
        tracks: List<Song>,
        totalTrackCount: Int,
        config: PlaylistPosterConfig,
        ratio: PlaylistPosterRatio,
        style: PlaylistPosterStyle,
    ): TracklistLayoutResult {
        if (tracks.isEmpty() || area.height < 80f) {
            return TracklistLayoutResult(emptyList(), 0, null, 0)
        }
        val v = config.visibility
        val showNumbers = v.showTrackNumbers
        val showThumbs = v.showTrackThumbnails
        val showArtists = v.showArtistNames
        val showDurations = v.showTrackDurations

        val baseRowH = when (ratio) {
            PlaylistPosterRatio.SQUARE -> if (showArtists) 98f else 78f
            PlaylistPosterRatio.LANDSCAPE -> if (showArtists) 104f else 82f
            PlaylistPosterRatio.STORY -> if (showArtists) 114f else 88f
            PlaylistPosterRatio.PORTRAIT -> if (showArtists) 106f else 84f
        }
        val thumbSize = when {
            !showThumbs -> 0f
            baseRowH >= 110f -> 82f
            baseRowH >= 100f -> 76f
            else -> 68f
        }

        val remainingHeightReserve = if (v.showRemainingCount) 48f else 0f
        val usableH = (area.height - remainingHeightReserve).coerceAtLeast(0f)
        val capacityByHeight = floor(usableH / baseRowH).toInt().coerceAtLeast(0)

        val desiredLimit = when (config.trackCountMode) {
            PosterTrackCountMode.AUTO -> min(ratio.maxAutoTracks, capacityByHeight)
            PosterTrackCountMode.COUNT_4 -> 4
            PosterTrackCountMode.COUNT_6 -> 6
            PosterTrackCountMode.COUNT_8 -> 8
            PosterTrackCountMode.COUNT_10 -> 10
            PosterTrackCountMode.CUSTOM -> tracks.size
        }

        val displayCount = desiredLimit.coerceAtMost(capacityByHeight).coerceAtMost(tracks.size)
        val displayed = tracks.take(displayCount)
        val remaining = calculateRemainingTrackCount(totalTrackCount, displayed.size)

        // Distribute subtle breathing space when fewer than capacity tracks are shown so bottom looks balanced.
        val effectiveRowH = if (displayed.size > 1 && displayed.size < capacityByHeight) {
            val maxComfortableH = baseRowH * 1.18f
            val candidateH = ((area.height - if (remaining > 0 && v.showRemainingCount) 44f else 0f) / displayed.size)
            candidateH.coerceIn(baseRowH, maxComfortableH)
        } else {
            baseRowH
        }

        val titleFontSize = when {
            baseRowH >= 110f -> 32f
            baseRowH >= 100f -> 30f
            else -> 28f
        }.coerceAtLeast(MIN_TRACK_TITLE_SIZE)
        val artistFontSize = (titleFontSize - 6f).coerceAtLeast(MIN_TRACK_ARTIST_SIZE)
        val durationFontSize = (titleFontSize - 7f).coerceAtLeast(20f)

        val horizontalPadding = if (style == PlaylistPosterStyle.LIQUID_GLASS) 8f else 0f
        val startX = area.left + horizontalPadding
        val endX = area.right - horizontalPadding

        var y = area.top
        val placed = displayed.mapIndexed { idx, song ->
            val rowRect = PosterRect(startX, y, endX, y + effectiveRowH)
            var cursorX = startX
            val numberX = if (showNumbers) {
                val x = cursorX
                cursorX += if (style == PlaylistPosterStyle.RETRO_VINYL) 54f else 46f
                x
            } else null

            val thumbRect = if (showThumbs) {
                val tTop = y + (effectiveRowH - thumbSize) * 0.5f
                val r = PosterRect(cursorX, tTop, cursorX + thumbSize, tTop + thumbSize)
                cursorX = r.right + 22f
                r
            } else null

            val durationRight = if (showDurations && !song.durationText.isNullOrBlank()) endX else null
            val durationReserve = if (durationRight != null) 92f else 0f
            val textWidth = (endX - cursorX - durationReserve).coerceAtLeast(160f)

            val centerY = rowRect.centerY
            val titleY = if (showArtists && song.artist.isNotBlank()) {
                centerY - 12f
            } else {
                centerY + titleFontSize * 0.34f
            }
            val artistY = if (showArtists && song.artist.isNotBlank()) {
                centerY + artistFontSize * 1.18f
            } else null

            y += effectiveRowH
            PlacedTrackRow(
                displayNumber = idx + 1,
                song = song,
                rowRect = rowRect,
                thumbRect = thumbRect,
                numberX = numberX,
                textStartX = cursorX,
                textWidth = textWidth,
                titleY = titleY,
                artistY = artistY,
                durationRightX = durationRight,
                titleFontSize = titleFontSize,
                artistFontSize = artistFontSize,
                durationFontSize = durationFontSize,
            )
        }

        val remainingRect = if (remaining > 0 && v.showRemainingCount && area.bottom - y >= 46f) {
            val top = (y + 8f).coerceAtMost(area.bottom - 34f)
            PosterRect(startX, top, endX, (top + 38f).coerceAtMost(area.bottom))
        } else null

        return TracklistLayoutResult(
            placedTracks = placed,
            remainingCount = remaining,
            remainingRect = remainingRect,
            maxFittingTracks = capacityByHeight,
        )
    }
}
