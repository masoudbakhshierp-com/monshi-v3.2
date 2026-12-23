package com.example.ui.components

import android.app.Activity
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.PersianSpeechRecognizerManager
import com.example.ai.VoiceEngineMode
import com.example.ai.VoiceOrderUiState
import com.example.ui.theme.CleanRedContainer
import com.example.ui.theme.CleanRedError
import com.example.ui.theme.CleanWarningBg
import com.example.ui.theme.CleanWarningText
import com.example.ui.theme.HeaderSubtitleColor
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.ModernHeaderGradient
import com.example.ui.theme.PurpleSolidBright
import com.example.ui.theme.PurpleSolidPrimary
import com.example.ui.theme.SemanticOnlineGreen
import kotlinx.coroutines.delay

@Composable
fun VoiceOrderAssistantDialog(
    uiState: VoiceOrderUiState,
    engineMode: VoiceEngineMode = VoiceEngineMode.OFFLINE_FIRST,
    hasCustomGatewayConfigured: Boolean = false,
    onAnalyzeAudio: (ByteArray) -> Unit = {},
    onAnalyzeText: (String) -> Unit,
    onOpenVoiceSettings: () -> Unit = {},
    onResetError: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDark = LocalIsDarkTheme.current

    val modalBg = MaterialTheme.colorScheme.surface
    val borderCol = MaterialTheme.colorScheme.outline
    val gboardFieldFocusRequester = remember { FocusRequester() }

    var speechCapabilities by remember(context) {
        mutableStateOf(PersianSpeechRecognizerManager.checkCapabilities(context))
    }
    var transcript by remember { mutableStateOf("") }
    var localNotice by remember { mutableStateOf<String?>(null) }

    fun mergeTranscriptWithSnapshot(base: String, dictation: String): String {
        val cleanBase = base.trim()
        val cleanDictation = dictation.trim()
        return when {
            cleanBase.isBlank() -> cleanDictation
            cleanDictation.isBlank() -> cleanBase
            else -> "$cleanBase، $cleanDictation"
        }
    }

    // پنجره مستقیم تایپ صوتی گوگل با وقفه طولانی‌تر (~۴.۵ ثانیه)
    val directVoiceTypingLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val recognized = matches?.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
            if (recognized.isNotBlank()) {
                localNotice = null
                onResetError()
                transcript = mergeTranscriptWithSnapshot(transcript, recognized)
            }
        }
    }

    fun launchGooglePopupOrKeyboardFallback(caps: com.example.ai.SpeechCapabilities = PersianSpeechRecognizerManager.checkCapabilities(context)) {
        speechCapabilities = caps
        if (caps.googleSpeechPopupAvailable) {
            val intent = PersianSpeechRecognizerManager.createGoogleSpeechPopupIntent(
                preferOffline = engineMode == VoiceEngineMode.STRICT_OFFLINE
            )
            val launched = runCatching {
                directVoiceTypingLauncher.launch(intent)
                true
            }.getOrDefault(false)
            if (launched) return
        }

        // پشتیبان مستقیم: باز کردن کیبورد Gboard یا پنجره انتخاب کیبورد روی کادر متن
        runCatching { gboardFieldFocusRequester.requestFocus() }
        if (caps.gboardActive) {
            keyboardController?.show()
            localNotice = "کیبورد Gboard باز شد؛ آیکون میکروفون بالای کیبورد را بزنید."
        } else {
            PersianSpeechRecognizerManager.openInputMethodPicker(context)
            localNotice = "برای تایپ صوتی، کیبورد Gboard را انتخاب کنید."
        }
    }

    fun activateDirectVoiceTyping() {
        localNotice = null
        onResetError()
        val caps = PersianSpeechRecognizerManager.checkCapabilities(context)
        launchGooglePopupOrKeyboardFallback(caps)
    }

    // فوکوس خودکار روی کادر متن و باز کردن فوری کیبورد Gboard هنگام باز شدن دیالوگ
    LaunchedEffect(Unit) {
        delay(120L)
        runCatching { gboardFieldFocusRequester.requestFocus() }
        keyboardController?.show()
    }

    Dialog(
        onDismissRequest = {
            if (uiState !is VoiceOrderUiState.Analyzing) {
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = modalBg,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.2.dp, borderCol),
            tonalElevation = 10.dp,
            shadowElevation = 18.dp,
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 660.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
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
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "ثبت سفارش با تایپ صوتی",
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "تایپ صوتی سریع با Gboard",
                                    color = HeaderSubtitleColor,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    keyboardController?.hide()
                                    onOpenVoiceSettings()
                                },
                                enabled = uiState !is VoiceOrderUiState.Analyzing,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("voice_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "تنظیمات تحلیل هوشمند",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (uiState !is VoiceOrderUiState.Analyzing) {
                                        keyboardController?.hide()
                                        onDismiss()
                                    }
                                },
                                enabled = uiState !is VoiceOrderUiState.Analyzing,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "بستن دستیار صوتی",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val errorMsg = (uiState as? VoiceOrderUiState.Error)?.message
                    if (!errorMsg.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CleanRedContainer,
                            border = BorderStroke(1.dp, CleanRedError.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CleanRedError)
                                Text(
                                    text = errorMsg,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CleanRedError,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = uiState is VoiceOrderUiState.Analyzing,
                        label = "voiceGboardContent"
                    ) { isAnalyzing ->
                        if (isAnalyzing) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = PurpleSolidPrimary,
                                    strokeWidth = 3.5.dp,
                                    modifier = Modifier.size(54.dp)
                                )
                                Text(
                                    text = (uiState as? VoiceOrderUiState.Analyzing)?.statusLabel
                                        ?: "در حال استخراج اطلاعات سفارش...",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "مشخصات مشتری، آدرس و اقلام فرش به‌صورت خودکار در فرم سفارش قرار می‌گیرند.",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // نوار وضعیت ساده Gboard + دسترسی سریع تغییر کیبورد
                                val gboardReady = speechCapabilities.gboardActive
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (gboardReady) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        CleanWarningBg
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (gboardReady) {
                                            MaterialTheme.colorScheme.outlineVariant
                                        } else {
                                            CleanWarningText.copy(alpha = 0.35f)
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(if (gboardReady) SemanticOnlineGreen else CleanWarningText)
                                            )
                                            Text(
                                                text = localNotice ?: if (gboardReady) {
                                                    "میکروفون زیر را بزنید یا با میکروفون Gboard بگویید"
                                                } else {
                                                    "کیبورد Gboard فعال نیست؛ برای تایپ صوتی انتخابش کنید"
                                                },
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (gboardReady) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    CleanWarningText
                                                }
                                            )
                                        }

                                        Spacer(Modifier.width(8.dp))

                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (gboardReady) {
                                                PurpleSolidPrimary.copy(alpha = if (isDark) 0.28f else 0.12f)
                                            } else {
                                                CleanWarningText.copy(alpha = 0.16f)
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    if (gboardReady) {
                                                        runCatching { gboardFieldFocusRequester.requestFocus() }
                                                        keyboardController?.show()
                                                    } else {
                                                        PersianSpeechRecognizerManager.openInputMethodPicker(context)
                                                        speechCapabilities = PersianSpeechRecognizerManager.checkCapabilities(context)
                                                    }
                                                }
                                                .testTag("gboard_quick_action_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Keyboard,
                                                    contentDescription = null,
                                                    tint = if (gboardReady) MaterialTheme.colorScheme.primary else CleanWarningText,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = if (gboardReady) "کیبورد" else "انتخاب",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (gboardReady) MaterialTheme.colorScheme.primary else CleanWarningText
                                                )
                                            }
                                        }
                                    }
                                }

                                // آیکون میکروفون مستقیم برای فعال‌سازی فوری تایپ صوتی گوگل با وقفه طولانی‌تر
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        onClick = { activateDirectVoiceTyping() },
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        shadowElevation = 8.dp,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .testTag("voice_direct_mic_button")
                                    ) {
                                        Box(
                                            modifier = Modifier.background(
                                                Brush.linearGradient(
                                                    listOf(PurpleSolidPrimary, PurpleSolidBright)
                                                )
                                            ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Mic,
                                                contentDescription = "فعال‌سازی مستقیم تایپ صوتی",
                                                tint = Color.White,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "لمس میکروفون برای تایپ صوتی (وقفه حدود ۴.۵ ثانیه)",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                // کادر جادار دریافت متن سفارش
                                OutlinedTextField(
                                    value = transcript,
                                    onValueChange = {
                                        if (uiState is VoiceOrderUiState.Error) onResetError()
                                        localNotice = null
                                        transcript = it
                                    },
                                    label = { Text("متن سفارش") },
                                    placeholder = {
                                        Text(
                                            text = "مثال: خانم کریمی ۰۹۱۲۳۴۵۶۷۸۹ ستارخان کوچه سوم، دوتا ۱۲ متری اعلاشویی، بیعانه ۵۰۰ تومن کارتخوان، تحویل پس‌فردا",
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp
                                        )
                                    },
                                    trailingIcon = if (transcript.isNotBlank()) {
                                        {
                                            IconButton(
                                                onClick = {
                                                    transcript = ""
                                                    localNotice = null
                                                    if (uiState is VoiceOrderUiState.Error) onResetError()
                                                },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteSweep,
                                                    contentDescription = "پاک کردن متن"
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    minLines = 3,
                                    maxLines = 6,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(gboardFieldFocusRequester)
                                        .testTag("voice_text_input")
                                )
                            }
                        }
                    }
                }

                // Bottom Action Bar
                if (uiState !is VoiceOrderUiState.Analyzing) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassSecondaryButton(
                            onClick = {
                                keyboardController?.hide()
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("انصراف", fontWeight = FontWeight.Bold)
                        }

                        GlassOrangeButton(
                            onClick = {
                                keyboardController?.hide()
                                onAnalyzeText(transcript.trim())
                            },
                            enabled = transcript.trim().length >= 3,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.8f)
                                .height(48.dp)
                                .testTag("voice_analyze_text_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "تحلیل و تکمیل فرم",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
