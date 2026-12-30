package com.mochyy.mochymusic.ui.screens.donate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.core.updater.GithubRepoUrl
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.pressBounce
import com.mochyy.mochymusic.ui.screens.update.openUrl

private val UPI_ID = com.mochyy.mochymusic.BuildConfig.SONORA_SUPPORT_UPI

private val SupportSurface = Color(0xFF14121B)

fun PopupSheetState.showSupportSheet() {
    val popup = this
    show(fullBleed = true, topFade = false, surface = SupportSurface) {
        SupportContent(popup, pizza = false)
    }
}

private fun PopupSheetState.showPizzaSheet() {
    val popup = this
    show(fullBleed = true, topFade = false, surface = SupportSurface) {
        SupportContent(popup, pizza = true)
    }
}

@Composable
private fun SupportContent(popup: PopupSheetState, pizza: Boolean) {
    val context = LocalContext.current
    var notice by remember { mutableIntStateOf(0) }
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SupportHero(SupportSurface)
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(if (pizza) R.string.sonora_pizza_title else R.string.sonora_support_title),
                color = Color.White, fontSize = 27.sp, lineHeight = 32.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Text(
                stringResource(when {
                    pizza -> R.string.sonora_pizza_body
                    UPI_ID.isNotBlank() -> R.string.sonora_support_body
                    else -> R.string.sonora_star_body
                }),
                color = DonateSoftText, fontSize = 15.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
            )
            if (pizza) {
                Text(stringResource(R.string.sonora_dev) + " · " + UPI_ID, color = Color.White)
                if (notice != 0) Text(stringResource(notice), color = DonateSoftText)
                SupportAction(R.string.sonora_upi, primary = true) {
                    val payment = Uri.Builder().scheme("upi").authority("pay")
                        .appendQueryParameter("pa", UPI_ID)
                        .appendQueryParameter("pn", context.getString(R.string.sonora_dev))
                        .appendQueryParameter("tn", "Thank you for supporting Sonora")
                        .build()
                    val intent = Intent(Intent.ACTION_VIEW, payment)
                    runCatching { context.startActivity(intent) }.onFailure { notice = R.string.sonora_no_upi }
                }
                SupportAction(R.string.sonora_copy) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Sonora UPI ID", UPI_ID))
                    notice = R.string.sonora_copied
                }
            } else {
                SupportAction(R.string.sonora_star, primary = true) { context.openUrl(GithubRepoUrl) }
                if (UPI_ID.isNotBlank()) {
                    SupportAction(R.string.sonora_treat) { popup.showPizzaSheet() }
                }
            }
            DonatePillButton(
                text = stringResource(if (pizza) R.string.done else R.string.sonora_later),
                onClick = popup::dismiss, quiet = true,
            )
        }
    }
}

@Composable
private fun SupportAction(label: Int, primary: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 50.dp)
            .pressBounce(interaction, pressedScale = 0.97f).clip(CircleShape)
            .background(if (primary) Color.White else Color.Transparent)
            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(label), color = if (primary) Color.Black else Color.White,
            fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
    }
}

/** Soni is decorative. Coil sizes each decode to its actual slot. */
@Composable
internal fun SonoraMascot(modifier: Modifier) {
    AsyncImage(model = R.drawable.sonora_soni, contentDescription = null, modifier = modifier)
}

@Composable
internal fun SupportHero(background: Color) {
    val band = Color(0xFF41295D)
    val ink = Color(0xFFECD8FF)
    val still = android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()
    val arrival = remember(still) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(still) {
        if (!still) arrival.animateTo(1f, spring(dampingRatio = .72f, stiffness = 135f))
    }
    BoxWithConstraints(Modifier.fillMaxWidth().clipToBounds().clearAndSetSemantics { }) {
        val height = (maxWidth * .64f).coerceIn(174.dp, 298.dp)
        Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(.72f)
                .background(band).clipToBounds(), verticalArrangement = Arrangement.Center) {
                repeat(2) { index ->
                    Text(if (index == 0) "SONORA MUSIC" else "MUSIC SONORA",
                        color = ink.copy(alpha = .19f), fontWeight = FontWeight.Black,
                        fontSize = (height.value * .35f).sp, lineHeight = (height.value * .34f).sp,
                        letterSpacing = (-3).sp, maxLines = 1, softWrap = false,
                        modifier = Modifier.wrapContentWidth(Alignment.CenterHorizontally, unbounded = true)
                            .graphicsLayer {
                                translationX = (if (index == 0) 1f else -1f) * (1f - arrival.value) * 64.dp.toPx()
                            })
                }
            }
            SonoraMascot(Modifier.size(height).graphicsLayer {
                val t = arrival.value
                translationY = (1f - t) * size.height * .28f
                rotationZ = (1f - t) * -6f
                alpha = t.coerceIn(0f, 1f)
            })
            Box(Modifier.fillMaxWidth().fillMaxHeight(.35f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, background))))
        }
    }
}
