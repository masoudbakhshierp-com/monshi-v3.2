package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalNote
import com.example.data.local.LocalSketch
import com.example.data.local.NotesSketchesBackup
import com.example.data.local.NotesSketchesRepository
import com.example.data.local.RestoreMode
import com.example.data.local.SketchPoint
import com.example.data.local.SketchStroke
import com.example.ui.screens.NotesSketchesScreen
import com.example.ui.theme.ZomorrodManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotesSketchesBackupTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        NotesSketchesRepository.saveAll(context, emptyList(), emptyList())
    }

    @Test
    fun `json backup round trip preserves notes and sketches accurately`() {
        val original = NotesSketchesBackup(
            exportedAtMs = 1_760_000_000_000L,
            notes = listOf(
                LocalNote(
                    id = "note_1",
                    title = "یادداشت فرش تبریز",
                    content = "نیاز به لکه‌بری تخصصی",
                    updatedAtMs = 1_760_000_001_000L
                )
            ),
            sketches = listOf(
                LocalSketch(
                    id = "sketch_1",
                    title = "طرح آسیب ریشه",
                    strokes = listOf(
                        SketchStroke(
                            colorArgb = 0xFF5B21B6L,
                            strokeWidthDp = 5f,
                            points = listOf(
                                SketchPoint(0.1f, 0.2f),
                                SketchPoint(0.5f, 0.6f),
                                SketchPoint(0.9f, 0.3f)
                            )
                        )
                    ),
                    updatedAtMs = 1_760_000_002_000L
                )
            )
        )

        val encoded = NotesSketchesRepository.encodeBackupJson(original)
        val decoded = NotesSketchesRepository.decodeBackupJson(encoded).getOrThrow()

        assertEquals(NotesSketchesBackup.CURRENT_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(original.exportedAtMs, decoded.exportedAtMs)
        assertEquals(original.notes, decoded.notes)
        assertEquals(1, decoded.sketches.size)
        assertEquals("طرح آسیب ریشه", decoded.sketches[0].title)
        assertEquals(3, decoded.sketches[0].strokes[0].points.size)
        assertEquals(0.5f, decoded.sketches[0].strokes[0].points[1].x, 0.0001f)
    }

    @Test
    fun `decodeBackupJson rejects empty, malformed, unrelated, and unsupported version files`() {
        assertTrue(NotesSketchesRepository.decodeBackupJson("").isFailure)
        assertTrue(NotesSketchesRepository.decodeBackupJson("{ not json").isFailure)
        assertTrue(NotesSketchesRepository.decodeBackupJson("""{"hello": "world"}""").isFailure)
        assertTrue(
            NotesSketchesRepository.decodeBackupJson(
                """{"format":"other_app","schemaVersion":1,"notes":[]}"""
            ).isFailure
        )
        assertTrue(
            NotesSketchesRepository.decodeBackupJson(
                """{"format":"${NotesSketchesBackup.BACKUP_FORMAT_ID}","schemaVersion":99,"notes":[]}"""
            ).isFailure
        )
    }

    @Test
    fun `decodeBackupJson clamps out of range sketch coordinates and stroke width`() {
        val raw = """
            {
              "format": "${NotesSketchesBackup.BACKUP_FORMAT_ID}",
              "schemaVersion": 1,
              "notes": [],
              "sketches": [
                {
                  "id": "s1",
                  "title": "clamped",
                  "updatedAtMs": 1000,
                  "strokes": [
                    {
                      "colorArgb": 4284162486,
                      "strokeWidthDp": 120.0,
                      "points": [
                        {"x": -0.5, "y": 1.8},
                        {"x": 0.4, "y": 0.7}
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val decoded = NotesSketchesRepository.decodeBackupJson(raw).getOrThrow()
        val stroke = decoded.sketches.single().strokes.single()
        assertEquals(24f, stroke.strokeWidthDp, 0.001f)
        assertEquals(0f, stroke.points[0].x, 0.001f)
        assertEquals(1f, stroke.points[0].y, 0.001f)
    }

    @Test
    fun `merge and replace restore modes handle conflicts by updatedAtMs`() {
        val existingNotes = listOf(
            LocalNote("n1", "قدیمی", "متن قبلی", updatedAtMs = 100L),
            LocalNote("n2", "جدید محلی", "محلی جدیدتر", updatedAtMs = 500L),
            LocalNote("n3", "فقط محلی", "باید بماند", updatedAtMs = 200L)
        )
        val backup = NotesSketchesBackup(
            notes = listOf(
                LocalNote("n1", "به‌روزشده", "از بکاپ", updatedAtMs = 300L),
                LocalNote("n2", "قدیمی‌تر بکاپ", "نباید جایگزین شود", updatedAtMs = 200L),
                LocalNote("n4", "جدید بکاپ", "اضافه شود", updatedAtMs = 400L)
            )
        )

        val merged = NotesSketchesRepository.applyRestore(existingNotes, emptyList(), backup, RestoreMode.MERGE)
        assertEquals(1, merged.addedNotes)
        assertEquals(1, merged.updatedNotes)
        assertEquals(4, merged.finalNotes.size)
        val byId = merged.finalNotes.associateBy { it.id }
        assertEquals("به‌روزشده", byId["n1"]?.title)
        assertEquals("جدید محلی", byId["n2"]?.title)
        assertEquals("فقط محلی", byId["n3"]?.title)
        assertEquals("جدید بکاپ", byId["n4"]?.title)

        val replaced = NotesSketchesRepository.applyRestore(existingNotes, emptyList(), backup, RestoreMode.REPLACE)
        assertEquals(3, replaced.finalNotes.size)
        assertTrue(replaced.finalNotes.none { it.id == "n3" })
    }

    @Test
    fun `repository saveAll and loadAll persist notes and sketches locally`() {
        val notes = listOf(LocalNote("n_save", "عنوان", "محتوا", 1234L))
        val sketches = listOf(
            LocalSketch(
                id = "s_save",
                title = "طرح ۱",
                strokes = listOf(SketchStroke(0xFFF97316L, 4f, listOf(SketchPoint(0.2f, 0.3f)))),
                updatedAtMs = 5678L
            )
        )
        NotesSketchesRepository.saveAll(context, notes, sketches)

        val (loadedNotes, loadedSketches) = NotesSketchesRepository.loadAll(context)
        assertEquals(notes, loadedNotes)
        assertEquals(sketches, loadedSketches)
    }

    @Test
    fun `notes and sketches screen displays json backup controls, adds note, and opens sketch editor`() {
        composeTestRule.setContent {
            ZomorrodManagerTheme {
                NotesSketchesScreen(onBack = {})
            }
        }

        composeTestRule.onNodeWithTag("notes_backup_json_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notes_restore_json_button").assertIsDisplayed()

        // افزودن یک یادداشت جدید
        composeTestRule.onNodeWithTag("add_note_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("note_title_input").performTextInput("پیگیری سفارش ۴۰۲")
        composeTestRule.onNodeWithTag("note_content_input").performTextInput("تماس قبل از ارسال")
        composeTestRule.onNodeWithTag("note_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("پیگیری سفارش ۴۰۲").assertIsDisplayed()
        composeTestRule.onNodeWithText("تماس قبل از ارسال").assertIsDisplayed()

        // جابه‌جایی به تب طرح‌ها و باز کردن بوم نقاشی
        composeTestRule.onNodeWithTag("tab_sketches").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_sketch_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sketch_canvas").assertIsDisplayed()
    }
}
