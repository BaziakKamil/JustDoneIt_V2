package pl.kamilbaziak.justdoneit.ui.screens.projects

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
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.viewmodel.CreateProjectFormState

@OptIn(ExperimentalMaterial3Api::class)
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

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    var supervisorDropdownExpanded by remember { mutableStateOf(false) }
    val selectedSupervisorName = state.eligibleSupervisors
        .firstOrNull { it.id == state.selectedSupervisorId }
        ?.let { "${it.fullName} (@${it.username})" }
        .orEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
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
                text = "Nowy projekt",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            val errorText = state.validationError ?: state.submitError
            if (errorText != null) {
                InlineErrorBanner(message = errorText)
            }

            OutlinedTextField(
                value = state.title,
                onValueChange = onTitleChanged,
                label = { Text("Nazwa projektu *") },
                singleLine = true,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = state.address,
                onValueChange = onAddressChanged,
                label = { Text("Adres *") },
                singleLine = true,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = state.description,
                onValueChange = onDescriptionChanged,
                label = { Text("Opis zakresu *") },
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
                    label = { Text("Opiekun projektu *") },
                    supportingText = { Text("Jako brygadzista zostajesz opiekunem projektu.") },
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
                            "Ładowanie opiekunów..."
                        } else {
                            selectedSupervisorName
                        },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Opiekun projektu *") },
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.startDate,
                    onValueChange = onStartDateChanged,
                    label = { Text("Start") },
                    placeholder = { Text("RRRR-MM-DD") },
                    singleLine = true,
                    enabled = !state.isSubmitting,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = state.plannedEndDate,
                    onValueChange = onPlannedEndDateChanged,
                    label = { Text("Koniec") },
                    placeholder = { Text("RRRR-MM-DD") },
                    singleLine = true,
                    enabled = !state.isSubmitting,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = state.mainStageTitle,
                onValueChange = onMainStageTitleChanged,
                label = { Text("Nazwa głównego etapu (opcjonalnie)") },
                singleLine = true,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = state.toolsInput,
                onValueChange = onToolsInputChanged,
                label = { Text("Narzędzia do zabrania (oddziel przecinkiem)") },
                minLines = 1,
                maxLines = 3,
                enabled = !state.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )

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
                    Text("Anuluj", style = MaterialTheme.typography.labelLarge)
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
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text("Utwórz projekt", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
