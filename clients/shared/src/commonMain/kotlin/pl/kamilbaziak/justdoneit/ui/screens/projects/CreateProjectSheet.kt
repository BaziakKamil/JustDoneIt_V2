/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_date_format_placeholder
import justdoneit.shared.generated.resources.create_project_address_label
import justdoneit.shared.generated.resources.create_project_description_label
import justdoneit.shared.generated.resources.create_project_end_label
import justdoneit.shared.generated.resources.create_project_loading_supervisors
import justdoneit.shared.generated.resources.create_project_sheet_title
import justdoneit.shared.generated.resources.create_project_stage_title_label
import justdoneit.shared.generated.resources.create_project_start_label
import justdoneit.shared.generated.resources.create_project_submit
import justdoneit.shared.generated.resources.create_project_supervisor_label
import justdoneit.shared.generated.resources.create_project_supervisor_locked_hint
import justdoneit.shared.generated.resources.create_project_title_label
import justdoneit.shared.generated.resources.create_project_tools_label
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.FormModalBottomSheet
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.SheetFooterButtons
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme
import pl.kamilbaziak.justdoneit.ui.viewmodel.CreateProjectFormState

@Composable
fun CreateProjectSheet(
    state: CreateProjectFormState,
    onDismiss: () -> Unit,
    onTitleChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onSupervisorSelected: (String) -> Unit,
    onStartDateChanged: (String) -> Unit,
    onPlannedEndDateChanged: (String) -> Unit,
    onMainStageTitleChanged: (String) -> Unit,
    onToolsInputChanged: (String) -> Unit,
    onSubmit: () -> Unit
) {
    if (!state.isVisible) return

    FormModalBottomSheet(
        isSubmitting = state.isSubmitting,
        onDismiss = onDismiss
    ) {
        CreateProjectSheetContent(
            state = state,
            onDismiss = onDismiss,
            onTitleChanged = onTitleChanged,
            onAddressChanged = onAddressChanged,
            onDescriptionChanged = onDescriptionChanged,
            onSupervisorSelected = onSupervisorSelected,
            onStartDateChanged = onStartDateChanged,
            onPlannedEndDateChanged = onPlannedEndDateChanged,
            onMainStageTitleChanged = onMainStageTitleChanged,
            onToolsInputChanged = onToolsInputChanged,
            onSubmit = onSubmit
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreateProjectSheetContent(
    state: CreateProjectFormState,
    onDismiss: () -> Unit,
    onTitleChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onSupervisorSelected: (String) -> Unit,
    onStartDateChanged: (String) -> Unit,
    onPlannedEndDateChanged: (String) -> Unit,
    onMainStageTitleChanged: (String) -> Unit,
    onToolsInputChanged: (String) -> Unit,
    onSubmit: () -> Unit
) {
    var supervisorDropdownExpanded by remember { mutableStateOf(false) }
    val selectedSupervisorName = state.eligibleSupervisors
        .firstOrNull { it.id == state.selectedSupervisorId }
        ?.let { "${it.fullName} (@${it.username})" }
        .orEmpty()
    val datePlaceholder = stringResource(Res.string.common_date_format_placeholder)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(Res.string.create_project_sheet_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        val errorText = (state.validationError ?: state.submitError)?.asString()
        if (errorText != null) {
            InlineErrorBanner(message = errorText)
        }

        OutlinedTextField(
            value = state.title,
            onValueChange = onTitleChanged,
            label = { Text(stringResource(Res.string.create_project_title_label)) },
            singleLine = true,
            enabled = !state.isSubmitting,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = state.address,
            onValueChange = onAddressChanged,
            label = { Text(stringResource(Res.string.create_project_address_label)) },
            singleLine = true,
            enabled = !state.isSubmitting,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = state.description,
            onValueChange = onDescriptionChanged,
            label = { Text(stringResource(Res.string.create_project_description_label)) },
            minLines = 2,
            maxLines = 4,
            enabled = !state.isSubmitting,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        if (state.isSupervisorLocked) {
            OutlinedTextField(
                value = selectedSupervisorName,
                onValueChange = {},
                readOnly = true,
                enabled = false,
                label = { Text(stringResource(Res.string.create_project_supervisor_label)) },
                supportingText = {
                    Text(stringResource(Res.string.create_project_supervisor_locked_hint))
                },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            ExposedDropdownMenuBox(
                expanded = supervisorDropdownExpanded,
                onExpandedChange = {
                    if (!state.isSubmitting && !state.isLoadingSupervisors) {
                        supervisorDropdownExpanded = it
                    }
                }
            ) {
                OutlinedTextField(
                    value = if (state.isLoadingSupervisors) {
                        stringResource(Res.string.create_project_loading_supervisors)
                    } else {
                        selectedSupervisorName
                    },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(Res.string.create_project_supervisor_label)) },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = supervisorDropdownExpanded)
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = supervisorDropdownExpanded,
                    onDismissRequest = { supervisorDropdownExpanded = false }
                ) {
                    state.eligibleSupervisors.forEach { supervisor ->
                        DropdownMenuItem(
                            text = { Text("${supervisor.fullName} (@${supervisor.username})") },
                            onClick = {
                                onSupervisorSelected(supervisor.id)
                                supervisorDropdownExpanded = false
                            }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = state.startDate,
                onValueChange = onStartDateChanged,
                label = { Text(stringResource(Res.string.create_project_start_label)) },
                placeholder = { Text(datePlaceholder) },
                singleLine = true,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.plannedEndDate,
                onValueChange = onPlannedEndDateChanged,
                label = { Text(stringResource(Res.string.create_project_end_label)) },
                placeholder = { Text(datePlaceholder) },
                singleLine = true,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = state.mainStageTitle,
            onValueChange = onMainStageTitleChanged,
            label = { Text(stringResource(Res.string.create_project_stage_title_label)) },
            singleLine = true,
            enabled = !state.isSubmitting,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = state.toolsInput,
            onValueChange = onToolsInputChanged,
            label = { Text(stringResource(Res.string.create_project_tools_label)) },
            minLines = 1,
            maxLines = 3,
            enabled = !state.isSubmitting,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        SheetFooterButtons(
            submitLabel = stringResource(Res.string.create_project_submit),
            isSubmitting = state.isSubmitting,
            submitEnabled = !state.isLoadingSupervisors,
            onDismiss = onDismiss,
            onSubmit = onSubmit
        )
    }
}

@PreviewLightDark
@Composable
private fun CreateProjectSheetPreview() {
    JustDoneItTheme {
        Surface {
            CreateProjectSheetContent(
                state = CreateProjectFormState(isVisible = true, title = "Remont biura"),
                onDismiss = {},
                onTitleChanged = {},
                onAddressChanged = {},
                onDescriptionChanged = {},
                onSupervisorSelected = {},
                onStartDateChanged = {},
                onPlannedEndDateChanged = {},
                onMainStageTitleChanged = {},
                onToolsInputChanged = {},
                onSubmit = {}
            )
        }
    }
}
