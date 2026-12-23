package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Driver
import com.example.ui.theme.*
import com.example.utils.FarsiUtils

@Composable
fun DriverPickerDialog(
    title: String,
    subtitle: String,
    drivers: List<Driver>,
    activeOrderCountsByDriver: Map<String, Int>,
    isAppOffline: Boolean = false,
    onDismiss: () -> Unit,
    onSelectDriver: (Driver) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = DarkSurfaceElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, GlassCardBorderColor),
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 580.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(shape = RoundedCornerShape(12.dp), color = CleanGreenPrimaryLight, modifier = Modifier.size(40.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.LocalShipping, contentDescription = null, tint = CleanGreenPrimary)
                            }
                        }
                        Column {
                            Text(title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Close, contentDescription = "بستن")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (isAppOffline && drivers.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CleanWarningBg,
                        border = BorderStroke(1.dp, CleanOrangeAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = CleanOrangeAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "حالت آفلاین • لیست سفیران از حافظه ذخیره بارگذاری شده و ارسال در صف همگام‌سازی ثبت می‌شود.",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CleanWarningText,
                                lineHeight = 16.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (drivers.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isAppOffline) Icons.Default.CloudOff else Icons.Default.PersonOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = if (isAppOffline) {
                                    "در حالت آفلاین فهرست راننده‌ای ذخیره نشده است."
                                } else {
                                    "هیچ راننده‌ای در پنل ثبت نشده است."
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isAppOffline) {
                                    "برای دریافت و ذخیره لیست سفیران، یک‌بار با اینترنت متصل دکمه همگام‌سازی بالای صفحه را بزنید."
                                } else {
                                    "ابتدا از پنل وب یک سفیر/راننده فعال ثبت کنید."
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        items(drivers, key = { it.id }) { drv ->
                            val activeCount = activeOrderCountsByDriver[drv.id] ?: 0
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (drv.isOnline) CleanGreenPrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectDriver(drv) }
                                    .testTag("select_driver_${drv.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(if (drv.isOnline) CleanGreenPrimaryLight else MaterialTheme.colorScheme.surface),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.Person,
                                                contentDescription = null,
                                                tint = if (drv.isOnline) CleanGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(drv.name, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = when {
                                                        isAppOffline -> CleanOrangeAccent.copy(alpha = 0.16f)
                                                        drv.isOnline -> SemanticOnlineGreen.copy(alpha = 0.18f)
                                                        else -> MaterialTheme.colorScheme.outlineVariant
                                                    }
                                                ) {
                                                    Text(
                                                        text = when {
                                                            isAppOffline -> "حافظه آفلاین"
                                                            drv.isOnline -> "آنلاین"
                                                            else -> "آفلاین"
                                                        },
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = when {
                                                            isAppOffline -> CleanOrangeAccent
                                                            drv.isOnline -> SemanticOnlineGreen
                                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            val metaText = buildString {
                                                if (drv.phone.isNotBlank()) append(FarsiUtils.toFarsiDigits(drv.phone))
                                                if (drv.vehicleModel.isNotBlank()) {
                                                    if (isNotEmpty()) append(" • ")
                                                    append(drv.vehicleModel)
                                                }
                                                if (isEmpty() && drv.vehiclePlate.isNotBlank()) {
                                                    append(FarsiUtils.toFarsiDigits(drv.vehiclePlate))
                                                }
                                            }.ifBlank { "سفیر ثبت‌شده کارگاه" }
                                            Text(
                                                text = metaText,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = CleanGreenPrimary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "${FarsiUtils.toFarsiDigits(activeCount.toString())} مأموریت",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = CleanGreenPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (isAppOffline) "ارسال در صف" else "انتخاب و ارسال",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CleanGreenPrimary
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
