package moe.susil.sonora.ui.screens
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.susil.sonora.ui.components.ListenTogetherAvatar

@Composable
internal fun Portrait(name: String, url: String?, accent: Color, size: Dp = 36.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(lerp(MaterialTheme.colorScheme.surfaceContainerHigh, accent, .18f))
        .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
        Text(name.trim().split(' ').filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.take(1) }.uppercase().ifBlank { "?" },
            color = accent, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        if (url != null && url.startsWith("https://", true)) ListenTogetherAvatar(url, size)
    }
}
