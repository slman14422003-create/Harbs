package com.salman.herbalencyclopedia.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.ui.theme.OnImage
import com.salman.herbalencyclopedia.ui.theme.OnImageMuted
import com.salman.herbalencyclopedia.ui.theme.Radius
import com.salman.herbalencyclopedia.ui.theme.Spacing
import com.salman.herbalencyclopedia.ui.theme.TelegramBlue
import com.salman.herbalencyclopedia.ui.theme.TelegramBlueDeep
import com.salman.herbalencyclopedia.ui.theme.rememberPressScale
import com.salman.herbalencyclopedia.ui.util.tr

const val TELEGRAM_CHANNEL_HANDLE = "semoharbal"
const val TELEGRAM_CHANNEL_URL = "https://t.me/semoharbal"

fun openTelegramChannel(context: Context) {
    val app = Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=$TELEGRAM_CHANNEL_HANDLE"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val web = Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_CHANNEL_URL))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(app) }
        .recoverCatching { context.startActivity(web) }
}

@Composable
fun TelegramChannelCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressScale by rememberPressScale(interaction, pressedScale = 0.97f)
    val shape = RoundedCornerShape(Radius.lg)
    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(Brush.linearGradient(listOf(TelegramBlue, TelegramBlueDeep)), shape)
            .border(BorderStroke(1.dp, OnImage.copy(alpha = 0.18f)), shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                openTelegramChannel(context)
            }
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(end = 8.dp, top = 8.dp)
                .size(120.dp)
                .clip(CircleShape)
                .background(OnImage.copy(alpha = 0.08f))
        )
        Column(
            Modifier.fillMaxWidth().padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(OnImage),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        tint = TelegramBlue,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(Spacing.sm))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("قناة التحديثات على تيليجرام"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = OnImage,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "t.me/$TELEGRAM_CHANNEL_HANDLE",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnImageMuted,
                        maxLines = 1
                    )
                }
            }
            Text(
                tr("تابع القناة لتصلك آخر الإصدارات والتحديثات والأخبار أولاً بأول."),
                style = MaterialTheme.typography.bodyMedium,
                color = OnImageMuted
            )
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(OnImage)
                    .padding(horizontal = Spacing.md, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = TelegramBlue, modifier = Modifier.size(18.dp))
                Text(
                    tr("انضم إلى القناة"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TelegramBlueDeep
                )
            }
        }
    }
}
