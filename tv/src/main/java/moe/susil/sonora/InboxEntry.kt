package moe.susil.sonora

import android.content.Context
import androidx.compose.runtime.Composable

// Android TV compiles the shared phone UI but has no private inbox activity.
internal const val INBOX_AVAILABLE = false

@Suppress("UNUSED_PARAMETER")
internal fun openInbox(context: Context) = Unit

@Composable
internal fun InboxHomeButton() = Unit
