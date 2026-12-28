package pl.justdoneit.shared

import java.util.Locale

object SqlLikeUtils {
    fun containsPattern(rawQuery: String): String {
        val escaped = rawQuery.trim().lowercase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }
}
