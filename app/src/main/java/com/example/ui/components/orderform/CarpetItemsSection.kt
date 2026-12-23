package com.example.ui.components.orderform

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanOrangeAccent
import com.example.ui.theme.CleanRedError
import com.example.utils.FarsiUtils

internal data class PendingCarpetTypeSelection(
    val count: Int = 0,
    val presetIndex: Int = 2 // پیش‌فرض: ۱۲ متری
)

internal data class RegisteredCarpetGroup(
    val key: String,
    val sample: CarpetDraft,
    val indices: List<Int>,
    val count: Int,
    val totalArea: Double,
    val totalPrice: Long
)

internal fun groupRegisteredCarpets(carpets: List<CarpetDraft>): List<RegisteredCarpetGroup> {
    if (carpets.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<String, MutableList<Int>>()
    carpets.forEachIndexed { index, draft ->
        val key = "${draft.carpetType}|${draft.lengthText}|${draft.widthText}|${draft.unitPrice}"
        grouped.getOrPut(key) { mutableListOf() }.add(index)
    }
    return grouped.map { (key, idxs) ->
        val first = carpets[idxs.first()]
        val areaSum = Math.round(idxs.sumOf { carpets[it].area } * 100.0) / 100.0
        val priceSum = idxs.sumOf { carpets[it].totalPrice }
        RegisteredCarpetGroup(
            key = key,
            sample = first,
            indices = idxs,
            count = idxs.size,
            totalArea = areaSum,
            totalPrice = priceSum
        )
    }
}

@Composable
internal fun CarpetTypeQuickCard(
    index: Int,
    carpetType: String,
    ratePerMeter: Long,
    selection: PendingCarpetTypeSelection,
    backgroundColor: Color,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onSelectPreset: (Int) -> Unit,
    onConfirm: () -> Unit
) {
    val isSelected = selection.count > 0
    val selectedPreset = carpetSizePresets.getOrElse(selection.presetIndex) { carpetSizePresets.first() }
    val previewArea = run {
        val len = FarsiUtils.toEnglishDigits(selectedPreset.lengthText).toDoubleOrNull() ?: 0.0
        val wid = FarsiUtils.toEnglishDigits(selectedPreset.widthText).toDoubleOrNull() ?: 0.0
        Math.round(len * wid * 100.0) / 100.0
    }
    val borderColor = if (isSelected) CleanGreenPrimary.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outlineVariant
    val cardBg = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
    } else {
        backgroundColor
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // ردیف اصلی کارت: ناحیه نام/تعداد برای افزودن با هر لمس مجزا از دکمه‌های کاهش و ثبت جلو کارت است
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(onClick = onIncrement)
                        .padding(start = 10.dp, end = if (isSelected) 4.dp else 10.dp)
                        .testTag("carpet_type_card_$index"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isSelected) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = CleanGreenPrimary
                        ) {
                            Text(
                                text = "×${FarsiUtils.toFarsiDigits(selection.count.toString())}",
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                tint = CleanGreenPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = carpetType,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isSelected) {
                                "${FarsiUtils.formatPrice(ratePerMeter)}/متر • ${selectedPreset.label} (${FarsiUtils.formatArea(previewArea * selection.count)})"
                            } else {
                                "${FarsiUtils.formatPrice(ratePerMeter)} در هر متر مربع"
                            },
                            fontSize = 10.sp,
                            color = if (isSelected) CleanGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isSelected) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "افزودن $carpetType",
                                tint = CleanGreenPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (isSelected) {
                    IconButton(
                        onClick = onDecrement,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("carpet_type_dec_$index")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "کاهش تعداد $carpetType",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onConfirm,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("carpet_type_confirm_$index")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CleanGreenPrimary)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "ثبت $carpetType",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // انتخاب سریع متراژ داخل همان کارت جمع‌وجور پس از لمس اول
            AnimatedVisibility(
                visible = isSelected,
                enter = expandVertically(animationSpec = tween(durationMillis = 180)) + fadeIn(tween(durationMillis = 150)),
                exit = shrinkVertically(animationSpec = tween(durationMillis = 150)) + fadeOut(tween(durationMillis = 120))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        carpetSizePresets.forEachIndexed { presetIndex, preset ->
                            val chipSelected = presetIndex == selection.presetIndex
                            Surface(
                                onClick = { onSelectPreset(presetIndex) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (chipSelected) CleanOrangeAccent else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (chipSelected) CleanOrangeAccent else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("carpet_type_preset_${index}_$presetIndex")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = preset.label,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (chipSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (chipSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@Composable
internal fun RegisteredCarpetGroupRow(
    index: Int,
    group: RegisteredCarpetGroup,
    backgroundColor: Color,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onRemoveAll: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("registered_carpet_group_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "${FarsiUtils.toFarsiDigits(group.count.toString())}×",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }

            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    text = group.sample.carpetType,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${FarsiUtils.toFarsiDigits("${group.sample.lengthText}×${group.sample.widthText}")} • ${FarsiUtils.formatArea(group.totalArea)} • ${FarsiUtils.formatPrice(group.totalPrice)}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onDecrement,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("registered_group_dec_$index")
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "کم کردن یک تخته ${group.sample.carpetType}",
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onIncrement,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("registered_group_inc_$index")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "افزودن یک تخته ${group.sample.carpetType}",
                    tint = CleanGreenPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onRemoveAll,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("registered_group_remove_$index")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "حذف ${group.sample.carpetType}",
                    tint = CleanRedError,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
