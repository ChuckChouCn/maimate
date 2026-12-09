package com.maimai.favpoc.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.PlaylistRow
import com.maimai.favpoc.data.SlotRow
import com.maimai.favpoc.data.SnapshotRow
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.SectionTitle
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.Violet

@Composable
fun WorkboxScreen(
    slots: List<SlotRow>,
    favoritePlaylist: PlaylistRow?,
    latestSnapshot: SnapshotRow?,
    onOpenSync: () -> Unit,
    onOpenQrSync: () -> Unit,
    onOpenProfileSheet: (ProfileSheet) -> Unit,
    onOpenFavorites: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(
                "工作箱",
                color = InkText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.3).sp,
            )
            Text(
                "集成工具与快捷入口，后续会继续扩充",
                color = Muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        // Sync hero -------------------------------------------------------
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(Pink, Violet)))
                .clickable(onClick = onOpenSync)
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(23.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "同步到机台",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "收藏夹 ${slots.size}/30 · ${latestSnapshot?.summary ?: "还没有同步记录"}",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Tools -----------------------------------------------------------
        Column {
            SectionTitle(text = "常用工具")
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                WorkboxTool(
                    icon = Icons.Rounded.QrCode2,
                    tint = Pink,
                    title = "官方成绩",
                    subtitle = "扫码更新头像与成绩",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenQrSync,
                )
                WorkboxTool(
                    icon = Icons.Rounded.Person,
                    tint = Violet,
                    title = "绑定落雪",
                    subtitle = "成绩与名片云端备份",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenProfileSheet(ProfileSheet.LXNS) },
                )
            }
            Spacer(Modifier.height(11.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                WorkboxTool(
                    icon = Icons.Rounded.Security,
                    tint = Sky,
                    title = "权限准备",
                    subtitle = "CA 证书与通知权限",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenProfileSheet(ProfileSheet.SYNC_PREP) },
                )
                WorkboxTool(
                    icon = Icons.Rounded.Save,
                    tint = Orange,
                    title = "备份与恢复",
                    subtitle = "导出 / 导入 JSON",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenProfileSheet(ProfileSheet.BACKUP) },
                )
            }
        }

        // Favorites -------------------------------------------------------
        Column {
            SectionTitle(text = "收藏夹槽位")
            Spacer(Modifier.height(6.dp))
            MaiCard(onClick = onOpenFavorites, contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Teal.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Album,
                            contentDescription = null,
                            tint = Teal,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            favoritePlaylist?.name ?: "未设置收藏夹",
                            color = InkText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${slots.size}/30 首" +
                                if (favoritePlaylist != null) {
                                    " · 当前收藏夹"
                                } else {
                                    " · 可在歌单长按设置"
                                },
                            color = Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Coming soon -----------------------------------------------------
        Column {
            SectionTitle(text = "更多集成")
            Spacer(Modifier.height(6.dp))
            MaiCard(contentPadding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Violet.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Violet,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "敬请期待",
                            color = InkText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "活动日历、成绩对比、机台记录等工具会陆续加入。",
                            color = Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 15.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkboxTool(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    MaiCard(
        modifier = modifier.height(126.dp),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            title,
            color = InkText,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            subtitle,
            color = Muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
