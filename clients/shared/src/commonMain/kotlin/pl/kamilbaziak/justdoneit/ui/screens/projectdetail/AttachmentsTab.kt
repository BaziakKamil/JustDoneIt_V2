package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.attachments_add_pdf_button
import justdoneit.shared.generated.resources.attachments_add_site_photo_button
import justdoneit.shared.generated.resources.attachments_add_stage_photo_button
import justdoneit.shared.generated.resources.attachments_empty_pdfs
import justdoneit.shared.generated.resources.attachments_empty_photos
import justdoneit.shared.generated.resources.attachments_limit_hint
import justdoneit.shared.generated.resources.attachments_section_photos
import justdoneit.shared.generated.resources.attachments_section_plans
import justdoneit.shared.generated.resources.attachments_uploading_label
import justdoneit.shared.generated.resources.project_detail_pool_restricted_body
import justdoneit.shared.generated.resources.project_detail_pool_restricted_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.EmptyStateCard
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailScreenUiState
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun AttachmentsTab(
    uiState: ProjectDetailScreenUiState,
    attachmentUrlProvider: (String) -> String,
    onUploadClick: (AttachmentType) -> Unit,
    onOpenAttachmentClick: (AttachmentItem) -> Unit,
    onDeleteAttachmentClick: (AttachmentItem) -> Unit,
    onRetryLoadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val details = uiState.details
    val permissions = details.permissions
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val showTopDivider by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    if (!permissions.canViewProjectResources) {
        EmptyStateCard(
            icon = Icons.Rounded.Lock,
            title = stringResource(Res.string.project_detail_pool_restricted_title),
            description = stringResource(Res.string.project_detail_pool_restricted_body),
            modifier = modifier
        )
        return
    }

    val pdfAttachments = uiState.pdfAttachments
    val photoRows = remember(uiState.photoAttachments) {
        uiState.photoAttachments.chunked(2)
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (showTopDivider) {
            HorizontalDivider(color = colors.outlineVariant)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (permissions.canUploadPlanPdf || permissions.canUploadPhoto) {
                item(key = "upload-actions", contentType = "actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (permissions.canUploadPlanPdf) {
                            Button(
                                onClick = { onUploadClick(AttachmentType.PLAN_PDF) },
                                enabled = !details.isUploadingAttachment,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureAsPdf,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(Res.string.attachments_add_pdf_button),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }

                        if (permissions.canUploadPhoto) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onUploadClick(AttachmentType.SITE_PHOTO) },
                                    enabled = !details.isUploadingAttachment,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddAPhoto,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(Res.string.attachments_add_site_photo_button),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onUploadClick(AttachmentType.STAGE_PHOTO) },
                                    enabled = !details.isUploadingAttachment,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddAPhoto,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(Res.string.attachments_add_stage_photo_button),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                }
                            }
                        }

                        if (details.isUploadingAttachment) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(Res.string.attachments_uploading_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = stringResource(Res.string.attachments_limit_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            when {
                details.isLoadingAttachments && details.attachments.isEmpty() -> {
                    item(key = "attachments-skeleton", contentType = "skeleton") {
                        CardListSkeleton(itemCount = 3)
                    }
                }

                details.attachmentsError != null && details.attachments.isEmpty() -> {
                    item(key = "attachments-error", contentType = "error") {
                        ErrorStateCard(
                            message = details.attachmentsError.toUiText().asString(),
                            onRetryClick = onRetryLoadClick
                        )
                    }
                }

                else -> {
                    // PDF Plans section
                    item(key = "pdf-section-header", contentType = "header") {
                        Text(
                            text = stringResource(Res.string.attachments_section_plans),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackground
                        )
                    }

                    if (pdfAttachments.isEmpty()) {
                        item(key = "pdf-empty", contentType = "empty-text") {
                            Text(
                                text = stringResource(Res.string.attachments_empty_pdfs),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                    } else {
                        items(
                            items = pdfAttachments,
                            key = { "pdf-${it.id}" },
                            contentType = { "pdf-row" }
                        ) { pdf ->
                            PdfAttachmentRow(
                                attachment = pdf,
                                canDelete = permissions.canDeleteAttachment(pdf),
                                isOpening = uiState.openingAttachmentId == pdf.id,
                                onOpenClick = { onOpenAttachmentClick(pdf) },
                                onDeleteClick = { onDeleteAttachmentClick(pdf) }
                            )
                        }
                    }

                    // Photos 2-column grid section
                    item(key = "photos-section-header", contentType = "header") {
                        Text(
                            text = stringResource(Res.string.attachments_section_photos),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackground,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }

                    if (photoRows.isEmpty()) {
                        item(key = "photos-empty", contentType = "empty-text") {
                            Text(
                                text = stringResource(Res.string.attachments_empty_photos),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                    } else {
                        items(
                            items = photoRows,
                            key = { row -> "photo-row-${row.joinToString("-") { it.id }}" },
                            contentType = { "photo-grid-row" }
                        ) { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { photo ->
                                    PhotoAttachmentTile(
                                        attachment = photo,
                                        imageUrl = attachmentUrlProvider(photo.id),
                                        canDelete = permissions.canDeleteAttachment(photo),
                                        onOpenClick = { onOpenAttachmentClick(photo) },
                                        onDeleteClick = { onDeleteAttachmentClick(photo) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun AttachmentsTabLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            AttachmentsTab(
                uiState = ProjectDetailPreviewFixtures.sampleScreenUiState,
                attachmentUrlProvider = { "" },
                onUploadClick = {},
                onOpenAttachmentClick = {},
                onDeleteAttachmentClick = {},
                onRetryLoadClick = {}
            )
        }
    }
}

@Preview
@Composable
private fun AttachmentsTabDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            AttachmentsTab(
                uiState = ProjectDetailPreviewFixtures.sampleScreenUiState,
                attachmentUrlProvider = { "" },
                onUploadClick = {},
                onOpenAttachmentClick = {},
                onDeleteAttachmentClick = {},
                onRetryLoadClick = {}
            )
        }
    }
}
