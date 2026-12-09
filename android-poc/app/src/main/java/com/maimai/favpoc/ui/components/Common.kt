package com.maimai.favpoc.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.network.HttpException
import coil.request.ImageRequest
import com.maimai.favpoc.LogBus
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.CoverRouteMemory
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.chartOptions
import com.maimai.favpoc.data.chartTypeLabel
import com.maimai.favpoc.data.coverUrls
import com.maimai.favpoc.data.difficultyColor
import com.maimai.favpoc.data.difficultyName
import com.maimai.favpoc.data.difficultyShortName
import com.maimai.favpoc.data.difficultyTextColor
import com.maimai.favpoc.data.formatFitDs
import com.maimai.favpoc.ui.theme.Danger
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import com.maimai.favpoc.ui.theme.Violet
import com.maimai.favpoc.ui.theme.toComposeColor
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

val LocalSnackbarHostState = staticCompositionLocalOf<SnackbarHostState> {
    error("SnackbarHostState not provided")
}

val LocalActivity = staticCompositionLocalOf<ComponentActivity> {
    error("Activity not provided")
}

/** Launches the VPN preparation flow. Kept as a composition local so the callback
 * always targets the current Activity instead of one captured by a ViewModel. */
val LocalStartSyncVpn = staticCompositionLocalOf<() -> Unit> { {} }

private val CardShape = RoundedCornerShape(20.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MaiCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    backgroundColor: Color = SurfaceWhite,
    borderColor: Color = Line.copy(alpha = 0.06f),
    shape: Shape = CardShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val ripple = androidx.compose.material3.ripple(bounded = true)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor, shape)
            .then(
                if (borderColor.alpha > 0f) {
                    Modifier.border(BorderStroke(0.8.dp, borderColor), shape)
                } else {
                    Modifier
                },
            )
            .then(
                when {
                    onLongClick != null -> Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = ripple,
                        onClick = onClick ?: {},
                        onLongClick = onLongClick,
                    )
                    onClick != null -> Modifier.clickable(
                        interactionSource = interaction,
                        indication = ripple,
                        onClick = onClick,
                    )
                    else -> Modifier
                },
            )
            .padding(contentPadding),
    ) {
        content()
    }
}

@Composable
fun MaiSoftCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    val ripple = androidx.compose.material3.ripple(bounded = true)
    Column(
        modifier = modifier
            .clip(shape)
            .background(SurfaceWhite, shape)
            .border(BorderStroke(0.8.dp, Line.copy(alpha = 0.06f)), shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = ripple, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun MaiPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressOffset by animateDpAsState(
        if (pressed && enabled) 1.dp else 0.dp,
        animationSpec = tween(80),
        label = "primaryPress",
    )
    val shape = RoundedCornerShape(14.dp)
    val ripple = androidx.compose.material3.ripple(bounded = true)
    val alpha = if (enabled) 1f else 0.42f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = pressOffset)
            .heightIn(min = 46.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFFF7EB6).copy(alpha = alpha),
                        Color(0xFFFF3D81).copy(alpha = alpha),
                    ),
                ),
            )
            .clickable(
                enabled = enabled && !loading,
                interactionSource = interaction,
                indication = ripple,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
        }
        if (loading || icon != null) Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MaiGhostButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    val alpha = if (enabled) 1f else 0.42f
    val ripple = androidx.compose.material3.ripple(bounded = true)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(shape)
            .background(Surface2.copy(alpha = if (enabled) 1f else 0.6f), shape)
            .border(BorderStroke(0.8.dp, Line.copy(alpha = 0.12f * alpha)), shape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = ripple,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = InkText.copy(alpha = alpha),
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = InkText.copy(alpha = alpha),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MaiDangerButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    val ripple = androidx.compose.material3.ripple(bounded = true)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFF8A8A), Danger)))
            .clickable(interactionSource = interaction, indication = ripple, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
        )
    }
}

