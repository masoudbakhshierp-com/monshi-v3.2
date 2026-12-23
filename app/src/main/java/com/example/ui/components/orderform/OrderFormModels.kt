package com.example.ui.components.orderform

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.utils.FarsiUtils
import kotlin.math.roundToLong

enum class OrderFormStep(
    val stepIndex: Int,
    val shortTitle: String,
    val fullTitle: String,
    val icon: ImageVector
) {
    CUSTOMER(
        stepIndex = 0,
        shortTitle = "مشخصات مشتری",
        fullTitle = "مرحله ۱ از ۳ • مشخصات مشتری",
        icon = Icons.Default.Person
    ),
    MAP_LOCATION(
        stepIndex = 1,
        shortTitle = "موقعیت نقشه",
        fullTitle = "مرحله ۲ از ۳ • مختصات روی نقشه",
        icon = Icons.Default.Map
    ),
    ITEMS_AND_REVIEW(
        stepIndex = 2,
        shortTitle = "اقلام و ثبت",
        fullTitle = "مرحله ۳ از ۳ • اقلام و ثبت نهایی",
        icon = Icons.AutoMirrored.Filled.ReceiptLong
    )
}

internal data class CarpetDraft(
    val id: String = "",
    val carpetType: String = "ماشینی 700 شانه",
    val lengthText: String = "4",
    val widthText: String = "3",
    val unitPriceText: String = "45000",
    val selectedServices: List<String> = listOf("شستشوی عادی"),
    val hasStain: Boolean = false,
    val stainDetails: String = "",
    val tagCode: String = ""
) {
    val length: Double get() = FarsiUtils.toEnglishDigits(lengthText).toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val width: Double get() = FarsiUtils.toEnglishDigits(widthText).toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val area: Double get() = Math.round(length * width * 100.0) / 100.0
    val unitPrice: Long get() = FarsiUtils.toEnglishDigits(unitPriceText).toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val totalPrice: Long get() = (area * unitPrice).roundToLong()
}

internal data class CarpetSizePreset(
    val label: String,
    val lengthText: String,
    val widthText: String
)

internal val carpetSizePresets = listOf(
    CarpetSizePreset("۶ متری", "3", "2"),
    CarpetSizePreset("۹ متری", "3.5", "2.5"),
    CarpetSizePreset("۱۲ متری", "4", "3"),
    CarpetSizePreset("کناره", "3", "1")
)

internal val defaultCarpetTypes = listOf(
    "ماشینی 700 شانه" to 45000L,
    "ماشینی 1200 شانه" to 55000L,
    "ماشینی 1500 شانه" to 65000L,
    "دستبافت کاشان" to 120000L,
    "دستبافت تبریز" to 140000L,
    "دستبافت ابریشم قم" to 220000L,
    "موکت و گلیم" to 35000L,
    "فرش بلژیکی و فانتزی" to 50000L
)

internal val defaultServicesList = listOf(
    "شستشوی عادی",
    "اعلاشویی و نانو",
    "لکه‌بری تخصصی",
    "رفوگری و ترمیمی",
    "شیرازه دوزی"
)
