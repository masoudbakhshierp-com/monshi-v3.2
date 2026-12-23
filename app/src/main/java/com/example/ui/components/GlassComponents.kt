package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

/**
 * دکمه شیشه‌ای نارنجی (Glassmorphic Orange CTA) با درخشش بالایی، حاشیه نورانی و کنتراست بالا در حالت تیره و روشن
 */
@Composable
fun GlassOrangeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    content: @Composable RowScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val fillBrush = if (enabled) {
        ModernPrimaryButtonGradient
    } else {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(Color(0x40FB923C), Color(0x33EA580C))
            } else {
                listOf(Color(0x66FB923C), Color(0x55EA580C))
            }
        )
    }
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFEDD5).copy(alpha = if (enabled) 0.85f else 0.30f),
            Color(0xFFFB923C).copy(alpha = if (enabled) 0.50f else 0.18f)
        )
    )
    val sheenBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (enabled) 0.30f else 0.10f),
            Color.White.copy(alpha = 0.04f),
            Color.Black.copy(alpha = if (enabled) 0.10f else 0.0f)
        )
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = Color.Transparent,
        contentColor = Color.White.copy(alpha = if (enabled) 1f else 0.62f),
        shadowElevation = if (enabled) 6.dp else 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(shape)
    ) {
        Box(
            modifier = Modifier
                .background(brush = fillBrush, shape = shape)
                .background(brush = sheenBrush, shape = shape)
                .border(width = 1.dp, brush = borderBrush, shape = shape)
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(
                LocalContentColor provides Color.White.copy(alpha = if (enabled) 1f else 0.62f)
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
}

/**
 * دکمه شیشه‌ای ثانویه (Frosted Glass Outline Button) با حاشیه ظریف بنفش یا نارنجی
 */
@Composable
fun GlassSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    warmAccent: Boolean = false,
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
    content: @Composable RowScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val fillBrush = if (warmAccent) {
        Brush.verticalGradient(
            colors = if (isDark) {
                listOf(Color(0x38FB923C), Color(0x22EA580C))
            } else {
                listOf(Color(0x38FB923C), Color(0x24F97316))
            }
        )
    } else {
        Brush.verticalGradient(
            colors = if (isDark) {
                listOf(Color.White.copy(alpha = 0.12f), Color(0x287C3AED))
            } else {
                listOf(Color.White.copy(alpha = 0.85f), Color(0xCCEFE6FF))
            }
        )
    }
    val borderColor = when {
        !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        warmAccent -> Color(0xFFFB923C).copy(alpha = if (isDark) 0.72f else 0.80f)
        isDark -> Color(0x6BC4B5FD)
        else -> Color(0x6B7C3AED)
    }
    val labelColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        warmAccent -> if (isDark) Color(0xFFFDBA74) else Color(0xFFC2410C)
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = Color.Transparent,
        contentColor = labelColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(shape)
    ) {
        Box(
            modifier = Modifier
                .background(brush = fillBrush, shape = shape)
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalContentColor provides labelColor) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
}

/**
 * دکمه شیشه‌ای قرمز برای عملیات حذف و خروج
 */
@Composable
fun GlassDangerButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    content: @Composable RowScope.() -> Unit
) {
    val fillBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xEBFA5252),
            Color(0xDDE11D48),
            Color(0xD9BE123C)
        )
    )
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFE4E6).copy(alpha = 0.78f),
            Color(0xFFFDA4AF).copy(alpha = 0.42f)
        )
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = Color.Transparent,
        contentColor = Color.White,
        shadowElevation = if (enabled) 5.dp else 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(shape)
    ) {
        Box(
            modifier = Modifier
                .background(brush = fillBrush, shape = shape)
                .border(width = 1.dp, brush = borderBrush, shape = shape)
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
}

/**
 * دکمه شناور شیشه‌ای نارنجی (Glassmorphic Orange Extended FAB)
 */
@Composable
fun GlassOrangeFab(
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    text: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFEDD5).copy(alpha = 0.90f),
            Color(0xFFFB923C).copy(alpha = 0.50f)
        )
    )
    val sheenBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.30f),
            Color.Transparent,
            Color.Black.copy(alpha = 0.10f)
        )
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = Color.Transparent,
        contentColor = Color.White,
        shadowElevation = 10.dp,
        modifier = modifier
            .heightIn(min = 54.dp)
            .clip(shape)
    ) {
        Box(
            modifier = Modifier
                .background(brush = ModernPrimaryButtonGradient, shape = shape)
                .background(brush = sheenBrush, shape = shape)
                .border(width = 1.1.dp, brush = borderBrush, shape = shape)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    icon()
                    Text(
                        text = text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * دکمه شناور فقط آیکون (+) با موشن جذاب، هاله تنفسی و واکنش فنری لمس
 */
@Composable
fun GlassAnimatedAddFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "addFabMotion")
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "addHaloScale"
    )
    val haloAlpha by infiniteTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "addHaloAlpha"
    )
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "addBreathScale"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "addPressScale"
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (isPressed) 90f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "addIconRotation"
    )

    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFEDD5).copy(alpha = 0.92f),
            Color(0xFFFB923C).copy(alpha = 0.55f)
        )
    )
    val sheenBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.34f),
            Color.Transparent,
            Color.Black.copy(alpha = 0.12f)
        )
    )

    Box(
        modifier = modifier.size(66.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .graphicsLayer {
                    scaleX = haloScale
                    scaleY = haloScale
                    alpha = haloAlpha
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            GlassOrangeStart.copy(alpha = 0.65f),
                            GlassOrangeEnd.copy(alpha = 0.05f)
                        )
                    )
                )
        )

        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = Color.White,
            shadowElevation = 10.dp,
            modifier = Modifier
                .size(58.dp)
                .minimumInteractiveComponentSize()
                .graphicsLayer {
                    val s = breathScale * pressScale
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush = ModernPrimaryButtonGradient, shape = CircleShape)
                    .background(brush = sheenBrush, shape = CircleShape)
                    .border(width = 1.25.dp, brush = borderBrush, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "ثبت سفارش جدید",
                    tint = Color.White,
                    modifier = Modifier
                        .size(29.dp)
                        .graphicsLayer { rotationZ = iconRotation }
                )
            }
        }
    }
}

