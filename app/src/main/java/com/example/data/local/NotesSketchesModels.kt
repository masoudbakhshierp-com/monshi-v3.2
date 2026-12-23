package com.example.data.local

data class LocalNote(
    val id: String,
    val title: String,
    val content: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/** مختصات نرمال‌شده (0f..1f) تا طرح در هر اندازه صفحه‌نمایش بدون تغییر نسبت نمایش داده شود. */
data class SketchPoint(
    val x: Float,
    val y: Float
)

data class SketchStroke(
    val colorArgb: Long,
    val strokeWidthDp: Float,
    val points: List<SketchPoint>
)

data class LocalSketch(
    val id: String,
    val title: String,
    val strokes: List<SketchStroke>,
    val updatedAtMs: Long = System.currentTimeMillis()
)

enum class RestoreMode {
    MERGE,
    REPLACE
}

data class NotesSketchesBackup(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val notes: List<LocalNote> = emptyList(),
    val sketches: List<LocalSketch> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
        const val BACKUP_FORMAT_ID: String = "smart_receptionist_notes_sketches"
    }
}

data class RestoreSummary(
    val addedNotes: Int,
    val updatedNotes: Int,
    val addedSketches: Int,
    val updatedSketches: Int,
    val finalNotes: List<LocalNote>,
    val finalSketches: List<LocalSketch>
)
