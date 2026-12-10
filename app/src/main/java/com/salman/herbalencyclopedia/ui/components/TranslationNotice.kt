package com.salman.herbalencyclopedia.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.data.model.TranslationInfo
import com.salman.herbalencyclopedia.data.translate.NoticeLevel

/** Shown (English UI only) when any text on the screen is an unreviewed machine translation. */
@Composable
fun TranslationNotice(
    info: TranslationInfo?,
    showingOriginal: Boolean,
    onToggleOriginal: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (info == null || info.originals.isEmpty()) return
    val level = when {
        info.hasMachineSafetyText -> NoticeLevel.MACHINE_MEDICAL_WARNING
        info.hasMachineText -> NoticeLevel.MACHINE
        else -> NoticeLevel.NONE
    }
    val message = when {
        showingOriginal -> "Showing the original Arabic text."
        level == NoticeLevel.MACHINE_MEDICAL_WARNING ->
            "Machine-translated and NOT medically reviewed, including safety warnings. Do not rely on the English text for safety decisions; check the Arabic original."
        level == NoticeLevel.MACHINE -> "Machine-translated, not reviewed. The Arabic original is available."
        else -> "Reviewed translation."
    }
    val strong = level == NoticeLevel.MACHINE_MEDICAL_WARNING && !showingOriginal
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (strong) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = if (strong) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onToggleOriginal) { Text(if (showingOriginal) "Show translation" else "Show original (Arabic)") }
        }
    }
}
