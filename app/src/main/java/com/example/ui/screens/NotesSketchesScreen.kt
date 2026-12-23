package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.LocalNote
import com.example.data.local.LocalSketch
import com.example.data.local.NotesSketchesBackup
import com.example.data.local.NotesSketchesRepository
import com.example.data.local.RestoreMode
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassOrangeButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanOrangeAccent
import com.example.ui.theme.CleanRedError
import com.example.ui.theme.HeaderSubtitleColor
import com.example.ui.theme.ModernAppBackgroundGradient
import com.example.ui.theme.ModernHeaderGradient
import com.example.utils.FarsiUtils
import kotlinx.coroutines.launch

private enum class NotesSketchesTab(val label: String) {
    NOTES("یادداشت‌ها"),
    SKETCHES("طرح‌ها")
}

@Composable
fun NotesSketchesScreen(
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var notes by remember { mutableStateOf(NotesSketchesRepository.loadAll(context).first) }
    var sketches by remember { mutableStateOf(NotesSketchesRepository.loadAll(context).second) }
    var selectedTab by remember { mutableStateOf(NotesSketchesTab.NOTES) }

    var editingNote by remember { mutableStateOf<LocalNote?>(null) }
    var showNoteEditor by remember { mutableStateOf(false) }

    var editingSketch by remember { mutableStateOf<LocalSketch?>(null) }
    var showSketchEditor by remember { mutableStateOf(false) }

    var pendingRestoreBackup by remember { mutableStateOf<NotesSketchesBackup?>(null) }

    fun persist(nextNotes: List<LocalNote>, nextSketches: List<LocalSketch>) {
        notes = nextNotes
        sketches = nextSketches
        NotesSketchesRepository.saveAll(context, nextNotes, nextSketches)
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val res = NotesSketchesRepository.exportToUri(context, uri, notes, sketches)
                res.onSuccess { bytes ->
                    val kb = (bytes / 1024.0).coerceAtLeast(0.1)
                    val kbLabel = String.format(java.util.Locale.US, "%.1f", kb)
                    snackbarHostState.showSnackbar(
                        "پشتیبان JSON ذخیره شد (${FarsiUtils.toFarsiDigits(notes.size.toString())} یادداشت، ${FarsiUtils.toFarsiDigits(sketches.size.toString())} طرح • ${FarsiUtils.toFarsiDigits(kbLabel)} کیلوبایت)"
                    )
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "خطا در ذخیره فایل پشتیبان JSON")
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val res = NotesSketchesRepository.importFromUri(context, uri)
                res.onSuccess { backup ->
                    pendingRestoreBackup = backup
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "خطا در خواندن فایل JSON")
                }
            }
        }
    }

    if (showNoteEditor) {
        NoteEditorDialog(
            initialNote = editingNote,
            onDismiss = {
                showNoteEditor = false
                editingNote = null
            },
            onSave = { title, content ->
                val now = System.currentTimeMillis()
                val existing = editingNote
                val nextNotes = if (existing == null) {
                    listOf(
                        LocalNote(
                            id = NotesSketchesRepository.newId("note"),
                            title = title,
                            content = content,
                            updatedAtMs = now
                        )
                    ) + notes
                } else {
                    notes.map {
                        if (it.id == existing.id) it.copy(title = title, content = content, updatedAtMs = now)
                        else it
                    }.sortedByDescending { it.updatedAtMs }
                }
                persist(nextNotes, sketches)
                showNoteEditor = false
                editingNote = null
            }
        )
    }

    if (showSketchEditor) {
        SketchEditorDialog(
            initialSketch = editingSketch,
            onDismiss = {
                showSketchEditor = false
                editingSketch = null
            },
            onSave = { title, strokes ->
                val now = System.currentTimeMillis()
                val existing = editingSketch
                val nextSketches = if (existing == null) {
                    listOf(
                        LocalSketch(
                            id = NotesSketchesRepository.newId("sketch"),
                            title = title,
                            strokes = strokes,
                            updatedAtMs = now
                        )
                    ) + sketches
                } else {
                    sketches.map {
                        if (it.id == existing.id) it.copy(title = title, strokes = strokes, updatedAtMs = now)
                        else it
                    }.sortedByDescending { it.updatedAtMs }
                }
                persist(notes, nextSketches)
                showSketchEditor = false
                editingSketch = null
            }
        )
    }

    pendingRestoreBackup?.let { backup ->
        RestoreBackupConfirmDialog(
            backup = backup,
            onDismiss = { pendingRestoreBackup = null },
            onConfirmRestore = { mode ->
                val summary = NotesSketchesRepository.applyRestore(notes, sketches, backup, mode)
                persist(summary.finalNotes, summary.finalSketches)
                pendingRestoreBackup = null
                coroutineScope.launch {
                    val modeText = if (mode == RestoreMode.MERGE) "ادغام" else "جایگزینی"
                    snackbarHostState.showSnackbar(
                        "بازیابی ($modeText) انجام شد: ${FarsiUtils.toFarsiDigits(summary.finalNotes.size.toString())} یادداشت، ${FarsiUtils.toFarsiDigits(summary.finalSketches.size.toString())} طرح"
                    )
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ModernAppBackgroundGradient)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == NotesSketchesTab.NOTES) {
                            editingNote = null
                            showNoteEditor = true
                        } else {
                            editingSketch = null
                            showSketchEditor = true
                        }
                    },
                    containerColor = CleanOrangeAccent,
                    contentColor = Color.White,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        .testTag(
                            if (selectedTab == NotesSketchesTab.NOTES) "add_note_button" else "add_sketch_button"
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = if (selectedTab == NotesSketchesTab.NOTES) "افزودن یادداشت" else "افزودن طرح"
                    )
                }
            },
            topBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ModernHeaderGradient)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp)
                            .align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("notes_sketches_back_button")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.30f)),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "بازگشت",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "یادداشت‌ها و طرح‌ها",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${FarsiUtils.toFarsiDigits(notes.size.toString())} یادداشت • ${FarsiUtils.toFarsiDigits(sketches.size.toString())} طرح • ذخیره محلی",
                                color = HeaderSubtitleColor,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // کارت پشتیبان‌گیری و بازیابی محلی با JSON
                    item(key = "backup_card") {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "پشتیبان‌گیری و بازیابی محلی (JSON)",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "تمامی یادداشت‌ها و طرح‌های خود را بدون نیاز به مجوز حافظه در یک فایل JSON ذخیره یا بازیابی کنید.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassOrangeButton(
                                        onClick = {
                                            exportJsonLauncher.launch(NotesSketchesRepository.suggestedBackupFileName())
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("notes_backup_json_button")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("پشتیبان JSON", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                    }
                                    GlassSecondaryButton(
                                        onClick = {
                                            importJsonLauncher.launch(
                                                arrayOf("application/json", "text/plain", "application/octet-stream")
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("notes_restore_json_button")
                                    ) {
                                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("بازیابی JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    // تب انتخاب بین یادداشت‌ها و طرح‌ها
                    item(key = "tabs_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NotesSketchesTab.entries.forEach { tab ->
                                val isActive = tab == selectedTab
                                val count = if (tab == NotesSketchesTab.NOTES) notes.size else sketches.size
                                Surface(
                                    onClick = { selectedTab = tab },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isActive) CleanGreenPrimary else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isActive) CleanGreenPrimary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag(
                                            if (tab == NotesSketchesTab.NOTES) "tab_notes" else "tab_sketches"
                                        )
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (tab == NotesSketchesTab.NOTES) Icons.Default.Description else Icons.Default.Draw,
                                            contentDescription = null,
                                            tint = if (isActive) MaterialTheme.colorScheme.onPrimary else CleanGreenPrimary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "${tab.label} (${FarsiUtils.toFarsiDigits(count.toString())})",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedTab == NotesSketchesTab.NOTES) {
                        if (notes.isEmpty()) {
                            item(key = "notes_empty") {
                                EmptyNotesSketchesState(
                                    icon = Icons.Default.Description,
                                    title = "هنوز یادداشتی ثبت نشده است",
                                    tip = "با دکمه + پایین صفحه یک یادداشت جدید اضافه کنید یا فایل پشتیبان JSON را بازیابی نمایید."
                                )
                            }
                        } else {
                            items(notes, key = { it.id }) { note ->
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            editingNote = note
                                            showNoteEditor = true
                                        }
                                        .testTag("note_card_${note.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = note.title.ifBlank { "یادداشت بدون عنوان" },
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (note.content.isNotBlank()) {
                                                Text(
                                                    text = note.content,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "ویرایش: ${FarsiUtils.formatShortTime(note.updatedAtMs)}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                persist(notes.filterNot { it.id == note.id }, sketches)
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "حذف یادداشت ${note.title}",
                                                tint = CleanRedError,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (sketches.isEmpty()) {
                            item(key = "sketches_empty") {
                                EmptyNotesSketchesState(
                                    icon = Icons.Default.Draw,
                                    title = "هنوز طرحی رسم نشده است",
                                    tip = "با دکمه + پایین صفحه یک طرح جدید بکشید یا فایل پشتیبان JSON را بازیابی کنید."
                                )
                            }
                        } else {
                            items(sketches, key = { it.id }) { sketch ->
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            editingSketch = sketch
                                            showSketchEditor = true
                                        }
                                        .testTag("sketch_card_${sketch.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(96.dp)
                                                .aspectRatio(1.35f)
                                                .clip(RoundedCornerShape(10.dp))
                                        ) {
                                            SketchPreviewCanvas(
                                                strokes = sketch.strokes,
                                                backgroundColor = Color.White,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = sketch.title.ifBlank { "طرح بدون عنوان" },
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${FarsiUtils.toFarsiDigits(sketch.strokes.size.toString())} خط • ${FarsiUtils.formatShortTime(sketch.updatedAtMs)}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                persist(notes, sketches.filterNot { it.id == sketch.id })
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "حذف طرح ${sketch.title}",
                                                tint = CleanRedError,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNotesSketchesState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tip: String
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CleanGreenPrimary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = tip,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
