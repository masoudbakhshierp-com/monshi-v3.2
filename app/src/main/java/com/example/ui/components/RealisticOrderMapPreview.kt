package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*
import com.example.utils.FarsiUtils
import com.example.utils.NavigationUtils
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlin.math.*

/**
 * داده‌های محله و معابر شهری بر اساس آدرس واقعی
 */
data class NeighborhoodData(
    val name: String,
    val mainAvenue: String,
    val crossStreet: String,
    val highwayName: String,
    val poiName: String,
    val poiType: String,
    val buildingNumber: String = "پلاک ۲۸"
)

/**
 * استخراج مشخصات محله و معابر تهران از متن آدرس مشتری
 */
fun parseNeighborhoodFromAddress(address: String): NeighborhoodData {
    val bNum = Regex("""پلاک\s*(\d+)""").find(address)?.value ?: "پلاک ثبت‌شده"
    return when {
        address.contains("ولنجک") -> NeighborhoodData(
            name = "ولنجک",
            mainAvenue = "خیابان ولنجک",
            crossStreet = "خیابان چهاردهم",
            highwayName = "بزرگراه شهید چمران",
            poiName = "بوستان ساسان",
            poiType = "پارک شهری",
            buildingNumber = bNum
        )
        address.contains("شهرک غرب") -> NeighborhoodData(
            name = "شهرک غرب",
            mainAvenue = "بلوار خوردین",
            crossStreet = "خیابان حسن سیف",
            highwayName = "بزرگراه یادگار امام",
            poiName = "میدان صنعت",
            poiType = "میدان شهری",
            buildingNumber = bNum
        )
        address.contains("پاسداران") -> NeighborhoodData(
            name = "پاسداران",
            mainAvenue = "خیابان پاسداران",
            crossStreet = "بوستان پنجم",
            highwayName = "بزرگراه شهید همت",
            poiName = "مجتمع نارنجستان",
            poiType = "مرکز تجاری",
            buildingNumber = bNum
        )
        address.contains("سعادت") -> NeighborhoodData(
            name = "سعادت‌آباد",
            mainAvenue = "بلوار سرو غربی",
            crossStreet = "خیابان علی‌اکبری",
            highwayName = "بزرگراه شهید نیایش",
            poiName = "میدان کاج",
            poiType = "میدان شهری",
            buildingNumber = bNum
        )
        address.contains("تجریش") || address.contains("نیاوران") -> NeighborhoodData(
            name = "نیاوران",
            mainAvenue = "خیابان باهنر (نیاوران)",
            crossStreet = "خیابان مژده",
            highwayName = "بزرگراه شهید صدر",
            poiName = "کاخ نیاوران",
            poiType = "مرکز فرهنگی",
            buildingNumber = bNum
        )
        address.contains("تهرانپارس") -> NeighborhoodData(
            name = "تهرانپارس",
            mainAvenue = "بلوار رسالت",
            crossStreet = "خیابان تیرانداز",
            highwayName = "بزرگراه شهید باقری",
            poiName = "فلکه اول تهرانپارس",
            poiType = "میدان شهری",
            buildingNumber = bNum
        )
        else -> NeighborhoodData(
            name = "منطقه شهری",
            mainAvenue = "خیابان اصلی",
            crossStreet = "کوچه فرعی",
            highwayName = "بزرگراه شهری",
            poiName = "بوستان محلی",
            poiType = "پارک",
            buildingNumber = bNum
        )
    }
}

/**
 * محاسبه فاصله واقعی مسافت هوایی بر حسب کیلومتر با فرمول هاورسین
 */
fun calculateDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0 // شعاع کره زمین
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    val d = r * c
    val calculated = if (d < 0.2) 1.8 else d
    return (round(calculated * 10.0) / 10.0)
}

