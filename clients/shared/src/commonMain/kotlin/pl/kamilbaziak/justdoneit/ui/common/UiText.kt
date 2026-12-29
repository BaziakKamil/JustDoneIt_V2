/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Presentation-layer text wrapper allowing ViewModels and mappers to emit localized Compose
 * resource references without holding a platform context or hardcoding UI strings.
 */
sealed interface UiText {
    data class StringResourceText(
        val resource: StringResource,
        val formatArgs: List<Any> = emptyList()
    ) : UiText

    data class PluralResourceText(
        val resource: PluralStringResource,
        val quantity: Int,
        val formatArgs: List<Any> = emptyList()
    ) : UiText

    data class DynamicText(
        val value: String
    ) : UiText
}

@Composable
fun UiText.asString(): String = when (this) {
    is UiText.StringResourceText -> {
        if (formatArgs.isEmpty()) {
            stringResource(resource)
        } else {
            stringResource(resource, *formatArgs.toTypedArray())
        }
    }

    is UiText.PluralResourceText -> {
        if (formatArgs.isEmpty()) {
            pluralStringResource(resource, quantity)
        } else {
            pluralStringResource(resource, quantity, *formatArgs.toTypedArray())
        }
    }

    is UiText.DynamicText -> value
}

suspend fun UiText.resolveString(): String = when (this) {
    is UiText.StringResourceText -> {
        if (formatArgs.isEmpty()) {
            getString(resource)
        } else {
            getString(resource, *formatArgs.toTypedArray())
        }
    }

    is UiText.PluralResourceText -> {
        if (formatArgs.isEmpty()) {
            getPluralString(resource, quantity)
        } else {
            getPluralString(resource, quantity, *formatArgs.toTypedArray())
        }
    }

    is UiText.DynamicText -> value
}
