package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.closed_banner_meta_date
import justdoneit.shared.generated.resources.closed_banner_meta_person_and_date
import justdoneit.shared.generated.resources.closed_banner_readonly_note
import justdoneit.shared.generated.resources.closed_banner_reason_label
import justdoneit.shared.generated.resources.closed_banner_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.formatIsoTimestampToPolish
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

/**
 * Stone archive seal displayed at the top of irreversibly `CLOSED` projects.
 */
@Composable
fun ClosedArchiveBanner(
    closureReason: String?,
    closedAt: String?,
    closedByFullName: String?,
    modifier: Modifier = Modifier
) {
    val closedColors = JustDoneItTheme.extendedColors.statusClosed
    val formattedDate = closedAt?.let { formatIsoTimestampToPolish(it) }.orEmpty()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = closedColors.container,
        border = BorderStroke(1.dp, closedColors.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = closedColors.content,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(Res.string.closed_banner_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = closedColors.content
                )
            }

            if (!closureReason.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(Res.string.closed_banner_reason_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = closedColors.content
                    )
                    Text(
                        text = closureReason,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (formattedDate.isNotEmpty()) {
                val metaText = if (!closedByFullName.isNullOrBlank()) {
                    stringResource(
                        Res.string.closed_banner_meta_person_and_date,
                        closedByFullName,
                        formattedDate
                    )
                } else {
                    stringResource(Res.string.closed_banner_meta_date, formattedDate)
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = closedColors.content
                )
            }

            Text(
                text = stringResource(Res.string.closed_banner_readonly_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview
@Composable
private fun ClosedArchiveBannerLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClosedArchiveBanner(
                closureReason = "Odbiór końcowy bez uwag, rozliczenie zakończone.",
                closedAt = "2026-12-20T14:30:00Z",
                closedByFullName = "Kamil Baziak",
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview
@Composable
private fun ClosedArchiveBannerDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClosedArchiveBanner(
                closureReason = "Odbiór końcowy bez uwag, rozliczenie zakończone.",
                closedAt = "2026-12-20T14:30:00Z",
                closedByFullName = "Kamil Baziak",
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
