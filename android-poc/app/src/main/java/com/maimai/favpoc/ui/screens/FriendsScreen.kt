package com.maimai.favpoc.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.FriendBestsResult
import com.maimai.favpoc.data.FriendHistoryItem
import com.maimai.favpoc.data.FriendRow
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.computeB50
import com.maimai.favpoc.data.difficultyColor
import com.maimai.favpoc.data.difficultyShortName
import com.maimai.favpoc.data.difficultyTextColor
import com.maimai.favpoc.data.formatFcLabel
import com.maimai.favpoc.data.formatFsLabel
import com.maimai.favpoc.data.formatRating
import com.maimai.favpoc.ui.components.ChartTypeBadge
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.PlayerAvatar
import com.maimai.favpoc.ui.components.PlayerCard
import com.maimai.favpoc.ui.components.SectionTitle
import com.maimai.favpoc.ui.components.formatDateTime
import com.maimai.favpoc.ui.theme.Danger
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.Violet
import com.maimai.favpoc.ui.theme.toComposeColor
import kotlinx.coroutines.launch
import java.util.Locale

private enum class FriendDetailTab(val label: String) {
    PROFILE("主页"),
    B50("B50"),
    HISTORY("游玩记录"),
}

private enum class FriendB50Filter(val label: String) {
    ALL("全部"),
    B35("B35"),
    B15("B15"),
}

