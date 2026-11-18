package com.salman.herbalencyclopedia.ui.screens.maintenance

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salman.herbalencyclopedia.ui.components.openTelegramChannel
import com.salman.herbalencyclopedia.ui.theme.LocalAppColors
import com.salman.herbalencyclopedia.ui.theme.OnImage
import com.salman.herbalencyclopedia.ui.theme.TelegramBlue
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed
import com.salman.herbalencyclopedia.ui.util.tr

@Composable
fun MaintenanceScreen(message: String) {
    val colors = LocalAppColors.current
    val amber = colors.warning
    val smooth = rememberSmoothMotionAllowed()
    val context = LocalContext.current
    val pulse = if (smooth) {
        val transition = rememberInfiniteTransition(label = "maintenancePulse")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
            label = "pulseValue"
        )
        value
    } else 0f

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.backgroundBrush)
            .background(
                Brush.radialGradient(
                    listOf(amber.copy(alpha = 0.22f), Color.Transparent),
                    radius = 900f
                )
            )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(120.dp)
                        .graphicsLayer {
                            val s = 1f + pulse * 0.45f
                            scaleX = s
                            scaleY = s
                            alpha = 0.55f * (1f - pulse)
                        }
                        .border(BorderStroke(3.dp, amber), CircleShape)
                )
                Box(
                    Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(amber, amber.copy(alpha = 0.75f))), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Construction,
                        contentDescription = null,
                        tint = if (colors.isDark) Color(0xFF1B1200) else Color.White,
                        modifier = Modifier.size(64.dp)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(amber.copy(alpha = 0.22f))
                    .border(BorderStroke(1.dp, amber.copy(alpha = 0.8f)), RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    tr("صيانة مؤقتة"),
                    color = amber,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                tr("التطبيق قيد الصيانة حالياً"),
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 28.sp,
                lineHeight = 38.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.cardHigh)
                    .border(BorderStroke(1.5.dp, amber.copy(alpha = 0.65f)), RoundedCornerShape(24.dp))
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    message.ifBlank { tr("نعمل على تحسين التطبيق حالياً، عودوا خلال وقت قصير.") },
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 19.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(28.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(TelegramBlue)
                    .clickable { openTelegramChannel(context) }
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = OnImage, modifier = Modifier.size(20.dp))
                Text(
                    tr("تابع آخر الأخبار على تيليجرام"),
                    color = OnImage,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                tr("سيعود التطبيق للعمل تلقائياً فور انتهاء الصيانة."),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}
