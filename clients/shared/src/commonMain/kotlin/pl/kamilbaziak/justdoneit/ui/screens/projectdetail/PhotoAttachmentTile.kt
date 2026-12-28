package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.attachments_delete_description
import justdoneit.shared.generated.resources.attachments_preview_unavailable
import justdoneit.shared.generated.resources.attachments_type_other
import justdoneit.shared.generated.resources.attachments_type_plan_pdf
import justdoneit.shared.generated.resources.attachments_type_site_photo
import justdoneit.shared.generated.resources.attachments_type_stage_photo
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.ui.common.formatFileSizeBytes
import pl.kamilbaziak.justdoneit.ui.platform.LocalAttachmentImageLoader
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@Composable
fun PhotoAttachmentTile(
    attachment: AttachmentItem,
    imageUrl: String,
    canDelete: Boolean,
    onOpenClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val imageLoader = LocalAttachmentImageLoader.current
    val typeLabel = stringResource(
        when (attachment.type) {
            AttachmentType.PLAN_PDF -> Res.string.attachments_type_plan_pdf
            AttachmentType.SITE_PHOTO -> Res.string.attachments_type_site_photo
            AttachmentType.STAGE_PHOTO -> Res.string.attachments_type_stage_photo
            AttachmentType.OTHER -> Res.string.attachments_type_other
        }
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenClick),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (imageLoader != null) {
                    SubcomposeAsyncImage(
                        model = imageUrl,
                        imageLoader = imageLoader,
                        contentDescription = attachment.fileName,
                        contentScale = ContentScale.Crop,
                        loading = {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        error = {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BrokenImage,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = stringResource(Res.string.attachments_preview_unavailable),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = attachment.fileName,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                }

                if (canDelete) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colors.surface.copy(alpha = 0.88f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                    ) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(
                                    Res.string.attachments_delete_description,
                                    attachment.fileName
                                ),
                                tint = colors.error
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = attachment.fileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    )
                    Text(
                        text = formatFileSizeBytes(attachment.fileSizeBytes),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun PhotoAttachmentTileLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            PhotoAttachmentTile(
                attachment = ProjectDetailPreviewFixtures.samplePhotoAttachment,
                imageUrl = "",
                canDelete = true,
                onOpenClick = {},
                onDeleteClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview
@Composable
private fun PhotoAttachmentTileDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            PhotoAttachmentTile(
                attachment = ProjectDetailPreviewFixtures.samplePhotoAttachment,
                imageUrl = "",
                canDelete = false,
                onOpenClick = {},
                onDeleteClick = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
