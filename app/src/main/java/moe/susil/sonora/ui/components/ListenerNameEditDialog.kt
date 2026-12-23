package moe.susil.sonora.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import moe.susil.sonora.R
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.ui.onboarding.limitOnboardingName
import moe.susil.sonora.ui.onboarding.normalizeOnboardingName

/** Edits the local Sonora listener name, independently of the connected Google account. */
@Composable
internal fun ListenerNameEditDialog(initialName: String, onDismiss: () -> Unit) {
    var nameDraft by rememberSaveable(initialName) { mutableStateOf(limitOnboardingName(initialName)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.polish_edit_name)) },
        text = {
            OutlinedTextField(
                value = nameDraft,
                onValueChange = { nameDraft = limitOnboardingName(it) },
                singleLine = true,
                label = { Text(stringResource(R.string.polish_listener_name)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = normalizeOnboardingName(nameDraft) != null,
                onClick = {
                    normalizeOnboardingName(nameDraft)?.let { ListenTogether.setNickname(it) }
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
