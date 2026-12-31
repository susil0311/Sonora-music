package com.mochyy.mochymusic.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.player.models.TrackInfo

/** The shared artwork morph owns the cover. Measure the remaining space after the actions. */
@Composable
internal fun SonoraPageHeader(
    info: TrackInfo,
    originalButtons: Boolean,
    onLike: () -> Unit,
    likeModifier: Modifier,
    onMenu: () -> Unit,
    menuModifier: Modifier,
) {
    Row(
        modifier = Modifier.padding(start = 12.dp).then(if (originalButtons) Modifier.height(60.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = if (originalButtons) 10.dp else 4.dp)) {
            Text(
                text = info.title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (originalButtons) 17.6.sp else 16.sp,
                lineHeight = if (originalButtons) 22.4.sp else 21.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (info.artist.isNotBlank()) {
                Text(
                    text = info.artist,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = if (originalButtons) 12.8.sp else 14.sp,
                    fontWeight = if (originalButtons) FontWeight.Medium else FontWeight.Normal,
                    lineHeight = if (originalButtons) 17.6.sp else 19.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (originalButtons) {
            SonoraStar(info.liked, likeModifier, onLike)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(horizontal = 4.dp))
        } else PressScaleActionButton(
            icon = if (info.liked) R.drawable.ic_np_star_filled else R.drawable.ic_np_star,
            tint = Color.White,
            containerColor = Color.Transparent,
            onClick = onLike,
            modifier = likeModifier,
            size = 40.dp,
        )
        if (originalButtons) SonoraMore(menuModifier, onMenu) else PressScaleActionButton(
            icon = R.drawable.more_horiz,
            tint = Color.White,
            containerColor = Color.Transparent,
            onClick = onMenu,
            modifier = menuModifier,
            size = 40.dp,
        )
    }
}
