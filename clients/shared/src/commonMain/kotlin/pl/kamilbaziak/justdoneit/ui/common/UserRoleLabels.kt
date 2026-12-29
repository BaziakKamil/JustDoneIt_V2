/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.role_admin
import justdoneit.shared.generated.resources.role_super_admin
import justdoneit.shared.generated.resources.role_supervisor
import justdoneit.shared.generated.resources.role_worker
import justdoneit.shared.generated.resources.theme_mode_dark
import justdoneit.shared.generated.resources.theme_mode_light
import justdoneit.shared.generated.resources.theme_mode_system
import org.jetbrains.compose.resources.StringResource
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.theme.ThemeMode

fun UserRole.labelResource(): StringResource = when (this) {
    UserRole.SUPER_ADMIN -> Res.string.role_super_admin
    UserRole.ADMIN -> Res.string.role_admin
    UserRole.SUPERVISOR -> Res.string.role_supervisor
    UserRole.WORKER -> Res.string.role_worker
}

fun ThemeMode.labelResource(): StringResource = when (this) {
    ThemeMode.SYSTEM -> Res.string.theme_mode_system
    ThemeMode.LIGHT -> Res.string.theme_mode_light
    ThemeMode.DARK -> Res.string.theme_mode_dark
}

private val WHITESPACE_REGEX = Regex("\\s+")

fun userInitials(fullName: String): String {
    val parts = fullName.trim().split(WHITESPACE_REGEX).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts.first().take(2).uppercase()
        else -> "${parts.first().first()}${parts.last().first()}".uppercase()
    }
}
