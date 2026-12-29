/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.model.NotificationItem
import pl.kamilbaziak.justdoneit.model.NotificationType
import pl.kamilbaziak.justdoneit.ui.common.formatIsoTimestampToPolish
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@Composable
internal fun NotificationCard(
    item: NotificationItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val extended = JustDoneItTheme.extendedColors
    val (icon, iconTint) = when (item.type) {
        NotificationType.MATERIAL_REQUEST_CREATED ->
            Icons.Rounded.Inventory2 to extended.materialOpen.content
        NotificationType.MATERIAL_REQUEST_STATUS_CHANGED ->
            Icons.Rounded.Inventory2 to extended.materialPrepared.content
        NotificationType.STAGE_ASSIGNED ->
            Icons.Rounded.GroupAdd to extended.statusInProgress.content
        NotificationType.SUPERVISOR_CHANGED ->
            Icons.Rounded.SupervisorAccount to extended.statusPlanned.content
        NotificationType.PROJECT_CLOSED ->
            Icons.Rounded.Lock to extended.statusClosed.content
    }

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (item.isRead) colors.surface else colors.primaryContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (item.isRead) colors.outlineVariant else colors.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = CircleShape,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.SemiBold
                        ),
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (!item.isRead) {
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(extended.accentMuted)
                        )
                    }
                }
                Text(
                    text = item.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                Text(
                    text = formatIsoTimestampToPolish(item.createdAt),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

internal val previewNotificationItem = NotificationItem(
    id = "notif-1",
    type = NotificationType.MATERIAL_REQUEST_CREATED,
    title = "Nowy brak materiałowy",
    body = "Klej do płytek C2TE zgłoszony w projekcie ul. Leśna 14.",
    projectId = "project-1",
    isRead = false,
    createdAt = "2026-12-28T14:30:00Z"
)

@PreviewLightDark
@Composable
private fun NotificationCardPreview() {
    JustDoneItTheme {
        Surface {
            NotificationCard(
                item = previewNotificationItem,
                onClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
