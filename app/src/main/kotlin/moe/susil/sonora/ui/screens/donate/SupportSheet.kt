package moe.susil.sonora.ui.screens.donate

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.susil.sonora.R
import moe.susil.sonora.core.updater.GithubRepoUrl
import moe.susil.sonora.ui.component.PopupSheetHandleHeight
import moe.susil.sonora.ui.component.PopupSheetState
import moe.susil.sonora.ui.screens.update.SonoraUrl
import moe.susil.sonora.ui.screens.update.openUrl

// the band ends around her chest, above where her fade starts (56%), or the letters show through her
private const val BandEndsOnCharacter = 0.53f

private const val UpiId = "iamsusil@fam"

private fun Context.openSonoraTip() {
    val uri = Uri.parse("upi://pay").buildUpon()
        .appendQueryParameter("pa", UpiId)
        .appendQueryParameter("pn", getString(R.string.developer_name))
        .appendQueryParameter("tn", "Thank You so much for this support")
        .build()
    try {
        startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, getString(R.string.sonora_support_no_upi, UpiId), Toast.LENGTH_LONG).show()
    }
}

fun PopupSheetState.showSupportSheet(upstream: Boolean = false) {
    val popup = this
    show(fullBleed = true, topFade = false, buttonBar = { SupportButtons(popup, upstream) }) {
        SupportSheetContent(upstream)
    }
}

@Composable
private fun SupportSheetContent(upstream: Boolean) {
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val characterWidth = characterWidth(maxWidth, maxHeight)
        val bandHeight = PopupSheetHandleHeight + CharacterTop + characterWidth * CharacterAspect * BandEndsOnCharacter

        NameMarquee(
            label = if (upstream) "MOCHY MUSIC" else "SONORA",
            modifier = Modifier
                // starts up behind the handle so the blue runs right to the sheet's top edge, and takes no room of its own
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, bandHeight.roundToPx()))
                    layout(constraints.maxWidth, 0) { placeable.place(0, -PopupSheetHandleHeight.roundToPx()) }
                }
                // rides along when a short screen has to scroll, read at draw time so scrolling never recomposes
                .graphicsLayer { translationY = -scroll.value.toFloat() },
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 26.dp),
        ) {
            Spacer(Modifier.height(CharacterTop))
            DonateCharacter(width = characterWidth)
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(if (upstream) R.string.supplemental_support_enjoying else R.string.sonora_support_enjoying),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = DonateSoftText,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(if (upstream) R.string.supplemental_support_title else R.string.sonora_support_title),
                fontSize = 32.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1).sp,
                textAlign = TextAlign.Center,
                color = Color.White,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(if (upstream) R.string.supplemental_support_body else R.string.sonora_support_body),
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = DonateSoftText,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SupportButtons(popup: PopupSheetState, upstream: Boolean) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DonatePillButton(
                text = stringResource(if (upstream) R.string.supplemental_support_donate else R.string.sonora_support_donate),
                onClick = { if (upstream) popup.showDonateSheet() else context.openSonoraTip() },
                modifier = Modifier.weight(1f),
            )
            DonatePillButton(
                text = stringResource(R.string.supplemental_support_star),
                onClick = { context.openUrl(if (upstream) GithubRepoUrl else SonoraUrl) },
                modifier = Modifier.weight(1f),
            )
        }
        DonatePillButton(
            text = stringResource(if (upstream) R.string.supplemental_support_dismiss else R.string.sonora_support_dismiss),
            onClick = popup::dismiss,
            quiet = true,
        )
    }
}
