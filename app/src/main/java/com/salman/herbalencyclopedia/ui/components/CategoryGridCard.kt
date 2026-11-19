package com.salman.herbalencyclopedia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salman.herbalencyclopedia.ui.theme.DisplayFontFamily
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode
import com.salman.herbalencyclopedia.ui.theme.rememberPressScale
import com.salman.herbalencyclopedia.ui.util.tr
import androidx.compose.ui.graphics.graphicsLayer

/** بطاقة تصنيف كبيرة بلونها وأيقونتها الخاصة وعدد أعشابها. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryGridCard(
    name: String,
    icon: ImageVector,
    accent: Color,
    herbCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale by rememberPressScale(interactionSource, pressedScale = 0.96f)
    val eco = !LocalPerformanceMode.current.isHighQuality
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .height(140.dp)
            .then(if (eco) Modifier else Modifier.shadow(4.dp, shape, ambientColor = accent.copy(alpha = 0.35f), spotColor = accent.copy(alpha = 0.35f))),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.10f)))
            ).padding(14.dp)
        ) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(accent).align(Alignment.TopStart),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.align(Alignment.BottomStart)) {
                Text(
                    name,
                    fontFamily = DisplayFontFamily,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 19.sp, lineHeight = 26.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(
                    "$herbCount " + tr("عشبة"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
