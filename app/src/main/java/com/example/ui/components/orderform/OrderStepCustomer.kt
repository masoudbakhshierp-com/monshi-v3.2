package com.example.ui.components.orderform

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.VoiceOrderPrefill
import com.example.call.CustomerCallCache
import com.example.data.model.Customer
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.UnifiedStatusPill
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanGreenPrimaryDark
import com.example.ui.theme.CleanGreenPrimaryLight
import com.example.ui.theme.CleanOrangeAccent
import com.example.ui.theme.CleanWarningBg
import com.example.ui.theme.CleanWarningText
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.PurpleSolidPrimary
import com.example.utils.CallLogHelper
import com.example.utils.FarsiUtils

@Composable
internal fun OrderStepCustomer(
    isEditMode: Boolean,
    prefillVoice: VoiceOrderPrefill?,
    onRetakeVoiceOrder: (() -> Unit)?,
    customers: List<Customer>,
    customerName: String,
    customerPhone: String,
    customerAddress: String,
    subscriptionCode: String,
    attemptedAdvance: Boolean,
    callLogPermissionDenied: Boolean,
    onCustomerNameChange: (String) -> Unit,
    onCustomerPhoneChange: (String) -> Unit,
    onCustomerAddressChange: (String) -> Unit,
    onSelectExistingCustomer: (Customer) -> Unit,
    onIncomingCallsClick: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    var showCustomerPicker by remember { mutableStateOf(false) }
    var customerSearch by remember { mutableStateOf("") }

    val phoneMatchedCustomer = remember(customerPhone, customers) {
        val clean = FarsiUtils.toEnglishDigits(customerPhone).filter { it.isDigit() }
        if (clean.length < 10) null
        else customers.firstOrNull { CustomerCallCache.phonesMatch(it.phone, customerPhone) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isEditMode && prefillVoice != null) {
            VoiceOrderReviewBanner(
                prefillVoice = prefillVoice,
                isDark = isDark,
                onRetakeVoiceOrder = onRetakeVoiceOrder
            )
        }

        // ردیف دسترسی سریع به اطلاعات مشتری (مشترکین قبلی + تماس ورودی)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (customers.isNotEmpty()) {
                Surface(
                    onClick = { showCustomerPicker = !showCustomerPicker },
                    shape = RoundedCornerShape(14.dp),
                    color = if (showCustomerPicker) {
                        MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.25f else 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (showCustomerPicker) PurpleSolidPrimary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("crm_lookup_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contacts,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "مشترکین (${FarsiUtils.toFarsiDigits(customers.size.toString())})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = if (showCustomerPicker) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            GlassSecondaryButton(
                onClick = onIncomingCallsClick,
                warmAccent = true,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("pick_incoming_call_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.PhoneCallback,
                    contentDescription = "انتخاب از تماس‌های ورودی",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "از تماس ورودی",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        AnimatedVisibility(visible = showCustomerPicker) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, PurpleSolidPrimary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customerSearch,
                        onValueChange = { customerSearch = it },
                        placeholder = { Text("جستجوی نام، موبایل یا کد اشتراک...", fontSize = 11.5.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val q = FarsiUtils.toEnglishDigits(customerSearch.trim().lowercase())
                        .replace('ي', 'ی')
                        .replace('ك', 'ک')
                        .replace('ة', 'ه')
                    val filteredCust = customers.filter {
                        if (q.isBlank()) return@filter true
                        fun norm(s: String) = FarsiUtils.toEnglishDigits(s.lowercase())
                            .replace('ي', 'ی')
                            .replace('ك', 'ک')
                            .replace('ة', 'ه')
                        norm(it.name).contains(q) ||
                            FarsiUtils.toEnglishDigits(it.phone).contains(q) ||
                            norm(it.subscriptionCode).contains(q) ||
                            norm(it.address).contains(q)
                    }.take(6)

                    if (filteredCust.isEmpty()) {
                        Text(
                            text = "مشترکی با این مشخصات یافت نشد.",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(6.dp)
                        )
                    } else {
                        filteredCust.forEach { cust ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelectExistingCustomer(cust)
                                        showCustomerPicker = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cust.name, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                        Text(
                                            "${FarsiUtils.toFarsiDigits(cust.phone)} • ${cust.address}",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (cust.subscriptionCode.isNotBlank()) {
                                        Text(
                                            cust.subscriptionCode,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (callLogPermissionDenied) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CleanWarningBg,
                border = BorderStroke(1.dp, CleanOrangeAccent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "برای نمایش تماس‌های ورودی، دسترسی تاریخچه تماس را تأیید کنید.",
                        fontSize = 11.sp,
                        color = CleanWarningText,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("تنظیمات", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CleanGreenPrimary)
                    }
                }
            }
        }

        // کارت فرم مشخصات مشتری
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "مشخصات تماس و نشانی",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    if (subscriptionCode.isNotBlank()) {
                        UnifiedStatusPill(
                            text = "اشتراک ${FarsiUtils.toFarsiDigits(subscriptionCode)}",
                            backgroundColor = CleanGreenPrimaryLight,
                            contentColor = CleanGreenPrimaryDark
                        )
                    }
                }

                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { raw -> onCustomerPhoneChange(CallLogHelper.normalizeLivePhoneInput(raw)) },
                    label = { Text("شماره تماس مشتری *") },
                    placeholder = { Text("0912...") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Phone,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = if (customerPhone.isNotBlank()) {
                        {
                            IconButton(
                                onClick = { onCustomerPhoneChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "پاک کردن شماره", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    isError = attemptedAdvance && customerPhone.isBlank(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Next
                    ),
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("order_customer_phone_input")
                )

                // پیشنهاد هوشمند جایگذاری اطلاعات در صورت تطابق شماره با مشترک قبلی
                if (phoneMatchedCustomer != null && customerName.isBlank()) {
                    Surface(
                        onClick = { onSelectExistingCustomer(phoneMatchedCustomer) },
                        shape = RoundedCornerShape(12.dp),
                        color = CleanGreenPrimaryLight,
                        border = BorderStroke(1.dp, CleanGreenPrimary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "مشترک یافت شد: ${phoneMatchedCustomer.name}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanGreenPrimaryDark,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "جایگذاری",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CleanGreenPrimary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customerName,
                    onValueChange = onCustomerNameChange,
                    label = { Text("نام و نام خانوادگی *") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    isError = attemptedAdvance && customerName.isBlank(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("order_customer_name_input")
                )

                OutlinedTextField(
                    value = customerAddress,
                    onValueChange = onCustomerAddressChange,
                    label = { Text("آدرس متنی (اختیاری • قابل تکمیل روی نقشه)") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = CleanOrangeAccent
                        )
                    },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("order_customer_address_input")
                )
            }
        }
    }
}

@Composable
private fun VoiceOrderReviewBanner(
    prefillVoice: VoiceOrderPrefill,
    isDark: Boolean,
    onRetakeVoiceOrder: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isDark) Color(0xFF28164F) else Color(0xFFF3E8FF),
        border = BorderStroke(1.dp, Color(0xFFA855F7).copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_order_review_banner")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFFA855F7),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "اطلاعات از متن صوتی استخراج شد",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDark) Color(0xFFE9D5FF) else Color(0xFF581C87)
                    )
                }
                if (onRetakeVoiceOrder != null) {
                    TextButton(
                        onClick = onRetakeVoiceOrder,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تغییر متن", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (prefillVoice.transcript.isNotBlank()) {
                Text(
                    text = "«${prefillVoice.transcript}»",
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (prefillVoice.warnings.isNotEmpty()) {
                prefillVoice.warnings.forEach { warn ->
                    Text(
                        text = "• $warn",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = CleanWarningText
                    )
                }
            }
        }
    }
}