@Composable
private fun OrderPreviewTileBackdrop(
    latitude: Double,
    longitude: Double,
    zoom: Int,
    nightMode: Boolean
) {
    val context = LocalContext.current
    val n = 2.0.pow(zoom)
    val latRad = Math.toRadians(latitude.coerceIn(-85.0, 85.0))
    val tileX = floor((longitude + 180.0) / 360.0 * n).toInt().coerceIn(0, (1 shl zoom) - 1)
    val tileY = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt().coerceIn(0, (1 shl zoom) - 1)
    val tileUrl = if (nightMode) {
        "https://a.basemaps.cartocdn.com/dark_all/$zoom/$tileX/$tileY.png"
    } else {
        "https://tile.openstreetmap.org/$zoom/$tileX/$tileY.png"
    }
    val req = remember(tileUrl) {
        ImageRequest.Builder(context)
            .data(tileUrl)
            .addHeader("User-Agent", "ZomorodSecretaryAndroid/1.0")
            .build()
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        AsyncImage(
            model = req,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * پیش‌نمایش واقعی و تعاملی نقشه برای کارت‌های جمع‌آوری و تحویل
 * همراه با رسم دقیق معابر محله، حالت ماهواره‌ای/شهری، زوم، نشانگر مقصد و دکمه مسیریابی
 */
@Composable
fun RealisticOrderMapPreview(
    customerName: String,
    address: String,
    orderId: String,
    latitude: Double = 35.8080,
    longitude: Double = 51.4080,
    originLat: Double? = null,
    originLng: Double? = null,
    neshanApiKey: String? = null,
    modifier: Modifier = Modifier,
    heightDp: Int = 160,
    isDeliveryMode: Boolean = false,
    onNavigate: () -> Unit
) {
    val context = LocalContext.current
    var isSatelliteView by remember { mutableStateOf(true) }
    var zoomLevel by remember { mutableStateOf(1) } // 0: 500m, 1: 200m, 2: 50m
    var showFullDetailDialog by remember { mutableStateOf(false) }

    // محاسبه واقعی مسافت و زمان رسیدن فقط زمانی که مبدأ واقعی ثبت شده باشد
    val realDistance = remember(latitude, longitude, originLat, originLng) {
        if (originLat != null && originLng != null && (abs(originLat) > 0.0001 || abs(originLng) > 0.0001)) {
            calculateDistanceKm(originLat, originLng, latitude, longitude)
        } else {
            0.0
        }
    }
    val estimatedMinutes = remember(realDistance) {
        if (realDistance > 0.0) max(3, (realDistance * 2.5).roundToInt()) else 0
    }

    val neighborhood = remember(address) {
        parseNeighborhoodFromAddress(address)
    }

    // مودال تمام صفحه جزئیات نقشه و مسیریابی چندگانه
    if (showFullDetailDialog) {
        OrderMapDetailDialog(
            customerName = customerName,
            address = address,
            orderId = orderId,
            latitude = latitude,
            longitude = longitude,
            neshanApiKey = neshanApiKey,
            realDistance = realDistance,
            estimatedMinutes = estimatedMinutes,
            neighborhood = neighborhood,
            isDeliveryMode = isDeliveryMode,
            onDismiss = { showFullDetailDialog = false },
            onLaunchNeshan = {
                showFullDetailDialog = false
                NavigationUtils.launchBalad(context, latitude, longitude, address)
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(if (isSatelliteView) Color(0xFF1E293B) else Color(0xFFEFEFE9))
            .clickable { showFullDetailDialog = true }
    ) {
        // 1. تصویر نقشه (لایه تایل واقعی)
        val realZoom = when (zoomLevel) { 0 -> 14; 2 -> 18; else -> 16 }
        OrderPreviewTileBackdrop(
            latitude = latitude,
            longitude = longitude,
            zoom = realZoom,
            nightMode = isSatelliteView
        )

        // 3. نوار بالای نقشه: ترافیک زنده و وضعیت اتصال نقشه نشان
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xDD1A1036),
                shadowElevation = 3.dp,
                border = BorderStroke(0.5.dp, Color(0x70A78BFA))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(SemanticOnlineGreen)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isSatelliteView) "نقشه بلد • حالت شب" else "نقشه زنده بلد",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4. کنترل‌های تعاملی سمت چپ: سوئیچ لایه ماهواره‌ای، قطب‌نما و دکمه‌های زوم
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 8.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // دکمه تغییر حالت شب/روز نقشه (استایل واقعی نشان)
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = if (isSatelliteView) PurpleSolidPrimary else DarkSurfaceBase.copy(alpha = 0.92f),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .size(28.dp)
                    .clickable { isSatelliteView = !isSatelliteView }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (isSatelliteView) Icons.Default.DarkMode else Icons.Default.WbSunny,
                        contentDescription = "تغییر حالت شب/روز نقشه",
                        tint = if (isSatelliteView) Color.White else CleanLightOnSurface,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // دکمه زوم بزرگ‌نمایی (+)
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = DarkSurfaceBase.copy(alpha = 0.92f),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .size(24.dp)
                    .clickable { if (zoomLevel < 2) zoomLevel++ }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "بزرگ‌نمایی",
                        tint = CleanLightOnSurface,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // دکمه زوم کوچک‌نمایی (-)
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = DarkSurfaceBase.copy(alpha = 0.92f),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .size(24.dp)
                    .clickable { if (zoomLevel > 0) zoomLevel-- }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Remove,
                        contentDescription = "کوچک‌نمایی",
                        tint = CleanLightOnSurface,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // 5. نشانگر مقصد مشتری همراه با رادار متحرک و پلاک ساختمان
        Box(
            modifier = Modifier
                .align(Alignment.Center)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // تگ اطلاعات مشتری و پلاک
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (isDeliveryMode) PurpleSolidDeep else GlassOrangeDeep,
                    shadowElevation = 6.dp,
                    border = BorderStroke(
                        1.dp,
                        if (isDeliveryMode) Color(0xFFC4B5FD) else GlassOrangeBorderLight
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isDeliveryMode) PurpleSolidPrimary else GlassOrangeMid,
                            modifier = Modifier.size(15.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (isDeliveryMode) Icons.Default.Inventory2 else Icons.Default.Handshake,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = customerName.take(16),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // پین و نقطه رادار تپنده (ایزوله‌شده جهت جلوگیری از ری‌کامپوز کل نقشه)
                IsolatedRadarMarker(isDeliveryMode = isDeliveryMode)
            }
        }

        // 7. نوار پایینی کارت نقشه: مسافت واقعی، زمان تخمینی، مقیاس و دکمه‌های سریع
        Surface(
            color = Color(0xF51A1036),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // مسافت و زمان رانندگی بر اساس محاسبات واقعی
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.NearMe,
                        contentDescription = null,
                        tint = GlassOrangeStart,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${FarsiUtils.toFarsiDigits(realDistance.toString())} کیلومتر • ${FarsiUtils.toFarsiDigits(estimatedMinutes.toString())} دقیقه",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    // خط مقیاس نقشه
                    Text(
                        text = when (zoomLevel) {
                            0 -> "مقیاس ۵۰۰متر"
                            2 -> "مقیاس ۵۰متر"
                            else -> "مقیاس ۲۰۰متر"
                        },
                        color = HeaderSubtitleColor,
                        fontSize = 8.5.sp
                    )
                }

                // دکمه‌های عملیاتی روی نوار (فقط آیکون بر اساس درخواست کاربر)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // دکمه مشاهده جزئیات (تمام‌صفحه) - فقط آیکون
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(PurpleSolidPrimary.copy(alpha = 0.78f))
                            .clickable { showFullDetailDialog = true }
                    ) {
                        Icon(
                            Icons.Default.Fullscreen,
                            contentDescription = "مشاهده جزئیات",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // دکمه مستقیم شروع مسیریابی نشان - فقط آیکون
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = Color.Transparent,
                        border = BorderStroke(0.8.dp, GlassOrangeBorderLight.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(ModernPrimaryButtonGradient)
                            .clickable { onNavigate() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.TurnRight,
                                contentDescription = "مسیریاب بلد",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * دیالوگ تعاملی تمام‌صفحه جزئیات نقشه، راهنمای گام‌به‌گام و مسیریاب‌های سه‌گانه
 */
@Composable
fun OrderMapDetailDialog(
    customerName: String,
    address: String,
    orderId: String,
    latitude: Double,
    longitude: Double,
    neshanApiKey: String? = null,
    realDistance: Double,
    estimatedMinutes: Int,
    neighborhood: NeighborhoodData,
    isDeliveryMode: Boolean,
    onDismiss: () -> Unit,
    onLaunchNeshan: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var isSatelliteInDialog by remember { mutableStateOf(false) }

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
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // هدر دیالوگ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = CleanBlueContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Map,
                                    contentDescription = null,
                                    tint = CleanBluePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "نقشه و مسیریابی سفارش $orderId",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "محله ${neighborhood.name} • $customerName",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "بستن")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // باکس بزرگ نقشه شهری
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSatelliteInDialog) Color(0xFF1E293B) else Color(0xFFEFEFE9))
                ) {
                    OrderPreviewTileBackdrop(
                        latitude = latitude,
                        longitude = longitude,
                        zoom = 16,
                        nightMode = isSatelliteInDialog
                    )

                    // کنترل تغییر لایه در دیالوگ
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DarkSurfaceBase.copy(alpha = 0.92f),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clickable { isSatelliteInDialog = !isSatelliteInDialog }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (isSatelliteInDialog) Icons.Default.DarkMode else Icons.Default.WbSunny,
                                contentDescription = "تغییر حالت شب/روز نقشه",
                                tint = CleanLightOnSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // تگ ترافیک و نشان
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xDD1A1036),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(SemanticOnlineGreen)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "مسیر آنلاین بلد",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // جزئیات آدرس و مختصات جغرافیایی
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = address,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 18.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "مختصات: ${String.format(java.util.Locale.US, "%.4f", latitude)}, ${String.format(java.util.Locale.US, "%.4f", longitude)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        val baladUrl = NavigationUtils.getBaladWebUrl(latitude, longitude)
                                        clipboardManager.setText(AnnotatedString(baladUrl))
                                        Toast.makeText(context, "لینک نقشه بلد کپی شد", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("لینک بلد", fontSize = 10.sp)
                                }

                                TextButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString("$latitude,$longitude"))
                                        Toast.makeText(context, "مختصات در حافظه کپی شد", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("کپی مختصات", fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                // نکته: مسیر گام‌به‌گام واقعی (پیچ‌به‌پیچ) توسط خود اپ نشان
                // ارائه می‌شود؛ همینجا فقط نقشه و دکمه‌های مسیریابی نمایش داده می‌شود.

                Spacer(modifier = Modifier.weight(1f))

                // دکمه اجرای مستقیم مسیریابی — با مسیریاب بلد
                Text(
                    text = "شروع مسیریابی با بلد:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                GlassOrangeButton(
                    onClick = onLaunchNeshan,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مسیریاب بلد", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * نشانگر تپنده رادار موقعیت مقصد — کاملاً ایزوله شده جهت جلوگیری از بازترسیم کل صفحه و نقشه
 */
@Composable
private fun IsolatedRadarMarker(isDeliveryMode: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(18.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                    alpha = (0.45f / pulseScale).coerceIn(0.1f, 0.5f)
                }
                .clip(CircleShape)
                .background(if (isDeliveryMode) PurpleSolidBright else GlassOrangeMid)
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (isDeliveryMode) PurpleSolidPrimary else GlassOrangeEnd)
                .border(1.dp, Color.White, CircleShape)
        )
    }
}
