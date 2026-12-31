
package com.mochyy.mochymusic.ui.screens.gesture

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.pressBounce
import com.mochyy.mochymusic.ui.component.rememberResourcePainter
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.player.findActivity
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.utils.AppIcon
import com.mochyy.mochymusic.utils.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.mochyy.mochymusic.ui.component.RemoteFocus

private val TileSize = 66.dp
// close to a launcher's squircle, so the tile reads as the icon it will be
private val TileShape by squarable { RoundedCornerShape(TileSize * 0.27f) }
private val TileRing = Color.White.copy(alpha = 0.12f)
private val TileRingPicked = Color.White.copy(alpha = 0.9f)

@Composable
internal fun IconsSection() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf(AppIcons.current(context)) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    // load only the active icon while collapsed so opening customisation skips decoding the full gallery
    val pickedPainter = rememberResourcePainter(picked.foreground)

    fun pick(icon: AppIcon) {
        if (icon == picked) return
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        picked = icon
        context.findActivity()?.let { AppIcons.syncSplash(it, icon) }
        // the package manager is a call to the system, kept off the main thread
        scope.launch(Dispatchers.IO) { AppIcons.apply(context.applicationContext, icon) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(LabColors.Card)
            .padding(top = CardTextInset, bottom = 20.dp),
    ) {
        PickedIcon(icon = picked, painter = pickedPainter, expanded = expanded, onToggle = { expanded = !expanded })
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(tween()),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(tween()),
        ) {
            val art = rememberIconArt()
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(AppIcon.Default, AppIcon.presets.first { it.name == "MarkWhite" }).forEach { icon ->
                    IconTile(icon, art, icon == picked, { pick(icon) }) {
                        TileLabel(stringResource(icon.label), icon == picked)
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberIconArt(): Map<Int, Painter> {
    val ids = listOf(R.drawable.ic_launcher_mark, R.drawable.ic_launcher_outline_dark)
    return ids.associateWith { rememberResourcePainter(it) }
}

// the icon in use with its name and family, and the chevron that opens every other choice
@Composable
private fun PickedIcon(icon: AppIcon, painter: Painter, expanded: Boolean, onToggle: () -> Unit) {
    val turn = animateFloatAsState(if (expanded) 180f else 0f, tween(260), label = "iconsChevron")
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onToggle)
            .padding(horizontal = CardTextInset),
    ) {
        Text(
            text = stringResource(R.string.customise_icons),
            style = CardLabelStyle,
            color = Color.White.copy(alpha = 0.9f),
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconArt(icon = icon, painter = painter, picked = true)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(icon.label),
                    style = CardLabelStyle,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(icon.family.title),
                    style = CaptionStyle,
                    color = Color.White.copy(alpha = 0.5f),
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .pressBounce(interaction, pressedScale = 0.9f)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.expand_more),
                    contentDescription = stringResource(if (expanded) R.string.customise_icons_show_less else R.string.customise_icons_show_all),
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = turn.value },
                )
            }
        }
    }
}

@Composable
private fun IconTile(icon: AppIcon, art: Map<Int, Painter>, picked: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(TileSize + 10.dp),
    ) {
        IconArt(
            icon = icon,
            painter = art.getValue(icon.foreground),
            picked = picked,
            modifier = Modifier
                .pressBounce(interaction, pressedScale = 0.94f)
                .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick),
        )
        Spacer(Modifier.height(8.dp))
        label()
    }
}

// draws the launcher icon preview with its adaptive crop and animated ring
@Composable
private fun IconArt(icon: AppIcon, painter: Painter, picked: Boolean, modifier: Modifier = Modifier) {
    val ring by animateColorAsState(if (picked) TileRingPicked else TileRing, tween(220), label = "iconRing")
    // a custom tile fades between colours as they're picked; a see-through one has nothing behind its art
    val fill by animateColorAsState(icon.background?.let { colorResource(it) } ?: Color.Transparent, tween(220), label = "iconFill")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(TileSize)
            .clip(TileShape)
            .drawBehind { drawRect(fill) }
            .border(if (picked) 2.dp else 1.dp, ring, TileShape),
    ) {
        Image(
            painter = painter,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.requiredSize(TileSize * 1.5f),
        )
    }
}

@Composable
private fun TileLabel(text: String, picked: Boolean) {
    Text(
        text = text,
        style = CaptionStyle,
        color = Color.White.copy(alpha = if (picked) 0.95f else 0.6f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
