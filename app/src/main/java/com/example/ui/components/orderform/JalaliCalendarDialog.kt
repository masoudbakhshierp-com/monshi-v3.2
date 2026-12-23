package com.example.ui.components.orderform

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.components.GlassOrangeButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanGreenPrimaryDark
import com.example.ui.theme.CleanGreenPrimaryLight
import com.example.ui.theme.CleanRedError
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.PurpleSolidPrimary
import com.example.utils.FarsiUtils

private val persianWeekdayHeaders = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")

@Composable
internal fun JalaliCalendarDialog(
    title: String,
    initialDate: String,
    onDismiss: () -> Unit,
    onConfirmDate: (String) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val today = remember {
        FarsiUtils.parseJalaliDate(FarsiUtils.getCurrentJalaliDate(0))
            ?: FarsiUtils.JalaliDate(1405, 1, 1)
    }
    val initialParsed = remember(initialDate) {
        FarsiUtils.parseJalaliDate(initialDate) ?: today
    }

    var selectedDate by remember(initialParsed) { mutableStateOf(initialParsed) }
    var displayedYear by remember(initialParsed) { mutableIntStateOf(initialParsed.jy) }
    var displayedMonth by remember(initialParsed) { mutableIntStateOf(initialParsed.jm) }

    val daysInMonth = remember(displayedYear, displayedMonth) {
        FarsiUtils.getJalaliMonthDays(displayedYear, displayedMonth)
    }
    val firstDayOffset = remember(displayedYear, displayedMonth) {
        FarsiUtils.getJalaliDayOfWeekSaturdayBased(displayedYear, displayedMonth, 1)
    }
    val selectedWeekdayName = remember(selectedDate) {
        val dow = FarsiUtils.getJalaliDayOfWeekSaturdayBased(selectedDate.jy, selectedDate.jm, selectedDate.jd)
        FarsiUtils.getJalaliWeekdayName(dow)
    }

    fun selectShortcut(offsetDays: Int) {
        val parsed = FarsiUtils.parseJalaliDate(FarsiUtils.getCurrentJalaliDate(offsetDays)) ?: return
        selectedDate = parsed
        displayedYear = parsed.jy
        displayedMonth = parsed.jm
    }

    fun goPrevMonth() {
        if (displayedMonth == 1) {
            displayedMonth = 12
            displayedYear--
        } else {
            displayedMonth--
        }
    }

    fun goNextMonth() {
        if (displayedMonth == 12) {
            displayedMonth = 1
            displayedYear++
        } else {
            displayedMonth++
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = if (isDark) Color(0xFF1B1035) else Color.White,
            border = BorderStroke(1.dp, PurpleSolidPrimary.copy(alpha = 0.45f)),
            tonalElevation = 8.dp,
            shadowElevation = 16.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .testTag("jalali_calendar_dialog")
        ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // عنوان و تاریخ انتخاب‌شده
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PurpleSolidPrimary.copy(alpha = 0.14f),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = PurpleSolidPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$selectedWeekdayName ${FarsiUtils.toFarsiDigits(selectedDate.jd.toString())} ${FarsiUtils.getJalaliMonthName(selectedDate.jm)} ${FarsiUtils.toFarsiDigits(selectedDate.jy.toString())}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanGreenPrimary
                            )
                        }
                    }

                    // میان‌برهای سریع انتخاب تاریخ
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "امروز" to 0,
                            "فردا" to 1,
                            "۳ روز بعد" to 3
                        ).forEach { (label, offset) ->
                            val target = FarsiUtils.parseJalaliDate(FarsiUtils.getCurrentJalaliDate(offset))
                            val isActive = target == selectedDate
                            Surface(
                                onClick = { selectShortcut(offset) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isActive) CleanGreenPrimaryLight else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) CleanGreenPrimary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isActive) CleanGreenPrimaryDark else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // نوار جابه‌جایی ماه و سال
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = ::goPrevMonth,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "ماه قبل")
                            }
                            Text(
                                text = "${FarsiUtils.getJalaliMonthName(displayedMonth)} ${FarsiUtils.toFarsiDigits(displayedYear.toString())}",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = ::goNextMonth,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "ماه بعد")
                            }
                        }
                    }

                    // سرستون روزهای هفته
                    Row(modifier = Modifier.fillMaxWidth()) {
                        persianWeekdayHeaders.forEachIndexed { idx, dayLabel ->
                            Text(
                                text = dayLabel,
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (idx == 6) CleanRedError else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // شبکه روزهای ماه شمسی
                    val totalCells = firstDayOffset + daysInMonth
                    val rowCount = (totalCells + 6) / 7
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (row in 0 until rowCount) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                for (col in 0 until 7) {
                                    val cellIndex = row * 7 + col
                                    val dayNum = cellIndex - firstDayOffset + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val cellDate = FarsiUtils.JalaliDate(displayedYear, displayedMonth, dayNum)
                                        val isSelected = cellDate == selectedDate
                                        val isToday = cellDate == today
                                        val isFriday = col == 6

                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(28.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> PurpleSolidPrimary
                                                        isToday -> CleanGreenPrimary.copy(alpha = 0.16f)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .clickable { selectedDate = cellDate }
                                        ) {
                                            Text(
                                                text = FarsiUtils.toFarsiDigits(dayNum.toString()),
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected || isToday) FontWeight.ExtraBold else FontWeight.Medium,
                                                color = when {
                                                    isSelected -> Color.White
                                                    isFriday -> CleanRedError
                                                    isToday -> CleanGreenPrimary
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f).height(28.dp))
                                    }
                                }
                            }
                        }
                    }

                    // دکمه‌های تأیید و انصراف
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassSecondaryButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("انصراف", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                        GlassOrangeButton(
                            onClick = {
                                onConfirmDate(
                                    FarsiUtils.formatJalaliDate(
                                        selectedDate.jy,
                                        selectedDate.jm,
                                        selectedDate.jd
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("confirm_jalali_date_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("تأیید تاریخ", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                        }
                }
            }
        }
    }
}
