@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.davide.gallery.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.davide.gallery.data.MediaDetails
import dev.davide.gallery.data.MediaDetailsQuery
import dev.davide.gallery.model.MediaItem

/**
 * Everything about one item — and, deliberately, **Added** and **Taken** on adjacent
 * lines. Seeing that a picture was shot in 2019 and reached this phone last Tuesday is
 * what makes the timeline's ordering make sense rather than look broken.
 */
@Composable
fun InfoSheet(item: MediaItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var details by remember(item.id) { mutableStateOf<MediaDetails?>(null) }

    LaunchedEffect(item.id) {
        details = MediaDetailsQuery.load(context, item.uri)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                item.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            InfoRow("Added", DayHeaders.timestamp(item.addedAt))

            val taken = details?.takenAt ?: 0L
            if (taken > 0L) {
                InfoRow("Taken", DayHeaders.timestamp(taken))
                gapText(item.addedAt - taken)?.let { gap ->
                    Text(
                        "Reached this phone $gap after it was taken.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            InfoRow("From", item.source)
            if (item.isVideo && item.durationMs > 0) {
                InfoRow("Length", formatDuration(item.durationMs))
            }

            details?.let { d ->
                if (d.relativePath.isNotBlank()) InfoRow("Folder", d.relativePath)
                if (d.sizeBytes > 0) {
                    InfoRow("Size", Formatter.formatShortFileSize(context, d.sizeBytes))
                }
                if (d.width > 0 && d.height > 0) InfoRow("Pixels", "${d.width} × ${d.height}")
                if (d.mimeType.isNotBlank()) InfoRow("Type", d.mimeType)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            modifier = Modifier.width(96.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Rounded, because "1,274 days" is not how anyone thinks about it. */
private fun gapText(millis: Long): String? {
    val days = millis / 86_400_000L
    return when {
        days < 1 -> null
        days == 1L -> "a day"
        days < 30 -> "$days days"
        days < 60 -> "a month"
        days < 365 -> "${days / 30} months"
        days < 730 -> "a year"
        else -> "${days / 365} years"
    }
}
