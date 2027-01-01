/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.materials_empty_description
import justdoneit.shared.generated.resources.materials_empty_title
import justdoneit.shared.generated.resources.materials_report_button
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.ui.common.UiTestTags
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.components.CardListSkeleton
import pl.kamilbaziak.justdoneit.ui.components.EmptyStateCard
import pl.kamilbaziak.justdoneit.ui.components.ErrorStateCard
import pl.kamilbaziak.justdoneit.ui.components.PoolRestrictedStateCard
import pl.kamilbaziak.justdoneit.ui.components.rememberScrolledPastTop
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailScreenUiState
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun MaterialsTab(
    uiState: ProjectDetailScreenUiState,
    onReportClick: () -> Unit,
    onRetryLoadClick: () -> Unit,
    onUpdateStatusClick: (MaterialRequest, MaterialRequestStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val details = uiState.details
    val permissions = details.permissions
    val listState = rememberLazyListState()
    val showTopDivider = rememberScrolledPastTop(listState)

    if (!permissions.canViewProjectResources) {
        PoolRestrictedStateCard(modifier = modifier)
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (showTopDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (permissions.canReportMaterialRequest) {
                item(key = "report-material-cta", contentType = "cta") {
                    Button(
                        onClick = onReportClick,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag(UiTestTags.MATERIALS_REPORT_BUTTON)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(Res.string.materials_report_button),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            when {
                details.isLoadingMaterials && details.materialRequests.isEmpty() -> {
                    item(key = "materials-skeleton", contentType = "skeleton") {
                        CardListSkeleton(itemCount = 3)
                    }
                }

                details.materialsError != null && details.materialRequests.isEmpty() -> {
                    item(key = "materials-error", contentType = "error") {
                        ErrorStateCard(
                            message = details.materialsError.toUiText().asString(),
                            onRetryClick = onRetryLoadClick
                        )
                    }
                }

                details.materialRequests.isEmpty() -> {
                    item(key = "materials-empty", contentType = "empty") {
                        EmptyStateCard(
                            icon = Icons.Rounded.Inventory2,
                            title = stringResource(Res.string.materials_empty_title),
                            description = stringResource(Res.string.materials_empty_description)
                        )
                    }
                }

                else -> {
                    items(
                        items = details.materialRequests,
                        key = { it.id },
                        contentType = { "material-request" }
                    ) { request ->
                        MaterialRequestCard(
                            request = request,
                            allowedTransitions = permissions.allowedMaterialRequestTransitions(request),
                            isMutating = details.isMutating,
                            onStatusSelected = { status -> onUpdateStatusClick(request, status) }
                        )
                    }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun MaterialsTabPreview() {
    JustDoneItTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            MaterialsTab(
                uiState = ProjectDetailPreviewFixtures.sampleScreenUiState,
                onReportClick = {},
                onRetryLoadClick = {},
                onUpdateStatusClick = { _, _ -> }
            )
        }
    }
}
