package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.call.PostCallSmsManager
import com.example.data.local.OfflineSyncItem
import com.example.data.local.OfflineSyncOpType
import com.example.data.remote.ManagerSupabaseConfig
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDangerButton
import com.example.ui.components.GlassOrangeButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.theme.*
import com.example.ui.viewmodel.ManagerUiState
import com.example.utils.FarsiUtils

@Composable
fun SettingsScreen(
    uiState: ManagerUiState,
    hasNotificationsPermission: Boolean,
    hasOverlayPermission: Boolean = true,
    hasCallDetectionPermission: Boolean = true,
    hasContactsPermission: Boolean = true,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBack: () -> Unit,
    onFlushSyncQueueNow: () -> Unit,
    onRemovePendingSyncItem: (String) -> Unit,
    onToggleWashingAlert: () -> Unit,
    onToggleSettlementAlert: () -> Unit,
    onToggleCallerOverlay: () -> Unit = {},
    onToggleCallerOverlayUnknown: () -> Unit = {},
    onRequestOverlayPermission: () -> Unit = {},
    onRequestCallDetectionPermission: () -> Unit = {},
    onRequestContactsPermission: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit,
    onSelectThemeMode: (ManagerSupabaseConfig.AppThemeMode) -> Unit,
    onOpenPostCallSmsSettings: () -> Unit,
    onOpenVoiceAiSettings: () -> Unit = {},
    onOpenNotesAndSketches: () -> Unit = {},
    onOpenPanelConfig: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val panelHost = remember(uiState.panelUrl) {
        uiState.panelUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .ifBlank { "تنظیم نشده" }
    }

    val smsCfg = PostCallSmsManager.getConfig(context)
    val smsGranted = PostCallSmsManager.hasSendSmsPermission(context)
    val contactsGranted = PostCallSmsManager.hasReadContactsPermission(context)
    val callDetectGranted = PostCallSmsManager.hasCallDetectionPermissions(context)
    val smsActive = smsCfg.enabled && smsGranted && contactsGranted && callDetectGranted

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ModernAppBackgroundGradient)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_back_button")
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
                                    text = "تنظیمات",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = uiState.workshop.name,
                                    color = HeaderSubtitleColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (uiState.isOnline) Color(0x3810B981) else Color(0x4DF43F5E),
                            border = BorderStroke(
                                1.dp,
                                if (uiState.isOnline) Color(0x8834D399) else Color(0x99FDA4AF)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (uiState.isOnline) Color(0xFF34D399) else Color(0xFFFDA4AF))
                                )
                                Text(
                                    text = if (uiState.isOnline) "آنلاین" else "آفلاین",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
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
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                            )
                        )
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // کارت وضعیت صف همگام‌سازی: تنها زمانی نمایش داده می‌شود که مورد ارسال‌نشده در صف وجود داشته باشد
                    if (uiState.pendingSyncQueue.isNotEmpty()) {
                        GlassCard(
                            highlighted = true,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(CleanWarningBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CloudUpload,
                                                contentDescription = null,
                                                tint = CleanOrangeAccent,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = "در انتظار ارسال (${FarsiUtils.toFarsiDigits(uiState.pendingSyncQueue.size.toString())})",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (uiState.isOnline) {
                                                    "آماده ارسال خودکار به سرور"
                                                } else {
                                                    "با برقراری اینترنت خودکار ارسال می‌شوند"
                                                },
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    if (uiState.isOnline) {
                                        GlassOrangeButton(
                                            onClick = onFlushSyncQueueNow,
                                            enabled = !uiState.isFlushingSyncQueue,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("settings_flush_sync_queue_button")
                                        ) {
                                            if (uiState.isFlushingSyncQueue) {
                                                CircularProgressIndicator(
                                                    color = Color.White,
                                                    modifier = Modifier.size(15.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                Text("ارسال فوری", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }

                                uiState.pendingSyncQueue.forEach { item ->
                                    OfflineSyncQueueItemRow(
                                        item = item,
                                        onRemove = { onRemovePendingSyncItem(item.id) }
                                    )
                                }
                            }
                        }
                    }

                    // ۱. اعلان‌ها و پیامک تماس
                    SettingsSectionCard(
                        title = "اعلان‌ها و پیامک",
                        icon = Icons.Default.NotificationsActive
                    ) {
                        SettingsSwitchRow(
                            icon = if (uiState.isWashingAlertEnabled) Icons.Default.LocalLaundryService else Icons.Default.NotificationsOff,
                            title = "اعلان ورود به شست‌وشو",
                            subtitle = when {
                                !uiState.isWashingAlertEnabled -> "غیرفعال"
                                !hasNotificationsPermission -> "نیاز به مجوز اعلان گوشی"
                                else -> "زنگ و اعلان هنگام ورود سفارش جدید"
                            },
                            checked = uiState.isWashingAlertEnabled,
                            accentColor = if (hasNotificationsPermission) CleanGreenPrimary else CleanOrangeAccent,
                            testTagName = "settings_menu_washing_alert_toggle",
                            onCheckedChange = { onToggleWashingAlert() }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        SettingsSwitchRow(
                            icon = if (uiState.isSettlementAlertEnabled) Icons.Default.AccountBalanceWallet else Icons.Default.NotificationsOff,
                            title = "اعلان ورود به تسویه",
                            subtitle = when {
                                !uiState.isSettlementAlertEnabled -> "غیرفعال"
                                !hasNotificationsPermission -> "نیاز به مجوز اعلان گوشی"
                                else -> "زنگ و اعلان هنگام درخواست یا سفارش تسویه"
                            },
                            checked = uiState.isSettlementAlertEnabled,
                            accentColor = if (hasNotificationsPermission) CleanGreenPrimary else CleanOrangeAccent,
                            testTagName = "settings_menu_settlement_alert_toggle",
                            onCheckedChange = { onToggleSettlementAlert() }
                        )

                        if ((uiState.isWashingAlertEnabled || uiState.isSettlementAlertEnabled) && !hasNotificationsPermission) {
                            GlassSecondaryButton(
                                onClick = onRequestNotificationPermission,
                                warmAccent = true,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.NotificationAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("فعال‌سازی مجوز اعلان گوشی", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        SettingsActionRow(
                            icon = Icons.Default.Sms,
                            title = "پیامک خودکار پایان تماس",
                            subtitle = when {
                                !smsCfg.enabled -> "غیرفعال"
                                !smsGranted || !contactsGranted || !callDetectGranted -> "نیاز به بررسی مجوزها"
                                else -> "فعال برای تماس‌های ورودی جدید"
                            },
                            statusColor = when {
                                smsActive -> SemanticOnlineGreen
                                smsCfg.enabled -> CleanOrangeAccent
                                else -> MaterialTheme.colorScheme.outline
                            },
                            testTagName = "settings_menu_post_call_sms",
                            onClick = onOpenPostCallSmsSettings
                        )
                    }

                    // ۱.۵ کارت شناور شناسایی تماس ورودی (بدون ذخیره مخاطب و بدون تغییر دیالر)
                    val callerOverlayReady = uiState.isCallerOverlayEnabled &&
                        hasOverlayPermission &&
                        hasCallDetectionPermission &&
                        hasContactsPermission
                    SettingsSectionCard(
                        title = "شناسایی تماس ورودی (کارت شناور)",
                        icon = Icons.Default.ContactPhone
                    ) {
                        SettingsSwitchRow(
                            icon = if (uiState.isCallerOverlayEnabled) Icons.Default.PermContactCalendar else Icons.Default.PhoneDisabled,
                            title = "نمایش کارت شناور هنگام تماس",
                            subtitle = when {
                                !uiState.isCallerOverlayEnabled -> "غیرفعال"
                                !hasOverlayPermission -> "نیاز به مجوز نمایش روی سایر برنامه‌ها"
                                !hasCallDetectionPermission -> "نیاز به مجوز تشخیص شماره تماس"
                                !hasContactsPermission -> "نیاز به مجوز مخاطبین برای عدم نمایش روی مخاطبین گوشی"
                                else -> "فعال • فقط برای تماس‌های جدید و مشتریان داخل اپ (بدون مخاطبین گوشی)"
                            },
                            checked = uiState.isCallerOverlayEnabled,
                            accentColor = if (callerOverlayReady) SemanticOnlineGreen else CleanOrangeAccent,
                            testTagName = "settings_caller_overlay_toggle",
                            onCheckedChange = { onToggleCallerOverlay() }
                        )

                        if (uiState.isCallerOverlayEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsSwitchRow(
                                icon = Icons.Default.PersonSearch,
                                title = "نمایش برای شماره‌های ثبت‌نشده",
                                subtitle = if (uiState.isCallerOverlayShowUnknown) {
                                    "شماره‌های جدید غیرمخاطب با دکمه ثبت سفارش سریع نمایش داده می‌شوند"
                                } else {
                                    "فقط برای مشتریان ثبت‌شده در اپ (بدون نمایش روی مخاطبین گوشی)"
                                },
                                checked = uiState.isCallerOverlayShowUnknown,
                                accentColor = PurpleSolidPrimary,
                                testTagName = "settings_caller_overlay_unknown_toggle",
                                onCheckedChange = { onToggleCallerOverlayUnknown() }
                            )

                            if (!hasOverlayPermission) {
                                GlassOrangeButton(
                                    onClick = onRequestOverlayPermission,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_caller_overlay_perm_button")
                                ) {
                                    Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("فعال‌سازی مجوز نمایش روی سایر برنامه‌ها", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (!hasCallDetectionPermission) {
                                GlassSecondaryButton(
                                    onClick = onRequestCallDetectionPermission,
                                    warmAccent = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_caller_detect_perm_button")
                                ) {
                                    Icon(Icons.Default.PhoneInTalk, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("فعال‌سازی مجوز تشخیص شماره تماس", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (!hasContactsPermission) {
                                GlassSecondaryButton(
                                    onClick = onRequestContactsPermission,
                                    warmAccent = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_caller_contacts_perm_button")
                                ) {
                                    Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("مجوز مخاطبین (عدم نمایش روی مخاطب گوشی)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // ۲. ظاهر برنامه
                    SettingsSectionCard(
                        title = "ظاهر برنامه",
                        icon = Icons.Default.Palette
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_menu_theme_toggle"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeModeChip(
                                label = "هماهنگ با گوشی",
                                icon = Icons.Default.BrightnessAuto,
                                selected = uiState.themeMode == ManagerSupabaseConfig.AppThemeMode.SYSTEM,
                                onClick = { onSelectThemeMode(ManagerSupabaseConfig.AppThemeMode.SYSTEM) },
                                modifier = Modifier.weight(1f)
                            )
                            ThemeModeChip(
                                label = "روشن",
                                icon = Icons.Default.LightMode,
                                selected = uiState.themeMode == ManagerSupabaseConfig.AppThemeMode.LIGHT,
                                onClick = { onSelectThemeMode(ManagerSupabaseConfig.AppThemeMode.LIGHT) },
                                modifier = Modifier.weight(1f)
                            )
                            ThemeModeChip(
                                label = "تیره",
                                icon = Icons.Default.DarkMode,
                                selected = uiState.themeMode == ManagerSupabaseConfig.AppThemeMode.DARK,
                                onClick = { onSelectThemeMode(ManagerSupabaseConfig.AppThemeMode.DARK) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // ۲.۵ یادداشت‌ها و طرح‌های محلی (پشتیبان‌گیری و بازیابی JSON)
                    val notesSketchesCounts = remember {
                        val (loadedNotes, loadedSketches) = com.example.data.local.NotesSketchesRepository.loadAll(context)
                        loadedNotes.size to loadedSketches.size
                    }
                    SettingsSectionCard(
                        title = "یادداشت‌ها و طرح‌ها",
                        icon = Icons.Default.Draw
                    ) {
                        SettingsActionRow(
                            icon = Icons.Default.Description,
                            title = "دفترچه یادداشت و طرح (محلی)",
                            subtitle = "${FarsiUtils.toFarsiDigits(notesSketchesCounts.first.toString())} یادداشت • ${FarsiUtils.toFarsiDigits(notesSketchesCounts.second.toString())} طرح • پشتیبان‌گیری و بازیابی JSON",
                            statusColor = CleanGreenPrimary,
                            testTagName = "settings_menu_notes_sketches",
                            onClick = onOpenNotesAndSketches
                        )
                    }

                    // ۳. اتصال پنل و حساب کاربری
                    SettingsSectionCard(
                        title = "حساب کاربری و اتصال",
                        icon = Icons.Default.AdminPanelSettings
                    ) {
                        SettingsActionRow(
                            icon = Icons.Default.AutoAwesome,
                            title = "دستیار صوتی و هوش مصنوعی",
                            subtitle = uiState.voiceEngineMode.title,
                            statusColor = CleanGreenPrimary,
                            testTagName = "settings_menu_voice_ai_config",
                            onClick = onOpenVoiceAiSettings
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        SettingsActionRow(
                            icon = Icons.Default.Language,
                            title = "آدرس پنل وب",
                            subtitle = panelHost,
                            statusColor = CleanGreenPrimary,
                            testTagName = "settings_menu_panel_config",
                            onClick = onOpenPanelConfig
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = CleanGreenPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "حساب مدیر",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = uiState.managerEmail.ifBlank { "واردشده" },
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        GlassDangerButton(
                            onClick = onLogoutClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_menu_logout")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "خروج از حساب کاربری",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = "طراحی و پشتیبانی: گروه مهندسی یاس الکتریک",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CleanGreenPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    testTagName: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp)
            )
            Column {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentColor
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    statusColor: Color,
    testTagName: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(21.dp)
            )
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                }
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ThemeModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) CleanGreenPrimaryLight else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (selected) 1.4.dp else 1.dp,
            color = if (selected) CleanGreenPrimary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) CleanGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                color = if (selected) CleanGreenPrimaryDark else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OfflineSyncQueueItemRow(
    item: OfflineSyncItem,
    onRemove: () -> Unit
) {
    val opIcon = when (item.opType) {
        OfflineSyncOpType.CREATE_ORDER -> Icons.Default.AddCircleOutline
        OfflineSyncOpType.UPDATE_ORDER -> Icons.Default.EditNote
        OfflineSyncOpType.DELETE_ORDER -> Icons.Default.DeleteSweep
        OfflineSyncOpType.SEND_CHAT_MESSAGE -> Icons.AutoMirrored.Filled.Chat
        OfflineSyncOpType.CREATE_SETTLEMENT,
        OfflineSyncOpType.UPDATE_SETTLEMENT,
        OfflineSyncOpType.DELETE_SETTLEMENT -> Icons.Default.AccountBalanceWallet
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
        border = BorderStroke(
            1.dp,
            if (!item.lastError.isNullOrBlank()) CleanRedError.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = opIcon,
                    contentDescription = null,
                    tint = CleanOrangeAccent,
                    modifier = Modifier.size(19.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val timeStr = FarsiUtils.formatShortTime(item.createdAtMs)
                    val meta = buildString {
                        if (item.subtitle.isNotBlank()) append(item.subtitle).append(" • ")
                        append("ثبت: ").append(timeStr)
                        if (item.retryCount > 0) {
                            append(" • تلاش ").append(FarsiUtils.toFarsiDigits(item.retryCount.toString()))
                        }
                    }
                    Text(
                        text = meta,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.lastError.isNullOrBlank()) {
                        Text(
                            text = item.lastError,
                            fontSize = 10.sp,
                            color = CleanRedError,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "حذف از صف همگام‌سازی",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
