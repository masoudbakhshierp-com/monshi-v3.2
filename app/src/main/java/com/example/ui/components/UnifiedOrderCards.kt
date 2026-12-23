package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Order
import com.example.data.model.WashStage
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanGreenPrimaryDark
import com.example.ui.theme.CleanGreenPrimaryLight
import com.example.ui.theme.CleanOrangeAccent
import com.example.ui.theme.CleanRedError
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.PurpleSolidPrimary
import com.example.utils.FarsiUtils

private val TIME_EXTRACT_REGEX = Regex("""\b(\d{2}:\d{2})""")
private val DATE_EXTRACT_REGEX = Regex("""\b(\d{4}[/-]\d{1,2}[/-]\d{1,2})""")

/**
 * استخراج زمان یا تاریخ خلاصه برای نمایش در کارت‌های یکپارچه
 */
fun formatOrderShortTime(order: Order): Pair<String, String> {
    val candidates = listOf(order.updatedAt, order.createdAt, order.pickupDate, order.deliveryDate)
    for (raw in candidates) {
        val text = raw.trim()
        if (text.isBlank()) continue
        val timeMatch = TIME_EXTRACT_REGEX.find(text)
        if (timeMatch != null) {
            return "ثبت ${FarsiUtils.toFarsiDigits(timeMatch.groupValues[1])}" to "زمان آخرین وضعیت"
        }
    }
    for (raw in candidates) {
        val text = raw.trim()
        if (text.isBlank()) continue
        val dateMatch = DATE_EXTRACT_REGEX.find(text)
        if (dateMatch != null) {
            return FarsiUtils.toFarsiDigits(dateMatch.groupValues[1]) to "تاریخ ثبت سفارش"
        }
        return FarsiUtils.toFarsiDigits(text.take(16)) to "تاریخ ثبت سفارش"
    }
    return "ثبت‌شده" to "زمان آخرین وضعیت"
}

/**
 * نگاشت مرحله سفارش به ایندکس استپر ۴مرحله‌ای چرخه کامل سفارش
 */
fun orderLifecycleStepInfo(stage: WashStage): Triple<Int, Boolean, String> {
    return when (stage) {
        WashStage.REGISTERED -> Triple(0, false, "مرحله فعلی: ثبت اولیه؛ آماده اعزام سفیر جمع‌آوری")
        WashStage.PICKUP_ASSIGNED -> Triple(1, false, "مرحله فعلی: سفیر در مسیر جمع‌آوری از مشتری")
        WashStage.COLLECTED -> Triple(1, false, "مرحله فعلی: جمع‌آوری شده؛ در مسیر ورود به کارگاه")
        WashStage.FACTORY_RECEIVED -> Triple(2, false, "مرحله فعلی: ورود به کارگاه؛ آماده انتقال به شست‌وشو")
        WashStage.DUSTING,
        WashStage.WASHING,
        WashStage.DEHYDRATING,
        WashStage.DRYING_ROOM,
        WashStage.QUALITY_CONTROL,
        WashStage.PACKAGING -> Triple(2, false, "مرحله فعلی: ${stage.persianLabel} در کارگاه")
        WashStage.READY_FOR_DELIVERY -> Triple(3, false, "مرحله فعلی: آماده تحویل به مشتری")
        WashStage.OUT_FOR_DELIVERY -> Triple(3, false, "مرحله فعلی: در مسیر تحویل به مشتری")
        WashStage.RETURNED_TO_CLEAN_WAREHOUSE -> Triple(3, false, "مرحله فعلی: برگشت به انبار تمیز؛ آماده هماهنگی مجدد")
        WashStage.DELIVERED -> Triple(3, true, "مرحله فعلی: تحویل‌شده به مشتری")
        WashStage.OFFICE_SETTLED -> Triple(3, true, "مرحله فعلی: تسویه نهایی با دفتر")
    }
}

val ORDER_LIFECYCLE_STEPS = listOf("ثبت سفارش", "جمع‌آوری", "شست‌وشو", "تحویل و تسویه")

/**
 * ردیف هدر بالای کارت یکپارچه:
 *  - سمت شروع (راست در RTL): بج برجسته بنفش با کد سفارش/سند
 *  - سمت پایان (چپ در RTL): بج وضعیت یا محتوای تکمیلی
 */
@Composable
fun UnifiedCardHeaderRow(
    primaryBadgeText: String,
    modifier: Modifier = Modifier,
    primaryBadgeColor: Color = PurpleSolidPrimary,
    trailingContent: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = primaryBadgeColor,
            contentColor = Color.White,
            shadowElevation = 2.dp
        ) {
            Text(
                text = primaryBadgeText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = trailingContent
        )
    }
}

