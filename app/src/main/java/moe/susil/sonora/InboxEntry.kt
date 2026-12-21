package moe.susil.sonora

import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.Icon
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
    IconButton(onClick = { openInbox(context) }) {
        Icon(Icons.Rounded.ChatBubbleOutline, "Whispers",tint=MaterialTheme.colorScheme.onSurface)
    }
}
