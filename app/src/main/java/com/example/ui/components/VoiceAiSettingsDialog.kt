package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.PersianSpeechRecognizerManager
import com.example.ai.VoiceAiPreferences
import com.example.ai.VoiceEngineMode
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanGreenPrimaryDark
import com.example.ui.theme.CleanGreenPrimaryLight
import com.example.ui.theme.CleanWarningBg
import com.example.ui.theme.CleanWarningText
import com.example.ui.theme.HeaderSubtitleColor
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.ModernHeaderGradient
import com.example.ui.theme.PurpleSolidPrimary

@Composable
fun VoiceAiSettingsDialog(
    currentMode: VoiceEngineMode,
    currentBaseUrl: String,
    currentApiKey: String,
    currentChatModel: String,
    currentAudioModel: String,
    isTestingConnection: Boolean,
    testResult: String?,
    onClearTestResult: () -> Unit,
    onTestGateway: (baseUrl: String, apiKey: String) -> Unit,
    onSave: (
        mode: VoiceEngineMode,
        baseUrl: String,
        apiKey: String,
        chatModel: String,
        audioModel: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val modalBg = if (isDark) Color(0xFF190E33) else Color(0xFFFAF7FF)
    val sectionBg = if (isDark) Color(0xFF231546) else Color.White

    var selectedMode by remember(currentMode) { mutableStateOf(currentMode) }
    var baseUrl by remember(currentBaseUrl) { mutableStateOf(currentBaseUrl) }
    var apiKey by remember(currentApiKey) { mutableStateOf(currentApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var chatModel by remember(currentChatModel) {
        mutableStateOf(currentChatModel.ifBlank { VoiceAiPreferences.DEFAULT_CHAT_MODEL })
    }
    var audioModel by remember(currentAudioModel) {
        mutableStateOf(currentAudioModel.ifBlank { VoiceAiPreferences.DEFAULT_AUDIO_MODEL })
    }

    val speechCaps = remember(context) { PersianSpeechRecognizerManager.checkCapabilities(context) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = modalBg,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.2.dp, PurpleSolidPrimary.copy(alpha = 0.45f)),
            tonalElevation = 10.dp,
            shadowElevation = 18.dp,
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .fillMaxWidth(0.94f)
                .widthIn(max = 580.dp)
                .heightIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ModernHeaderGradient)
                ) {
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
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Tune, contentDescription = null, tint = Color.White)
                                }
                            }
                            Column {
                                Text(
                                    text = "تنظیمات هوش مصنوعی و تشخیص صدا",
                                    color = Color.White,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "بهینه‌شده برای ایران (آفلاین و بدون فیلترشکن)",
                                    color = HeaderSubtitleColor,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "بستن تنظیمات صوتی", tint = Color.White)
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
                    // Speech & Gboard capability indicator
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (speechCaps.anyAvailable || speechCaps.gboardInstalled) CleanGreenPrimaryLight else CleanWarningBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (speechCaps.googleRecognitionComponent != null || speechCaps.gboardInstalled) {
                                    Icons.Default.RecordVoiceOver
                                } else {
                                    Icons.Default.OfflineBolt
                                },
                                contentDescription = null,
                                tint = if (speechCaps.anyAvailable || speechCaps.gboardInstalled) CleanGreenPrimary else CleanWarningText
                            )
                            Text(
                                text = when {
                                    speechCaps.gboardInstalled && (speechCaps.googleRecognitionComponent != null || speechCaps.googleSpeechPopupAvailable) ->
                                        "موتور گفتار گوگل و کیبورد Gboard روی این گوشی شناسایی شد؛ می‌توانید مستقیماً با فناوری گوگل صحبت کنید تا موتور فارسی برنامه به‌صورت آفلاین سفارش را تفکیک کند."
                                    speechCaps.gboardInstalled ->
                                        "کیبورد Gboard روی گوشی شما فعال است؛ در بخش «کیبورد Gboard» با آیکون میکروفون صحبت کنید تا بلافاصله به سفارش تبدیل شود."
                                    speechCaps.anyAvailable ->
                                        "تشخیص گفتار سیستم فعال است و با موتور تحلیل آفلاین فارسی بدون نیاز به فیلترشکن کار می‌کند."
                                    else ->
                                        "سرویس گفتار بومی روی این گوشی یافت نشد؛ می‌توانید متن سفارش را وارد کنید تا موتور آفلاین برنامه بلافاصله آن را تحلیل کند."
                                },
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = if (speechCaps.anyAvailable || speechCaps.gboardInstalled) CleanGreenPrimaryDark else CleanWarningText
                            )
                        }
                    }

                    // Mode picker
                    Text(
                        text = "انتخاب حالت موتور هوشمند",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    VoiceEngineMode.entries.forEach { mode ->
                        val isSelected = selectedMode == mode
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = sectionBg,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) PurpleSolidPrimary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedMode = mode }
                                .testTag("voice_mode_${mode.storageKey}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selectedMode = mode }
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = mode.title,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = mode.description,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Optional Iran cloud gateway configuration
                    AnimatedVisibility(
                        visible = selectedMode == VoiceEngineMode.OFFLINE_FIRST ||
                            selectedMode == VoiceEngineMode.IRAN_CLOUD_GATEWAY
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = sectionBg,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = CleanGreenPrimary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (selectedMode == VoiceEngineMode.OFFLINE_FIRST) {
                                            "درگاه بدون فیلترشکن (اختیاری — در صورت خالی بودن کاملاً آفلاین کار می‌کند)"
                                        } else {
                                            "تنظیمات درگاه ابری بدون فیلترشکن"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    VoiceAiPreferences.IRAN_PRESETS.forEach { preset ->
                                        val isCurrent = baseUrl.equals(preset.baseUrl, ignoreCase = true) && preset.baseUrl.isNotBlank()
                                        FilterChip(
                                            selected = isCurrent,
                                            onClick = {
                                                onClearTestResult()
                                                if (preset.baseUrl.isNotBlank()) {
                                                    baseUrl = preset.baseUrl
                                                    chatModel = preset.chatModel
                                                    audioModel = preset.audioModel
                                                }
                                            },
                                            label = { Text(preset.name, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = baseUrl,
                                    onValueChange = {
                                        onClearTestResult()
                                        baseUrl = it
                                    },
                                    label = { Text("آدرس پایه API (Base URL)") },
                                    placeholder = { Text("https://api.avalai.ir/v1", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = {
                                        onClearTestResult()
                                        apiKey = it
                                    },
                                    label = { Text("کلید API (رمزنگاری امن روی گوشی)") },
                                    singleLine = true,
                                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showApiKey = !showApiKey }) {
                                            Icon(
                                                imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = if (showApiKey) "مخفی کردن کلید" else "نمایش کلید"
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = chatModel,
                                        onValueChange = { chatModel = it },
                                        label = { Text("مدل تحلیل") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = audioModel,
                                        onValueChange = { audioModel = it },
                                        label = { Text("مدل تبدیل صوت") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                GlassSecondaryButton(
                                    onClick = { onTestGateway(baseUrl, apiKey) },
                                    enabled = !isTestingConnection && baseUrl.isNotBlank() && apiKey.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (isTestingConnection) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("در حال بررسی اتصال...", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("تست اتصال بدون فیلترشکن", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (!testResult.isNullOrBlank()) {
                                    Text(
                                        text = testResult,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (testResult.contains("موفق")) CleanGreenPrimary else CleanWarningText
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassSecondaryButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("بستن", fontWeight = FontWeight.Bold)
                    }
                    GlassOrangeButton(
                        onClick = {
                            onSave(selectedMode, baseUrl, apiKey, chatModel, audioModel)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.7f)
                            .height(48.dp)
                            .testTag("save_voice_ai_settings_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ذخیره تنظیمات", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
