/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import pl.kamilbaziak.justdoneit.ui.common.UiText

data class TempPasswordDialogData(
    val userId: String,
    val username: String,
    val fullName: String,
    val temporaryPassword: String,
    val title: UiText
) {
    override fun toString(): String =
        "TempPasswordDialogData(userId=$userId, username=***, fullName=***, temporaryPassword=***, title=$title)"
}