/**
 * چیپ وضعیت هماهنگ با تم بنفش/نارنجی
 */
@Composable
fun UnifiedStatusPill(
    text: String,
    backgroundColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    borderColor: Color = contentColor.copy(alpha = 0.22f),
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

/**
 * ردیف هویت مشتری/راننده + دکمه تماس یک‌ضرب شماره تلفن
 */
@Composable
fun UnifiedIdentityPhoneRow(
    name: String,
    phone: String = "",
    subtitle: String? = null,
    avatarIcon: ImageVector = Icons.Default.Person,
    onCall: (() -> Unit)? = null,
    trailingBadge: (@Composable () -> Unit)? = null
) {
    val isDark = LocalIsDarkTheme.current
    val avatarBg = if (isDark) Color(0x407C3AED) else CleanGreenPrimaryLight
    val avatarTint = if (isDark) Color(0xFFD8B4FE) else CleanGreenPrimaryDark

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = avatarBg,
                border = BorderStroke(1.dp, CleanGreenPrimary.copy(alpha = 0.25f)),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = avatarIcon,
                        contentDescription = null,
                        tint = avatarTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = name.ifBlank { "بدون نام" },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        val cleanPhone = phone.trim()
        if (cleanPhone.isNotBlank() && onCall != null) {
            val phoneBg = if (isDark) Color(0x287C3AED) else Color(0x147C3AED)
            val phoneBorder = CleanGreenPrimary.copy(alpha = if (isDark) 0.55f else 0.42f)
            Surface(
                onClick = onCall,
                shape = RoundedCornerShape(11.dp),
                color = phoneBg,
                contentColor = CleanGreenPrimary,
                border = BorderStroke(1.dp, phoneBorder),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = "تماس با $name",
                        tint = CleanGreenPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = FarsiUtils.toFarsiDigits(cleanPhone),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) Color(0xFFE9D5FF) else CleanGreenPrimaryDark,
                        maxLines = 1
                    )
                }
            }
        } else if (trailingBadge != null) {
            trailingBadge()
        }
    }
}

/**
 * باکس استپر مراحل پیشرفت کار با خطوط اتصال تراز شده و شرح مرحله فعلی
 */
