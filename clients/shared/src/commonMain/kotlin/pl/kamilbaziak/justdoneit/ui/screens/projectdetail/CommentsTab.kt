package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.comments_append_only_info
import justdoneit.shared.generated.resources.comments_empty_description
import justdoneit.shared.generated.resources.comments_empty_title
import justdoneit.shared.generated.resources.comments_input_label
import justdoneit.shared.generated.resources.comments_input_placeholder
import justdoneit.shared.generated.resources.comments_send_description
import justdoneit.shared.generated.resources.project_detail_pool_restricted_body
import justdoneit.shared.generated.resources.project_detail_pool_restricted_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.EmptyStateCard
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.components.InlineInfoBanner
import pl.kamilbaziak.justdoneit.ui.components.RetryBanner
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailScreenUiState
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun CommentsTab(
    uiState: ProjectDetailScreenUiState,
    onCommentDraftChanged: (String) -> Unit,
    onSubmitCommentClick: () -> Unit,
    onRetryLoadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val details = uiState.details
    val permissions = details.permissions
    val draft = details.commentDraft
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        if (showTopDivider) {
            HorizontalDivider(color = colors.outlineVariant)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "comments-info-banner", contentType = "info") {
                InlineInfoBanner(
                    message = stringResource(Res.string.comments_append_only_info)
                )
            }

            when {
                details.isLoadingComments && details.comments.isEmpty() -> {
                    item(key = "comments-skeleton", contentType = "skeleton") {
                        CardListSkeleton(itemCount = 3)
                    }
                }

                details.commentsError != null && details.comments.isEmpty() -> {
                    item(key = "comments-error", contentType = "error") {
                        ErrorStateCard(
                            message = details.commentsError.toUiText().asString(),
                            onRetryClick = onRetryLoadClick
                        )
                    }
                }

                details.comments.isEmpty() -> {
                    item(key = "comments-empty", contentType = "empty") {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Rounded.Comment,
                            title = stringResource(Res.string.comments_empty_title),
                            description = stringResource(Res.string.comments_empty_description)
                        )
                    }
                }

                else -> {
                    items(
                        items = details.comments,
                        key = { it.id },
                        contentType = { "comment" }
                    ) { comment ->
                        CommentCard(comment = comment)
                    }
                }
            }
        }

        if (permissions.canAddComment) {
            HorizontalDivider(color = colors.outlineVariant)
            Surface(color = colors.surface) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (draft.error != null) {
                        RetryBanner(
                            errorMessage = draft.error.toUiText().asString(),
                            isRetrying = draft.isSubmitting,
                            onRetryClick = onSubmitCommentClick
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = draft.content,
                            onValueChange = onCommentDraftChanged,
                            label = { Text(stringResource(Res.string.comments_input_label)) },
                            placeholder = { Text(stringResource(Res.string.comments_input_placeholder)) },
                            enabled = !draft.isSubmitting,
                            minLines = 1,
                            maxLines = 4,
                            shape = MaterialTheme.shapes.small,
                            isError = uiState.commentValidationError != null,
                            supportingText = uiState.commentValidationError?.let { errorText ->
                                { Text(errorText.asString()) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onSubmitCommentClick,
                            enabled = !draft.isSubmitting,
                            modifier = Modifier.size(48.dp)
                        ) {
                            if (draft.isSubmitting) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(Res.string.comments_send_description),
                                    tint = colors.primary
                                )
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
private fun CommentsTabLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            CommentsTab(
                uiState = ProjectDetailPreviewFixtures.sampleScreenUiState,
                onCommentDraftChanged = {},
                onSubmitCommentClick = {},
                onRetryLoadClick = {}
            )
        }
    }
}

@Preview
@Composable
private fun CommentsTabDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            CommentsTab(
                uiState = ProjectDetailPreviewFixtures.sampleScreenUiState,
                onCommentDraftChanged = {},
                onSubmitCommentClick = {},
                onRetryLoadClick = {}
            )
        }
    }
}