/**
 * دکمه شناور میکروفون ثبت سفارش صوتی هوشمند با موج پالس صوتی
 */
@Composable
fun GlassAnimatedVoiceFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "voiceFabMotion")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.26f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "voicePulseScale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "voicePulseAlpha"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.89f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "voicePressScale"
    )

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF9333EA),
            Color(0xFF7C3AED),
            Color(0xFF4F46E5)
        )
    )
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFE9D5FF).copy(alpha = 0.90f),
            Color(0xFF34D399).copy(alpha = 0.55f)
        )
    )
    val sheenBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.28f),
            Color.Transparent,
            Color.Black.copy(alpha = 0.14f)
        )
    )

    Box(
        modifier = modifier.size(60.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                    alpha = pulseAlpha
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFA855F7).copy(alpha = 0.70f),
                            Color(0xFF7C3AED).copy(alpha = 0.0f)
                        )
                    )
                )
        )

        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = Color.White,
            shadowElevation = 9.dp,
            modifier = Modifier
                .size(52.dp)
                .minimumInteractiveComponentSize()
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush = gradientBrush, shape = CircleShape)
                    .background(brush = sheenBrush, shape = CircleShape)
                    .border(width = 1.2.dp, brush = borderBrush, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "ثبت سفارش صوتی هوشمند",
                    tint = Color.White,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
}

/**
 * کارت شیشه‌ای هماهنگ با تم گرادیانی بنفش (در حالت روشن و تیره)
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    highlighted: Boolean = false,
    elevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val borderBrush = if (highlighted) {
        Brush.verticalGradient(
            listOf(
                Color(0xFFC084FC).copy(alpha = 0.85f),
                Color(0xFF7C3AED).copy(alpha = 0.50f)
            )
        )
    } else {
        Brush.verticalGradient(
            if (isDark) {
                listOf(Color.White.copy(alpha = 0.22f), Color(0x40A78BFA))
            } else {
                listOf(Color.White.copy(alpha = 0.92f), Color(0x528B5CF6))
            }
        )
    }
    Surface(
        shape = shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = elevation,
        border = BorderStroke(if (highlighted) 1.4.dp else 1.dp, borderBrush),
        modifier = modifier.clip(shape)
    ) {
        Column(
            modifier = Modifier.background(brush = ModernCardGradient),
            content = content
        )
    }
}
