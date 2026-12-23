package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CarpetItem
import com.example.data.model.Order
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanGreenPrimaryDark
import com.example.ui.theme.CleanGreenPrimaryLight
import com.example.ui.theme.CleanOrangeAccent
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.PurpleSolidPrimary
import com.example.utils.FarsiUtils
import java.util.Locale

private fun normalizeQrToken(raw: String): String {
    return FarsiUtils.toEnglishDigits(raw.trim()).uppercase(Locale.US)
}

/**
 * استخراج کد تگ مؤثر برای هر قلم فرش در سفارش
 */
fun effectiveCarpetTag(order: Order, carpet: CarpetItem, indexZeroBased: Int): String {
    val explicit = carpet.tagCode.trim().ifBlank { carpet.barcodeTag.trim() }
    if (explicit.isNotBlank()) return explicit
    val seq = order.orderSequence
        ?: FarsiUtils.extractOrderSequence(order.trackingCode).takeIf { it > 0 }
        ?: 0
    return if (seq > 0) {
        FarsiUtils.generateCarpetTagCode(seq, indexZeroBased + 1)
    } else {
        "${order.trackingCode}-${(indexZeroBased + 1).toString().padStart(2, '0')}"
    }
}

/**
 * کلید پایدار یکتا برای نگهداری وضعیت تیک هر قلم فرش
 */
fun carpetVerificationKey(order: Order, carpet: CarpetItem, indexZeroBased: Int): String {
    return carpet.id.trim().takeIf { it.isNotBlank() }
        ?: "${effectiveCarpetTag(order, carpet, indexZeroBased)}_$indexZeroBased"
}

/**
 * بررسی انطباق کد QR / بارکد اسکن‌شده با تگ روی فرش
 */
fun matchesScannedQrToCarpet(
    scannedRaw: String,
    order: Order,
    carpet: CarpetItem,
    indexZeroBased: Int
): Boolean {
    val scanned = normalizeQrToken(scannedRaw)
    if (scanned.isBlank()) return false

    val candidates = buildSet {
        carpet.tagCode.trim().takeIf { it.isNotBlank() }?.let { add(normalizeQrToken(it)) }
        carpet.barcodeTag.trim().takeIf { it.isNotBlank() }?.let { add(normalizeQrToken(it)) }
        add(normalizeQrToken(effectiveCarpetTag(order, carpet, indexZeroBased)))
        carpet.id.trim().takeIf { it.length >= 4 }?.let { add(normalizeQrToken(it)) }
    }

    return candidates.any { candidate ->
        if (scanned == candidate) return@any true
        val boundaryRegex = Regex("(?<![A-Z0-9])${Regex.escape(candidate)}(?![A-Z0-9])")
        boundaryRegex.containsMatchIn(scanned)
    }
}

/**
 * جستجوی تگ اسکن‌شده بین سفارش‌های موجود در انبار (ورودی کارگاه)
 */
fun findCarpetMatchAcrossWarehouse(
    scannedRaw: String,
    orders: List<Order>
): Pair<Order, Int>? {
    val warehouse = orders.filter { it.stage.isWashingWarehouseEntry }
    for (ord in warehouse) {
        ord.carpets.forEachIndexed { idx, carpet ->
            if (matchesScannedQrToCarpet(scannedRaw, ord, carpet, idx)) {
                return ord to idx
            }
        }
    }
    return null
}

/**
 * جستجوی تگ اسکن‌شده در کل سفارش‌های منوی شست‌وشو (شامل در حال شست‌وشو)
 */
fun findCarpetMatchAcrossWashingMenu(
    scannedRaw: String,
    orders: List<Order>
): Pair<Order, Int>? {
    findCarpetMatchAcrossWarehouse(scannedRaw, orders)?.let { return it }
    val washing = orders.filter { it.stage.isInActiveWashing }
    for (ord in washing) {
        ord.carpets.forEachIndexed { idx, carpet ->
            if (matchesScannedQrToCarpet(scannedRaw, ord, carpet, idx)) {
                return ord to idx
            }
        }
    }
    return null
}

private fun formatDim(v: Double): String {
    val formatted = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
    return FarsiUtils.toFarsiDigits(formatted)
}

