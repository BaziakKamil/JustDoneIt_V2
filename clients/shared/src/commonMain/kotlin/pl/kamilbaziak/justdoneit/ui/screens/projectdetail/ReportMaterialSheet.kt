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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.common_cancel
import justdoneit.shared.generated.resources.materials_sheet_item_label
import justdoneit.shared.generated.resources.materials_sheet_item_placeholder
import justdoneit.shared.generated.resources.materials_sheet_quantity_label
import justdoneit.shared.generated.resources.materials_sheet_quantity_placeholder
import justdoneit.shared.generated.resources.materials_sheet_submit
import justdoneit.shared.generated.resources.materials_sheet_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.domain.MaterialRequestDraftState
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.asString
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.components.RetryBanner
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportMaterialSheet(
    isVisible: Boolean,
    draft: MaterialRequestDraftState,
    validationError: UiText?,
    onItemNameChanged: (String) -> Unit,
    onQuantityNoteChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        ReportMaterialSheetContent(
            draft = draft,
            validationError = validationError,
            onItemNameChanged = onItemNameChanged,
            onQuantityNoteChanged = onQuantityNoteChanged,
            onSubmit = onSubmit,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun ReportMaterialSheetContent(
    draft: MaterialRequestDraftState,
    validationError: UiText?,
    onItemNameChanged: (String) -> Unit,
    onQuantityNoteChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme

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
            text = stringResource(Res.string.materials_sheet_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface
        )

        if (validationError != null) {
            InlineErrorBanner(message = validationError.asString())
        }

        if (draft.error != null) {
            RetryBanner(
                errorMessage = draft.error.toUiText().asString(),
                isRetrying = draft.isSubmitting,
                onRetryClick = onSubmit
            )
        }

        OutlinedTextField(
            value = draft.itemName,
            onValueChange = onItemNameChanged,
            label = { Text(stringResource(Res.string.materials_sheet_item_label)) },
            placeholder = { Text(stringResource(Res.string.materials_sheet_item_placeholder)) },
            enabled = !draft.isSubmitting,
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = draft.quantityNote,
            onValueChange = onQuantityNoteChanged,
            label = { Text(stringResource(Res.string.materials_sheet_quantity_label)) },
            placeholder = { Text(stringResource(Res.string.materials_sheet_quantity_placeholder)) },
            enabled = !draft.isSubmitting,
            minLines = 2,
            maxLines = 4,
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
                enabled = !draft.isSubmitting,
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
                enabled = !draft.isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                if (draft.isSubmitting) {
                    CircularProgressIndicator(
                        color = colors.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = stringResource(Res.string.materials_sheet_submit),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun ReportMaterialSheetLightPreview() {
    JustDoneItTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            ReportMaterialSheetContent(
                draft = MaterialRequestDraftState(
                    itemName = "Fuga elastyczna",
                    quantityNote = "2 wiadra"
                ),
                validationError = null,
                onItemNameChanged = {},
                onQuantityNoteChanged = {},
                onSubmit = {},
                onDismiss = {}
            )
        }
    }
}

@Preview
@Composable
private fun ReportMaterialSheetDarkPreview() {
    JustDoneItTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            ReportMaterialSheetContent(
                draft = MaterialRequestDraftState(
                    itemName = "Fuga elastyczna",
                    error = ApiError.Network("timeout")
                ),
                validationError = null,
                onItemNameChanged = {},
                onQuantityNoteChanged = {},
                onSubmit = {},
                onDismiss = {}
            )
        }
    }
}