@Composable
fun MaiIconButton(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
    tint: Color = SubText,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val ripple = androidx.compose.material3.ripple(bounded = true)
    val alpha = if (enabled) 1f else 0.35f
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(SurfaceWhite)
            .border(BorderStroke(0.8.dp, Line.copy(alpha = 0.08f * alpha)), CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = ripple,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = tint.copy(alpha = alpha),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun ChartTypeBadge(
    type: ChartType,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isDx = type == ChartType.DX
    val bg = if (isDx) Color(0xFFE0F2FE) else Color(0xFFEEF2F6)
    val fg = if (isDx) Color(0xFF0369A1) else Color(0xFF475569)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(
                horizontal = if (compact) 5.dp else 6.dp,
                vertical = if (compact) 2.dp else 2.5.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = chartTypeLabel(type),
            color = fg,
            fontSize = if (compact) 8.5.sp else 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 10.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun ChartDsBadge(
    levelIndex: Int,
    ds: Double? = null,
    labelPrefix: String = "定数 ",
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val background = difficultyColor(levelIndex).toComposeColor()
    val foreground = difficultyTextColor(levelIndex).toComposeColor()
    val borderColor = if (levelIndex == 4) Line.copy(alpha = 0.2f) else Color.Transparent
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(background)
            .then(
                if (borderColor.alpha > 0f) {
                    Modifier.border(0.6.dp, borderColor, CircleShape)
                } else {
                    Modifier
                },
            )
            .padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 3.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (ds != null && ds > 0.0) {
                "$labelPrefix${String.format(java.util.Locale.US, "%.1f", ds)}"
            } else {
                difficultyShortName(levelIndex)
            },
            color = foreground,
            fontSize = if (compact) 9.sp else 10.sp,
            fontWeight = FontWeight.Black,
            lineHeight = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun ChartSpecRow(
    type: ChartType,
    levelIndex: Int,
    ds: Double? = null,
    fitDs: Double? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChartTypeBadge(type = type, compact = compact)
        Spacer(Modifier.width(if (compact) 4.dp else 5.dp))
        ChartDsBadge(
            levelIndex = levelIndex,
            ds = ds,
            compact = compact,
        )
        if (fitDs != null && fitDs > 0.0) {
            Spacer(Modifier.width(if (compact) 5.dp else 6.dp))
            Text(
                text = "拟合 ${formatFitDs(fitDs)}",
                color = SubText,
                fontSize = if (compact) 9.5.sp else 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SongChartSummaryRow(
    song: Song,
    compact: Boolean = false,
    typeFilter: ChartType? = null,
    showFitDs: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val sdCharts = remember(song.id, typeFilter) {
        if (typeFilter == ChartType.DX) emptyList()
        else {
            val all = song.chartsOf(ChartType.SD).mapIndexed { idx, meta -> idx to meta }
            val high = all.filter { it.first >= 2 }
            high.ifEmpty { all.takeLast(1) }
        }
    }
    val dxCharts = remember(song.id, typeFilter) {
        if (typeFilter == ChartType.SD) emptyList()
        else {
            val all = song.chartsOf(ChartType.DX).mapIndexed { idx, meta -> idx to meta }
            val high = all.filter { it.first >= 2 }
            high.ifEmpty { all.takeLast(1) }
        }
    }
    val mainChart = remember(song.id, typeFilter) {
        chartOptions(song)
            .filter { typeFilter == null || it.type == typeFilter }
            .maxWithOrNull(compareBy<com.maimai.favpoc.data.ChartOption> { it.ds }.thenBy { it.levelIndex })
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (sdCharts.isNotEmpty() && dxCharts.isNotEmpty()) {
            ChartTypeBadge(ChartType.SD, compact = true)
            val topSd = sdCharts.maxByOrNull { it.second.ds }!!
            ChartDsBadge(topSd.first, topSd.second.ds, labelPrefix = "", compact = true)
            Spacer(Modifier.width(2.dp))
            ChartTypeBadge(ChartType.DX, compact = true)
            val topDx = dxCharts.maxByOrNull { it.second.ds }!!
            ChartDsBadge(topDx.first, topDx.second.ds, labelPrefix = "", compact = true)
        } else {
            val type = if (dxCharts.isNotEmpty()) ChartType.DX else ChartType.SD
            val list = if (dxCharts.isNotEmpty()) dxCharts else sdCharts
            ChartTypeBadge(type, compact = compact)
            list.forEach { (idx, meta) ->
                ChartDsBadge(idx, meta.ds, labelPrefix = "", compact = compact)
            }
        }
        val fit = if (showFitDs) mainChart?.fitDs else null
        if (fit != null && fit > 0.0) {
            Spacer(Modifier.width(2.dp))
            Text(
                text = "拟合 ${formatFitDs(fit)}",
                color = SubText,
                fontSize = if (compact) 9.sp else 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun DiffPill(
    type: com.maimai.favpoc.data.ChartType,
    levelIndex: Int,
    level: String? = null,
    ds: Double? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    ChartSpecRow(
        type = type,
        levelIndex = levelIndex,
        ds = ds,
        compact = compact,
        modifier = modifier,
    )
}

@Composable
fun Jacket(
    song: Song? = null,
    songId: Int? = null,
    title: String? = null,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
) {
    val id = song?.id ?: songId ?: 0
    val name = song?.title ?: title.orEmpty()
    val hasSd = song?.chartsOf(ChartType.SD)?.isNotEmpty()
    val candidates = remember(id, hasSd) { coverUrls(id, song) }
    var urlIndex by remember(id) { mutableIntStateOf(0) }
    var retryCycle by remember(id) { mutableIntStateOf(0) }
    var exhausted by remember(id) { mutableStateOf(false) }
    val initials = name.replace(Regex("[\\s　]+"), "").take(2).ifBlank { "?" }
    val context = LocalContext.current

    LaunchedEffect(id, exhausted, retryCycle) {
        if (exhausted && retryCycle < 1 && candidates.isNotEmpty()) {
            delay(2_000)
            urlIndex = 0
            exhausted = false
            retryCycle += 1
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFFFD1E6), Color(0xFFE9D5FF), Color(0xFFBAE6FD)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials,
            color = Color(0xFF243B53).copy(alpha = 0.7f),
            fontWeight = FontWeight.Black,
            fontSize = 16.sp,
            maxLines = 1,
        )
        val activeUrl = candidates.getOrNull(urlIndex)
        if (activeUrl != null) {
            val cacheKey = "jacket_$id"
            val request = remember(activeUrl, cacheKey, retryCycle) {
                ImageRequest.Builder(context)
                    .data(activeUrl)
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(cacheKey)
                    .setParameter("retry", retryCycle, memoryCacheKey = null)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onSuccess = {
                    CoverRouteMemory.recordSuccess(id, activeUrl)
                },
                onError = { state ->
                    val err = state.result.throwable
                    val isNotFound = err is HttpException && err.response.code == 404
                    if (!isNotFound) {
                        CoverRouteMemory.recordNetworkFailure(activeUrl)
                    }
                    if (urlIndex < candidates.lastIndex) {
                        urlIndex += 1
                    } else {
                        if (retryCycle == 0) {
                            LogBus.log("曲绘加载失败 id=$id ($activeUrl): ${err.javaClass.simpleName}: ${err.message}")
                        }
                        exhausted = true
                    }
                },
            )
        }
    }
}

@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = SubText, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = SubText,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.7.sp,
        )
        Spacer(Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun MaiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = {
            Text(placeholder, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        },
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = InkText,
            fontWeight = FontWeight.Bold,
        ),
        singleLine = singleLine,
        shape = RoundedCornerShape(16.dp),
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { onImeAction?.invoke() },
            onSearch = { onImeAction?.invoke() },
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Pink,
            unfocusedBorderColor = Line.copy(alpha = 0.12f),
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            cursorColor = Pink,
            focusedTextColor = InkText,
            unfocusedTextColor = InkText,
        ),
    )
}

@Composable
fun MaiSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceWhite,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    color = Muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                cursorBrush = SolidColor(Pink),
                textStyle = TextStyle(
                    color = InkText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "清空",
                    tint = Muted,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun MaiChip(
    text: String,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val background by animateColorAsState(
        if (active) Pink else Color.White,
        animationSpec = tween(150),
        label = "chipBg",
    )
    val border by animateColorAsState(
        if (active) Pink else Line.copy(alpha = 0.08f),
        animationSpec = tween(150),
        label = "chipBorder",
    )
    val ripple = androidx.compose.material3.ripple(bounded = true)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(background)
            .border(BorderStroke(0.8.dp, border), CircleShape)
            .clickable(indication = ripple, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = if (active) Color.White else SubText,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

data class SegmentOption(val value: String, val label: String)

@Composable
fun Segmented(
    options: List<SegmentOption>,
    selected: String,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceWhite)
            .border(BorderStroke(0.8.dp, Line.copy(alpha = 0.08f)), RoundedCornerShape(12.dp))
            .padding(3.dp),
    ) {
        options.forEach { option ->
            val active = option.value == selected
            val background by animateColorAsState(
                if (active) Pink else Color.Transparent,
                animationSpec = tween(150),
                label = "segmentBg",
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(background)
                    .clickable { onSelect(option.value) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    option.label,
                    color = if (active) Color.White else Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    desc: String? = null,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceWhite)
            .border(BorderStroke(0.8.dp, Line.copy(alpha = 0.06f)), RoundedCornerShape(20.dp))
            .padding(horizontal = 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Pink.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Pink, modifier = Modifier.size(25.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
        Text(title, color = InkText, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (desc != null) {
            Spacer(Modifier.height(5.dp))
            Text(
                desc,
                color = Muted,
                fontSize = 11.5.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaiSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    fullHeight: Boolean = false,
    open: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    // ModalBottomSheet keeps its dialog window alive while it stays composed.
    // Once dismissed it can linger as a full-screen, transparent window that
    // swallows every touch, freezing the screen underneath. Never compose it
    // when it is not supposed to be visible.
    if (!open) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        contentColor = InkText,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color(0x8C0B1B2B),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 38.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(Line.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fullHeight) Modifier.fillMaxSize() else Modifier)
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        ) {
            if (title != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        color = InkText,
                        modifier = Modifier.weight(1f),
                    )
                    MaiIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        modifier = Modifier.size(36.dp),
                        onClick = onDismiss,
                    )
                }
            }
            content()
        }
    }
}

@Composable
fun MaiConfirmDialog(
    open: Boolean,
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmText: String = "确认",
    cancelText: String = "取消",
    danger: Boolean = false,
) {
    if (!open) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 0.dp,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                color = SubText,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmText,
                    color = if (danger) Danger else Pink,
                    fontWeight = FontWeight.Black,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelText, color = Muted, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
fun MaiPromptDialog(
    open: Boolean,
    title: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    initial: String = "",
    confirmText: String = "确定",
) {
    if (!open) return
    var value by remember(open, initial) { mutableStateOf(initial) }
    LaunchedEffect(open) {
        if (open) value = initial
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 0.dp,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            MaiTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = placeholder,
                imeAction = ImeAction.Done,
                onImeAction = { if (value.trim().isNotEmpty()) onConfirm(value.trim()) },
            )
        },
        confirmButton = {
            TextButton(
                enabled = value.trim().isNotEmpty(),
                onClick = { onConfirm(value.trim()) },
            ) {
                Text(
                    confirmText,
                    color = if (value.trim().isNotEmpty()) Pink else Muted,
                    fontWeight = FontWeight.Black,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = Muted, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
fun NavActionText(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Pink,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
fun RowScope.StatTile(label: String, value: String, valueColor: Color = InkText) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = valueColor, fontSize = 17.sp, fontWeight = FontWeight.Black)
        Text(label, color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AvatarPlaceholder(
    name: String,
    modifier: Modifier = Modifier,
    corner: Dp = 17.dp,
    fontSize: TextUnit = 26.sp,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(
                Brush.linearGradient(listOf(Color(0xFFFF9EC9), Color(0xFFFF4D93), Violet)),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).ifBlank { "?" },
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
        )
    }
}

@Composable
fun PlayerAvatar(
    iconId: Int?,
    name: String,
    size: Dp = 40.dp,
    corner: Dp? = null,
    modifier: Modifier = Modifier,
) {
    val outerShape = if (corner != null) RoundedCornerShape(corner) else CircleShape
    val innerShape = if (corner != null) RoundedCornerShape((corner - 2.dp).coerceAtLeast(4.dp)) else CircleShape
    val iconSrc = MaiAssets.lxnsIcon(iconId)
    Box(
        modifier = modifier
            .size(size)
            .clip(outerShape)
            .background(Brush.linearGradient(listOf(Pink, Violet, Sky)))
            .padding(1.5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(innerShape)
                .background(Color.White)
                .padding(1.dp),
            contentAlignment = Alignment.Center,
        ) {
            AvatarPlaceholder(
                name = name,
                modifier = Modifier.fillMaxSize(),
                corner = corner?.let { (it - 3.dp).coerceAtLeast(4.dp) } ?: size,
                fontSize = (size.value * 0.38f).sp,
            )
            if (iconSrc != null) {
                AsyncImage(
                    model = iconSrc,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(innerShape),
                    contentScale = ContentScale.Crop,
                )
            } else if (name.isBlank()) {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.45f),
                )
            }
        }
    }
}

fun formatDateTime(iso: String?): String {
    if (iso.isNullOrBlank()) return "—"
    return try {
        val instant = Instant.parse(iso)
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")
            .withZone(ZoneId.systemDefault())
            .format(instant)
    } catch (_: Exception) {
        iso
    }
}

fun formatDate(iso: String?): String {
    if (iso.isNullOrBlank()) return "—"
    return try {
        val instant = Instant.parse(iso)
        DateTimeFormatter.ofPattern("yyyy/MM/dd")
            .withZone(ZoneId.systemDefault())
            .format(instant)
    } catch (_: Exception) {
        iso
    }
}

@Composable
fun rememberSnackbar(): SnackbarHostState =
    LocalSnackbarHostState.current
