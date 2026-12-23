package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.LocalNote
import com.example.data.local.LocalSketch
import com.example.data.local.NotesSketchesBackup
import com.example.data.local.RestoreMode
import com.example.data.local.SketchPoint
import com.example.data.local.SketchStroke
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDangerButton
import com.example.ui.components.GlassOrangeButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanOrangeAccent
import com.example.ui.theme.CleanRedError
import com.example.utils.FarsiUtils

private val sketchColorOptions = listOf(
    0xFF5B21B6L, // Purple
    0xFF1E1038L, // Deep ink
    0xFFF97316L, // Orange
    0xFFF43F5EL, // Red
    0xFF10B981L  // Green
)

private val sketchWidthOptions = listOf(
    "نازک" to 2.5f,
    "متوسط" to 5f,
    "ضخیم" to 9f
)

@Composable
internal fun SketchPreviewCanvas(
    strokes: List<SketchStroke>,
    activeStroke: SketchStroke? = null,
    backgroundColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .background(backgroundColor)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        fun drawOne(stroke: SketchStroke) {
            if (stroke.points.isEmpty()) return
            val color = Color(stroke.colorArgb.toInt())
            val pxWidth = stroke.strokeWidthDp.dp.toPx()
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                drawCircle(
                    color = color,
                    radius = pxWidth / 2f,
                    center = Offset(p.x * w, p.y * h)
                )
            } else {
                val path = Path().apply {
                    val first = stroke.points.first()
                    moveTo(first.x * w, first.y * h)
                    for (i in 1 until stroke.points.size) {
                        val pt = stroke.points[i]
                        lineTo(pt.x * w, pt.y * h)
                    }
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(
                        width = pxWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        strokes.forEach(::drawOne)
        activeStroke?.let(::drawOne)
    }
}

@Composable
internal fun NoteEditorDialog(
    initialNote: LocalNote?,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String) -> Unit
) {
    var title by remember(initialNote) { mutableStateOf(initialNote?.title.orEmpty()) }
    var content by remember(initialNote) { mutableStateOf(initialNote?.content.orEmpty()) }
    var showError by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassCard(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
                .testTag("note_editor_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialNote == null) "یادداشت جدید" else "ویرایش یادداشت",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "بستن")
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (showError) showError = false
                    },
                    label = { Text("عنوان یادداشت") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_title_input")
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = {
                        content = it
                        if (showError) showError = false
                    },
                    label = { Text("متن یادداشت") },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_content_input")
                )

                if (showError) {
                    Text(
                        text = "لطفاً عنوان یا متن یادداشت را وارد کنید.",
                        color = CleanRedError,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassSecondaryButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("انصراف", fontWeight = FontWeight.Bold)
                    }
                    GlassOrangeButton(
                        onClick = {
                            if (title.isBlank() && content.isBlank()) {
                                showError = true
                            } else {
                                onSave(title.trim().ifBlank { "یادداشت بدون عنوان" }, content.trim())
                            }
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("note_save_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ذخیره", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SketchEditorDialog(
    initialSketch: LocalSketch?,
    onDismiss: () -> Unit,
    onSave: (title: String, strokes: List<SketchStroke>) -> Unit
) {
    var title by remember(initialSketch) { mutableStateOf(initialSketch?.title.orEmpty()) }
    var strokes by remember(initialSketch) { mutableStateOf(initialSketch?.strokes ?: emptyList()) }
    var activePoints by remember { mutableStateOf<List<SketchPoint>>(emptyList()) }
    var selectedColor by remember { mutableLongStateOf(sketchColorOptions.first()) }
    var selectedWidth by remember { mutableFloatStateOf(sketchWidthOptions[1].second) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var showError by remember { mutableStateOf(false) }

    val activeStroke = remember(activePoints, selectedColor, selectedWidth) {
        if (activePoints.isEmpty()) null
        else SketchStroke(colorArgb = selectedColor, strokeWidthDp = selectedWidth, points = activePoints)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassCard(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .widthIn(max = 560.dp)
                .testTag("sketch_editor_dialog")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialSketch == null) "طرح جدید" else "ویرایش طرح",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row {
                        IconButton(
                            onClick = {
                                if (strokes.isNotEmpty()) {
                                    strokes = strokes.dropLast(1)
                                }
                            },
                            enabled = strokes.isNotEmpty(),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sketch_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "واگرد آخرین خط")
                        }
                        IconButton(
                            onClick = {
                                strokes = emptyList()
                                activePoints = emptyList()
                            },
                            enabled = strokes.isNotEmpty(),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sketch_clear_button")
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = "پاک کردن بوم",
                                tint = if (strokes.isNotEmpty()) CleanRedError else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "بستن")
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان طرح (اختیاری)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sketch_title_input")
                )

                // بوم نقاشی لمسی با مختصات نرمال‌شده
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.35f)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(selectedColor, selectedWidth, canvasSize) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    if (canvasSize.width > 0 && canvasSize.height > 0) {
                                        showError = false
                                        val nx = (offset.x / canvasSize.width.toFloat()).coerceIn(0f, 1f)
                                        val ny = (offset.y / canvasSize.height.toFloat()).coerceIn(0f, 1f)
                                        activePoints = listOf(SketchPoint(nx, ny))
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (canvasSize.width > 0 && canvasSize.height > 0) {
                                        val nx = (change.position.x / canvasSize.width.toFloat()).coerceIn(0f, 1f)
                                        val ny = (change.position.y / canvasSize.height.toFloat()).coerceIn(0f, 1f)
                                        activePoints = activePoints + SketchPoint(nx, ny)
                                    }
                                },
                                onDragEnd = {
                                    if (activePoints.isNotEmpty()) {
                                        strokes = strokes + SketchStroke(
                                            colorArgb = selectedColor,
                                            strokeWidthDp = selectedWidth,
                                            points = activePoints
                                        )
                                        activePoints = emptyList()
                                    }
                                },
                                onDragCancel = { activePoints = emptyList() }
                            )
                        }
                        .testTag("sketch_canvas")
                ) {
                    SketchPreviewCanvas(
                        strokes = strokes,
                        activeStroke = activeStroke,
                        backgroundColor = Color.White,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (strokes.isEmpty() && activePoints.isEmpty()) {
                        Text(
                            text = "با انگشت روی این صفحه طرح بکشید",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                // انتخاب رنگ و ضخامت قلم
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        sketchColorOptions.forEach { argb ->
                            val isSelected = selectedColor == argb
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { selectedColor = argb }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb.toInt()))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) CleanOrangeAccent else Color.White.copy(alpha = 0.7f),
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        sketchWidthOptions.forEach { (label, widthDp) ->
                            val isSelected = selectedWidth == widthDp
                            Surface(
                                onClick = { selectedWidth = widthDp },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) CleanGreenPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                if (showError) {
                    Text(
                        text = "لطفاً حداقل یک خط روی بوم رسم کنید.",
                        color = CleanRedError,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassSecondaryButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("انصراف", fontWeight = FontWeight.Bold)
                    }
                    GlassOrangeButton(
                        onClick = {
                            if (strokes.isEmpty()) {
                                showError = true
                            } else {
                                onSave(title.trim().ifBlank { "طرح بدون عنوان" }, strokes)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("sketch_save_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ذخیره طرح", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RestoreBackupConfirmDialog(
    backup: NotesSketchesBackup,
    onDismiss: () -> Unit,
    onConfirmRestore: (RestoreMode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Restore,
                contentDescription = null,
                tint = CleanGreenPrimary
            )
        },
        title = {
            Text(
                text = "بازیابی فایل پشتیبان JSON",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("restore_backup_dialog")
            ) {
                Text(
                    text = "در فایل انتخاب‌شده موارد زیر یافت شد:",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "یادداشت‌ها: ${FarsiUtils.toFarsiDigits(backup.notes.size.toString())} مورد",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "طرح‌ها: ${FarsiUtils.toFarsiDigits(backup.sketches.size.toString())} مورد",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (backup.exportedAtMs > 0L) {
                            Text(
                                text = "زمان پشتیبان: ${FarsiUtils.formatShortTime(backup.exportedAtMs)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = "می‌خواهید موارد فایل با داده‌های فعلی ادغام شوند یا به‌طور کامل جایگزین گردند؟",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                GlassOrangeButton(
                    onClick = { onConfirmRestore(RestoreMode.MERGE) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("restore_mode_merge_button")
                ) {
                    Text("ادغام با موارد فعلی", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                }
                GlassDangerButton(
                    onClick = { onConfirmRestore(RestoreMode.REPLACE) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("restore_mode_replace_button")
                ) {
                    Text("جایگزینی کامل", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            GlassSecondaryButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("انصراف", fontWeight = FontWeight.Bold)
            }
        }
    )
}
