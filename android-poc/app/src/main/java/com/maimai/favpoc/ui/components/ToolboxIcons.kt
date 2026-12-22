package com.maimai.favpoc.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.PinkDeep
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.Violet
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.Sun

enum class ToolboxIconKind {
    ALIAS_LOOKUP,
    TARGET_RATING,
    IMAGINARY_B50,
    RATING_CALC,
    RANDOM_SONG,
    FRIENDS,
    CONFIG_GUIDE,
    COLLECTIBLES,
    CARD_STUDIO,
}

private data class ToolboxIconSpec(
    val icon: ImageVector,
    val tint: Color,
)

private fun iconSpec(kind: ToolboxIconKind): ToolboxIconSpec = when (kind) {
    ToolboxIconKind.ALIAS_LOOKUP -> ToolboxIconSpec(Icons.Rounded.LocalOffer, Pink)
    ToolboxIconKind.TARGET_RATING -> ToolboxIconSpec(Icons.Rounded.TrackChanges, Teal)
    ToolboxIconKind.IMAGINARY_B50 -> ToolboxIconSpec(Icons.Rounded.GridView, Violet)
    ToolboxIconKind.RATING_CALC -> ToolboxIconSpec(Icons.Rounded.Calculate, Orange)
    ToolboxIconKind.RANDOM_SONG -> ToolboxIconSpec(Icons.Rounded.Casino, Sky)
    ToolboxIconKind.FRIENDS -> ToolboxIconSpec(Icons.Rounded.Group, Pink)
    ToolboxIconKind.CONFIG_GUIDE -> ToolboxIconSpec(Icons.Rounded.AutoStories, PinkDeep)
    ToolboxIconKind.COLLECTIBLES -> ToolboxIconSpec(Icons.Rounded.CollectionsBookmark, Sun)
    ToolboxIconKind.CARD_STUDIO -> ToolboxIconSpec(Icons.Rounded.Checkroom, Violet)
}

/**
 * 工具箱图标：与全局一致的柔和浅色圆角方块 + 圆角线性图标，
 * 不再使用高饱和的拟物插画，避免和其余界面脱节。
 */
@Composable
fun ToolboxAppIcon(
    kind: ToolboxIconKind,
    size: Dp = 58.dp,
    modifier: Modifier = Modifier,
) {
    val spec = iconSpec(kind)
    val shape = RoundedCornerShape(size * 0.30f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(spec.tint.copy(alpha = 0.12f))
            .border(BorderStroke(0.8.dp, spec.tint.copy(alpha = 0.18f)), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            spec.icon,
            contentDescription = null,
            tint = spec.tint,
            modifier = Modifier.size(size * 0.46f),
        )
    }
}