/**
 * دیالوگ بررسی و تطبیق تک‌تک اقلام فرش با تگ روی فرش (الهام‌گرفته از اپ راننده با رنگ‌بندی بنفش/نارنجی)
 * پیش از ورود سفارش به سالن شست‌وشو
 */
@Composable
fun WashingCarpetVerificationDialog(
    order: Order,
    checkedKeys: Set<String>,
    isSyncing: Boolean,
    onToggleCarpet: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onConfirmEnterWashingHall: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val totalCount = order.carpets.size
    val checkedCount = order.carpets.indices.count { idx ->
        val key = carpetVerificationKey(order, order.carpets[idx], idx)
        checkedKeys.contains(key)
    }
    val allVerified = totalCount == 0 || checkedCount == totalCount
    val progress = if (totalCount > 0) checkedCount.toFloat() / totalCount.toFloat() else 1f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = DarkSurfaceElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.2.dp, PurpleSolidPrimary.copy(alpha = 0.55f)),
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .fillMaxWidth(0.95f)
                .heightIn(max = 760.dp)
                .padding(vertical = 12.dp)
                .testTag("washing_verify_dialog_${order.id}")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. ردیف بالا: بج مرحله + دکمه بستن
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UnifiedStatusPill(
                        text = "مرحله ۱ از ۲ • تطبیق تگ و ورود به شست‌وشو",
                        backgroundColor = CleanGreenPrimaryLight,
                        contentColor = CleanGreenPrimaryDark
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("washing_verify_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "بستن پنجره بررسی اقلام"
                        )
                    }
                }

                // 2. عنوان و مشخصات سفارش
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = PurpleSolidPrimary.copy(alpha = 0.20f),
                        border = BorderStroke(1.dp, PurpleSolidPrimary.copy(alpha = 0.40f)),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.FactCheck,
                                contentDescription = null,
                                tint = CleanGreenPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "بررسی اقلام سفارش ${order.trackingCode}",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "مشتری: ${order.customerName.ifBlank { "بدون نام" }}",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!order.rackCode.isNullOrBlank()) {
                                UnifiedStatusPill(
                                    text = "قفسه ${order.rackCode}",
                                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = CleanOrangeAccent
                                )
                            }
                        }
                    }
                }

                // 3. کارت پیشرفت بررسی + انتخاب همه/لغو + اسکن QR
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isDark) Color(0x9E140B29) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${FarsiUtils.toFarsiDigits(checkedCount.toString())} از ${FarsiUtils.toFarsiDigits(totalCount.toString())} قلم تطبیق و تیک شد",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (allVerified) CleanGreenPrimary else MaterialTheme.colorScheme.onSurface
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = onOpenQrScanner,
                                    shape = RoundedCornerShape(10.dp),
                                    color = CleanOrangeAccent.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, CleanOrangeAccent.copy(alpha = 0.55f)),
                                    modifier = Modifier.testTag("verify_dialog_qr_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.QrCodeScanner,
                                            contentDescription = "اسکن QR تگ",
                                            tint = CleanOrangeAccent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "اسکن QR",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = CleanOrangeAccent
                                        )
                                    }
                                }

                                Surface(
                                    onClick = if (allVerified) onClearAll else onSelectAll,
                                    shape = RoundedCornerShape(10.dp),
                                    color = PurpleSolidPrimary,
                                    contentColor = Color.White,
                                    modifier = Modifier.testTag("verify_dialog_toggle_all_button")
                                ) {
                                    Text(
                                        text = if (allVerified) "لغو انتخاب" else "تیک همه",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (allVerified) CleanGreenPrimary else CleanOrangeAccent,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }

                // 4. لیست کارت‌های اقلام فرش با تگ و تیک تطبیق
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 120.dp, max = 360.dp)
                ) {
                    itemsIndexed(
                        items = order.carpets,
                        key = { idx, c -> carpetVerificationKey(order, c, idx) }
                    ) { idx, carpet ->
                        val itemKey = carpetVerificationKey(order, carpet, idx)
                        val isChecked = checkedKeys.contains(itemKey)
                        val tagText = effectiveCarpetTag(order, carpet, idx)
                        CarpetTagCheckCard(
                            order = order,
                            carpet = carpet,
                            index = idx,
                            tagText = tagText,
                            isChecked = isChecked,
                            onClick = { onToggleCarpet(itemKey) }
                        )
                    }
                }

                // 5. باکس وضعیت نهایی تطبیق
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (allVerified) {
                        PurpleSolidPrimary.copy(alpha = if (isDark) 0.24f else 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (allVerified) PurpleSolidPrimary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = null,
                            tint = if (allVerified) CleanGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (allVerified) {
                                "تمامی اقلام با تگ روی فرش تطبیق داده شدند؛ آماده ورود به سالن شست‌وشو."
                            } else {
                                "تگ روی هر فرش را اسکن یا لمس کنید تا پس از تطبیق کامل وارد سالن شست‌وشو شود."
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // 6. دکمه نهایی ورود به سالن شست‌وشو
                GlassOrangeButton(
                    onClick = onConfirmEnterWashingHall,
                    enabled = allVerified && !isSyncing,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("confirm_washing_entry_${order.id}")
                ) {
                    Text(
                        text = if (isSyncing) "در حال ثبت..." else "تأیید نهایی اقلام و ورود به سالن شست‌وشو",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CarpetTagCheckCard(
    order: Order,
    carpet: CarpetItem,
    index: Int,
    tagText: String,
    isChecked: Boolean,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val cardBg = when {
        isChecked && isDark -> Color(0x337C3AED)
        isChecked && !isDark -> Color(0x167C3AED)
        isDark -> Color(0x88140B29)
        else -> MaterialTheme.colorScheme.surface
    }
    val cardBorder = if (isChecked) {
        PurpleSolidPrimary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    val areaVal = if (carpet.area > 0.0) carpet.area else carpet.length * carpet.width
    val dimsText = buildString {
        if (carpet.length > 0.0 && carpet.width > 0.0) {
            append("ابعاد: ${formatDim(carpet.length)} × ${formatDim(carpet.width)} متر")
            if (areaVal > 0.0) {
                append(" (${FarsiUtils.formatArea(areaVal)})")
            }
        } else if (areaVal > 0.0) {
            append("مساحت: ${FarsiUtils.formatArea(areaVal)}")
        } else {
            append("قلم شماره ${FarsiUtils.toFarsiDigits((index + 1).toString())}")
        }
    }

    val conditionText = buildString {
        if (carpet.hasStain && carpet.stainDetails.isNotBlank()) {
            append("لکه/وضعیت: ${carpet.stainDetails}")
        } else if (carpet.hasStain) {
            append("نیازمند لکه‌بری تخصصی")
        } else if (carpet.notes.isNotBlank()) {
            append("توضیح: ${carpet.notes}")
        } else {
            append("وضعیت ظاهری: بدون عیب اولیه")
        }
        if (carpet.services.isNotEmpty()) {
            append(" • ${carpet.services.joinToString("، ")}")
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(if (isChecked) 1.6.dp else 1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("carpet_verify_item_${order.id}_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // نشانگر تیک دایره‌ای
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        if (isChecked) CleanGreenPrimary else Color.Transparent
                    )
                    .border(
                        width = if (isChecked) 0.dp else 1.6.dp,
                        color = if (isChecked) Color.Transparent else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isChecked) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "تأیید شده",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // مشخصات فرش و تگ
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = carpet.carpetType.ifBlank { "فرش شماره ${FarsiUtils.toFarsiDigits((index + 1).toString())}" },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = tagText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isDark) Color(0xFFE9D5FF) else CleanGreenPrimaryDark,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Straighten,
                        contentDescription = null,
                        tint = CleanGreenPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = dimsText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = conditionText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = CleanOrangeAccent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // قیمت یا کد قفسه در انتهای کارت
            if (carpet.totalPrice > 0L) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FarsiUtils.formatPriceShort(carpet.totalPrice),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CleanGreenPrimary
                    )
                    Text(
                        text = "تومان",
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (carpet.rackLocation.isNotBlank()) {
                UnifiedStatusPill(
                    text = carpet.rackLocation,
                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = CleanOrangeAccent
                )
            }
        }
    }
}
