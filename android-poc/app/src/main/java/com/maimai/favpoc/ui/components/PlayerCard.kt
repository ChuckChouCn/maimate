package com.maimai.favpoc.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.Violet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PlayerCard(
    prober: ProberRow?,
    @Suppress("UNUSED_PARAMETER") scores: List<ScoreRow>,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val name = prober?.nickname?.ifBlank { prober.playerName }.orEmpty()
    val iconSrc = MaiAssets.lxnsIcon(prober?.iconId)

    MaiCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Pink.copy(alpha = 0.09f), Color.Transparent),
                            center = Offset(size.width * 0.9f, size.height * 0.15f),
                            radius = size.height * 1.15f,
                        ),
                        radius = size.height * 1.15f,
                        center = Offset(size.width * 0.9f, size.height * 0.15f),
                    )
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Pink, Violet, Sky)))
                    .padding(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(1.5.dp),
                ) {
                    AvatarPlaceholder(name = name, modifier = Modifier.fillMaxSize(), corner = 14.5.dp)
                    if (iconSrc != null) {
                        AsyncImage(
                            model = iconSrc,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.5.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    } else if (name.isBlank()) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(30.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name.ifBlank { "mai搭子" },
                    color = InkText,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(6.dp))

                if (prober != null) {
                    RatingPlate(
                        rating = prober.rating,
                        modifier = Modifier
                            .width(166.dp)
                            .height(32.dp),
                    )
                } else {
                    Text(
                        "请先在左上角菜单绑定或扫码同步",
                        color = Pink,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// 机台的 DX RATING 不是字体，而是十张固定尺寸的数字位图。这里按底板原图
//（664x128）的坐标缩放，把数字放回五个槽位，保持原生字形与间距。
@Composable
private fun RatingPlate(rating: Int?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val digits by produceState<Map<Int, ImageBitmap>>(emptyMap()) {
        value = withContext(Dispatchers.IO) {
            (0..9).mapNotNull { digit ->
                runCatching {
                    context.assets.open("mai/rating/num/$digit.png").use {
                        BitmapFactory.decodeStream(it)
                    }
                }.getOrNull()?.let { digit to it.asImageBitmap() }
            }.toMap()
        }
    }

    BoxWithConstraints(modifier) {
        val scale = minOf(maxWidth.value / 664f, maxHeight.value / 128f)
        AsyncImage(
            model = MaiAssets.ratingPlate(rating),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(width = (664f * scale).dp, height = (128f * scale).dp),
            contentScale = ContentScale.FillBounds,
        )

        val text = rating?.toString()?.takeLast(5).orEmpty()
        val digitBoxHeight = 80f * scale
        val slotWidth = 53f * scale
        val spriteHeight = digitBoxHeight * 1.02f
        val spriteWidth = spriteHeight * (30f / 34f)

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (308f * scale).dp, y = (24f * scale).dp)
                .size(width = (slotWidth * 5).dp, height = digitBoxHeight.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(5) { index ->
                val digit = text.getOrNull(index - (5 - text.length))?.digitToIntOrNull()
                val bitmap = digit?.let(digits::get)
                Box(
                    modifier = Modifier
                        .width(slotWidth.dp)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier.size(
                                width = spriteWidth.dp,
                                height = spriteHeight.dp,
                            ),
                        )
                    }
                }
            }
        }
    }
}
