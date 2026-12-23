package com.example.data.local

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * ذخیره محلی یادداشت‌ها و طرح‌ها و پشتیبان‌گیری/بازیابی با فایل JSON
 * از طریق Storage Access Framework (بدون نیاز به مجوزهای ذخیره‌سازی گوشی).
 */
object NotesSketchesRepository {

    private const val PREFS_NAME = "zm_notes_sketches_v1"
    private const val KEY_NOTES_JSON = "notes_json_v1"
    private const val KEY_SKETCHES_JSON = "sketches_json_v1"
    private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024 // 10 MB safety limit

    private val lock = Any()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(12)}"

    fun suggestedBackupFileName(nowMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMs))
        return "notes-sketches-backup-$stamp.json"
    }

    fun loadAll(context: Context): Pair<List<LocalNote>, List<LocalSketch>> {
        synchronized(lock) {
            val p = prefs(context)
            val notes = parseNotesArray(p.getString(KEY_NOTES_JSON, null))
            val sketches = parseSketchesArray(p.getString(KEY_SKETCHES_JSON, null))
            return notes to sketches
        }
    }

    fun saveAll(context: Context, notes: List<LocalNote>, sketches: List<LocalSketch>) {
        synchronized(lock) {
            val notesArr = JSONArray().apply { notes.forEach { put(noteToJson(it)) } }
            val sketchesArr = JSONArray().apply { sketches.forEach { put(sketchToJson(it)) } }
            prefs(context).edit()
                .putString(KEY_NOTES_JSON, notesArr.toString())
                .putString(KEY_SKETCHES_JSON, sketchesArr.toString())
                .apply()
        }
    }

    fun encodeBackupJson(backup: NotesSketchesBackup): String {
        val root = JSONObject().apply {
            put("format", NotesSketchesBackup.BACKUP_FORMAT_ID)
            put("schemaVersion", backup.schemaVersion)
            put("exportedAtMs", backup.exportedAtMs)
            put("notes", JSONArray().apply { backup.notes.forEach { put(noteToJson(it)) } })
            put("sketches", JSONArray().apply { backup.sketches.forEach { put(sketchToJson(it)) } })
        }
        return root.toString(2)
    }

    fun decodeBackupJson(rawJson: String): Result<NotesSketchesBackup> = runCatching {
        val trimmed = rawJson.trim().removePrefix("\uFEFF")
        require(trimmed.isNotEmpty()) { "فایل پشتیبان خالی است." }

        val root = JSONObject(trimmed)
        val hasNotes = root.has("notes")
        val hasSketches = root.has("sketches")
        require(hasNotes || hasSketches) {
            "ساختار فایل JSON معتبر نیست (بخش notes یا sketches پیدا نشد)."
        }

        val format = root.optString("format", "")
        if (format.isNotBlank() && format != NotesSketchesBackup.BACKUP_FORMAT_ID) {
            throw IllegalArgumentException("این فایل متعلق به پشتیبان یادداشت‌ها و طرح‌ها نیست.")
        }

        val version = root.optInt("schemaVersion", NotesSketchesBackup.CURRENT_SCHEMA_VERSION)
        require(version in 1..NotesSketchesBackup.CURRENT_SCHEMA_VERSION) {
            "نسخه فایل پشتیبان ($version) توسط این نسخه از برنامه پشتیبانی نمی‌شود."
        }

        val notesArr = if (hasNotes) root.optJSONArray("notes") else JSONArray()
        val sketchesArr = if (hasSketches) root.optJSONArray("sketches") else JSONArray()
        require((!hasNotes || notesArr != null) && (!hasSketches || sketchesArr != null)) {
            "فرمت لیست یادداشت‌ها یا طرح‌ها در فایل JSON نامعتبر است."
        }

        NotesSketchesBackup(
            schemaVersion = version,
            exportedAtMs = root.optLong("exportedAtMs", System.currentTimeMillis()).coerceAtLeast(0L),
            notes = notesArr?.let(::jsonArrayToNotes) ?: emptyList(),
            sketches = sketchesArr?.let(::jsonArrayToSketches) ?: emptyList()
        )
    }

    fun applyRestore(
        existingNotes: List<LocalNote>,
        existingSketches: List<LocalSketch>,
        backup: NotesSketchesBackup,
        mode: RestoreMode
    ): RestoreSummary {
        return when (mode) {
            RestoreMode.REPLACE -> RestoreSummary(
                addedNotes = backup.notes.size,
                updatedNotes = 0,
                addedSketches = backup.sketches.size,
                updatedSketches = 0,
                finalNotes = backup.notes.sortedByDescending { it.updatedAtMs },
                finalSketches = backup.sketches.sortedByDescending { it.updatedAtMs }
            )

            RestoreMode.MERGE -> {
                val noteMap = LinkedHashMap<String, LocalNote>()
                existingNotes.forEach { noteMap[it.id] = it }
                var addedNotes = 0
                var updatedNotes = 0
                backup.notes.forEach { incoming ->
                    val current = noteMap[incoming.id]
                    when {
                        current == null -> {
                            noteMap[incoming.id] = incoming
                            addedNotes++
                        }
                        incoming.updatedAtMs >= current.updatedAtMs -> {
                            noteMap[incoming.id] = incoming
                            updatedNotes++
                        }
                    }
                }

                val sketchMap = LinkedHashMap<String, LocalSketch>()
                existingSketches.forEach { sketchMap[it.id] = it }
                var addedSketches = 0
                var updatedSketches = 0
                backup.sketches.forEach { incoming ->
                    val current = sketchMap[incoming.id]
                    when {
                        current == null -> {
                            sketchMap[incoming.id] = incoming
                            addedSketches++
                        }
                        incoming.updatedAtMs >= current.updatedAtMs -> {
                            sketchMap[incoming.id] = incoming
                            updatedSketches++
                        }
                    }
                }

                RestoreSummary(
                    addedNotes = addedNotes,
                    updatedNotes = updatedNotes,
                    addedSketches = addedSketches,
                    updatedSketches = updatedSketches,
                    finalNotes = noteMap.values.sortedByDescending { it.updatedAtMs },
                    finalSketches = sketchMap.values.sortedByDescending { it.updatedAtMs }
                )
            }
        }
    }

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        notes: List<LocalNote>,
        sketches: List<LocalSketch>
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = encodeBackupJson(
                NotesSketchesBackup(
                    exportedAtMs = System.currentTimeMillis(),
                    notes = notes,
                    sketches = sketches
                )
            )
            val bytes = payload.toByteArray(Charsets.UTF_8)
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw IllegalStateException("امکان نوشتن در فایل انتخاب‌شده وجود ندارد.")
            stream.use { it.write(bytes) }
            bytes.size
        }
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri
    ): Result<NotesSketchesBackup> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("امکان خواندن فایل انتخاب‌شده وجود ندارد.")
            val raw = stream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    require(total <= MAX_BACKUP_BYTES) {
                        "حجم فایل پشتیبان بیشتر از حد مجاز (۱۰ مگابایت) است."
                    }
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
            decodeBackupJson(raw).getOrThrow()
        }
    }

    private fun noteToJson(note: LocalNote): JSONObject = JSONObject().apply {
        put("id", note.id)
        put("title", note.title)
        put("content", note.content)
        put("updatedAtMs", note.updatedAtMs)
    }

    private fun sketchToJson(sketch: LocalSketch): JSONObject = JSONObject().apply {
        put("id", sketch.id)
        put("title", sketch.title)
        put("updatedAtMs", sketch.updatedAtMs)
        put("strokes", JSONArray().apply {
            sketch.strokes.forEach { stroke ->
                put(JSONObject().apply {
                    put("colorArgb", stroke.colorArgb)
                    put("strokeWidthDp", stroke.strokeWidthDp.toDouble())
                    put("points", JSONArray().apply {
                        stroke.points.forEach { pt ->
                            put(JSONObject().apply {
                                put("x", pt.x.toDouble())
                                put("y", pt.y.toDouble())
                            })
                        }
                    })
                })
            }
        })
    }

    private fun parseNotesArray(raw: String?): List<LocalNote> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { jsonArrayToNotes(JSONArray(raw)) }.getOrDefault(emptyList())
    }

    private fun parseSketchesArray(raw: String?): List<LocalSketch> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { jsonArrayToSketches(JSONArray(raw)) }.getOrDefault(emptyList())
    }

    private fun jsonArrayToNotes(arr: JSONArray): List<LocalNote> {
        val result = ArrayList<LocalNote>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim().ifBlank { newId("note") }
            val title = obj.optString("title", "").trim()
            val content = obj.optString("content", "")
            val updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()).coerceAtLeast(0L)
            result.add(LocalNote(id = id, title = title, content = content, updatedAtMs = updatedAtMs))
        }
        return result.sortedByDescending { it.updatedAtMs }
    }

    private fun jsonArrayToSketches(arr: JSONArray): List<LocalSketch> {
        val result = ArrayList<LocalSketch>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim().ifBlank { newId("sketch") }
            val title = obj.optString("title", "").trim()
            val updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()).coerceAtLeast(0L)
            val strokesArr = obj.optJSONArray("strokes") ?: JSONArray()
            val strokes = ArrayList<SketchStroke>(strokesArr.length())
            for (s in 0 until strokesArr.length()) {
                val strokeObj = strokesArr.optJSONObject(s) ?: continue
                val color = strokeObj.optLong("colorArgb", 0xFF5B21B6L)
                val width = strokeObj.optDouble("strokeWidthDp", 4.0)
                    .toFloat()
                    .takeIf { it.isFinite() }
                    ?.coerceIn(1f, 24f) ?: 4f
                val pointsArr = strokeObj.optJSONArray("points") ?: JSONArray()
                val points = ArrayList<SketchPoint>(pointsArr.length())
                for (p in 0 until pointsArr.length()) {
                    val ptObj = pointsArr.optJSONObject(p) ?: continue
                    val x = ptObj.optDouble("x", Double.NaN).toFloat()
                    val y = ptObj.optDouble("y", Double.NaN).toFloat()
                    if (x.isFinite() && y.isFinite()) {
                        points.add(SketchPoint(x = x.coerceIn(0f, 1f), y = y.coerceIn(0f, 1f)))
                    }
                }
                if (points.isNotEmpty()) {
                    strokes.add(SketchStroke(colorArgb = color, strokeWidthDp = width, points = points))
                }
            }
            result.add(LocalSketch(id = id, title = title, strokes = strokes, updatedAtMs = updatedAtMs))
        }
        return result.sortedByDescending { it.updatedAtMs }
    }
}
