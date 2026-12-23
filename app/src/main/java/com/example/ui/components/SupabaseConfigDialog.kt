package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*

@Composable
fun SupabaseConfigDialog(
    initialPanelUrl: String,
    currentSupabaseHost: String = "",
    isConnecting: Boolean,
    testResult: String?,
    onDismiss: () -> Unit,
    onTestPanelConnection: (panelUrl: String) -> Unit,
    onConnectAndSavePanel: (panelUrl: String) -> Unit
) {
    var panelUrlText by remember(initialPanelUrl) {
        mutableStateOf(initialPanelUrl)
    }
    val clipboardManager = LocalClipboardManager.current

    Dialog(
        onDismissRequest = { if (!isConnecting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = DarkSurfaceElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, GlassCardBorderColor),
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .wrapContentHeight()
                .padding(vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CleanGreenPrimaryLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Language,
                                contentDescription = null,
                                tint = CleanGreenPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column {
                            Text(
                                text = "اتصال به پنل مدیریت",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CleanLightOnSurface
                            )
                            Text(
                                text = "واردکردن آدرس وب پنل راه‌اندازی‌شده",
                                fontSize = 11.sp,
                                color = CleanLightOnSurfaceMuted
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        enabled = !isConnecting,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_supabase_config_button")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "بستن تنظیمات",
                            tint = CleanLightOnSurfaceMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = CleanLightOutline)
                Spacer(modifier = Modifier.height(14.dp))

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
                            text = "آدرس HTTPS پنل مدیریت را وارد کنید.",
                            fontSize = 11.5.sp,
                            color = CleanGreenPrimaryDark
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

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
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(14.dp), tint = CleanGreenPrimary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("چسباندن", fontSize = 11.sp, color = CleanGreenPrimary)
                        }
                    }

                    OutlinedTextField(
                        value = panelUrlText,
                        onValueChange = { panelUrlText = it },
                        placeholder = { Text("https://panel.example.com", fontSize = 13.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Link, contentDescription = null, tint = CleanGreenPrimary, modifier = Modifier.size(20.dp))
                        },
                        trailingIcon = {
                            if (panelUrlText.isNotBlank() && !isConnecting) {
                                IconButton(onClick = { panelUrlText = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "پاک کردن آدرس", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        enabled = !isConnecting,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = RoundedCornerShape(14.dp),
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

                Spacer(modifier = Modifier.height(14.dp))

                GlassSecondaryButton(
                    onClick = { onTestPanelConnection(panelUrlText.trim()) },
                    enabled = panelUrlText.trim().isNotEmpty() && !isConnecting,
                    warmAccent = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("test_panel_connection_button")
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            color = CleanGreenPrimary,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("در حال بررسی و دریافت اطلاعات پنل...", fontSize = 12.sp)
                    } else {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تست اتصال به پنل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (!testResult.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val isSuccess = !testResult.contains("❌") && !testResult.contains("خطا") && !testResult.contains("نامعتبر") && !testResult.contains("یافت نشد")
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSuccess) CleanGreenPrimaryLight else CleanRedContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isSuccess) CleanGreenPrimary.copy(alpha = 0.3f) else CleanRedError.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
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
                                text = testResult,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSuccess) CleanGreenPrimaryDark else CleanRedError
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(color = CleanLightOutline)
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassSecondaryButton(
                        onClick = onDismiss,
                        enabled = !isConnecting,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(
                            text = "انصراف",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    GlassOrangeButton(
                        onClick = { onConnectAndSavePanel(panelUrlText.trim()) },
                        enabled = panelUrlText.trim().isNotEmpty() && !isConnecting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(2f)
                            .height(48.dp)
                            .testTag("save_panel_url_button")
                    ) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "اتصال و ذخیره",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
