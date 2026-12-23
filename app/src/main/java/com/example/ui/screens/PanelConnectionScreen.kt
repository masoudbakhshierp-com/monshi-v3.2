package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassOrangeButton
import com.example.ui.theme.*

@Composable
fun PanelConnectionScreen(
    initialPanelUrl: String,
    currentSupabaseHost: String = "",
    isServerConfigured: Boolean,
    isConnecting: Boolean,
    testResult: String?,
    canNavigateBack: Boolean,
    onBackToLogin: () -> Unit,
    onTestPanelConnection: (panelUrl: String) -> Unit,
    onConnectAndSavePanel: (panelUrl: String) -> Unit
) {
    var panelUrlText by remember(initialPanelUrl) {
        mutableStateOf(initialPanelUrl)
    }
    val clipboardManager = LocalClipboardManager.current

    BackHandler(enabled = canNavigateBack && !isConnecting) {
        onBackToLogin()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ModernAppBackgroundGradient)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("panel_connection_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Top Step Header Bar (non-floating full-screen navigation)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canNavigateBack) {
                    TextButton(
                        onClick = onBackToLogin,
                        enabled = !isConnecting,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("back_to_login_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "بازگشت به صفحه ورود",
                            tint = CleanLightOnSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "بازگشت به ورود",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CleanLightOnSurface
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = GlassOrangeMid.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, GlassOrangeStart.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "مرحله ۱ از ۲ • اتصال به سرور",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GlassOrangeStart,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                if (isServerConfigured && currentSupabaseHost.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SemanticOnlineGreen.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, SemanticOnlineGreen.copy(alpha = 0.4f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = SemanticOnlineGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "متصل",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = SemanticOnlineGreen
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Brand Hero Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 6.dp,
                color = DarkSurfaceBase,
                border = BorderStroke(1.dp, CleanLightOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                ) {
                    AsyncImage(
                        model = R.drawable.yas_electric_banner_1787716844702,
                        contentDescription = "بنر گروه مهندسی یاس الکتریک",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 7.5f),
                        contentScale = ContentScale.Crop
                    )

                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x262E1065),
                                        Color(0x803B0764),
                                        Color(0xEB140829)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = GlassOrangeMid,
                                border = BorderStroke(0.8.dp, GlassOrangeBorderLight.copy(alpha = 0.7f))
                            ) {
                                Text(
                                    text = "نسخه مدیریت",
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                                )
                            }
                            Text(
                                text = "گروه مهندسی یاس الکتریک",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "راه‌اندازی اولیه اتصال به پنل وب مدیریت کارخانه",
                            color = HeaderSubtitleColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Main Full-Page Connection Card
            GlassCard(
                shape = RoundedCornerShape(24.dp),
                elevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CleanGreenPrimaryLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Language,
                                contentDescription = null,
                                tint = CleanGreenPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "اتصال به پنل مدیریت",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CleanLightOnSurface
                            )
                            Text(
                                text = "پس از تایید اتصال صحیح، وارد صفحه ورود مدیر می‌شوید",
                                fontSize = 11.5.sp,
                                color = CleanLightOnSurfaceMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CleanGreenPrimaryLight.copy(alpha = 0.50f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, CleanGreenAccent.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = CleanGreenPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "آدرس HTTPS پنل مدیریت کارخانه را وارد کنید.",
                                fontSize = 11.5.sp,
                                color = CleanGreenPrimaryDark
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "آدرس پنل (Panel URL)",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanLightOnSurface
                            )
                            TextButton(
                                onClick = {
                                    val clip = clipboardManager.getText()?.text
                                    if (!clip.isNullOrBlank()) {
                                        panelUrlText = clip.trim()
                                    }
                                },
                                enabled = !isConnecting,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Default.ContentPaste,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = CleanGreenPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("چسباندن", fontSize = 11.sp, color = CleanGreenPrimary)
                            }
                        }

                        OutlinedTextField(
                            value = panelUrlText,
                            onValueChange = { panelUrlText = it },
                            placeholder = { Text("https://panel.example.com", fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Link,
                                    contentDescription = null,
                                    tint = CleanGreenPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                if (panelUrlText.isNotBlank() && !isConnecting) {
                                    IconButton(onClick = { panelUrlText = "" }) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "پاک کردن آدرس",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            enabled = !isConnecting,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (panelUrlText.trim().isNotEmpty() && !isConnecting) {
                                        onConnectAndSavePanel(panelUrlText.trim())
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            textStyle = LocalTextStyle.current.copy(
                                fontSize = 14.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CleanGreenPrimary,
                                unfocusedBorderColor = CleanLightOutline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("panel_url_input")
                        )
                    }

                    AnimatedVisibility(
                        visible = !testResult.isNullOrBlank(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val msg = testResult.orEmpty()
                        val isSuccess = !msg.contains("❌") &&
                            !msg.contains("خطا") &&
                            !msg.contains("نامعتبر") &&
                            !msg.contains("یافت نشد")
                        Column {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSuccess) CleanGreenPrimaryLight else CleanRedContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSuccess) CleanGreenPrimary.copy(alpha = 0.35f) else CleanRedError.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("panel_connection_result_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (isSuccess) CleanGreenPrimary else CleanRedError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = msg,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSuccess) CleanGreenPrimaryDark else CleanRedError
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    GlassOrangeButton(
                        onClick = { onConnectAndSavePanel(panelUrlText.trim()) },
                        enabled = panelUrlText.trim().isNotEmpty() && !isConnecting,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_panel_url_button")
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "در حال اتصال به پنل...",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "اتصال و ورود به صفحه لاگین",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Footer
            GlassCard(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "طراحی و پشتیبانی: گروه مهندسی یاس الکتریک",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CleanGreenPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "📧 yas.electrical.co@gmail.com  |  📞 ۰۹۰۱۱۹۹۰۰۱۴",
                        fontSize = 11.sp,
                        color = CleanLightOnSurfaceMuted,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
