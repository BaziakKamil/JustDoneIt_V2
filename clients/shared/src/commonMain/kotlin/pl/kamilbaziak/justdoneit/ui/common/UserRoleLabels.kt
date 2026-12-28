package pl.kamilbaziak.justdoneit.ui.common

import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.theme.ThemeMode

fun UserRole.toPolishLabel(): String = when (this) {
    UserRole.ADMIN -> "Administrator"
    UserRole.SUPERVISOR -> "Brygadzista"
    UserRole.WORKER -> "Pracownik"
}

fun ThemeMode.toPolishLabel(): String = when (this) {
    ThemeMode.SYSTEM -> "System"
    ThemeMode.LIGHT -> "Jasny"
    ThemeMode.DARK -> "Ciemny"
}

fun userInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts.first().take(2).uppercase()
        else -> "${parts.first().first()}${parts.last().first()}".uppercase()
    }
}