@Composable
fun FriendsScreen(
    repo: MaiRepository,
    songs: List<Song>,
    onOpenSong: (Song, ChartType, Int) -> Unit,
    onClose: (() -> Unit)? = null,
) {
    val friends by repo.friends.collectAsStateWithLifecycle()
    val songMap = remember(songs) { songs.associateBy { it.id } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCode by rememberSaveable { mutableStateOf<Long?>(null) }
    var addOpen by rememberSaveable { mutableStateOf(false) }

    val selectedFriend = remember(friends, selectedCode) {
        selectedCode?.let { code -> friends.firstOrNull { it.friendCode == code } }
    }

    BackHandler(enabled = addOpen || selectedFriend != null || onClose != null) {
        when {
            addOpen -> addOpen = false
            selectedFriend != null -> selectedCode = null
            else -> onClose?.invoke()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface2),
    ) {
        if (selectedFriend == null) {
            FriendsListView(
                friends = friends,
                onSelect = { selectedCode = it.friendCode },
                onAddClick = { addOpen = true },
                onClose = onClose,
            )
        } else {
            FriendDetailView(
                repo = repo,
                friend = selectedFriend,
                songMap = songMap,
                songs = songs,
                onOpenSong = onOpenSong,
                onBack = { selectedCode = null },
                onDeleted = {
                    selectedCode = null
                    Toast.makeText(context, "已移除搭子", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    if (addOpen) {
        AddFriendSheet(
            onLookup = { query, isQq -> repo.lookupFriend(query, isQq) },
            onSave = { preview, alias ->
                scope.launch {
                    val saved = repo.saveFriend(preview.copy(alias = alias.trim()))
                    addOpen = false
                    selectedCode = saved.friendCode
                    Toast.makeText(context, "已添加「${saved.displayName()}」", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { addOpen = false },
        )
    }
}

@Composable
private fun FriendsListView(
    friends: List<FriendRow>,
    onSelect: (FriendRow) -> Unit,
    onAddClick: () -> Unit,
    onClose: (() -> Unit)?,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onClose != null) {
                MaiIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    onClick = onClose,
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "我的搭子",
                    color = InkText,
                    fontSize = if (onClose == null) 22.sp else 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    if (friends.isEmpty()) "输入好友码或 QQ 号即可添加" else "共 ${friends.size} 位 · 点进查看主页、B50 与游玩记录",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Pink)
                    .clickable(onClick = onAddClick)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.PersonAdd,
                    contentDescription = "添加搭子",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    "添加",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        if (friends.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    EmptyState(
                        title = "还没有添加搭子",
                        desc = "输入对方在落雪的好友码或绑定 QQ 号，就能查看搭子名片、B50（支持存图）与最近游玩记录。",
                        icon = Icons.Rounded.Group,
                    )
                    MaiPrimaryButton(
                        text = "添加第一个搭子",
                        icon = Icons.Rounded.Add,
                        modifier = Modifier.padding(horizontal = 24.dp),
                        onClick = onAddClick,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(friends, key = { it.friendCode }) { friend ->
                    FriendSummaryCard(
                        friend = friend,
                        onClick = { onSelect(friend) },
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun FriendSummaryCard(
    friend: FriendRow,
    onClick: () -> Unit,
) {
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerAvatar(
                iconId = friend.iconId,
                name = friend.displayName(),
                size = 50.dp,
                corner = 14.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = friend.displayName(),
                        color = InkText,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (friend.alias.isNotBlank() && friend.name.isNotBlank() && friend.alias != friend.name) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "(${friend.name})",
                            color = Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Pink.copy(alpha = 0.12f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            "DX ${formatRating(friend.rating)}",
                            color = Pink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Text(
                        friend.uploadTime?.let { "更新 ${formatDateTime(it)}" } ?: "好友码 ${friend.friendCode}",
                        color = Muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun AddFriendSheet(
    onLookup: suspend (String, Boolean) -> Result<FriendRow>,
    onSave: (FriendRow, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var byQq by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var alias by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<FriendRow?>(null) }

    fun doLookup() {
        val cleaned = query.trim()
        if (cleaned.isEmpty() || searching) return
        searching = true
        error = null
        preview = null
        scope.launch {
            val res = onLookup(cleaned, byQq)
            searching = false
            res.onSuccess { preview = it }
                .onFailure { error = it.message ?: "查找失败" }
        }
    }

    MaiSheet(onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "添加搭子",
                color = InkText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f),
            )
            MaiIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "关闭",
                modifier = Modifier.size(34.dp),
                onClick = onDismiss,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "对方需已在落雪上传过成绩，并开启第三方信息/成绩授权",
            color = Muted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MaiChip(
                text = "好友码",
                active = !byQq,
                onClick = {
                    byQq = false
                    error = null
                    preview = null
                },
            )
            MaiChip(
                text = "QQ 号",
                active = byQq,
                onClick = {
                    byQq = true
                    error = null
                    preview = null
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { value ->
                    query = value.filter { it.isDigit() }
                    error = null
                },
                placeholder = {
                    Text(
                        if (byQq) "输入对方在落雪绑定的 QQ 号" else "输入 15 位好友码",
                        fontSize = 13.sp,
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = { doLookup() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Pink,
                    unfocusedBorderColor = Line.copy(alpha = 0.14f),
                    focusedContainerColor = Surface2,
                    unfocusedContainerColor = Surface2,
                ),
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (query.isNotBlank() && !searching) Pink else Pink.copy(alpha = 0.45f))
                    .clickable(enabled = query.isNotBlank() && !searching) { doLookup() }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (searching) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = "查找",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                error!!,
                color = Danger,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        preview?.let { found ->
            Spacer(Modifier.height(14.dp))
            PlayerCard(
                prober = found.toProberRow(),
                scores = emptyList(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = alias,
                onValueChange = { alias = it },
                placeholder = { Text("备注名（选填，例如：机厅搭子）", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Pink,
                    unfocusedBorderColor = Line.copy(alpha = 0.14f),
                    focusedContainerColor = Surface2,
                    unfocusedContainerColor = Surface2,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            MaiPrimaryButton(
                text = "添加到搭子列表",
                icon = Icons.Rounded.Add,
                onClick = { onSave(found, alias) },
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun FriendDetailView(
    repo: MaiRepository,
    friend: FriendRow,
    songMap: Map<Int, Song>,
    songs: List<Song>,
    onOpenSong: (Song, ChartType, Int) -> Unit,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var activeTab by remember(friend.friendCode) { mutableStateOf(FriendDetailTab.PROFILE) }
    var b50Filter by remember(friend.friendCode) { mutableStateOf(FriendB50Filter.ALL) }
    var fullB50Open by remember(friend.friendCode) { mutableStateOf(false) }

    var bests by remember(friend.friendCode) { mutableStateOf<FriendBestsResult?>(null) }
    var bestsLoading by remember(friend.friendCode) { mutableStateOf(false) }
    var bestsError by remember(friend.friendCode) { mutableStateOf<String?>(null) }

    var history by remember(friend.friendCode) { mutableStateOf<List<FriendHistoryItem>?>(null) }
    var historyLoading by remember(friend.friendCode) { mutableStateOf(false) }
    var historyError by remember(friend.friendCode) { mutableStateOf<String?>(null) }

    var refreshingProfile by remember { mutableStateOf(false) }
    var editAliasOpen by remember { mutableStateOf(false) }
    var deleteConfirmOpen by remember { mutableStateOf(false) }

    fun loadBests(force: Boolean = false) {
        if (bestsLoading || (!force && bests != null)) return
        bestsLoading = true
        bestsError = null
        scope.launch {
            repo.fetchFriendBests(friend.friendCode)
                .onSuccess { bests = it }
                .onFailure { bestsError = it.message ?: "B50 获取失败" }
            bestsLoading = false
        }
    }

    fun loadHistory(force: Boolean = false) {
        if (historyLoading || (!force && history != null)) return
        historyLoading = true
        historyError = null
        scope.launch {
            repo.fetchFriendHistory(friend.friendCode)
                .onSuccess { history = it }
                .onFailure { historyError = it.message ?: "游玩记录获取失败" }
            historyLoading = false
        }
    }

    fun refreshCurrent() {
        if (!refreshingProfile) {
            refreshingProfile = true
            scope.launch {
                repo.refreshFriendProfile(friend.friendCode)
                    .onFailure {
                        Toast.makeText(context, it.message ?: "名片刷新失败", Toast.LENGTH_SHORT).show()
                    }
                refreshingProfile = false
            }
        }
        when (activeTab) {
            FriendDetailTab.PROFILE -> loadBests(force = true)
            FriendDetailTab.B50 -> loadBests(force = true)
            FriendDetailTab.HISTORY -> loadHistory(force = true)
        }
    }

    LaunchedEffect(friend.friendCode, activeTab) {
        when (activeTab) {
            FriendDetailTab.PROFILE -> if (bests == null && bestsError == null) loadBests()
            FriendDetailTab.B50 -> loadBests()
            FriendDetailTab.HISTORY -> loadHistory()
        }
    }

    val bestsScores = bests?.scores.orEmpty()
    val b50Summary = remember(bestsScores, songMap, friend) {
        if (bestsScores.isEmpty()) null else computeB50(bestsScores, songMap)
    }
    val proberForFriend = remember(friend, b50Summary, bests) {
        friend.toProberRow(
            b35Floor = b50Summary?.b35Floor ?: 0,
            b15Floor = b50Summary?.b15Floor ?: 0,
            b35Sum = bests?.standardTotal ?: b50Summary?.b35Sum ?: 0,
            b15Sum = bests?.dxTotal ?: b50Summary?.b15Sum ?: 0,
        )
    }

    if (fullB50Open) {
        B50Screen(
            songs = songs,
            scores = bestsScores,
            prober = proberForFriend,
            initialFilter = "all",
            onOpenSong = onOpenSong,
            onClose = { fullB50Open = false },
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MaiIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    friend.displayName(),
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "好友码 ${friend.friendCode}",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MaiIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "刷新",
                    enabled = !refreshingProfile,
                    onClick = ::refreshCurrent,
                )
                MaiIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = "修改备注",
                    onClick = { editAliasOpen = true },
                )
                MaiIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "移除搭子",
                    tint = Danger,
                    onClick = { deleteConfirmOpen = true },
                )
            }
        }

        // Sub tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FriendDetailTab.entries.forEach { tab ->
                MaiChip(
                    text = tab.label,
                    active = activeTab == tab,
                    onClick = { activeTab = tab },
                )
            }
        }

        when (activeTab) {
            FriendDetailTab.PROFILE -> FriendProfileTab(
                friend = friend,
                prober = proberForFriend,
                bests = bests,
                bestsLoading = bestsLoading,
                bestsError = bestsError,
                onCopyCode = {
                    clipboard.setText(AnnotatedString(friend.friendCode.toString()))
                    Toast.makeText(context, "已复制好友码", Toast.LENGTH_SHORT).show()
                },
                onOpenB50 = { activeTab = FriendDetailTab.B50 },
                onOpenFullB50 = { fullB50Open = true },
                onOpenHistory = { activeTab = FriendDetailTab.HISTORY },
            )

            FriendDetailTab.B50 -> FriendB50Tab(
                bests = bests,
                summaryScores = bestsScores,
                loading = bestsLoading,
                error = bestsError,
                filter = b50Filter,
                songMap = songMap,
                onFilterChange = { b50Filter = it },
                onRetry = { loadBests(force = true) },
                onOpenPoster = { fullB50Open = true },
                onOpenSong = onOpenSong,
            )

            FriendDetailTab.HISTORY -> FriendHistoryTab(
                items = history,
                loading = historyLoading,
                error = historyError,
                songMap = songMap,
                onRetry = { loadHistory(force = true) },
                onOpenSong = onOpenSong,
            )
        }
    }

    if (editAliasOpen) {
        var draftAlias by remember(friend.friendCode, editAliasOpen) { mutableStateOf(friend.alias) }
        AlertDialog(
            onDismissRequest = { editAliasOpen = false },
            containerColor = SurfaceWhite,
            title = { Text("修改备注名", color = InkText, fontWeight = FontWeight.Black) },
            text = {
                OutlinedTextField(
                    value = draftAlias,
                    onValueChange = { draftAlias = it },
                    placeholder = { Text("留空则显示游戏昵称「${friend.name}」", fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Pink,
                        unfocusedBorderColor = Line.copy(alpha = 0.14f),
                        focusedContainerColor = Surface2,
                        unfocusedContainerColor = Surface2,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        editAliasOpen = false
                        scope.launch {
                            repo.updateFriendAlias(friend.friendCode, draftAlias)
                            Toast.makeText(context, "备注已更新", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text("保存", color = Pink, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { editAliasOpen = false }) {
                    Text("取消", color = SubText, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (deleteConfirmOpen) {
        AlertDialog(
            onDismissRequest = { deleteConfirmOpen = false },
            containerColor = SurfaceWhite,
            title = { Text("移除搭子", color = InkText, fontWeight = FontWeight.Black) },
            text = {
                Text(
                    "确定把「${friend.displayName()}」从本地搭子列表里移除吗？",
                    color = SubText,
                    fontSize = 13.5.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteConfirmOpen = false
                        scope.launch {
                            repo.removeFriend(friend.friendCode)
                            onDeleted()
                        }
                    },
                ) {
                    Text("移除", color = Danger, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmOpen = false }) {
                    Text("取消", color = SubText, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun FriendProfileTab(
    friend: FriendRow,
    prober: com.maimai.favpoc.data.ProberRow,
    bests: FriendBestsResult?,
    bestsLoading: Boolean,
    bestsError: String?,
    onCopyCode: () -> Unit,
    onOpenB50: () -> Unit,
    onOpenFullB50: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlayerCard(
            prober = prober,
            scores = bests?.scores.orEmpty(),
        )

        MaiCard(contentPadding = PaddingValues(14.dp)) {
            Text(
                "玩家资料",
                color = SubText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(10.dp))
            ProfileMetaRow(
                label = "游戏昵称",
                value = friend.name.ifBlank { "—" },
            )
            ProfileMetaRow(
                label = "好友码",
                value = "${friend.friendCode}（点此复制）",
                valueColor = Pink,
                onClick = onCopyCode,
            )
            if (!friend.trophyName.isNullOrBlank()) {
                ProfileMetaRow(label = "称号", value = friend.trophyName)
            }
            if ((friend.courseRank ?: 0) > 0 || (friend.classRank ?: 0) > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "段位 / 阶级",
                        color = Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MaiAssets.courseBadge(friend.courseRank)?.takeIf { (friend.courseRank ?: 0) > 0 }?.let { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = "段位",
                                modifier = Modifier.height(22.dp),
                                contentScale = ContentScale.Fit,
                            )
                        }
                        MaiAssets.classBadge(friend.classRank)?.takeIf { (friend.classRank ?: 0) > 0 }?.let { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = "阶级",
                                modifier = Modifier.height(22.dp),
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }
                }
            }
            if ((friend.star ?: 0) > 0) {
                ProfileMetaRow(label = "星星数", value = "★ ${friend.star}")
            }
            ProfileMetaRow(
                label = "落雪传分时间",
                value = formatDateTime(friend.uploadTime),
            )
        }

        MaiCard(
            onClick = onOpenB50,
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "B50 概览",
                    color = SubText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "展开全部",
                    color = Pink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Pink,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            when {
                bests != null -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatMiniBox(
                            label = "B35 旧曲",
                            value = formatRating(bests.standardTotal),
                            accent = Pink,
                            modifier = Modifier.weight(1f),
                        )
                        StatMiniBox(
                            label = "B15 新曲",
                            value = formatRating(bests.dxTotal),
                            accent = Teal,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    MaiGhostButton(
                        text = "查看完整 B50 / 存海豹图",
                        icon = Icons.Rounded.Download,
                        onClick = onOpenFullB50,
                    )
                }
                bestsLoading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(color = Pink, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Text("正在加载 B50…", color = Muted, fontSize = 12.sp)
                    }
                }
                bestsError != null -> {
                    Text(bestsError, color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        MaiGhostButton(
            text = "查看最近游玩记录",
            icon = Icons.Rounded.History,
            onClick = onOpenHistory,
        )
    }
}

@Composable
private fun ProfileMetaRow(
    label: String,
    value: String,
    valueColor: Color = InkText,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            color = valueColor,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatMiniBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        Text(value, color = InkText, fontSize = 18.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun FriendB50Tab(
    bests: FriendBestsResult?,
    summaryScores: List<ScoreRow>,
    loading: Boolean,
    error: String?,
    filter: FriendB50Filter,
    songMap: Map<Int, Song>,
    onFilterChange: (FriendB50Filter) -> Unit,
    onRetry: () -> Unit,
    onOpenPoster: () -> Unit,
    onOpenSong: (Song, ChartType, Int) -> Unit,
) {
    when {
        loading && bests == null -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Pink, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
            }
        }
        error != null && bests == null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EmptyState(
                        title = "无法获取 B50",
                        desc = error,
                        icon = Icons.Rounded.AutoAwesome,
                    )
                    MaiGhostButton(
                        text = "重试",
                        icon = Icons.Rounded.Refresh,
                        modifier = Modifier.padding(horizontal = 40.dp),
                        onClick = onRetry,
                    )
                }
            }
        }
        summaryScores.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "暂无 B50 成绩",
                    desc = "对方尚未在落雪上传有效谱面成绩。",
                    icon = Icons.Rounded.AutoAwesome,
                )
            }
        }
        else -> {
            val summary = remember(summaryScores, songMap) { computeB50(summaryScores, songMap) }
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FriendB50Filter.entries.forEach { item ->
                        val count = when (item) {
                            FriendB50Filter.ALL -> summary.b35.size + summary.b15.size
                            FriendB50Filter.B35 -> summary.b35.size
                            FriendB50Filter.B15 -> summary.b15.size
                        }
                        MaiChip(
                            text = "${item.label} ($count)",
                            active = filter == item,
                            onClick = { onFilterChange(item) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Pink)
                            .clickable(onClick = onOpenPoster)
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = "存图",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "存图",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (filter == FriendB50Filter.ALL || filter == FriendB50Filter.B35) {
                        item(key = "f_h_b35") {
                            SectionTitle(
                                text = "BEST 35 · 旧曲 (${summary.b35.size}/35)",
                                action = {
                                    Text(
                                        "合计 ${bests?.standardTotal ?: summary.b35Sum}",
                                        color = Pink,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                },
                            )
                        }
                        itemsIndexed(summary.b35, key = { _, r -> "fb35_${r.key}" }) { index, row ->
                            val song = songMap[row.songId]
                            B50ScoreCard(
                                rankNum = index + 1,
                                score = row,
                                song = song,
                                onClick = { song?.let { onOpenSong(it, row.chartType, row.levelIndex) } },
                            )
                        }
                    }

                    if (filter == FriendB50Filter.ALL || filter == FriendB50Filter.B15) {
                        item(key = "f_h_b15") {
                            Spacer(Modifier.height(4.dp))
                            SectionTitle(
                                text = "BEST 15 · 新曲 (${summary.b15.size}/15)",
                                action = {
                                    Text(
                                        "合计 ${bests?.dxTotal ?: summary.b15Sum}",
                                        color = Teal,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                },
                            )
                        }
                        itemsIndexed(summary.b15, key = { _, r -> "fb15_${r.key}" }) { index, row ->
                            val song = songMap[row.songId]
                            B50ScoreCard(
                                rankNum = index + 1,
                                score = row,
                                song = song,
                                onClick = { song?.let { onOpenSong(it, row.chartType, row.levelIndex) } },
                            )
                        }
                    }

                    item(key = "f_b50_pad") { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun FriendHistoryTab(
    items: List<FriendHistoryItem>?,
    loading: Boolean,
    error: String?,
    songMap: Map<Int, Song>,
    onRetry: () -> Unit,
    onOpenSong: (Song, ChartType, Int) -> Unit,
) {
    when {
        loading && items == null -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Pink, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
            }
        }
        error != null && items == null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EmptyState(
                        title = "无法获取游玩记录",
                        desc = error,
                        icon = Icons.Rounded.History,
                    )
                    MaiGhostButton(
                        text = "重试",
                        icon = Icons.Rounded.Refresh,
                        modifier = Modifier.padding(horizontal = 40.dp),
                        onClick = onRetry,
                    )
                }
            }
        }
        items.isNullOrEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "暂无游玩记录",
                    desc = "落雪尚未记录到该玩家近期的成绩更新。",
                    icon = Icons.Rounded.History,
                )
            }
        }
        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = items,
                    key = { index, item -> "${item.songId}_${item.chartType}_${item.levelIndex}_${item.uploadTime}_$index" },
                ) { _, item ->
                    val song = songMap[item.songId]
                    FriendHistoryCard(
                        item = item,
                        song = song,
                        onClick = { song?.let { onOpenSong(it, item.chartType, item.levelIndex) } },
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun FriendHistoryCard(
    item: FriendHistoryItem,
    song: Song?,
    onClick: () -> Unit,
) {
    val chart = song?.chart(item.chartType, item.levelIndex)
    val diffBg = difficultyColor(item.levelIndex).toComposeColor()
    val diffFg = difficultyTextColor(item.levelIndex).toComposeColor()
    val fcLabel = formatFcLabel(item.fc)
    val fsLabel = formatFsLabel(item.fs)
    val rankAsset = MaiAssets.rankIcon(item.rate)
    val timeText = (item.playTime?.takeIf { it.isNotBlank() } ?: item.uploadTime)
        ?.let { formatDateTime(it) }
        ?: "—"

    MaiCard(
        onClick = if (song != null) onClick else null,
        borderColor = diffBg.copy(alpha = 0.28f),
        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(52.dp)) {
                Jacket(
                    song = song,
                    songId = item.songId,
                    modifier = Modifier.fillMaxSize(),
                    corner = 11.dp,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(diffBg)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        chart?.ds?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f", it) }
                            ?: difficultyShortName(item.levelIndex),
                        color = diffFg,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 10.sp,
                    )
                }
            }

            Spacer(Modifier.width(11.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song?.title ?: item.songName.ifBlank { "#${item.songId}" },
                    color = InkText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ChartTypeBadge(type = item.chartType, compact = true)
                    Text(
                        difficultyShortName(item.levelIndex),
                        color = SubText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (item.dxScore > 0) {
                        Text(
                            "DX ${item.dxScore}",
                            color = Muted,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    timeText,
                    color = Muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (rankAsset != null) {
                        AsyncImage(
                            model = rankAsset,
                            contentDescription = item.rate,
                            modifier = Modifier.height(15.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    Text(
                        String.format(Locale.US, "%.4f%%", item.achievements),
                        color = InkText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                if (fcLabel != null || fsLabel != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (fcLabel != null) {
                            HistoryBadge(
                                text = fcLabel,
                                bg = if (fcLabel.startsWith("AP")) Orange else Color(0xFF16A34A),
                            )
                        }
                        if (fsLabel != null) {
                            HistoryBadge(
                                text = fsLabel,
                                bg = if (fsLabel.startsWith("FDX")) Violet else Sky,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryBadge(text: String, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 4.5.dp, vertical = 1.dp),
    ) {
        Text(
            text,
            color = Color.White,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Black,
            lineHeight = 10.sp,
        )
    }
}
