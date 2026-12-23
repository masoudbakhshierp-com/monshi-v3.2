package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
fun ManagerLoginScreen(
    initialEmail: String,
    panelUrl: String,
    supabaseHost: String = "",
    isServerConfigured: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    onSignIn: (email: String, password: String) -> Unit,
    onOpenPanelConnection: () -> Unit
) {
    var email by remember(initialEmail) { mutableStateOf(initialEmail.ifBlank { "admin@yaselectrical.ir" }) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ModernAppBackgroundGradient)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Luxury Brand Banner (Tap or Long-Press opens Full-Screen Panel Connection Screen)
            Surface(
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                color = DarkSurfaceBase,
                border = BorderStroke(1.dp, CleanLightOutline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onOpenPanelConnection() },
                            onLongPress = { onOpenPanelConnection() }
                        )
                    }
                    .testTag("login_brand_banner")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    AsyncImage(
                        model = R.drawable.yas_electric_banner_1787716844702,
                        contentDescription = "بنر گروه مهندسی یاس الکتریک",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f),
                        contentScale = ContentScale.Crop
                    )

                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x262E1065),
                                        Color(0x733B0764),
                                        Color(0xE6140829)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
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
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "گروه مهندسی یاس الکتریک",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "پنل همراه مدیر • ثبت سفارش، اعزام راننده و تسویه‌حساب",
                            color = HeaderSubtitleColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Server Config Status Strip
            Surface(
                onClick = { onOpenPanelConnection() },
                shape = RoundedCornerShape(14.dp),
                color = if (isServerConfigured) CleanGreenPrimaryLight.copy(alpha = 0.4f) else CleanWarningBg,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(
                    1.dp,
                    if (isServerConfigured) CleanGreenPrimary.copy(alpha = 0.45f) else CleanOrangeAccent.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("open_supabase_config_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isServerConfigured) Icons.Default.CloudDone else Icons.Default.SettingsEthernet,
                            contentDescription = null,
                            tint = if (isServerConfigured) CleanGreenPrimary else CleanOrangeAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isServerConfigured) {
                                    val displayUrl = panelUrl.removePrefix("https://").removePrefix("http://").ifBlank { "پنل متصل است" }
                                    "متصل به پنل: $displayUrl (تغییر آدرس)"
                                } else {
                                    "تنظیم و وارد کردن آدرس پنل مدیریت"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isServerConfigured) CleanGreenPrimaryDark else CleanWarningText
                            )
                            if (isServerConfigured && supabaseHost.isNotBlank()) {
                                Text(
                                    text = "پایگاه ابری: $supabaseHost",
                                    fontSize = 10.sp,
                                    color = CleanGreenPrimaryDark.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = "تنظیم آدرس پنل",
                        tint = if (isServerConfigured) CleanGreenPrimary else CleanOrangeAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Manager Auth Card
            GlassCard(
                shape = RoundedCornerShape(24.dp),
                elevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "ورود به پنل مدیریت کارخانه",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CleanLightOnSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "احراز هویت مدیر جهت ثبت سفارش و اعزام به اپلیکیشن راننده",
                        fontSize = 12.sp,
                        color = CleanLightOnSurfaceMuted,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("ایمیل سازمانی مدیر") },
                        placeholder = { Text("admin@yaselectrical.ir") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = CleanGreenPrimary) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CleanGreenPrimary,
                            focusedLabelColor = CleanGreenPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manager_email_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("رمز عبور سیستم") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = CleanGreenPrimary) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (passwordVisible) "مخفی‌کردن رمز" else "نمایش رمز"
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CleanGreenPrimary,
                            focusedLabelColor = CleanGreenPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manager_password_input")
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    GlassOrangeButton(
                        onClick = {
                            if (!isServerConfigured) {
                                onOpenPanelConnection()
                            } else {
                                onSignIn(email, password)
                            }
                        },
                        enabled = email.isNotBlank() && password.isNotBlank() && !isLoading,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("manager_login_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isServerConfigured) "ورود به سامانه مدیریت" else "اتصال به پنل و ورود",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CleanRedContainer
                        ) {
                            Text(
                                text = errorMessage,
                                color = CleanRedError,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
