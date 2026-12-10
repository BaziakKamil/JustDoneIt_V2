package pl.justdoneit.shared

object SqlLikeUtils {
    fun containsPattern(rawQuery: String): String {
        val escaped = rawQuery.trim().lowercase()
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }
}
