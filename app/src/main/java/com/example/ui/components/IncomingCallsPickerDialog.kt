package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Customer
import com.example.ui.theme.*
import com.example.utils.CallLogHelper
import com.example.utils.FarsiUtils
import com.example.utils.IncomingCallEntry
import com.example.utils.IncomingCallType

private enum class CallLogFilter(val label: String) {
    ALL("همه تماس‌ها"),
    ANSWERED("پاسخ‌داده‌شده"),
    MISSED("بی‌پاسخ / رد شده")
}

@Composable
fun IncomingCallsPickerDialog(
    calls: List<IncomingCallEntry>,
    customers: List<Customer>,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onSelectCall: (entry: IncomingCallEntry, matchedCustomer: Customer?) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(CallLogFilter.ALL) }

    val customerByPhone = remember(customers) {
        customers.associateBy { CallLogHelper.normalizeIranianPhone(it.phone) }
    }

    val filteredCalls = remember(calls, searchQuery, filter, customerByPhone) {
        calls.filter { item ->
            val matchType = when (filter) {
                CallLogFilter.ALL -> true
                CallLogFilter.ANSWERED -> item.callType == IncomingCallType.INCOMING
                CallLogFilter.MISSED -> item.callType == IncomingCallType.MISSED || item.callType == IncomingCallType.REJECTED
            }
            val q = FarsiUtils.toEnglishDigits(searchQuery.trim().lowercase())
            val crmName = customerByPhone[item.phoneNumber]?.name.orEmpty().lowercase()
            val cached = item.cachedName.orEmpty().lowercase()
            val matchSearch = q.isBlank() ||
                item.phoneNumber.contains(q) ||
                cached.contains(q) ||
                crmName.contains(q)
            matchType && matchSearch
        }
    }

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
                .imePadding()
                .fillMaxWidth(0.94f)
                .widthIn(max = 580.dp)
                .fillMaxHeight(0.84f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxWidth().background(ModernHeaderGradient)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.PhoneCallback,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Column {
                                Text(
                                    text = "لیست تماس‌های ورودی",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "شماره مشتری را از تماس‌های اخیر انتخاب کنید",
                                    color = HeaderSubtitleColor,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onRefresh,
                                enabled = !isLoading,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "بروزرسانی لیست تماس", tint = Color.White)
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("close_incoming_calls_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("جستجوی شماره تماس یا نام مخاطب...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "پاک کردن")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("incoming_calls_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CallLogFilter.entries.forEach { item ->
                            FilterChip(
                                selected = filter == item,
                                onClick = { filter = item },
                                label = { Text(item.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    when {
                        isLoading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(color = CleanGreenPrimary)
                                    Text("در حال خواندن تماس‌های ورودی...", fontSize = 12.sp)
                                }
                            }
                        }

                        filteredCalls.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PhoneMissed,
                                        contentDescription = null,
                                        tint = CleanGreenPrimary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = "تماس ورودی یافت نشد",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = "هیچ تماس ورودی اخیر در تاریخچه گوشی پیدا نشد یا فیلتر جستجو نتیجه‌ای نداشت.",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(filteredCalls, key = { it.id }) { entry ->
                                    val crmMatch = customerByPhone[entry.phoneNumber]
                                    val badgeColor = when (entry.callType) {
                                        IncomingCallType.INCOMING -> CleanGreenPrimary
                                        IncomingCallType.MISSED -> CleanOrangeAccent
                                        IncomingCallType.REJECTED -> CleanRedError
                                    }
                                    val badgeIcon = when (entry.callType) {
                                        IncomingCallType.INCOMING -> Icons.AutoMirrored.Filled.PhoneCallback
                                        IncomingCallType.MISSED -> Icons.Default.PhoneMissed
                                        IncomingCallType.REJECTED -> Icons.Default.CallEnd
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(
                                            1.dp,
                                            if (crmMatch != null) CleanGreenPrimary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onSelectCall(entry, crmMatch) }
                                            .testTag("incoming_call_item_${entry.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = badgeColor.copy(alpha = 0.16f),
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = badgeIcon,
                                                        contentDescription = entry.callType.label,
                                                        tint = badgeColor,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }

                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = entry.phoneNumber,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = badgeColor.copy(alpha = 0.15f)
                                                    ) {
                                                        Text(
                                                            text = entry.callType.label,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = badgeColor,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }

                                                val displayName = when {
                                                    crmMatch != null -> "مشتری قبلی: ${crmMatch.name}"
                                                    !entry.cachedName.isNullOrBlank() -> entry.cachedName
                                                    else -> "مخاطب ذخیره نشده"
                                                }
                                                Text(
                                                    text = displayName,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (crmMatch != null) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (crmMatch != null) CleanGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = entry.formattedTime,
                                                    fontSize = 10.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            Icon(
                                                Icons.Default.CheckCircleOutline,
                                                contentDescription = "انتخاب شماره",
                                                tint = CleanGreenPrimary,
                                                modifier = Modifier.size(22.dp)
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
