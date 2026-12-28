package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_cancel
import justdoneit.shared.generated.resources.common_date_format_placeholder
import justdoneit.shared.generated.resources.common_save
import justdoneit.shared.generated.resources.edit_project_address_label
import justdoneit.shared.generated.resources.edit_project_description_label
import justdoneit.shared.generated.resources.edit_project_end_date_label
import justdoneit.shared.generated.resources.edit_project_loading_supervisors
import justdoneit.shared.generated.resources.edit_project_sheet_title
import justdoneit.shared.generated.resources.edit_project_start_date_label
import justdoneit.shared.generated.resources.edit_project_supervisor_label
import justdoneit.shared.generated.resources.edit_project_supervisor_locked_hint
import justdoneit.shared.generated.resources.edit_project_title_label
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.EditProjectSheetState
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProjectSheet(
    state: EditProjectSheetState,
    currentSupervisorName: String,
    onTitleChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onSupervisorSelected: (String) -> Unit,
    onStartDateChanged: (String) -> Unit,
    onPlannedEndDateChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        EditProjectSheetContent(
            state = state,
            currentSupervisorName = currentSupervisorName,
            onTitleChanged = onTitleChanged,
            onAddressChanged = onAddressChanged,
            onDescriptionChanged = onDescriptionChanged,
            onSupervisorSelected = onSupervisorSelected,
            onStartDateChanged = onStartDateChanged,
            onPlannedEndDateChanged = onPlannedEndDateChanged,
            onSubmit = onSubmit,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProjectSheetContent(
    state: EditProjectSheetState,
    currentSupervisorName: String,
    onTitleChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onSupervisorSelected: (String) -> Unit,
    onStartDateChanged: (String) -> Unit,
    onPlannedEndDateChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val errorText = (state.validationError ?: state.submitError)?.asString()
    var supervisorDropdownExpanded by remember { mutableStateOf(false) }
    val selectedSupervisorLabel = state.eligibleSupervisors
        .firstOrNull { it.id == state.selectedSupervisorId }
        ?.let { "${it.fullName} (@${it.username})" }
        ?: currentSupervisorName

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
            text = stringResource(Res.string.edit_project_sheet_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface
        )

        if (errorText != null) {
            InlineErrorBanner(message = errorText)
        }

        OutlinedTextField(
            value = state.title,
            onValueChange = onTitleChanged,
            label = { Text(stringResource(Res.string.edit_project_title_label)) },
            enabled = !state.isSubmitting,
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = state.address,
            onValueChange = onAddressChanged,
            label = { Text(stringResource(Res.string.edit_project_address_label)) },
            enabled = !state.isSubmitting,
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = state.description,
            onValueChange = onDescriptionChanged,
            label = { Text(stringResource(Res.string.edit_project_description_label)) },
            enabled = !state.isSubmitting,
            minLines = 2,
            maxLines = 5,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        if (state.canChangeSupervisor) {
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
                        stringResource(Res.string.edit_project_loading_supervisors)
                    } else {
                        selectedSupervisorLabel
                    },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(Res.string.edit_project_supervisor_label)) },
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
        } else {
            OutlinedTextField(
                value = currentSupervisorName,
                onValueChange = {},
                readOnly = true,
                enabled = false,
                label = { Text(stringResource(Res.string.edit_project_supervisor_label)) },
                supportingText = { Text(stringResource(Res.string.edit_project_supervisor_locked_hint)) },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = state.startDate,
                onValueChange = onStartDateChanged,
                label = { Text(stringResource(Res.string.edit_project_start_date_label)) },
                placeholder = { Text(stringResource(Res.string.common_date_format_placeholder)) },
                singleLine = true,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.plannedEndDate,
                onValueChange = onPlannedEndDateChanged,
                label = { Text(stringResource(Res.string.edit_project_end_date_label)) },
                placeholder = { Text(stringResource(Res.string.common_date_format_placeholder)) },
                singleLine = true,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(Res.string.common_cancel),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Button(
                onClick = onSubmit,
                enabled = !state.isSubmitting && !state.isLoadingSupervisors,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                if (state.isSubmitting) {
                    CircularProgressIndicator(
                        color = colors.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = stringResource(Res.string.common_save),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun EditProjectSheetLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            EditProjectSheetContent(
                state = EditProjectSheetState(
                    isVisible = true,
                    title = "Apartament Mokotowska 12",
                    address = "ul. Mokotowska 12/4",
                    description = "Wykończenie łazienki",
                    canChangeSupervisor = false
                ),
                currentSupervisorName = "Marek Kowalski",
                onTitleChanged = {},
                onAddressChanged = {},
                onDescriptionChanged = {},
                onSupervisorSelected = {},
                onStartDateChanged = {},
                onPlannedEndDateChanged = {},
                onSubmit = {},
                onDismiss = {}
            )
        }
    }
}

@Preview
@Composable
private fun EditProjectSheetDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            EditProjectSheetContent(
                state = EditProjectSheetState(
                    isVisible = true,
                    title = "Apartament Mokotowska 12",
                    address = "ul. Mokotowska 12/4",
                    description = "Wykończenie łazienki",
                    canChangeSupervisor = true,
                    selectedSupervisorId = ProjectDetailPreviewFixtures.sampleSupervisor.id,
                    eligibleSupervisors = listOf(ProjectDetailPreviewFixtures.sampleSupervisor)
                ),
                currentSupervisorName = "Marek Kowalski",
                onTitleChanged = {},
                onAddressChanged = {},
                onDescriptionChanged = {},
                onSupervisorSelected = {},
                onStartDateChanged = {},
                onPlannedEndDateChanged = {},
                onSubmit = {},
                onDismiss = {}
            )
        }
    }
}
