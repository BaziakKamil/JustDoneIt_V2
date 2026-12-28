package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.SubcomposeAsyncImage
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.attachments_open_external_button
import justdoneit.shared.generated.resources.attachments_photo_preview_title
import justdoneit.shared.generated.resources.attachments_preview_unavailable
import justdoneit.shared.generated.resources.attachments_uploaded_by
import justdoneit.shared.generated.resources.common_close
import justdoneit.shared.generated.resources.project_detail_unknown_person
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.ui.common.formatFileSizeBytes
import pl.kamilbaziak.justdoneit.ui.common.formatIsoTimestampToPolish
import pl.kamilbaziak.justdoneit.ui.platform.LocalAttachmentImageLoader
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.theme.tabular

@Composable
fun PhotoAttachmentPreviewDialog(
    attachment: AttachmentItem,
    imageUrl: String,
    isOpeningExternal: Boolean,
    onOpenExternalClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        PhotoAttachmentPreviewContent(
            attachment = attachment,
            imageUrl = imageUrl,
            isOpeningExternal = isOpeningExternal,
            onOpenExternalClick = onOpenExternalClick,
            onDismiss = onDismiss,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun PhotoAttachmentPreviewContent(
    attachment: AttachmentItem,
    imageUrl: String,
    isOpeningExternal: Boolean,
    onOpenExternalClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val imageLoader = LocalAttachmentImageLoader.current
    val uploader = attachment.uploadedByFullName?.takeIf { it.isNotBlank() }
        ?: stringResource(Res.string.project_detail_unknown_person)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(Res.string.attachments_photo_preview_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (imageLoader != null) {
                    SubcomposeAsyncImage(
                        model = imageUrl,
                        imageLoader = imageLoader,
                        contentDescription = attachment.fileName,
                        contentScale = ContentScale.Fit,
                        loading = {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        },
                        error = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BrokenImage,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = stringResource(Res.string.attachments_preview_unavailable),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant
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
                        modifier = Modifier.size(48.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = attachment.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatFileSizeBytes(attachment.fileSizeBytes)} · ${
                        stringResource(
                            Res.string.attachments_uploaded_by,
                            uploader,
                            formatIsoTimestampToPolish(attachment.createdAt)
                        )
                    }",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = colors.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenExternalClick,
                    enabled = !isOpeningExternal,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    if (isOpeningExternal) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = stringResource(Res.string.attachments_open_external_button),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = onDismiss,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.common_close),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun PhotoAttachmentPreviewDialogLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            PhotoAttachmentPreviewContent(
                attachment = ProjectDetailPreviewFixtures.samplePhotoAttachment,
                imageUrl = "",
                isOpeningExternal = false,
                onOpenExternalClick = {},
                onDismiss = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview
@Composable
private fun PhotoAttachmentPreviewDialogDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            PhotoAttachmentPreviewContent(
                attachment = ProjectDetailPreviewFixtures.samplePhotoAttachment,
                imageUrl = "",
                isOpeningExternal = false,
                onOpenExternalClick = {},
                onDismiss = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
