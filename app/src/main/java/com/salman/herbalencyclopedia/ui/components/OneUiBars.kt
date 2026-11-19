package com.salman.herbalencyclopedia.ui.components

import kotlin.math.roundToInt
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun TopBarBrandTitle(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    large: Boolean = false,
    scrollBehavior: TopAppBarScrollBehavior? = null
) {

    val surface = androidx.compose.ui.graphics.lerp(
        MaterialTheme.colorScheme.surfaceContainerHigh,
        MaterialTheme.colorScheme.primary,
        0.24f
    )
    val shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)

    val shadowTint = surface.copy(alpha = 0.7f)

    LiquidGlassSurface(
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, clip = false, ambientColor = shadowTint, spotColor = shadowTint),
        tint = surface,

        borderAlpha = 0.30f,

        backdropTintAlphaTop = 0.80f,
        backdropTintAlphaBottom = 0.68f,

        blurBubbles = false,

        sheen = false,

        backdrop = LocalGlassBackdrop.current
    ) {

        TopAppBar(
            title = title,
            navigationIcon = navigationIcon,
            actions = actions,
            expandedHeight = if (large) 84.dp else TopAppBarDefaults.TopAppBarExpandedHeight,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            ),
            scrollBehavior = scrollBehavior
        )
    }
}

data class OneUiNavItem(
    val label: String,
    val icon: ImageVector,
    val route: String,
    val selectedIcon: ImageVector = icon
)

@Composable
fun OneUiFloatingNavBar(
    items: List<OneUiNavItem>,
    currentRoute: String?,
    onItemClick: (OneUiNavItem) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true
) {
    val colors = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current
    val shape = RoundedCornerShape(32.dp)
    val highQuality = com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode.current.isHighQuality
    val blurSupported = highQuality && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    val container = androidx.compose.ui.graphics.lerp(colors.cardHigh, colors.accent, 0.05f)
    val smooth = com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hideProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = if (smooth) androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ) else androidx.compose.animation.core.snap(),
        label = "navBarHide"
    )
    val selectedIndex = items.indexOfFirst { it.route == currentRoute }
    val slot by androidx.compose.animation.core.animateFloatAsState(
        targetValue = selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = if (smooth) androidx.compose.animation.core.spring(
            dampingRatio = 0.72f,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
        ) else androidx.compose.animation.core.snap(),
        label = "navIndicatorSlot"
    )

    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .graphicsLayer {
                translationY = hideProgress * (size.height + 32.dp.toPx())
                alpha = 1f - hideProgress * 0.5f
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (highQuality) 18.dp else 6.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.30f),
                    spotColor = Color.Black.copy(alpha = 0.40f)
                )
                .background(container.copy(alpha = if (blurSupported && LocalGlassLevel.current > 0) GlassLevels.barUnderlayAlpha(LocalGlassLevel.current) else 0.97f), shape)
                .border(androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder.copy(alpha = if (colors.isDark) 0.16f else 0.30f)), shape)
        ) {
            LiquidGlassSurface(
                shape = shape,
                modifier = Modifier.fillMaxWidth(),
                tint = container,
                glowColor = colors.accent,
                borderAlpha = 0.0f,
                blurBubbles = false,
                backdrop = LocalGlassBackdrop.current,
                backdropTintAlphaTop = 0.70f,
                backdropTintAlphaBottom = 0.62f
            ) {
                BoxWithConstraints(Modifier.padding(6.dp)) {
                    val cellWidth = maxWidth / items.size.coerceAtLeast(1)
                    val cellHeight = 58.dp
                    if (selectedIndex >= 0) {
                        Box(
                            Modifier
                                .offset { androidx.compose.ui.unit.IntOffset((slot * cellWidth.toPx()).roundToInt(), 0) }
                                .size(cellWidth, cellHeight)
                                .padding(horizontal = 2.dp)
                                .background(colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.18f), RoundedCornerShape(26.dp))
                                .border(
                                    androidx.compose.foundation.BorderStroke(1.dp, colors.accent.copy(alpha = 0.32f)),
                                    RoundedCornerShape(26.dp)
                                )
                        )
                    }
                    Row(Modifier.fillMaxWidth()) {
                        items.forEachIndexed { index, item ->
                            OneUiFloatingNavItem(
                                item = item,
                                selected = index == selectedIndex,
                                modifier = Modifier.weight(1f).height(cellHeight),
                                onClick = {
                                    if (index != selectedIndex) {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn)
                                    }
                                    onItemClick(item)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OneUiFloatingNavItem(
    item: OneUiNavItem,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current
    val content by animateColorAsState(
        if (selected) colors.accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
        animationSpec = com.salman.herbalencyclopedia.ui.theme.AppMotion.snappy(),
        label = "navContent"
    )
    val iconScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1.14f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "navIconScale"
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                role = androidx.compose.ui.semantics.Role.Tab,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) item.selectedIcon else item.icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
        Text(
            item.label,
            color = content,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OneUiNavigationRail(
    items: List<OneUiNavItem>,
    currentRoute: String?,
    onItemClick: (OneUiNavItem) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationRail(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        windowInsets = WindowInsets(0, 0, 0, 0)
    ) {
        Spacer(Modifier.height(12.dp))
        items.forEach { item ->
            val selected = item.route == currentRoute
            NavigationRailItem(
                selected = selected,
                onClick = { onItemClick(item) },
                icon = { Icon(item.icon, contentDescription = item.label) },
                label = { Text(item.label, fontWeight = FontWeight.SemiBold) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
