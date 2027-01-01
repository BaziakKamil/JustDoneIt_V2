/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import pl.kamilbaziak.justdoneit.ui.platform.enableTestTagsAsResourceId

/**
 * Shared form [ModalBottomSheet] wrapper that prevents swipe/back dismissal while [isSubmitting]
 * is `true` so sheet visibility cannot desync from ViewModel state mid-request.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormModalBottomSheet(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val currentIsSubmitting by rememberUpdatedState(isSubmitting)
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = { target ->
            target != SheetValue.Hidden || !currentIsSubmitting
        }
    )

    ModalBottomSheet(
        onDismissRequest = {
            if (!currentIsSubmitting) onDismiss()
        },
        modifier = Modifier.enableTestTagsAsResourceId(),
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = !isSubmitting
        ),
        containerColor = MaterialTheme.colorScheme.surface,
        content = content
    )
}
