package com.salman.herbalencyclopedia.ui.screens.support

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.ui.components.GlassCircleButton
import com.salman.herbalencyclopedia.ui.components.GlassSurface
import com.salman.herbalencyclopedia.ui.components.LiquidGlassSurface
import com.salman.herbalencyclopedia.ui.components.LocalGlassBackdrop
import com.salman.herbalencyclopedia.ui.theme.LocalAppColors
import com.salman.herbalencyclopedia.ui.theme.OnImage
import com.salman.herbalencyclopedia.ui.theme.Radius
import com.salman.herbalencyclopedia.ui.theme.Spacing
import com.salman.herbalencyclopedia.ui.util.tr

private const val SUPPORT_PHONE_LOCAL = "0932934273"
private const val SUPPORT_WHATSAPP_COUNTRY_CODE = "963"
private const val SUPPORT_CONTACT_NAME = "المعالج الفيزيائي سلمان"
private val WhatsAppGreen = Color(0xFF25D366)

@Composable
fun SupportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LiquidGlassSurface(
                shape = androidx.compose.ui.graphics.RectangleShape,
                modifier = Modifier.fillMaxWidth(),
                tint = colors.backgroundTop,
                borderAlpha = 0f,
                blurBubbles = false,
                backdrop = LocalGlassBackdrop.current,
                backdropTintAlphaTop = 0.82f,
                backdropTintAlphaBottom = 0.72f
            ) {
                Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        GlassCircleButton(onClick = onBack, contentDescription = tr("رجوع")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                        Text(
                            tr("الدعم الفني"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.cardBorder))
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = Spacing.md, vertical = Spacing.lg)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Box(
                Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(colors.simoStart, colors.simoEnd)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = OnImage, modifier = Modifier.size(52.dp))
            }
            Text(
                tr("بحاجة لمساعدة؟"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                tr("لأي استفسار، ملاحظة، أو مشكلة تقنية تواجهك في التطبيق، يمكنك التواصل المباشر عبر واتساب:"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            GlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(Radius.lg), elevated = true) {
                Column(
                    Modifier.fillMaxWidth().padding(Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(SUPPORT_CONTACT_NAME, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(SUPPORT_PHONE_LOCAL, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Spacing.xs))
                    SupportAction(
                        label = tr("تواصل عبر واتساب"),
                        icon = Icons.AutoMirrored.Filled.Chat,
                        filled = true,
                        onClick = { openWhatsApp(context) }
                    )
                    SupportAction(
                        label = tr("نسخ الرقم"),
                        icon = Icons.Filled.ContentCopy,
                        filled = false,
                        onClick = { copySupportNumber(context) }
                    )
                }
            }
            Text(
                tr("غالباً يصلك الرد خلال يوم عمل واحد."),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
            GlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(Radius.lg)) {
                Column(
                    Modifier.fillMaxWidth().padding(Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(28.dp), tint = colors.danger)
                    Text(
                        tr("إذا وجدت هذا التطبيق مفيداً، بإمكانك دعم المطوّر عبر سيرياتيل كاش على الرقم الظاهر أعلى الشاشة:"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Text(SUPPORT_PHONE_LOCAL, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SupportAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, filled: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(if (filled) WhatsAppGreen else colors.cardLow, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) Color.White else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(8.dp))
        Text(
            label,
            color = if (filled) Color.White else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private fun toast(context: Context, text: String) {
    runCatching { Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show() }
}

private fun openWhatsApp(context: Context) {
    val digitsOnly = SUPPORT_PHONE_LOCAL.trimStart('0')
    val fullNumber = "$SUPPORT_WHATSAPP_COUNTRY_CODE$digitsOnly"
    val message = Uri.encode("مرحباً، لدي استفسار حول تطبيق موسوعة الأعشاب.")
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$fullNumber?text=$message"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        toast(context, "تعذّر فتح واتساب، تأكد من تثبيت التطبيق")
    }
}

private fun copySupportNumber(context: Context) {
    val copied = runCatching {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("support_phone", SUPPORT_PHONE_LOCAL))
    }.isSuccess
    toast(context, if (copied) "تم نسخ الرقم" else "تعذّر نسخ الرقم")
}
