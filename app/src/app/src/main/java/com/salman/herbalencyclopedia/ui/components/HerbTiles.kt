package com.salman.herbalencyclopedia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.ui.theme.HerbNameStyle
import com.salman.herbalencyclopedia.ui.theme.ImageChipBackground
import com.salman.herbalencyclopedia.ui.theme.LocalAppColors
import com.salman.herbalencyclopedia.ui.theme.OnImage
import com.salman.herbalencyclopedia.ui.theme.OnImageMuted
import com.salman.herbalencyclopedia.ui.theme.Radius
import com.salman.herbalencyclopedia.ui.theme.ScientificNameStyle

@Composable
fun HerbTileCard(
    herb: Herb,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeLabel: String? = null,
    isFavorite: Boolean = false
) {
    val colors = LocalAppColors.current
    PressableCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(Radius.md),
        elevated = true
    ) {
        Box(Modifier.fillMaxSize()) {
            HerbImageFill(herb.imageUrl, accent, Modifier)
            ImageScrim(Modifier.matchParentSize(), startFraction = 0.30f)
            if (isFavorite || !badgeLabel.isNullOrBlank()) {
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ImageChipBackground)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isFavorite) {
                        Icon(Icons.Filled.Favorite, contentDescription = null, tint = colors.danger, modifier = Modifier.size(13.dp))
                    }
                    if (!badgeLabel.isNullOrBlank()) {
                        Text(
                            badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = OnImage,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Text(
                    herb.name,
                    style = HerbNameStyle.copy(fontSize = 19.sp, lineHeight = 26.sp),
                    color = OnImage,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (herb.scientificName.isNotBlank()) {
                    Text(
                        herb.scientificName,
                        style = ScientificNameStyle,
                        color = OnImageMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