@Composable
fun UnifiedStageStepperBox(
    steps: List<String>,
    activeIndex: Int,
    currentStageSummary: String,
    allCompleted: Boolean = false,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val boxBg = if (isDark) Color(0x9E140B29) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val boxBorder = MaterialTheme.colorScheme.outlineVariant
    val completedColor = CleanGreenPrimary
    val activeColor = if (isError) CleanRedError else CleanOrangeAccent
    val futureTrackColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = boxBg,
        border = BorderStroke(1.dp, boxBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                steps.forEachIndexed { idx, label ->
                    val isDone = allCompleted || idx < activeIndex
                    val isCurrent = !allCompleted && idx == activeIndex

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // خط سمت شروع (قبل از دایره)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(2.5.dp)
                                        .background(
                                            when {
                                                idx == 0 -> Color.Transparent
                                                allCompleted || idx <= activeIndex -> completedColor
                                                else -> futureTrackColor
                                            }
                                        )
                                )
                                // خط سمت پایان (بعد از دایره)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(2.5.dp)
                                        .background(
                                            when {
                                                idx == steps.lastIndex -> Color.Transparent
                                                allCompleted || idx < activeIndex -> completedColor
                                                else -> futureTrackColor
                                            }
                                        )
                                )
                            }

                            when {
                                isDone -> {
                                    Box(
                                        modifier = Modifier
                                            .size(25.dp)
                                            .clip(CircleShape)
                                            .background(completedColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                isCurrent -> {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(activeColor.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(if (isDark) Color(0xFF1A0F36) else Color.White)
                                                .border(2.dp, activeColor, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isError) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = null,
                                                    tint = activeColor,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(9.dp)
                                                        .clip(CircleShape)
                                                        .background(activeColor)
                                                )
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .border(1.2.dp, futureTrackColor, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = when {
                                isCurrent || isDone -> FontWeight.ExtraBold
                                else -> FontWeight.Medium
                            },
                            color = when {
                                isCurrent -> activeColor
                                isDone -> if (isDark) Color(0xFFD8B4FE) else CleanGreenPrimaryDark
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                    contentDescription = null,
                    tint = when {
                        isError -> CleanRedError
                        allCompleted -> completedColor
                        else -> CleanOrangeAccent
                    },
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = currentStageSummary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * باکس نشانی دقیق مشتری همراه با پین قرمز و دکمه سریع مسیریابی نشان
 */
@Composable
fun UnifiedAddressBox(
    address: String,
    onOpenNeshan: () -> Unit,
    modifier: Modifier = Modifier,
    neshanButtonModifier: Modifier = Modifier,
    caption: String = "نشانی دقیق مشتری:"
) {
    val isDark = LocalIsDarkTheme.current
    val boxBg = if (isDark) Color(0x9E140B29) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val neshanBg = if (isDark) Color(0x407C3AED) else CleanGreenPrimaryLight
    val neshanFg = if (isDark) Color(0xFFE9D5FF) else CleanGreenPrimaryDark

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = boxBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = CleanRedError.copy(alpha = if (isDark) 0.22f else 0.12f),
                border = BorderStroke(1.dp, CleanRedError.copy(alpha = 0.28f)),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = CleanRedError,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = caption,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = address.ifBlank { "آدرس ثبت نشده است" },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = onOpenNeshan,
                shape = RoundedCornerShape(10.dp),
                color = neshanBg,
                contentColor = neshanFg,
                border = BorderStroke(1.dp, CleanGreenPrimary.copy(alpha = 0.35f)),
                modifier = neshanButtonModifier.minimumInteractiveComponentSize()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Navigation,
                        contentDescription = "مسیریابی بلد",
                        tint = neshanFg,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "بلد",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = neshanFg
                    )
                }
            }
        }
    }
}

/**
 * ردیف دوتایی مشخصات/آمار کارت (مثل تعداد فرش/متراژ و زمان/سفیر)
 */
@Composable
fun UnifiedTelemetryPairRow(
    startIcon: ImageVector,
    startTitle: String,
    startSubtitle: String,
    endIcon: ImageVector,
    endTitle: String,
    endSubtitle: String,
    modifier: Modifier = Modifier,
    startTint: Color = CleanGreenPrimary,
    endTint: Color = CleanOrangeAccent
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TelemetryMetricItem(
            icon = startIcon,
            title = startTitle,
            subtitle = startSubtitle,
            tint = startTint,
            modifier = Modifier.weight(1f)
        )
        TelemetryMetricItem(
            icon = endIcon,
            title = endTitle,
            subtitle = endSubtitle,
            tint = endTint,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TelemetryMetricItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val iconBg = tint.copy(alpha = if (isDark) 0.22f else 0.12f)
    val iconFg = if (isDark) tint.copy(alpha = 0.95f) else tint

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(11.dp),
            color = iconBg,
            border = BorderStroke(1.dp, tint.copy(alpha = 0.24f)),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconFg,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * باکس هایلایت داخلی کارت (هماهنگ با تم بنفش/نارنجی) برای اطلاعات مالی، قفسه‌ها یا زمان‌بندی مسیر
 */
@Composable
fun UnifiedHighlightBox(
    modifier: Modifier = Modifier,
    warmAccent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val bgColor = when {
        warmAccent && isDark -> Color(0x33F97316)
        warmAccent && !isDark -> Color(0x16F97316)
        isDark -> Color(0x365B21B6)
        else -> Color(0x147C3AED)
    }
    val borderColor = when {
        warmAccent -> CleanOrangeAccent.copy(alpha = if (isDark) 0.55f else 0.40f)
        else -> PurpleSolidPrimary.copy(alpha = if (isDark) 0.62f else 0.36f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/**
 * دکمه مربعی ۴۸dp برای اکشن‌های ثانویه در نوار پایین کارت
 */
@Composable
fun UnifiedSquareActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = tint,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .size(48.dp)
            .minimumInteractiveComponentSize()
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) tint else tint.copy(alpha = 0.4f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * کارت سفارش بازشونده (با پیش‌فرض بسته) هماهنگ با لیست منوی سفارشات:
 * در حالت بسته فقط عنوان، زیرعنوان فشرده، چیپ وضعیت و آیکون باز/بسته شدن را نمایش می‌دهد.
 */
@Composable
fun UnifiedExpandableOrderCard(
    customerName: String,
    subtitle: String,
    badgeText: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    subtitleColor: Color = CleanGreenPrimary,
    badgeBackgroundColor: Color = CleanGreenPrimaryLight,
    badgeContentColor: Color = CleanGreenPrimaryDark,
    expandedContent: @Composable ColumnScope.() -> Unit
) {
    GlassCard(
        shape = RoundedCornerShape(16.dp),
        highlighted = isExpanded,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = headerModifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = customerName.ifBlank { "مشتری بدون نام" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.5.sp,
                        color = subtitleColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeBackgroundColor
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "بستن جزئیات سفارش" else "مشاهده جزئیات کامل سفارش",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    expandedContent()
                }
            }
        }
    }
}

