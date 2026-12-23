package com.example.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.call.PostCallSmsConfig
import com.example.call.PostCallSmsManager
import com.example.call.PostCallSmsStatus
import com.example.ui.theme.*
import com.example.utils.FarsiUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PostCallSmsSettingsDialog(
    workshopName: String,
    panelUrl: String,
    onSaved: () -> Unit,
    onDismiss: () -> Unit,
    onOpenPanelConfig: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val initialConfig = remember { PostCallSmsManager.getConfig(context) }
    val recentEvents by PostCallSmsManager.recentEvents.collectAsStateWithLifecycle()

    var hasSmsPermission by remember { mutableStateOf(PostCallSmsManager.hasSendSmsPermission(context)) }
    var hasContactsPermission by remember { mutableStateOf(PostCallSmsManager.hasReadContactsPermission(context)) }
    var hasCallDetectionPermissions by remember { mutableStateOf(PostCallSmsManager.hasCallDetectionPermissions(context)) }

    var enabled by remember { mutableStateOf(initialConfig.enabled) }
    var messageTemplate by remember { mutableStateOf(initialConfig.messageTemplate) }
    var skipDrivers by remember { mutableStateOf(initialConfig.skipDriverNumbers) }
    var skipDeviceContacts by remember { mutableStateOf(initialConfig.skipDeviceContacts) }
    var skipRegisteredCustomers by remember { mutableStateOf(initialConfig.skipRegisteredCustomers) }
    var includeOutgoing by remember { mutableStateOf(initialConfig.includeOutgoingCalls) }
    var cooldownMinutes by remember { mutableIntStateOf(initialConfig.cooldownMinutes) }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasSmsPermission = PostCallSmsManager.hasSendSmsPermission(context)
        hasContactsPermission = PostCallSmsManager.hasReadContactsPermission(context)
        hasCallDetectionPermissions = PostCallSmsManager.hasCallDetectionPermissions(context)
    }

    val effectiveWorkshopName = remember(workshopName) {
        PostCallSmsManager.resolveAutoWorkshopName(context, workshopName)
    }
    val isWorkshopNameSynced = remember(workshopName, effectiveWorkshopName) {
        effectiveWorkshopName != "قالیشویی"
    }
    val effectiveOrderLink = remember(panelUrl) {
        PostCallSmsManager.formatOrderLinkFromPanelUrl(panelUrl)
            .ifBlank { PostCallSmsManager.resolveOrderLink(context) }
    }

    val allRequiredPermsGranted = hasSmsPermission && hasContactsPermission && hasCallDetectionPermissions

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
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp)
                .heightIn(max = 780.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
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
                            Icon(Icons.Default.Sms, contentDescription = null, tint = Color.White)
                            Column {
                                Text(
                                    text = "پیامک خودکار پایان تماس",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "فقط برای تماس‌های ورودی پاسخ‌داده‌شده جدید",
                                    color = HeaderSubtitleColor,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Permissions card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (allRequiredPermsGranted) CleanGreenPrimaryLight.copy(alpha = 0.4f) else CleanWarningBg,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            1.dp,
                            if (allRequiredPermsGranted) CleanGreenPrimary.copy(alpha = 0.45f) else CleanOrangeAccent.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (allRequiredPermsGranted) Icons.Default.CheckCircle else Icons.Default.MarkEmailUnread,
                                    contentDescription = null,
                                    tint = if (allRequiredPermsGranted) CleanGreenPrimary else CleanOrangeAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (allRequiredPermsGranted) {
                                            "تمامی دسترسی‌های پیامک، مخاطبین و تشخیص تماس فعال است"
                                        } else {
                                            "تأیید مجوزهای لازم برای ارسال هوشمند پیامک"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = buildString {
                                            append("پیامک (SEND_SMS): ${if (hasSmsPermission) "تأیید ✓" else "نیاز به تأیید"}")
                                            append(" • مخاطبین: ${if (hasContactsPermission) "تأیید ✓" else "نیاز به تأیید"}")
                                            append(" • تشخیص تماس: ${if (hasCallDetectionPermissions) "تأیید ✓" else "نیاز به تأیید"}")
                                        },
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!allRequiredPermsGranted) {
                                    GlassOrangeButton(
                                        onClick = {
                                            multiPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.SEND_SMS,
                                                    Manifest.permission.READ_CONTACTS,
                                                    Manifest.permission.READ_PHONE_STATE,
                                                    Manifest.permission.READ_CALL_LOG
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("grant_send_sms_permission_button")
                                    ) {
                                        Text("تأیید مجوزها", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Master enable switch
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ارسال خودکار پیامک بعد از پایان تماس",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "فقط برای تماس‌های دریافتی پاسخ‌داده‌شده از شماره‌های جدید ارسال می‌شود",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { enabled = it },
                                modifier = Modifier.testTag("post_call_sms_enabled_switch")
                            )
                        }
                    }

                    // Panel-synced workshop name & connected panel URL card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("post_call_sms_panel_sync_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = null,
                                    tint = CleanGreenPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "اطلاعات همگام‌سازی‌شده از پنل وب",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CleanGreenPrimary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "نام قالیشویی (از پنل):",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (isWorkshopNameSynced) effectiveWorkshopName else "$effectiveWorkshopName (در انتظار همگام‌سازی)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isWorkshopNameSynced) MaterialTheme.colorScheme.onSurface else CleanOrangeAccent,
                                    modifier = Modifier.testTag("post_call_sms_synced_workshop_text")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "لینک ثبت سفارش (آدرس پنل وب متصل):",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (effectiveOrderLink.isNotBlank()) {
                                    Text(
                                        text = effectiveOrderLink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CleanGreenPrimary,
                                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                                        modifier = Modifier.testTag("post_call_sms_synced_link_text")
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "آدرس پنل وب هنوز تنظیم نشده است",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CleanRedError,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (onOpenPanelConfig != null) {
                                            TextButton(
                                                onClick = onOpenPanelConfig,
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text("تنظیم آدرس پنل", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            Text(
                                text = "نام قالیشویی و لینک انتهای پیامک به‌صورت خودکار از پنل وب متصل به برنامه دریافت و ارسال می‌شوند.",
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    // Message template field
                    OutlinedTextField(
                        value = messageTemplate,
                        onValueChange = { messageTemplate = it },
                        label = { Text("متن محترمانه پیامک") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("post_call_sms_template_input")
                    )

                    // Quick placeholder chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                if (!messageTemplate.contains(PostCallSmsManager.PLACEHOLDER_WORKSHOP)) {
                                    messageTemplate = "$messageTemplate ${PostCallSmsManager.PLACEHOLDER_WORKSHOP}".trim()
                                }
                            },
                            label = { Text("+ نام قالیشویی", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = {
                                if (!messageTemplate.contains(PostCallSmsManager.PLACEHOLDER_LINK)) {
                                    messageTemplate = "$messageTemplate\n${PostCallSmsManager.PLACEHOLDER_LINK}".trim()
                                }
                            },
                            label = { Text("+ لینک سفارش", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = { messageTemplate = PostCallSmsManager.DEFAULT_TEMPLATE },
                            leadingIcon = {
                                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("متن پیش‌فرض", fontSize = 11.sp) }
                        )
                    }

                    // Filters & cooldown
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "قوانین فیلتر ارسال (فقط تماس ورودی پاسخ‌داده‌شده جدید)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CleanGreenPrimary
                            )
                            FilterToggleRow(
                                title = "عدم ارسال برای مخاطبین ذخیره شده در گوشی",
                                checked = skipDeviceContacts,
                                testTag = "post_call_sms_skip_contacts_switch",
                                onCheckedChange = { skipDeviceContacts = it }
                            )
                            FilterToggleRow(
                                title = "عدم ارسال برای مشتریان ثبت‌شده در سامانه",
                                checked = skipRegisteredCustomers,
                                testTag = "post_call_sms_skip_customers_switch",
                                onCheckedChange = { skipRegisteredCustomers = it }
                            )
                            FilterToggleRow(
                                title = "عدم ارسال برای تماس‌های سفیران/رانندگان",
                                checked = skipDrivers,
                                testTag = "post_call_sms_skip_drivers_switch",
                                onCheckedChange = { skipDrivers = it }
                            )
                            FilterToggleRow(
                                title = "ارسال در تماس‌های خروجی هم انجام شود",
                                checked = includeOutgoing,
                                testTag = "post_call_sms_include_outgoing_switch",
                                onCheckedChange = { includeOutgoing = it }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "فاصله جلوگیری از ارسال تکراری به یک شماره:",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val options = listOf(
                                    0 to "هر تماس",
                                    60 to "۱ ساعت",
                                    720 to "۱۲ ساعت",
                                    1440 to "۲۴ ساعت"
                                )
                                options.forEach { (mins, label) ->
                                    FilterChip(
                                        selected = cooldownMinutes == mins,
                                        onClick = { cooldownMinutes = mins },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }

                    // Recent post-call SMS activity log
                    if (recentEvents.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "گزارش آخرین بررسی‌های پایان تماس",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                recentEvents.take(5).forEach { ev ->
                                    val timeStr = remember(ev.timestampMs) {
                                        FarsiUtils.toFarsiDigits(
                                            SimpleDateFormat("HH:mm", Locale.US).format(Date(ev.timestampMs))
                                        )
                                    }
                                    val badgeColor = when (ev.status) {
                                        PostCallSmsStatus.SENT -> CleanGreenPrimary
                                        PostCallSmsStatus.FAILED,
                                        PostCallSmsStatus.SKIPPED_NO_PERMISSION,
                                        PostCallSmsStatus.SKIPPED_NO_LINK -> CleanRedError
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${ev.phone.ifBlank { "ناشناس" }} • $timeStr",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = ev.detail,
                                                fontSize = 10.sp,
                                                color = badgeColor,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Footer buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassSecondaryButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("انصراف", fontWeight = FontWeight.Bold)
                    }
                    GlassOrangeButton(
                        onClick = {
                            PostCallSmsManager.saveConfig(
                                context,
                                PostCallSmsConfig(
                                    enabled = enabled,
                                    messageTemplate = messageTemplate.trim().ifBlank { PostCallSmsManager.DEFAULT_TEMPLATE },
                                    skipDriverNumbers = skipDrivers,
                                    skipDeviceContacts = skipDeviceContacts,
                                    skipRegisteredCustomers = skipRegisteredCustomers,
                                    includeOutgoingCalls = includeOutgoing,
                                    cooldownMinutes = cooldownMinutes
                                )
                            )
                            onSaved()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("save_post_call_sms_settings_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ذخیره تنظیمات", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterToggleRow(
    title: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
