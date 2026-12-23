package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.ChatMessage
import com.example.data.model.Driver
import com.example.data.model.Order
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassOrangeButton
import com.example.ui.components.LiveDriversMapDialog
import com.example.ui.components.hasValidDriverGps
import com.example.ui.theme.*
import com.example.utils.DriverChatUtils
import com.example.utils.FarsiUtils
import com.example.utils.NavigationUtils
import kotlinx.coroutines.delay

private val QUICK_DISPATCH_TEMPLATES = listOf(
    "لطفاً موقعیت فعلی خود را اعلام کنید",
    "سفارش جدید برای شما ارسال شد",
    "با مشتری هماهنگی لازم انجام شد",
    "لطفاً پس از تحویل رسید را ثبت کنید"
)

@Composable
fun DriverChatScreen(
    drivers: List<Driver>,
    orders: List<Order>,
    messages: List<ChatMessage>,
    isSending: Boolean,
    onRefreshChat: () -> Unit,
    onSendMessage: (driver: Driver?, text: String) -> Unit,
    workshopLat: Double = 35.7219,
    workshopLng: Double = 51.3347,
    workshopName: String = "",
    neshanApiKey: String? = null,
    isRefreshingLiveLocations: Boolean = false,
    liveLocationsLastUpdatedLabel: String = "",
    liveLocationsError: String? = null,
    onRefreshLiveLocations: () -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    var selectedDriverId by remember { mutableStateOf<String?>(null) }
    var messageInput by remember { mutableStateOf("") }
    var showQuickTemplates by remember { mutableStateOf(false) }
    var showLiveDriversMap by remember { mutableStateOf(false) }
    var mapFocusDriverId by remember { mutableStateOf<String?>(null) }

    val selectedDriver = remember(drivers, selectedDriverId) {
        drivers.firstOrNull {
            it.id == selectedDriverId || (it.secondaryId.isNotBlank() && it.secondaryId == selectedDriverId)
        }
    }

    val onlineGpsCount = remember(drivers) {
        drivers.count { it.isOnline && hasValidDriverGps(it) }
    }

    val visibleMessages = remember(messages, selectedDriver) {
        if (selectedDriver == null) {
            messages
        } else {
            messages.filter { msg ->
                msg.driverId.isNullOrBlank() ||
                    msg.driverId == selectedDriver.id ||
                    (selectedDriver.secondaryId.isNotBlank() && msg.driverId == selectedDriver.secondaryId)
            }
        }
    }

    val listState = rememberLazyListState()

    val liveDotTransition = rememberInfiniteTransition(label = "chatLiveGpsPulse")
    val liveDotScale by liveDotTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "chatLiveDotScale"
    )

    // بروزرسانی دوره‌ای پیام‌ها و موقعیت زنده رانندگان در پس‌زمینه
    LaunchedEffect(Unit) {
        onRefreshLiveLocations()
        while (true) {
            delay(10_000L)
            onRefreshChat()
        }
    }

    // اسکرول خودکار به آخرین پیام
    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.size - 1)
        }
    }

    if (showLiveDriversMap) {
        LiveDriversMapDialog(
            drivers = drivers,
            orders = orders,
            workshopLat = workshopLat,
            workshopLng = workshopLng,
            workshopName = workshopName,
            neshanApiKey = neshanApiKey,
            initialSelectedDriverId = mapFocusDriverId,
            isRefreshing = isRefreshingLiveLocations,
            lastUpdatedLabel = liveLocationsLastUpdatedLabel,
            liveLocationsError = liveLocationsError,
            onRefreshNow = onRefreshLiveLocations,
            onMessageDriver = { drv ->
                selectedDriverId = drv.id
                showLiveDriversMap = false
            },
            onDismiss = { showLiveDriversMap = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp)
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. نوار فشرده و یکپارچه اطلاعات مخاطب + فقط یک دکمه موقعیت و یک دکمه تماس
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("live_gps_chat_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val isLiveActive = selectedDriver?.isOnline == true || (selectedDriver == null && onlineGpsCount > 0)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(28.dp)
                    ) {
                        if (isLiveActive) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .graphicsLayer {
                                        scaleX = liveDotScale
                                        scaleY = liveDotScale
                                        alpha = 0.28f
                                    }
                                    .clip(CircleShape)
                                    .background(SemanticOnlineGreen)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isLiveActive) SemanticOnlineGreen else MaterialTheme.colorScheme.primary
                                )
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedDriver?.name ?: "گفت‌وگوی گروهی رانندگان",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitleText = if (selectedDriver != null) {
                            buildString {
                                if (selectedDriver.isOnline && hasValidDriverGps(selectedDriver)) {
                                    append("آنلاین")
                                    if (selectedDriver.speedKmh > 0) {
                                        append(" • ${FarsiUtils.toFarsiDigits(selectedDriver.speedKmh.toString())} کم/س")
                                    }
                                } else {
                                    append(selectedDriver.vehicleModel.ifBlank { "راننده ناوگان" })
                                }
                                if (selectedDriver.phone.isNotBlank()) {
                                    append(" • ${FarsiUtils.toFarsiDigits(selectedDriver.phone)}")
                                }
                            }
                        } else {
                            "${FarsiUtils.toFarsiDigits(onlineGpsCount.toString())} آنلاین از ${FarsiUtils.toFarsiDigits(drivers.size.toString())} سفیر"
                        }
                        Text(
                            text = subtitleText,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // اکشن‌های یکتا: بدون هیچ تکراری در صفحه
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // دکمه یکتای موقعیت / نقشه زنده
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.24f else 0.10f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                mapFocusDriverId = selectedDriver?.id
                                showLiveDriversMap = true
                            }
                            .testTag(
                                if (selectedDriver != null) {
                                    "open_selected_driver_map_button"
                                } else {
                                    "open_live_driver_map_button"
                                }
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (selectedDriver != null) Icons.Default.MyLocation else Icons.Default.Map,
                                contentDescription = "مشاهده موقعیت روی نقشه",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (selectedDriver != null) "موقعیت" else "نقشه زنده",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // دکمه یکتای تماس (فقط هنگام انتخاب یک راننده دارای شماره)
                    if (selectedDriver != null && selectedDriver.phone.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SemanticOnlineGreen.copy(alpha = if (isDark) 0.25f else 0.14f),
                            border = BorderStroke(1.dp, SemanticOnlineGreen.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    NavigationUtils.makePhoneCall(context, selectedDriver.phone)
                                }
                                .testTag("call_selected_driver_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "تماس با ${selectedDriver.name}",
                                    tint = SemanticOnlineGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "تماس",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SemanticOnlineGreen
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. ردیف باریک انتخاب سریع مخاطب (بدون آیکون تماس تکراری روی چیپ‌ها)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                val isAll = selectedDriverId == null
                DriverFilterPill(
                    label = "همه (${FarsiUtils.toFarsiDigits(drivers.size.toString())})",
                    selected = isAll,
                    isOnline = false,
                    onClick = { selectedDriverId = null },
                    modifier = Modifier.testTag("chat_filter_all_drivers")
                )
            }

            items(drivers, key = { it.id }) { driver ->
                DriverFilterPill(
                    label = driver.name,
                    selected = selectedDriverId == driver.id,
                    isOnline = driver.isOnline,
                    onClick = { selectedDriverId = driver.id },
                    modifier = Modifier.testTag("chat_driver_chip_${driver.id}")
                )
            }
        }

        // 3. فضای اصلی و گسترده گفتگو (Chat Thread)
        GlassCard(
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (visibleMessages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (selectedDriver == null) {
                                "هنوز پیامی ثبت نشده است"
                            } else {
                                "پیامی با ${selectedDriver.name} ثبت نشده است"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "پیام خود را در کادر پایین بنویسید یا از پیام‌های آماده استفاده کنید",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("driver_chat_messages_list")
                ) {
                    items(visibleMessages, key = { it.id }) { msg ->
                        ChatBubbleItem(
                            message = msg,
                            drivers = drivers,
                            onOpenLocation = { lat, lng, label ->
                                NavigationUtils.launchBalad(context, lat, lng, label)
                            }
                        )
                    }
                }
            }
        }

        // 4. پیام‌های آماده به‌صورت جمع‌شونده (تا فضای اصلی به چت اختصاص یابد)
        AnimatedVisibility(visible = showQuickTemplates) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QUICK_DISPATCH_TEMPLATES.forEach { template ->
                    AssistChip(
                        onClick = {
                            messageInput = template
                            showQuickTemplates = false
                        },
                        label = { Text(template, fontSize = 11.sp, maxLines = 1) },
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            }
        }

        // 5. نوار ارسال پیام
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = { showQuickTemplates = !showQuickTemplates },
                modifier = Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("toggle_quick_templates_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = "پیام‌های آماده",
                    tint = if (showQuickTemplates) GlassOrangeMid else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = messageInput,
                onValueChange = { messageInput = it },
                placeholder = {
                    Text(
                        text = if (selectedDriver != null) "پیام به ${selectedDriver.name}..." else "پیام به همه رانندگان...",
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (messageInput.isNotBlank() && !isSending) {
                            val toSend = messageInput
                            messageInput = ""
                            onSendMessage(selectedDriver, toSend)
                        }
                    }
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input")
            )

            GlassOrangeButton(
                onClick = {
                    val toSend = messageInput
                    messageInput = ""
                    onSendMessage(selectedDriver, toSend)
                },
                enabled = messageInput.trim().isNotEmpty() && !isSending,
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("send_chat_message_button")
            ) {
                if (isSending) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "ارسال پیام",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DriverFilterPill(
    label: String,
    selected: Boolean,
    isOnline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isOnline) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White else SemanticOnlineGreen)
                )
            }
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: ChatMessage,
    drivers: List<Driver>,
    onOpenLocation: (Double, Double, String) -> Unit
) {
    val isOffice = message.isFromOffice
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isOffice) Alignment.Start else Alignment.End
    ) {
        val headerName = remember(message, drivers) {
            DriverChatUtils.resolveChatBubbleHeaderName(message, drivers)
        }
        Text(
            text = headerName,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )

        val bubbleShape = if (isOffice) {
            RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
        } else {
            RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
        }

        Surface(
            shape = bubbleShape,
            color = if (isOffice) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (isOffice) Color.White else MaterialTheme.colorScheme.onSurface,
            border = if (isOffice) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier
                    .then(
                        if (isOffice) {
                            Modifier.background(ModernPurpleBubbleGradient)
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!message.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = message.imageUrl,
                        contentDescription = "تصویر پیوست پیام",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                if (message.isVoice) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = null,
                            tint = if (isOffice) Color.White else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "پیام صوتی${message.audioDuration?.let { " • ${FarsiUtils.toFarsiDigits(it.toString())} ثانیه" } ?: ""}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isOffice) Color.White else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = if (isOffice) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                }

                if (message.locationLat != null && message.locationLng != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isOffice) Color.Black.copy(alpha = 0.22f) else CleanGreenPrimaryLight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onOpenLocation(
                                    message.locationLat,
                                    message.locationLng,
                                    message.locationLabel ?: "موقعیت ارسالی راننده"
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = if (isOffice) HeaderSubtitleColor else CleanGreenPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = message.locationLabel ?: "مشاهده موقعیت در بلد",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isOffice) Color.White else CleanGreenPrimaryDark
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (message.timestampLabel.isNotBlank()) {
                        Text(
                            text = FarsiUtils.toFarsiDigits(message.timestampLabel),
                            fontSize = 9.5.sp,
                            color = if (isOffice) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isOffice) {
                        Icon(
                            Icons.Default.DoneAll,
                            contentDescription = null,
                            tint = HeaderSubtitleColor,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}
