/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.create_project_validation_tool_max_length
import justdoneit.shared.generated.resources.create_project_validation_tools_max_count
import justdoneit.shared.generated.resources.edit_project_validation_address
import justdoneit.shared.generated.resources.edit_project_validation_date_order
import justdoneit.shared.generated.resources.edit_project_validation_description
import justdoneit.shared.generated.resources.edit_project_validation_end_date
import justdoneit.shared.generated.resources.edit_project_validation_start_date
import justdoneit.shared.generated.resources.edit_project_validation_supervisor
import justdoneit.shared.generated.resources.edit_project_validation_title

object ProjectValidationLimits {
    const val MAX_TOOLS_COUNT = 100
    const val MAX_TOOL_LENGTH = 200
}

/**
 * Shared validation for Create and Edit project forms so both flows enforce identical rules
 * and resource-backed error messages.
 */
fun validateProjectForm(
    title: String,
    address: String,
    description: String,
    supervisorId: String,
    startDate: String?,
    plannedEndDate: String?,
    tools: List<String> = emptyList()
): UiText? = when {
    title.isEmpty() -> UiText.StringResourceText(Res.string.edit_project_validation_title)
    address.isEmpty() -> UiText.StringResourceText(Res.string.edit_project_validation_address)
    description.isEmpty() -> UiText.StringResourceText(Res.string.edit_project_validation_description)
    supervisorId.isEmpty() -> UiText.StringResourceText(Res.string.edit_project_validation_supervisor)
    startDate != null && !isValidIsoDate(startDate) ->
        UiText.StringResourceText(Res.string.edit_project_validation_start_date)
    plannedEndDate != null && !isValidIsoDate(plannedEndDate) ->
        UiText.StringResourceText(Res.string.edit_project_validation_end_date)
    startDate != null && plannedEndDate != null &&
        (compareIsoDates(startDate, plannedEndDate) ?: 0) > 0 ->
        UiText.StringResourceText(Res.string.edit_project_validation_date_order)
    tools.size > ProjectValidationLimits.MAX_TOOLS_COUNT ->
        UiText.StringResourceText(
            Res.string.create_project_validation_tools_max_count,
            listOf(ProjectValidationLimits.MAX_TOOLS_COUNT)
        )
    tools.any { it.length > ProjectValidationLimits.MAX_TOOL_LENGTH } ->
        UiText.StringResourceText(
            Res.string.create_project_validation_tool_max_length,
            listOf(ProjectValidationLimits.MAX_TOOL_LENGTH)
        )
    else -> null
}
