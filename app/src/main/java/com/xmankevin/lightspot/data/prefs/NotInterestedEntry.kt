package com.xmankevin.lightspot.data.prefs

data class NotInterestedEntry(
    val link: String,
    val markedAtMillis: Long,
    val reasonTypes: Set<NotInterestedReasonType>,
    val note: String = "",
) {
    fun reasonTypesSummary(): String =
        reasonTypes.sortedBy { it.ordinal }
            .joinToString("、") { NotInterestedReasonType.displayLabel(it) }
            .ifBlank { NotInterestedReasonType.displayLabel(NotInterestedReasonType.CONTENT) }

    fun notePreview(maxLen: Int = 20): String =
        note.trim().take(maxLen).let { if (note.length > maxLen) "$it⋯" else it }
}
