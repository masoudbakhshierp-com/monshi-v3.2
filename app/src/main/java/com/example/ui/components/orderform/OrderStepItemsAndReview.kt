package com.example.ui.components.orderform

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanOrangeAccent
import com.example.utils.FarsiUtils

private enum class ActiveDateTarget {
    NONE,
    PICKUP,
    DELIVERY
}

@Composable
internal fun OrderStepItemsAndReview(
    customerName: String,
    customerPhone: String,
    customerAddress: String,
    hasPinnedLocation: Boolean,
    carpetOptions: List<Pair<String, Long>>,
    carpets: List<CarpetDraft>,
    subtotalAmount: Long,
    taxAmount: Long,
    discountAmount: Long,
    depositAmount: Long,
    finalPayable: Long,
    totalArea: Double,
    pickupDate: String,
    deliveryDate: String,
    discountText: String,
    depositText: String,
    notes: String,
    onEditCustomerStep: () -> Unit,
    onEditMapStep: () -> Unit,
    onAddCarpetBatch: (carpetType: String, rate: Long, preset: CarpetSizePreset, count: Int) -> Unit,
    onIncrementCarpetGroup: (RegisteredCarpetGroup) -> Unit,
    onDecrementCarpetGroup: (RegisteredCarpetGroup) -> Unit,
    onRemoveCarpetGroup: (RegisteredCarpetGroup) -> Unit,
    onPickupDateChange: (String) -> Unit,
    onDeliveryDateChange: (String) -> Unit,
    onDiscountChange: (String) -> Unit,
    onDepositChange: (String) -> Unit,
    onNotesChange: (String) -> Unit
) {
    val sectionBg = MaterialTheme.colorScheme.surface
    val nestedBg = MaterialTheme.colorScheme.surfaceVariant
    var activeDateTarget by remember { mutableStateOf(ActiveDateTarget.NONE) }
    var pendingByType by remember(carpetOptions) {
        mutableStateOf<Map<String, PendingCarpetTypeSelection>>(emptyMap())
    }
    val registeredGroups = remember(carpets) { groupRegisteredCarpets(carpets) }
    val hasAnyPendingSelection = remember(pendingByType) { pendingByType.values.any { it.count > 0 } }

    if (activeDateTarget != ActiveDateTarget.NONE) {
        val isPickup = activeDateTarget == ActiveDateTarget.PICKUP
        JalaliCalendarDialog(
            title = if (isPickup) "انتخاب تاریخ جمع‌آوری" else "انتخاب تاریخ تحویل",
            initialDate = if (isPickup) pickupDate else deliveryDate,
            onDismiss = { activeDateTarget = ActiveDateTarget.NONE },
            onConfirmDate = { chosen ->
                if (isPickup) onPickupDateChange(chosen) else onDeliveryDateChange(chosen)
                activeDateTarget = ActiveDateTarget.NONE
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CustomerSummaryStrip(
            customerName = customerName,
            customerPhone = customerPhone,
            customerAddress = customerAddress,
            hasPinnedLocation = hasPinnedLocation,
            backgroundColor = sectionBg,
            onEditCustomerStep = onEditCustomerStep,
            onEditMapStep = onEditMapStep
        )

        OrderStepSectionCard(
            title = "اقلام سفارش",
            icon = Icons.Default.Layers,
            backgroundColor = sectionBg,
            trailingContent = {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (carpets.isNotEmpty()) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        nestedBg
                    }
                ) {
                    Text(
                        text = if (carpets.isNotEmpty()) {
                            "${FarsiUtils.toFarsiDigits(carpets.size.toString())} تخته • ${FarsiUtils.formatArea(totalArea)}"
                        } else {
                            "اختیاری"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (carpets.isNotEmpty()) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        ) {
            if (hasAnyPendingSelection) {
                Text(
                    text = "متراژ را انتخاب کنید و آیکون ✓ جلو کارت را بزنید.",
                    fontSize = 10.sp,
                    color = CleanGreenPrimary,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    text = "روی هر قلم بزنید تا تعداد اضافه شود؛ ثبت قلم برای ارسال سفارش الزامی نیست.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                carpetOptions.forEachIndexed { index, (typeName, rate) ->
                    val currentSelection = pendingByType[typeName] ?: PendingCarpetTypeSelection()
                    CarpetTypeQuickCard(
                        index = index,
                        carpetType = typeName,
                        ratePerMeter = rate,
                        selection = currentSelection,
                        backgroundColor = nestedBg,
                        onIncrement = {
                            val latest = pendingByType[typeName] ?: PendingCarpetTypeSelection()
                            pendingByType = pendingByType + (
                                typeName to latest.copy(count = latest.count + 1)
                                )
                        },
                        onDecrement = {
                            val latest = pendingByType[typeName] ?: PendingCarpetTypeSelection()
                            val nextCount = (latest.count - 1).coerceAtLeast(0)
                            pendingByType = if (nextCount == 0) {
                                pendingByType - typeName
                            } else {
                                pendingByType + (typeName to latest.copy(count = nextCount))
                            }
                        },
                        onSelectPreset = { presetIndex ->
                            val latest = pendingByType[typeName] ?: PendingCarpetTypeSelection()
                            pendingByType = pendingByType + (
                                typeName to latest.copy(presetIndex = presetIndex)
                                )
                        },
                        onConfirm = {
                            val latest = pendingByType[typeName] ?: PendingCarpetTypeSelection()
                            if (latest.count > 0) {
                                val preset = carpetSizePresets.getOrElse(latest.presetIndex) {
                                    carpetSizePresets.first()
                                }
                                onAddCarpetBatch(typeName, rate, preset, latest.count)
                                pendingByType = pendingByType - typeName
                            }
                        }
                    )
                }
            }

            if (registeredGroups.isNotEmpty()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    text = "اقلام ثبت‌شده:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    registeredGroups.forEachIndexed { index, group ->
                        RegisteredCarpetGroupRow(
                            index = index,
                            group = group,
                            backgroundColor = nestedBg,
                            onIncrement = { onIncrementCarpetGroup(group) },
                            onDecrement = { onDecrementCarpetGroup(group) },
                            onRemoveAll = { onRemoveCarpetGroup(group) }
                        )
                    }
                }
            }
        }

        OrderStepSectionCard(
            title = "زمان‌بندی و جزئیات سفارش",
            icon = Icons.Default.Schedule,
            backgroundColor = sectionBg
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                JalaliDateSelectorField(
                    label = "تاریخ جمع‌آوری",
                    dateValue = pickupDate,
                    icon = Icons.Default.CalendarMonth,
                    accentColor = MaterialTheme.colorScheme.primary,
                    backgroundColor = nestedBg,
                    onClick = { activeDateTarget = ActiveDateTarget.PICKUP },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pickup_date_picker_button")
                )
                JalaliDateSelectorField(
                    label = "تاریخ تحویل",
                    dateValue = deliveryDate,
                    icon = Icons.Default.EventAvailable,
                    accentColor = CleanGreenPrimary,
                    backgroundColor = nestedBg,
                    onClick = { activeDateTarget = ActiveDateTarget.DELIVERY },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("delivery_date_picker_button")
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = discountText,
                    onValueChange = { onDiscountChange(sanitizeCurrencyDigits(it)) },
                    label = { Text("تخفیف (تومان)", fontSize = 11.sp) },
                    placeholder = { Text("مثلاً 100,000", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = ThousandSeparatorVisualTransformation,
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("order_discount_input")
                )
                OutlinedTextField(
                    value = depositText,
                    onValueChange = { onDepositChange(sanitizeCurrencyDigits(it)) },
                    label = { Text("بیعانه (تومان)", fontSize = 11.sp) },
                    placeholder = { Text("مثلاً 100,000", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = ThousandSeparatorVisualTransformation,
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("order_deposit_input")
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = onNotesChange,
                label = { Text("توضیحات سفارش", fontSize = 11.sp) },
                minLines = 1,
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        OrderStepSectionCard(
            title = "خلاصه فاکتور",
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            backgroundColor = sectionBg
        ) {
            if (carpets.isEmpty()) {
                Text(
                    text = "قلمی انتخاب نشده است؛ می‌توانید بدون انتخاب قلم سفارش را ثبت کنید تا مبلغ نهایی پس از کارشناسی در محل محاسبه شود.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                OrderSummaryLine(
                    label = "جمع اقلام (${FarsiUtils.toFarsiDigits(carpets.size.toString())} تخته • ${FarsiUtils.formatArea(totalArea)}):",
                    value = FarsiUtils.formatPrice(subtotalAmount)
                )
                OrderSummaryLine(
                    label = "مالیات بر ارزش افزوده (۹٪):",
                    value = FarsiUtils.formatPrice(taxAmount)
                )
            }
            if (discountAmount > 0L) {
                OrderSummaryLine(
                    label = "تخفیف:",
                    value = "- ${FarsiUtils.formatPrice(discountAmount)}",
                    valueColor = CleanOrangeAccent
                )
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 2.dp)
            )
            OrderSummaryLine(
                label = "مبلغ نهایی قابل پرداخت:",
                value = FarsiUtils.formatPrice(finalPayable),
                emphasize = true,
                valueColor = CleanGreenPrimary
            )
            if (depositAmount > 0L) {
                OrderSummaryLine(
                    label = "بیعانه:",
                    value = FarsiUtils.formatPrice(depositAmount)
                )
                if (finalPayable > 0L) {
                    OrderSummaryLine(
                        label = "باقیمانده:",
                        value = FarsiUtils.formatPrice((finalPayable - depositAmount).coerceAtLeast(0L)),
                        valueColor = CleanOrangeAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderSummaryLine(
    label: String,
    value: String,
    emphasize: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = if (emphasize) 12.sp else 11.sp,
            fontWeight = if (emphasize) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (emphasize) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontSize = if (emphasize) 13.sp else 11.5.sp,
            fontWeight = if (emphasize) FontWeight.ExtraBold else FontWeight.Bold,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun CustomerSummaryStrip(
    customerName: String,
    customerPhone: String,
    customerAddress: String,
    hasPinnedLocation: Boolean,
    backgroundColor: Color,
    onEditCustomerStep: () -> Unit,
    onEditMapStep: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${customerName.ifBlank { "مشتری" }} • ${FarsiUtils.toFarsiDigits(customerPhone)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = customerAddress.ifBlank {
                            if (hasPinnedLocation) "مختصات نقشه ثبت شد" else "بدون تعیین مختصات نقشه"
                        },
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onEditCustomerStep,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "ویرایش مشخصات مشتری", modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = onEditMapStep,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.LocalShipping,
                        contentDescription = "ویرایش موقعیت نقشه",
                        tint = CleanOrangeAccent,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun JalaliDateSelectorField(
    label: String,
    dateValue: String,
    icon: ImageVector,
    accentColor: Color,
    backgroundColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = FarsiUtils.toFarsiDigits(dateValue.ifBlank { "انتخاب تاریخ" }),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OrderStepSectionCard(
    title: String,
    icon: ImageVector,
    backgroundColor: Color,
    trailingContent: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = CleanGreenPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                trailingContent()
            }
            content()
        }
    }
}

internal fun sanitizeCurrencyDigits(raw: String): String =
    FarsiUtils.toEnglishDigits(raw).filter { it in '0'..'9' }.take(12)

internal object ThousandSeparatorVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty() || !raw.all { it in '0'..'9' }) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val len = raw.length
        val out = StringBuilder(len + len / 3)
        val origToTrans = IntArray(len + 1)
        val transToOrig = ArrayList<Int>(len + len / 3 + 1)

        for (i in 0 until len) {
            if (i > 0 && (len - i) % 3 == 0) {
                out.append(',')
                transToOrig.add(i)
            }
            origToTrans[i] = out.length
            out.append(raw[i])
            transToOrig.add(i)
        }
        origToTrans[len] = out.length
        transToOrig.add(len)

        val formatted = out.toString()
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                origToTrans[offset.coerceIn(0, len)]

            override fun transformedToOriginal(offset: Int): Int =
                transToOrig[offset.coerceIn(0, formatted.length)]
        }
        return TransformedText(AnnotatedString(formatted), mapping)
    }
}
