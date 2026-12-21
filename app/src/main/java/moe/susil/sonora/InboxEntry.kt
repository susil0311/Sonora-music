package moe.susil.sonora

import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.screens.ChatGlyph
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import android.content.Context
import android.content.Intent
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

// Shared UI can offer the inbox only on targets that register InboxActivity.
internal const val INBOX_AVAILABLE = true

internal fun openInbox(context: Context) {
    context.startActivity(Intent(context, InboxActivity::class.java))
}

@Composable
internal fun InboxHomeButton() {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    IconButton(onClick = { haptics.play(Haptic.Tap); openInbox(context) },
        modifier = Modifier.semantics { contentDescription = "Whispers" }) {
        ChatGlyph(MaterialTheme.colorScheme.onSurface)
    }
}
