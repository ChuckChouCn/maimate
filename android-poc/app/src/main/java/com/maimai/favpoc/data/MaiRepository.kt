package com.maimai.favpoc.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.random.Random

data class InitState(
    val ready: Boolean = false,
    val message: String = "正在准备…",
    val error: String? = null,
)

data class ActionResult(val ok: Boolean, val error: String? = null)

/** 本机数据上传落雪的结果：成绩变化条数、跳过条数 + 名片收藏品是否同步成功。 */
data class LxnsUploadResult(
    val changed: Int,
    val skipped: Int,
    val profileSynced: Boolean,
    val profileError: String?,
)

class MaiRepository(context: Context) {
    private val appContext = context.applicationContext
    private val helper = MaiDatabase(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    private val _initState = MutableStateFlow(InitState())
    val initState: StateFlow<InitState> = _initState.asStateFlow()

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private val _slots = MutableStateFlow<List<SlotRow>>(emptyList())
    val slots: StateFlow<List<SlotRow>> = _slots.asStateFlow()

    private val _playlists = MutableStateFlow<List<PlaylistRow>>(emptyList())
    val playlists: StateFlow<List<PlaylistRow>> = _playlists.asStateFlow()

    private val _playlistItems = MutableStateFlow<List<PlaylistItemRow>>(emptyList())
    val playlistItems: StateFlow<List<PlaylistItemRow>> = _playlistItems.asStateFlow()

    private val _scores = MutableStateFlow<List<ScoreRow>>(emptyList())
    val scores: StateFlow<List<ScoreRow>> = _scores.asStateFlow()

    private val _prober = MutableStateFlow<ProberRow?>(null)
    val prober: StateFlow<ProberRow?> = _prober.asStateFlow()

    private val _settings = MutableStateFlow<Map<String, String>>(emptyMap())
    val settings: StateFlow<Map<String, String>> = _settings.asStateFlow()

    private val _latestSnapshot = MutableStateFlow<SnapshotRow?>(null)
    val latestSnapshot: StateFlow<SnapshotRow?> = _latestSnapshot.asStateFlow()

    private val _latestCommittedSnapshot = MutableStateFlow<SnapshotRow?>(null)
    val latestCommittedSnapshot: StateFlow<SnapshotRow?> = _latestCommittedSnapshot.asStateFlow()

    private val _snapshotCount = MutableStateFlow(0)
    val snapshotCount: StateFlow<Int> = _snapshotCount.asStateFlow()

    private val _chartTags = MutableStateFlow(ChartTagCatalog.EMPTY)
    val chartTags: StateFlow<ChartTagCatalog> = _chartTags.asStateFlow()

    private val _friends = MutableStateFlow<List<FriendRow>>(emptyList())
    val friends: StateFlow<List<FriendRow>> = _friends.asStateFlow()

    @Volatile
    private var initInFlight = false

    fun init() {
        synchronized(this) {
            if (initInFlight || _initState.value.ready) return
            initInFlight = true
        }
        scope.launch {
            try {
                ensureSeed { message ->
                    _initState.value = InitState(ready = false, message = message)
                }
                refreshAll()
                _initState.value = InitState(ready = true, message = "准备完成")
            } catch (e: Exception) {
                _initState.value = InitState(
                    ready = false,
                    message = "曲库初始化失败",
                    error = e.message ?: e.javaClass.simpleName,
                )
            } finally {
                synchronized(this@MaiRepository) {
                    initInFlight = false
                }
            }
        }
    }

    fun setInitMessage(message: String) {
        if (!_initState.value.ready) {
            _initState.value = InitState(ready = false, message = message)
        }
    }

    // ------------------------------------------------------------------
    // One-time migration from the old WebView / IndexedDB build
    // ------------------------------------------------------------------

    suspend fun shouldTryLegacyMigration(): Boolean = withContext(Dispatchers.IO) {
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_LEGACY_MIGRATION_CHECKED, false)) {
            return@withContext false
        }
        val db = helper.readableDatabase
        val personal = count(db, "slots") +
            count(db, "playlists") +
            count(db, "scores") +
            count(db, "snapshots")
        if (personal > 0) {
            prefs.edit().putBoolean(KEY_LEGACY_MIGRATION_CHECKED, true).apply()
            false
        } else {
            true
        }
    }

    fun markLegacyMigrationChecked() {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LEGACY_MIGRATION_CHECKED, true)
            .apply()
    }

    /**
     * Imports the JSON produced by assets/migrate.html. The native database is
     * expected to be empty here; nothing is deleted, so a partial or repeated
     * import cannot wipe existing native data.
     */
    suspend fun importLegacy(payload: JSONObject): Result<Unit> = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                if (!payload.optBoolean("exists")) return@withContext Result.success(Unit)
                val data = payload.optJSONObject("data")
                    ?: return@withContext Result.success(Unit)
                val db = helper.writableDatabase
                db.beginTransaction()
                try {
                    forEachObject(data.optJSONArray("settings")) { row ->
                        val key = row.optString("key")
                        if (key.isNotBlank() && key != "seedVersion") {
                            putSettingBlocking(db, key, row.optString("value"))
                        }
                    }
                    forEachObject(data.optJSONArray("playlists")) {
                        insertPlaylist(db, playlistFromJson(it))
                    }
                    forEachObject(data.optJSONArray("playlistItems")) {
                        insertPlaylistItem(db, playlistItemFromJson(it))
                    }
                    forEachObject(data.optJSONArray("slots")) {
                        insertSlot(db, slotFromJson(it))
                    }
                    forEachObject(data.optJSONArray("scores")) {
                        insertScore(db, scoreFromJson(it))
                    }
                    forEachObject(data.optJSONArray("prober")) {
                        insertProber(db, proberFromJson(it))
                    }
                    forEachObject(data.optJSONArray("snapshots")) {
                        val snapshot = snapshotFromJson(it)
                        db.insertWithOnConflict(
                            "snapshots",
                            null,
                            snapshotValues(
                                snapshot.copy(status = snapshot.status.ifBlank { "committed" }),
                            ),
                            SQLiteDatabase.CONFLICT_REPLACE,
                        )
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                refreshAll()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    // ------------------------------------------------------------------
    // Seed
    // ------------------------------------------------------------------

    private fun ensureSeed(onProgress: (String) -> Unit) {
        val db = helper.writableDatabase
        val existing = count(db, "songs")
        val seedVersion = getSettingBlocking(db, "seedVersion")
        if (existing > 0 && seedVersion == SEED_VERSION) return

        onProgress(if (existing > 0) "正在更新内置曲库…" else "首次启动，正在导入内置曲库…")
        val text = appContext.assets.open("seed/songs.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val payload = JSONObject(text)
        val songsJson = payload.optJSONArray("songs")
            ?: throw IllegalStateException("内置曲库格式错误")
        if (songsJson.length() == 0) throw IllegalStateException("内置曲库为空")

        val songs = ArrayList<Song>(songsJson.length())
        for (i in 0 until songsJson.length()) {
            val json = songsJson.optJSONObject(i) ?: continue
            songs.add(songFromJson(json))
        }

        db.beginTransaction()
        try {
            db.delete("songs", null, null)
            songs.forEachIndexed { index, song ->
                insertSong(db, song)
                if (index % 120 == 119) {
                    onProgress("正在导入曲库 ${index + 1} / ${songs.size}")
                }
            }
            pruneRemovedSongData(db, songs.mapTo(HashSet()) { it.id })
            putSettingBlocking(db, "seedVersion", SEED_VERSION)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        onProgress("曲库准备完成，共 ${songs.size} 首")
    }

    private fun refreshAll() {
        val db = helper.readableDatabase
        _songs.value = readSongs(db)
        _slots.value = readSlots(db)
        _playlists.value = readPlaylists(db)
        _playlistItems.value = readPlaylistItems(db)
        _scores.value = readScores(db)
        _prober.value = readProber(db)
        _settings.value = readSettings(db)
        _chartTags.value = ChartTagStore.load(appContext)
        _friends.value = readFriends(db)
        refreshSnapshotState(db)
    }

    // ------------------------------------------------------------------
    // Slots
    // ------------------------------------------------------------------

    suspend fun addSlot(
        songId: Int,
        chartType: ChartType,
        levelIndex: Int,
        targetAchievement: Double,
        source: String = "manual",
    ): ActionResult = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            if (count(db, "slots") >= SLOT_LIMIT) {
                return@withContext ActionResult(false, "收藏夹已满（30/30）")
            }
            val exists = db.rawQuery(
                "SELECT 1 FROM slots WHERE song_id = ? LIMIT 1",
                arrayOf(songId.toString()),
            ).use { it.moveToFirst() }
            if (exists) return@withContext ActionResult(false, "这首歌已经在收藏夹里了")

            val lastOrder = db.rawQuery("SELECT MAX(sort_order) FROM slots", null).use {
                if (it.moveToFirst()) it.getInt(0) else -1
            }
            val values = ContentValues().apply {
                put("id", newId("slot"))
                put("song_id", songId)
                put("chart_type", chartType.name)
                put("level_index", levelIndex)
                put("target", targetAchievement)
                put("sort_order", lastOrder + 1)
                put("source", source)
                put("created_at", nowIso())
            }
            db.insert("slots", null, values)
            // A hand-added slot means favorites no longer mirror a playlist.
            db.delete("settings", "key = ?", arrayOf(SETTING_FAVORITE_PLAYLIST))
            _slots.value = readSlots(db)
            _settings.value = readSettings(db)
            ActionResult(true)
        }
    }

    suspend fun updateSlot(
        id: String,
        chartType: ChartType,
        levelIndex: Int,
        targetAchievement: Double,
    ) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val values = ContentValues().apply {
                put("chart_type", chartType.name)
                put("level_index", levelIndex)
                put("target", targetAchievement)
            }
            db.update("slots", values, "id = ?", arrayOf(id))
            _slots.value = readSlots(db)
        }
    }

    suspend fun updateSlotTarget(id: String, target: Double) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val values = ContentValues().apply { put("target", target) }
            db.update("slots", values, "id = ?", arrayOf(id))
            _slots.value = readSlots(db)
        }
    }

    suspend fun updateSlotChart(id: String, chartType: ChartType, levelIndex: Int) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val values = ContentValues().apply {
                put("chart_type", chartType.name)
                put("level_index", levelIndex)
            }
            db.update("slots", values, "id = ?", arrayOf(id))
            _slots.value = readSlots(db)
        }
    }

    suspend fun clearSlots() = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.delete("slots", null, null)
            db.delete("settings", "key = ?", arrayOf(SETTING_FAVORITE_PLAYLIST))
            _slots.value = emptyList()
            _settings.value = readSettings(db)
        }
    }

    suspend fun removeSlot(id: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.delete("slots", "id = ?", arrayOf(id))
            normalizeSlotOrder(db)
            _slots.value = readSlots(db)
        }
    }

    suspend fun moveSlot(id: String, direction: Int) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val slots = readSlots(db).toMutableList()
            val index = slots.indexOfFirst { it.id == id }
            if (index < 0) return@withContext
            val target = index + direction
            if (target !in slots.indices) return@withContext
            val swapped = slots[index]
            slots[index] = slots[target]
            slots[target] = swapped
            slots.forEachIndexed { order, slot ->
                db.update(
                    "slots",
                    ContentValues().apply { put("sort_order", order) },
                    "id = ?",
                    arrayOf(slot.id),
                )
            }
            _slots.value = readSlots(db)
        }
    }

    suspend fun reorderSlots(orderedIds: List<String>) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val slots = readSlots(db)
            val byId = slots.associateBy { it.id }
            val ordered = ArrayList<SlotRow>(slots.size)
            orderedIds.forEach { byId[it]?.let(ordered::add) }
            slots.forEach { if (it !in ordered) ordered.add(it) }
            ordered.forEachIndexed { order, slot ->
                db.update(
                    "slots",
                    ContentValues().apply { put("sort_order", order) },
                    "id = ?",
                    arrayOf(slot.id),
                )
            }
            _slots.value = readSlots(db)
        }
    }

    suspend fun fillSlotsFromPlaylist(playlistId: String): Pair<Int, Int> = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val items = readPlaylistItems(db)
                .filter { it.playlistId == playlistId }
                .sortedBy { it.sortOrder }
            val existingIds = readSlots(db).map { it.songId }.toMutableSet()
            var count = existingIds.size
            var order = (readSlots(db).maxOfOrNull { it.sortOrder } ?: -1) + 1
            var added = 0
            var skipped = 0
            db.beginTransaction()
            try {
                for (item in items) {
                    if (count >= SLOT_LIMIT) break
                    if (!existingIds.add(item.songId)) {
                        skipped++
                        continue
                    }
                    db.insert(
                        "slots",
                        null,
                        ContentValues().apply {
                            put("id", newId("slot"))
                            put("song_id", item.songId)
                            put("chart_type", item.chartType.name)
                            put("level_index", item.levelIndex)
                            put("target", item.targetAchievement)
                            put("sort_order", order++)
                            put("source", "playlist")
                            put("created_at", nowIso())
                        },
                    )
                    count++
                    added++
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            _slots.value = readSlots(db)
            added to skipped
        }
    }

    private fun normalizeSlotOrder(db: SQLiteDatabase) {
        readSlots(db).forEachIndexed { index, slot ->
            db.update(
                "slots",
                ContentValues().apply { put("sort_order", index) },
                "id = ?",
                arrayOf(slot.id),
            )
        }
    }

    /** Replace the whole favorites list with a playlist (its size is capped at 30). */
    suspend fun replaceSlotsFromPlaylist(playlistId: String): Int = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val seeds = playlistSlotSeeds(readPlaylistItems(db), playlistId)
            val count = replaceSlotsLocked(db, seeds)
            putSettingBlocking(db, SETTING_FAVORITE_PLAYLIST, playlistId)
            _settings.value = readSettings(db)
            count
        }
    }

    private fun playlistSlotSeeds(
        items: List<PlaylistItemRow>,
        playlistId: String,
    ): List<SlotSeed> {
        val seen = mutableSetOf<Int>()
        val seeds = ArrayList<SlotSeed>()
        for (item in items.filter { it.playlistId == playlistId }.sortedBy { it.sortOrder }) {
            if (seeds.size >= SLOT_LIMIT) break
            if (!seen.add(item.songId)) continue
            seeds.add(
                SlotSeed(item.songId, item.chartType, item.levelIndex, item.targetAchievement, "playlist"),
            )
        }
        return seeds
    }

    /** Keep the favorites slot mirrored while it is loaded from a playlist. */
    private fun refreshFavoriteMirror(db: SQLiteDatabase, playlistId: String) {
        if (readSettings(db)[SETTING_FAVORITE_PLAYLIST] != playlistId) return
        replaceSlotsLocked(db, playlistSlotSeeds(readPlaylistItems(db), playlistId))
    }

    /**
     * Import remote favorites as a real playlist so the favorites slot always
     * stays playlist-backed. Replace mode overwrites (or creates) the
     * 「机台收藏」playlist; append mode appends to the currently mounted playlist
     * when there is one. Returns added / unmatched counts and the target name.
     */
    suspend fun importRemoteFavorites(
        choices: List<RemoteFavoriteChoice>,
        replace: Boolean,
    ): RemoteImportResult = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val songs = _songs.value
            val settings = _settings.value
            val scores = _scores.value
            val seen = mutableSetOf<Int>()
            var missing = 0
            val matched = ArrayList<SlotSeed>()
            val prefsJson = runCatching {
                JSONObject(settings[SETTING_CHART_PREFS] ?: "{}")
            }.getOrElse { JSONObject() }
            for (choice in choices) {
                if (matched.size >= SLOT_LIMIT) break
                val item = choice.item
                val song = findSongForRemote(item, songs).song
                if (song == null) {
                    missing++
                    continue
                }
                val charts = song.chartsOf(item.chartType)
                val levelIndex = choice.levelIndex.takeIf { it in charts.indices }
                    ?: preferredLevelIndex(song, item.chartType, settings, scores)
                // Remember the confirmed import difficulty for this song.
                prefsJson.put(song.id.toString(), "${item.chartType.name}:$levelIndex")
                if (!seen.add(song.id)) continue
                matched.add(SlotSeed(song.id, item.chartType, levelIndex, 100.5, "wahlap"))
            }
            if (choices.isNotEmpty() && matched.isEmpty()) {
                return@withContext RemoteImportResult(0, missing, null)
            }

            val db = helper.writableDatabase
            if (matched.isNotEmpty()) {
                putSettingBlocking(db, SETTING_CHART_PREFS, prefsJson.toString())
            }
            val now = nowIso()
            val playlists = readPlaylists(db)
            val active = playlists.firstOrNull {
                it.id == readSettings(db)[SETTING_FAVORITE_PLAYLIST]
            }
            val machine = playlists.firstOrNull { it.name == MACHINE_PLAYLIST_NAME }

            val targetId: String
            val targetName: String
            if (!replace && active != null) {
                targetId = active.id
                targetName = active.name
            } else if (machine != null) {
                targetId = machine.id
                targetName = machine.name
            } else {
                targetId = newId("pl")
                targetName = MACHINE_PLAYLIST_NAME
                val lastOrder = playlists.maxOfOrNull { it.sortOrder } ?: -1
                db.insert(
                    "playlists",
                    null,
                    ContentValues().apply {
                        put("id", targetId)
                        put("name", targetName)
                        put("color", MACHINE_PLAYLIST_COLOR)
                        put("sort_order", lastOrder + 1)
                        put("created_at", now)
                        put("updated_at", now)
                    },
                )
            }

            val existing = readPlaylistItems(db)
                .filter { it.playlistId == targetId }
                .sortedBy { it.sortOrder }
            if (replace) db.delete("playlist_items", "playlist_id = ?", arrayOf(targetId))
            val songIds = if (replace) {
                mutableSetOf()
            } else {
                existing.mapTo(mutableSetOf()) { it.songId }
            }
            var count = if (replace) 0 else existing.size
            var order = if (replace) 0 else (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
            var added = 0
            for (seed in matched) {
                if (count >= PLAYLIST_LIMIT) break
                if (!songIds.add(seed.songId)) continue
                db.insert(
                    "playlist_items",
                    null,
                    ContentValues().apply {
                        put("id", newId("pi"))
                        put("playlist_id", targetId)
                        put("song_id", seed.songId)
                        put("chart_type", seed.chartType.name)
                        put("level_index", seed.levelIndex)
                        put("target", seed.target)
                        put("sort_order", order++)
                        put("created_at", now)
                    },
                )
                count++
                added++
            }
            db.update(
                "playlists",
                ContentValues().apply { put("updated_at", now) },
                "id = ?",
                arrayOf(targetId),
            )

            // Mount the playlist so favorites is never a free-floating list.
            replaceSlotsLocked(db, playlistSlotSeeds(readPlaylistItems(db), targetId))
            putSettingBlocking(db, SETTING_FAVORITE_PLAYLIST, targetId)
            _playlists.value = readPlaylists(db)
            _playlistItems.value = readPlaylistItems(db)
            _settings.value = readSettings(db)
            RemoteImportResult(added, missing, targetName)
        }
    }

    private data class SlotSeed(
        val songId: Int,
        val chartType: ChartType,
        val levelIndex: Int,
        val target: Double,
        val source: String,
    )

    private fun replaceSlotsLocked(db: SQLiteDatabase, seeds: List<SlotSeed>): Int {
        val now = nowIso()
        db.beginTransaction()
        try {
            db.delete("slots", null, null)
            seeds.forEachIndexed { index, seed ->
                db.insert(
                    "slots",
                    null,
                    ContentValues().apply {
                        put("id", newId("slot"))
                        put("song_id", seed.songId)
                        put("chart_type", seed.chartType.name)
                        put("level_index", seed.levelIndex)
                        put("target", seed.target)
                        put("sort_order", index)
                        put("source", seed.source)
                        put("created_at", now)
                    },
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _slots.value = readSlots(db)
        return seeds.size
    }

    // ------------------------------------------------------------------
    // Playlists
    // ------------------------------------------------------------------

    suspend fun createPlaylist(name: String, color: String): String = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val lastOrder = db.rawQuery("SELECT MAX(sort_order) FROM playlists", null).use {
                if (it.moveToFirst()) it.getInt(0) else -1
            }
            val id = newId("pl")
            val now = nowIso()
            db.insert(
                "playlists",
                null,
                ContentValues().apply {
                    put("id", id)
                    put("name", name)
                    put("color", color)
                    put("sort_order", lastOrder + 1)
                    put("created_at", now)
                    put("updated_at", now)
                },
            )
            _playlists.value = readPlaylists(db)
            id
        }
    }

    suspend fun renamePlaylist(id: String, name: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.update(
                "playlists",
                ContentValues().apply {
                    put("name", name)
                    put("updated_at", nowIso())
                },
                "id = ?",
                arrayOf(id),
            )
            _playlists.value = readPlaylists(db)
        }
    }

    suspend fun deletePlaylist(id: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val wasFavorite = readSettings(db)[SETTING_FAVORITE_PLAYLIST] == id
            db.beginTransaction()
            try {
                db.delete("playlist_items", "playlist_id = ?", arrayOf(id))
                db.delete("playlists", "id = ?", arrayOf(id))
                if (wasFavorite) {
                    db.delete("settings", "key = ?", arrayOf(SETTING_FAVORITE_PLAYLIST))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            _playlists.value = readPlaylists(db)
            _playlistItems.value = readPlaylistItems(db)
            if (wasFavorite) _settings.value = readSettings(db)
        }
    }

    suspend fun addPlaylistItem(
        playlistId: String,
        songId: Int,
        chartType: ChartType,
        levelIndex: Int,
        targetAchievement: Double,
    ): ActionResult = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val playlistItems = readPlaylistItems(db)
            val existingCount = playlistItems.count { it.playlistId == playlistId }
            if (existingCount >= PLAYLIST_LIMIT) {
                return@withContext ActionResult(false, "歌单最多 30 首，请新建歌单")
            }
            val duplicate = playlistItems.any {
                it.playlistId == playlistId &&
                    it.songId == songId &&
                    it.chartType == chartType &&
                    it.levelIndex == levelIndex
            }
            if (duplicate) return@withContext ActionResult(false, "这首歌已在歌单里了")

            val lastOrder = db.rawQuery(
                "SELECT MAX(sort_order) FROM playlist_items WHERE playlist_id = ?",
                arrayOf(playlistId),
            ).use { if (it.moveToFirst()) it.getInt(0) else -1 }
            db.insert(
                "playlist_items",
                null,
                ContentValues().apply {
                    put("id", newId("pi"))
                    put("playlist_id", playlistId)
                    put("song_id", songId)
                    put("chart_type", chartType.name)
                    put("level_index", levelIndex)
                    put("target", targetAchievement)
                    put("sort_order", lastOrder + 1)
                    put("created_at", nowIso())
                },
            )
            db.update(
                "playlists",
                ContentValues().apply { put("updated_at", nowIso()) },
                "id = ?",
                arrayOf(playlistId),
            )
            refreshFavoriteMirror(db, playlistId)
            _playlistItems.value = readPlaylistItems(db)
            _playlists.value = readPlaylists(db)
            ActionResult(true)
        }
    }

    suspend fun updatePlaylistItem(
        id: String,
        chartType: ChartType,
        levelIndex: Int,
        targetAchievement: Double,
    ): ActionResult = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val items = readPlaylistItems(db)
            val item = items.firstOrNull { it.id == id }
                ?: return@withContext ActionResult(false, "曲目不存在")
            val duplicate = items.any {
                it.id != id &&
                    it.playlistId == item.playlistId &&
                    it.songId == item.songId &&
                    it.chartType == chartType &&
                    it.levelIndex == levelIndex
            }
            if (duplicate) return@withContext ActionResult(false, "这个谱面已经在歌单里了")
            db.update(
                "playlist_items",
                ContentValues().apply {
                    put("chart_type", chartType.name)
                    put("level_index", levelIndex)
                    put("target", targetAchievement)
                },
                "id = ?",
                arrayOf(id),
            )
            db.update(
                "playlists",
                ContentValues().apply { put("updated_at", nowIso()) },
                "id = ?",
                arrayOf(item.playlistId),
            )
            refreshFavoriteMirror(db, item.playlistId)
            _playlistItems.value = readPlaylistItems(db)
            _playlists.value = readPlaylists(db)
            ActionResult(true)
        }
    }

    suspend fun reorderPlaylistItems(playlistId: String, orderedIds: List<String>) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val items = readPlaylistItems(db).filter { it.playlistId == playlistId }
            val byId = items.associateBy { it.id }
            val ordered = ArrayList<PlaylistItemRow>(items.size)
            orderedIds.forEach { byId[it]?.let(ordered::add) }
            items.forEach { if (it !in ordered) ordered.add(it) }
            db.beginTransaction()
            try {
                ordered.forEachIndexed { order, item ->
                    db.update(
                        "playlist_items",
                        ContentValues().apply { put("sort_order", order) },
                        "id = ?",
                        arrayOf(item.id),
                    )
                }
                db.update(
                    "playlists",
                    ContentValues().apply { put("updated_at", nowIso()) },
                    "id = ?",
                    arrayOf(playlistId),
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            refreshFavoriteMirror(db, playlistId)
            _playlistItems.value = readPlaylistItems(db)
            _playlists.value = readPlaylists(db)
        }
    }

    suspend fun updatePlaylistItemChart(
        id: String,
        chartType: ChartType,
        levelIndex: Int,
    ): ActionResult = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val items = readPlaylistItems(db)
            val item = items.firstOrNull { it.id == id }
                ?: return@withContext ActionResult(false, "曲目不存在")
            val duplicate = items.any {
                it.id != id &&
                    it.playlistId == item.playlistId &&
                    it.songId == item.songId &&
                    it.chartType == chartType &&
                    it.levelIndex == levelIndex
            }
            if (duplicate) return@withContext ActionResult(false, "这个谱面已经在歌单里了")
            db.update(
                "playlist_items",
                ContentValues().apply {
                    put("chart_type", chartType.name)
                    put("level_index", levelIndex)
                },
                "id = ?",
                arrayOf(id),
            )
            db.update(
                "playlists",
                ContentValues().apply { put("updated_at", nowIso()) },
                "id = ?",
                arrayOf(item.playlistId),
            )
            refreshFavoriteMirror(db, item.playlistId)
            _playlistItems.value = readPlaylistItems(db)
            _playlists.value = readPlaylists(db)
            ActionResult(true)
        }
    }

    suspend fun removePlaylistItem(id: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val row = readPlaylistItems(db).firstOrNull { it.id == id } ?: return@withContext
            db.delete("playlist_items", "id = ?", arrayOf(id))
            readPlaylistItems(db)
                .filter { it.playlistId == row.playlistId }
                .sortedBy { it.sortOrder }
                .forEachIndexed { index, item ->
                    db.update(
                        "playlist_items",
                        ContentValues().apply { put("sort_order", index) },
                        "id = ?",
                        arrayOf(item.id),
                    )
                }
            refreshFavoriteMirror(db, row.playlistId)
            _playlistItems.value = readPlaylistItems(db)
        }
    }

    suspend fun movePlaylistItem(id: String, direction: Int) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val row = readPlaylistItems(db).firstOrNull { it.id == id } ?: return@withContext
            val items = readPlaylistItems(db)
                .filter { it.playlistId == row.playlistId }
                .sortedBy { it.sortOrder }
                .toMutableList()
            val index = items.indexOfFirst { it.id == id }
            val target = index + direction
            if (index < 0 || target !in items.indices) return@withContext
            val swap = items[index]
            items[index] = items[target]
            items[target] = swap
            items.forEachIndexed { order, item ->
                db.update(
                    "playlist_items",
                    ContentValues().apply { put("sort_order", order) },
                    "id = ?",
                    arrayOf(item.id),
                )
            }
            refreshFavoriteMirror(db, row.playlistId)
            _playlistItems.value = readPlaylistItems(db)
        }
    }

    // ------------------------------------------------------------------
    // Scores / Lxns
    // ------------------------------------------------------------------

    /**
     * 从落雪只拉取成绩，保留本地由官方二维码导入的名片、头像与底板资料。
     */
    suspend fun fetchLxnsScores(token: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val result = LxnsClient.fetchScores(token, _songs.value)
            writeMutex.withLock {
                val db = helper.writableDatabase
                db.beginTransaction()
                try {
                    val existingPlayCounts = readScores(db).associate { it.key to it.playCount }
                    db.delete("scores", null, null)
                    result.scores.forEach { score ->
                        val merged = if (score.playCount > 0) {
                            score
                        } else {
                            score.copy(playCount = existingPlayCounts[score.key] ?: 0)
                        }
                        insertScore(db, merged)
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                _scores.value = readScores(db)
            }
            Result.success(result.scores.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 二维码同步：官方服务器读取全量成绩，覆盖本地成绩与名片；若提供落雪密钥，
     * 再把同一份成绩与名片收藏品（头像 / 姓名框）回传到落雪。
     * 官方读取失败时不会改动本地数据。
     */
    suspend fun importOfficialQr(
        qr: String,
        lxnsToken: String?,
    ): Result<OfficialSyncSummary> = withContext(Dispatchers.IO) {
        try {
            val official = OfficialClient.fetch(qr, _songs.value)
            writeMutex.withLock {
                val db = helper.writableDatabase
                db.beginTransaction()
                try {
                    db.delete("scores", null, null)
                    db.delete("prober", null, null)
                    official.scores.forEach { insertScore(db, it) }
                    insertProber(db, official.prober)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                _scores.value = readScores(db)
                _prober.value = readProber(db)
            }

            val token = lxnsToken?.trim().orEmpty()
            var changed = 0
            var skipped = 0
            var profileSynced = false
            var uploadError: String? = null
            if (token.isNotEmpty()) {
                try {
                    val upload = LxnsClient.uploadScores(token, official.scores, _songs.value)
                    changed = upload.changed
                    skipped = upload.skipped
                } catch (e: Exception) {
                    uploadError = e.message ?: "落雪上传失败"
                }
                if (uploadError == null) {
                    try {
                        profileSynced = LxnsClient.uploadProfileCollections(
                            token,
                            official.prober.iconId,
                            official.prober.plateId,
                            official.prober.frameId,
                        )
                    } catch (e: Exception) {
                        uploadError = e.message ?: "落雪名片上传失败"
                    }
                }
            }

            Result.success(
                OfficialSyncSummary(
                    scoreCount = official.scores.size,
                    rating = official.prober.rating,
                    lxnsTokenPresent = token.isNotEmpty(),
                    lxnsChanged = changed,
                    lxnsSkipped = skipped,
                    lxnsProfileSynced = profileSynced,
                    lxnsError = uploadError,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 把当前本地成绩与名片收藏品回传落雪。不重新扫码，也不改动本地数据。
     * 成绩返回落雪实际记录的变化条数；名片上传失败不会让整个操作失败。
     */
    suspend fun uploadLocalScoresToLxns(token: String): Result<LxnsUploadResult> =
        withContext(Dispatchers.IO) {
            try {
                val local = _scores.value
                if (local.isEmpty()) throw IllegalStateException("本地没有成绩，请先在首页扫码同步")
                val upload = LxnsClient.uploadScores(token, local, _songs.value)

                var profileSynced = false
                var profileError: String? = null
                _prober.value?.let { prober ->
                    try {
                        profileSynced = LxnsClient.uploadProfileCollections(
                            token,
                            prober.iconId,
                            prober.plateId,
                            prober.frameId,
                        )
                    } catch (e: Exception) {
                        profileError = e.message ?: "落雪名片上传失败"
                    }
                }

                Result.success(
                    LxnsUploadResult(
                        changed = upload.changed,
                        skipped = upload.skipped,
                        profileSynced = profileSynced,
                        profileError = profileError,
                    ),
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun clearScores() = writeMutex.withLock {        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                db.delete("scores", null, null)
                db.delete("prober", null, null)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            _scores.value = emptyList()
            _prober.value = null
        }
    }

    suspend fun refreshCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val updated = LxnsClient.refreshCatalog(_songs.value)
            if (updated.isEmpty()) throw IllegalStateException("曲库为空，请稍后重试")
            writeMutex.withLock {
                val db = helper.writableDatabase
                db.beginTransaction()
                try {
                    updated.forEach { insertSong(db, it) }
                    pruneRemovedSongData(db, updated.mapTo(HashSet()) { it.id })
                    putSettingBlocking(db, "catalogUpdatedAt", nowIso())
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                _songs.value = readSongs(db)
                _slots.value = readSlots(db)
                _playlistItems.value = readPlaylistItems(db)
                _scores.value = readScores(db)
                _settings.value = readSettings(db)
            }
            Result.success(updated.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshChartTags(): Result<ChartTagRefreshResult> = withContext(Dispatchers.IO) {
        try {
            val current = _chartTags.value
            val fetched = DxRatingTagClient.fetch(_songs.value, current.etag)
                ?: return@withContext Result.success(
                    ChartTagRefreshResult(
                        updated = false,
                        chartCount = current.charts.size,
                        tagCount = current.tags.size,
                        updatedAt = current.updatedAt,
                    ),
                )
            writeMutex.withLock {
                ChartTagStore.save(appContext, fetched)
                _chartTags.value = fetched
            }
            Result.success(
                ChartTagRefreshResult(
                    updated = true,
                    chartCount = fetched.charts.size,
                    tagCount = fetched.tags.size,
                    updatedAt = fetched.updatedAt,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ------------------------------------------------------------------
    // Friends (via Worker proxy)
    // ------------------------------------------------------------------

    suspend fun lookupFriend(query: String, isQq: Boolean): Result<FriendRow> =
        withContext(Dispatchers.IO) {
            try {
                val digits = query.trim().toLongOrNull()
                    ?: return@withContext Result.failure(
                        IllegalArgumentException(if (isQq) "请输入纯数字 QQ 号" else "请输入纯数字好友码"),
                    )
                val row = if (isQq) {
                    FriendClient.fetchPlayerByQq(digits)
                } else {
                    FriendClient.fetchPlayerByFriendCode(digits)
                }
                Result.success(row)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun saveFriend(friend: FriendRow): FriendRow = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val existing = readFriends(db).firstOrNull { it.friendCode == friend.friendCode }
            val merged = friend.copy(
                alias = friend.alias.ifBlank { existing?.alias.orEmpty() },
                updatedAt = nowIso(),
            )
            insertFriend(db, merged)
            _friends.value = readFriends(db)
            merged
        }
    }

    suspend fun updateFriendAlias(friendCode: Long, alias: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.update(
                "friends",
                ContentValues().apply {
                    put("alias", alias.trim())
                    put("updated_at", nowIso())
                },
                "friend_code = ?",
                arrayOf(friendCode.toString()),
            )
            _friends.value = readFriends(db)
        }
    }

    suspend fun removeFriend(friendCode: Long) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.delete("friends", "friend_code = ?", arrayOf(friendCode.toString()))
            _friends.value = readFriends(db)
        }
    }

    suspend fun refreshFriendProfile(friendCode: Long): Result<FriendRow> =
        withContext(Dispatchers.IO) {
            try {
                val fresh = FriendClient.fetchPlayerByFriendCode(friendCode)
                Result.success(saveFriend(fresh))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchFriendBests(friendCode: Long): Result<FriendBestsResult> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(FriendClient.fetchBests(friendCode, _songs.value))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchFriendHistory(friendCode: Long): Result<List<FriendHistoryItem>> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(FriendClient.fetchScoreHistory(friendCode))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    // ------------------------------------------------------------------
    // Snapshots
    // ------------------------------------------------------------------

    suspend fun saveSnapshot(snapshot: SnapshotRow) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.insertWithOnConflict(
                "snapshots",
                null,
                snapshotValues(snapshot),
                SQLiteDatabase.CONFLICT_REPLACE,
            )
            val count = count(db, "snapshots")
            if (count > 50) {
                db.delete(
                    "snapshots",
                    "id IN (SELECT id FROM snapshots ORDER BY created_at ASC LIMIT ?)",
                    arrayOf((count - 50).toString()),
                )
            }
            refreshSnapshotState(db)
        }
    }

    private fun refreshSnapshotState(db: SQLiteDatabase) {
        val snapshots = readSnapshots(db)
        _latestSnapshot.value = snapshots.firstOrNull()
        _latestCommittedSnapshot.value = snapshots.firstOrNull { it.status == "committed" }
        _snapshotCount.value = snapshots.size
    }

    // ------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------

    suspend fun setSetting(key: String, value: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            putSettingBlocking(db, key, value)
            _settings.value = readSettings(db)
        }
    }

    suspend fun removeSetting(key: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.delete("settings", "key = ?", arrayOf(key))
            _settings.value = readSettings(db)
        }
    }

    suspend fun saveImaginaryPlan(plan: ImaginaryPlan) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val existing = ImaginaryB50Engine.parsePlans(readSettings(db)[SETTING_IMAGINARY_PLANS])
                .filterNot { it.id == plan.id }
            val updated = (listOf(plan.copy(updatedAt = nowIso())) + existing)
                .sortedByDescending { it.updatedAt }
            putSettingBlocking(db, SETTING_IMAGINARY_PLANS, ImaginaryB50Engine.encodePlans(updated))
            _settings.value = readSettings(db)
        }
    }

    suspend fun deleteImaginaryPlan(planId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val updated = ImaginaryB50Engine.parsePlans(readSettings(db)[SETTING_IMAGINARY_PLANS])
                .filterNot { it.id == planId }
            putSettingBlocking(db, SETTING_IMAGINARY_PLANS, ImaginaryB50Engine.encodePlans(updated))
            _settings.value = readSettings(db)
        }
    }

    suspend fun setChartPreference(
        songId: Int,
        type: ChartType,
        levelIndex: Int,
        targetAchievement: Double? = null,
    ) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val prefs = readSettings(db)[SETTING_CHART_PREFS]
                ?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: JSONObject()
            val existingTarget = prefs.optString(songId.toString())
                .split(':')
                .getOrNull(2)
                ?.toDoubleOrNull()
            val finalTarget = targetAchievement ?: existingTarget
            val encoded = if (finalTarget != null) {
                "${type.name}:$levelIndex:${String.format(Locale.US, "%.1f", finalTarget)}"
            } else {
                "${type.name}:$levelIndex"
            }
            prefs.put(songId.toString(), encoded)
            putSettingBlocking(db, SETTING_CHART_PREFS, prefs.toString())
            _settings.value = readSettings(db)
        }
    }

    // ------------------------------------------------------------------
    // Backup
    // ------------------------------------------------------------------

    suspend fun buildBackup(includeSecrets: Boolean = false): JSONObject = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        val settings = readSettings(db)
        val settingsJson = JSONObject()
        settings.forEach { (key, value) ->
            if (includeSecrets || key !in SECRET_SETTINGS) settingsJson.put(key, value)
        }
        JSONObject()
            .put("format", "maimate-backup")
            .put("version", 1)
            .put("exportedAt", nowIso())
            .put("settings", settingsJson)
            .put("playlists", JSONArray(readPlaylists(db).map { it.toJson() }))
            .put("playlistItems", JSONArray(readPlaylistItems(db).map { it.toJson() }))
            .put("slots", JSONArray(readSlots(db).map { it.toJson() }))
            .put("scores", JSONArray(readScores(db).map { it.toJson() }))
            .put("prober", readProber(db)?.toJson() ?: JSONObject.NULL)
            .put("snapshots", JSONArray(readSnapshots(db).map { it.toJson() }))
            .put("friends", JSONArray(readFriends(db).map { it.toJson() }))
    }

    suspend fun restoreBackup(payload: JSONObject): Result<Unit> = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                if (payload.optString("format") != "maimate-backup" || payload.optInt("version") != 1) {
                    return@withContext Result.failure(IllegalArgumentException("不是有效的 mai搭子 备份文件"))
                }
                val db = helper.writableDatabase
                db.beginTransaction()
                try {
                    listOf(
                        "settings",
                        "playlists",
                        "playlist_items",
                        "slots",
                        "scores",
                        "prober",
                        "snapshots",
                        "friends",
                    ).forEach { db.delete(it, null, null) }

                    payload.optJSONObject("settings")?.let { settings ->
                        for (key in settings.keys()) {
                            putSettingBlocking(db, key, settings.optString(key))
                        }
                    }
                    forEachObject(payload.optJSONArray("playlists")) { insertPlaylist(db, playlistFromJson(it)) }
                    forEachObject(payload.optJSONArray("playlistItems")) {
                        insertPlaylistItem(db, playlistItemFromJson(it))
                    }
                    forEachObject(payload.optJSONArray("slots")) { insertSlot(db, slotFromJson(it)) }
                    forEachObject(payload.optJSONArray("scores")) { insertScore(db, scoreFromJson(it)) }
                    payload.optJSONObject("prober")?.let { insertProber(db, proberFromJson(it)) }
                    forEachObject(payload.optJSONArray("snapshots")) {
                        val snapshot = snapshotFromJson(it)
                        db.insert(
                            "snapshots",
                            null,
                            snapshotValues(snapshot.copy(status = snapshot.status.ifBlank { "committed" })),
                        )
                    }
                    forEachObject(payload.optJSONArray("friends")) { insertFriend(db, friendFromJson(it)) }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                refreshAll()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun clearPersonalData() = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                listOf(
                    "slots",
                    "playlists",
                    "playlist_items",
                    "snapshots",
                    "scores",
                    "prober",
                    "settings",
                    "friends",
                ).forEach { db.delete(it, null, null) }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            _slots.value = emptyList()
            _playlists.value = emptyList()
            _playlistItems.value = emptyList()
            _scores.value = emptyList()
            _prober.value = null
            _settings.value = emptyMap()
            _friends.value = emptyList()
            _latestSnapshot.value = null
            _latestCommittedSnapshot.value = null
            _snapshotCount.value = 0
            SidebarBackground.clear(appContext)
        }
    }

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------

    private fun readSongs(db: SQLiteDatabase): List<Song> {
        val list = ArrayList<Song>()
        db.rawQuery("SELECT * FROM songs ORDER BY id", null).use { cursor ->
            while (cursor.moveToNext()) {
                val chartsJson = try {
                    JSONObject(cursor.getString(cursor.getColumnIndexOrThrow("charts")))
                } catch (_: Exception) {
                    JSONObject()
                }
                fun parse(key: String): List<ChartMeta> {
                    val array = chartsJson.optJSONArray(key) ?: return emptyList()
                    return (0 until array.length()).mapNotNull { index ->
                        array.optJSONObject(index)?.let(::chartMetaFromJson)
                    }
                }
                list.add(
                    Song(
                        id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                        title = cursor.getString(cursor.getColumnIndexOrThrow("title")).orEmpty(),
                        artist = cursor.getString(cursor.getColumnIndexOrThrow("artist")).orEmpty(),
                        genre = cursor.getString(cursor.getColumnIndexOrThrow("genre")).orEmpty(),
                        bpm = cursor.getInt(cursor.getColumnIndexOrThrow("bpm")),
                        version = normalizeVersion(
                            cursor.getString(cursor.getColumnIndexOrThrow("version")).orEmpty(),
                        ),
                        isNew = cursor.getInt(cursor.getColumnIndexOrThrow("is_new")) == 1,
                        charts = mapOf(
                            ChartType.SD to parse("sd"),
                            ChartType.DX to parse("dx"),
                        ),
                        aliases = try {
                            JSONArray(cursor.getString(cursor.getColumnIndexOrThrow("aliases")))
                                .toStringList()
                        } catch (_: Exception) {
                            emptyList()
                        },
                        searchText = cursor.getString(cursor.getColumnIndexOrThrow("search_text")).orEmpty(),
                    ),
                )
            }
        }
        return list
    }

    private fun readSlots(db: SQLiteDatabase): List<SlotRow> {
        val list = ArrayList<SlotRow>()
        db.rawQuery("SELECT * FROM slots ORDER BY sort_order ASC", null).use { cursor ->
            while (cursor.moveToNext()) list.add(slotFromCursor(cursor))
        }
        return list
    }

    private fun readPlaylists(db: SQLiteDatabase): List<PlaylistRow> {
        val list = ArrayList<PlaylistRow>()
        db.rawQuery("SELECT * FROM playlists ORDER BY sort_order ASC", null).use { cursor ->
            while (cursor.moveToNext()) list.add(playlistFromCursor(cursor))
        }
        return list
    }

    private fun readPlaylistItems(db: SQLiteDatabase): List<PlaylistItemRow> {
        val list = ArrayList<PlaylistItemRow>()
        db.rawQuery("SELECT * FROM playlist_items ORDER BY sort_order ASC", null).use { cursor ->
            while (cursor.moveToNext()) list.add(playlistItemFromCursor(cursor))
        }
        return list
    }

    private fun readScores(db: SQLiteDatabase): List<ScoreRow> {
        val list = ArrayList<ScoreRow>()
        db.rawQuery("SELECT * FROM scores", null).use { cursor ->
            val pcCol = cursor.getColumnIndex("play_count")
            while (cursor.moveToNext()) {
                list.add(
                    ScoreRow(
                        key = cursor.getString(cursor.getColumnIndexOrThrow("score_key")),
                        songId = cursor.getInt(cursor.getColumnIndexOrThrow("song_id")),
                        chartType = if (cursor.getString(cursor.getColumnIndexOrThrow("chart_type")) == "DX") {
                            ChartType.DX
                        } else {
                            ChartType.SD
                        },
                        levelIndex = cursor.getInt(cursor.getColumnIndexOrThrow("level_index")),
                        achievements = cursor.getDouble(cursor.getColumnIndexOrThrow("achievements")),
                        dxRating = cursor.getInt(cursor.getColumnIndexOrThrow("dx_rating")),
                        dxScore = cursor.getInt(cursor.getColumnIndexOrThrow("dx_score")),
                        rate = cursor.getString(cursor.getColumnIndexOrThrow("rate")).orEmpty(),
                        fc = cursor.getStringOrNull(cursor.getColumnIndexOrThrow("fc")),
                        fs = cursor.getStringOrNull(cursor.getColumnIndexOrThrow("fs")),
                        isB15 = cursor.getInt(cursor.getColumnIndexOrThrow("is_b15")) == 1,
                        isB35 = cursor.getInt(cursor.getColumnIndexOrThrow("is_b35")) == 1,
                        playCount = if (pcCol >= 0) cursor.getInt(pcCol) else 0,
                    ),
                )
            }
        }
        return list
    }

    private fun readProber(db: SQLiteDatabase): ProberRow? {
        db.rawQuery("SELECT * FROM prober LIMIT 1", null).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return ProberRow(
                id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                provider = cursor.getString(cursor.getColumnIndexOrThrow("provider")).orEmpty(),
                playerName = cursor.getString(cursor.getColumnIndexOrThrow("player_name")).orEmpty(),
                nickname = cursor.getString(cursor.getColumnIndexOrThrow("nickname")).orEmpty(),
                rating = cursor.getInt(cursor.getColumnIndexOrThrow("rating")),
                b35Floor = cursor.getInt(cursor.getColumnIndexOrThrow("b35_floor")),
                b15Floor = cursor.getInt(cursor.getColumnIndexOrThrow("b15_floor")),
                b35Sum = cursor.getInt(cursor.getColumnIndexOrThrow("b35_sum")),
                b15Sum = cursor.getInt(cursor.getColumnIndexOrThrow("b15_sum")),
                updatedAt = cursor.getString(cursor.getColumnIndexOrThrow("updated_at")).orEmpty(),
                iconId = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("icon_id")),
                plateId = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("plate_id")),
                frameId = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("frame_id")),
                courseRank = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("course_rank")),
                classRank = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("class_rank")),
                trophyName = cursor.getStringOrNull(cursor.getColumnIndexOrThrow("trophy_name")),
                trophyColor = cursor.getStringOrNull(cursor.getColumnIndexOrThrow("trophy_color")),
                star = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("star")),
            )
        }
    }

    private fun readSnapshots(db: SQLiteDatabase): List<SnapshotRow> {
        val list = ArrayList<SnapshotRow>()
        db.rawQuery("SELECT * FROM snapshots ORDER BY created_at DESC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    SnapshotRow(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        direction = cursor.getString(cursor.getColumnIndexOrThrow("direction")).orEmpty(),
                        status = cursor.getString(cursor.getColumnIndexOrThrow("status")).orEmpty(),
                        summary = cursor.getString(cursor.getColumnIndexOrThrow("summary")).orEmpty(),
                        createdAt = cursor.getString(cursor.getColumnIndexOrThrow("created_at")).orEmpty(),
                        remoteBefore = try {
                            remoteListFromJson(
                                JSONArray(cursor.getString(cursor.getColumnIndexOrThrow("remote_before"))),
                            )
                        } catch (_: Exception) {
                            emptyList()
                        },
                        remoteAfter = try {
                            remoteListFromJson(
                                JSONArray(cursor.getString(cursor.getColumnIndexOrThrow("remote_after"))),
                            )
                        } catch (_: Exception) {
                            emptyList()
                        },
                        targets = try {
                            targetListFromJson(
                                JSONArray(cursor.getString(cursor.getColumnIndexOrThrow("targets"))),
                            )
                        } catch (_: Exception) {
                            emptyList()
                        },
                        sessionId = cursor.getStringOrNull(cursor.getColumnIndexOrThrow("session_id")),
                    ),
                )
            }
        }
        return list
    }

    private fun readSettings(db: SQLiteDatabase): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        db.rawQuery("SELECT * FROM settings", null).use { cursor ->
            while (cursor.moveToNext()) {
                map[cursor.getString(cursor.getColumnIndexOrThrow("key"))] =
                    cursor.getString(cursor.getColumnIndexOrThrow("value")).orEmpty()
            }
        }
        return map
    }

    private fun readFriends(db: SQLiteDatabase): List<FriendRow> {
        val list = ArrayList<FriendRow>()
        db.rawQuery("SELECT * FROM friends ORDER BY updated_at DESC, rating DESC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    FriendRow(
                        friendCode = cursor.getLong(cursor.getColumnIndexOrThrow("friend_code")),
                        alias = cursor.getString(cursor.getColumnIndexOrThrow("alias")).orEmpty(),
                        name = cursor.getString(cursor.getColumnIndexOrThrow("name")).orEmpty(),
                        rating = cursor.getInt(cursor.getColumnIndexOrThrow("rating")),
                        iconId = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("icon_id")),
                        plateId = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("plate_id")),
                        frameId = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("frame_id")),
                        courseRank = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("course_rank")),
                        classRank = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("class_rank")),
                        trophyName = cursor.getStringOrNull(cursor.getColumnIndexOrThrow("trophy_name")),
                        trophyColor = cursor.getStringOrNull(cursor.getColumnIndexOrThrow("trophy_color")),
                        star = cursor.getIntOrNull(cursor.getColumnIndexOrThrow("star")),
                        uploadTime = cursor.getStringOrNull(cursor.getColumnIndexOrThrow("upload_time")),
                        updatedAt = cursor.getString(cursor.getColumnIndexOrThrow("updated_at")).orEmpty(),
                    ),
                )
            }
        }
        return list
    }

    private fun getSettingBlocking(db: SQLiteDatabase, key: String): String? {
        db.rawQuery("SELECT value FROM settings WHERE key = ?", arrayOf(key)).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun putSettingBlocking(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict(
            "settings",
            null,
            ContentValues().apply {
                put("key", key)
                put("value", value)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    // ------------------------------------------------------------------
    // Insert helpers
    // ------------------------------------------------------------------

    /** 曲库更新或内置种子替换后，清掉已下架曲目在歌单 / 收藏夹 / 成绩里的残留引用。 */
    private fun pruneRemovedSongData(db: SQLiteDatabase, validSongIds: Set<Int>) {
        listOf("slots", "playlist_items", "scores").forEach { table ->
            val orphans = ArrayList<Int>()
            db.rawQuery("SELECT DISTINCT song_id FROM $table", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val songId = cursor.getInt(0)
                    if (songId !in validSongIds) orphans.add(songId)
                }
            }
            orphans.forEach { songId ->
                db.delete(table, "song_id = ?", arrayOf(songId.toString()))
            }
        }
    }

    private fun insertSong(db: SQLiteDatabase, song: Song) {
        val charts = JSONObject()
            .put("sd", JSONArray(song.chartsOf(ChartType.SD).map { it.toJson() }))
            .put("dx", JSONArray(song.chartsOf(ChartType.DX).map { it.toJson() }))
        db.insertWithOnConflict(
            "songs",
            null,
            ContentValues().apply {
                put("id", song.id)
                put("title", song.title)
                put("artist", song.artist)
                put("genre", song.genre)
                put("bpm", song.bpm)
                put("version", song.version)
                put("is_new", if (song.isNew) 1 else 0)
                put("charts", charts.toString())
                put("aliases", JSONArray(song.aliases).toString())
                put("search_text", song.searchText.ifBlank {
                    buildSearchText(song.title, song.artist, song.id, song.genre, song.version, song.aliases)
                })
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun insertSlot(db: SQLiteDatabase, slot: SlotRow) {
        db.insertWithOnConflict(
            "slots",
            null,
            slotValues(slot),
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun insertPlaylist(db: SQLiteDatabase, playlist: PlaylistRow) {
        db.insertWithOnConflict(
            "playlists",
            null,
            ContentValues().apply {
                put("id", playlist.id)
                put("name", playlist.name)
                put("color", playlist.color)
                put("sort_order", playlist.sortOrder)
                put("created_at", playlist.createdAt)
                put("updated_at", playlist.updatedAt)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun insertPlaylistItem(db: SQLiteDatabase, item: PlaylistItemRow) {
        db.insertWithOnConflict(
            "playlist_items",
            null,
            ContentValues().apply {
                put("id", item.id)
                put("playlist_id", item.playlistId)
                put("song_id", item.songId)
                put("chart_type", item.chartType.name)
                put("level_index", item.levelIndex)
                put("target", item.targetAchievement)
                put("sort_order", item.sortOrder)
                put("created_at", item.createdAt)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun insertScore(db: SQLiteDatabase, score: ScoreRow) {
        db.insertWithOnConflict(
            "scores",
            null,
            ContentValues().apply {
                put("score_key", score.key)
                put("song_id", score.songId)
                put("chart_type", score.chartType.name)
                put("level_index", score.levelIndex)
                put("achievements", score.achievements)
                put("dx_rating", score.dxRating)
                put("dx_score", score.dxScore)
                put("rate", score.rate)
                putNullable("fc", score.fc)
                putNullable("fs", score.fs)
                put("is_b15", if (score.isB15) 1 else 0)
                put("is_b35", if (score.isB35) 1 else 0)
                put("play_count", score.playCount)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun insertProber(db: SQLiteDatabase, prober: ProberRow) {
        db.insertWithOnConflict(
            "prober",
            null,
            ContentValues().apply {
                put("id", prober.id)
                put("provider", prober.provider)
                put("player_name", prober.playerName)
                put("nickname", prober.nickname)
                put("rating", prober.rating)
                put("b35_floor", prober.b35Floor)
                put("b15_floor", prober.b15Floor)
                put("b35_sum", prober.b35Sum)
                put("b15_sum", prober.b15Sum)
                put("updated_at", prober.updatedAt)
                putNullable("icon_id", prober.iconId)
                putNullable("plate_id", prober.plateId)
                putNullable("frame_id", prober.frameId)
                putNullable("course_rank", prober.courseRank)
                putNullable("class_rank", prober.classRank)
                putNullable("trophy_name", prober.trophyName)
                putNullable("trophy_color", prober.trophyColor)
                putNullable("star", prober.star)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun insertFriend(db: SQLiteDatabase, friend: FriendRow) {
        db.insertWithOnConflict(
            "friends",
            null,
            ContentValues().apply {
                put("friend_code", friend.friendCode)
                put("alias", friend.alias)
                put("name", friend.name)
                put("rating", friend.rating)
                putNullable("icon_id", friend.iconId)
                putNullable("plate_id", friend.plateId)
                putNullable("frame_id", friend.frameId)
                putNullable("course_rank", friend.courseRank)
                putNullable("class_rank", friend.classRank)
                putNullable("trophy_name", friend.trophyName)
                putNullable("trophy_color", friend.trophyColor)
                putNullable("star", friend.star)
                putNullable("upload_time", friend.uploadTime)
                put("updated_at", friend.updatedAt.ifBlank { nowIso() })
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun slotValues(slot: SlotRow) = ContentValues().apply {
        put("id", slot.id)
        put("song_id", slot.songId)
        put("chart_type", slot.chartType.name)
        put("level_index", slot.levelIndex)
        put("target", slot.targetAchievement)
        put("sort_order", slot.sortOrder)
        put("source", slot.source)
        put("created_at", slot.createdAt.ifBlank { nowIso() })
    }

    private fun snapshotValues(snapshot: SnapshotRow) = ContentValues().apply {
        put("id", snapshot.id)
        put("direction", snapshot.direction)
        put("status", snapshot.status)
        put("summary", snapshot.summary)
        put("created_at", snapshot.createdAt)
        put("remote_before", JSONArray(snapshot.remoteBefore.map { it.toJson() }).toString())
        put("remote_after", JSONArray(snapshot.remoteAfter.map { it.toJson() }).toString())
        put("targets", JSONArray(snapshot.targets.map { it.toJson() }).toString())
        putNullable("session_id", snapshot.sessionId)
    }

    // ------------------------------------------------------------------
    // Cursor helpers
    // ------------------------------------------------------------------

    private fun slotFromCursor(cursor: Cursor) = SlotRow(
        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
        songId = cursor.getInt(cursor.getColumnIndexOrThrow("song_id")),
        chartType = if (cursor.getString(cursor.getColumnIndexOrThrow("chart_type")) == "DX") {
            ChartType.DX
        } else {
            ChartType.SD
        },
        levelIndex = cursor.getInt(cursor.getColumnIndexOrThrow("level_index")),
        targetAchievement = cursor.getDouble(cursor.getColumnIndexOrThrow("target")),
        sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow("sort_order")),
        source = cursor.getString(cursor.getColumnIndexOrThrow("source")).orEmpty(),
        createdAt = cursor.getString(cursor.getColumnIndexOrThrow("created_at")).orEmpty(),
    )

    private fun playlistFromCursor(cursor: Cursor) = PlaylistRow(
        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
        name = cursor.getString(cursor.getColumnIndexOrThrow("name")).orEmpty(),
        color = cursor.getString(cursor.getColumnIndexOrThrow("color")).orEmpty(),
        sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow("sort_order")),
        createdAt = cursor.getString(cursor.getColumnIndexOrThrow("created_at")).orEmpty(),
        updatedAt = cursor.getString(cursor.getColumnIndexOrThrow("updated_at")).orEmpty(),
    )

    private fun playlistItemFromCursor(cursor: Cursor) = PlaylistItemRow(
        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
        playlistId = cursor.getString(cursor.getColumnIndexOrThrow("playlist_id")).orEmpty(),
        songId = cursor.getInt(cursor.getColumnIndexOrThrow("song_id")),
        chartType = if (cursor.getString(cursor.getColumnIndexOrThrow("chart_type")) == "DX") {
            ChartType.DX
        } else {
            ChartType.SD
        },
        levelIndex = cursor.getInt(cursor.getColumnIndexOrThrow("level_index")),
        targetAchievement = cursor.getDouble(cursor.getColumnIndexOrThrow("target")),
        sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow("sort_order")),
        createdAt = cursor.getString(cursor.getColumnIndexOrThrow("created_at")).orEmpty(),
    )

    companion object {
        const val SLOT_LIMIT = 30
        const val PLAYLIST_LIMIT = 30
        const val SEED_VERSION = "2026-12-22-1309-circle2-b15two"
        const val MACHINE_PLAYLIST_NAME = "机台收藏"
        private const val MACHINE_PLAYLIST_COLOR = "#0D9488"
        private const val PREFS = "maimate_prefs"
        private const val KEY_LEGACY_MIGRATION_CHECKED = "legacyMigrationChecked"
        private val SECRET_SETTINGS = setOf("lxnsToken", "divingfishImportToken")
    }
}

// ---------------------------------------------------------------------------
// Small shared helpers
// ---------------------------------------------------------------------------

fun newId(prefix: String): String =
    "${prefix}_${System.currentTimeMillis().toString(36)}_${Random.nextInt(100000, 999999)}"

private fun count(db: SQLiteDatabase, table: String): Int =
    db.rawQuery("SELECT COUNT(*) FROM $table", null).use {
        if (it.moveToFirst()) it.getInt(0) else 0
    }

private fun ContentValues.putNullable(key: String, value: Any?) {
    when (value) {
        null -> putNull(key)
        is Int -> put(key, value)
        is Long -> put(key, value)
        is Double -> put(key, value)
        is Float -> put(key, value)
        is Boolean -> put(key, if (value) 1 else 0)
        else -> put(key, value.toString())
    }
}

private fun Cursor.getStringOrNull(index: Int): String? =
    if (isNull(index)) null else getString(index)

private fun Cursor.getIntOrNull(index: Int): Int? =
    if (isNull(index)) null else getInt(index)

private fun forEachObject(array: JSONArray?, action: (JSONObject) -> Unit) {
    if (array == null) return
    for (i in 0 until array.length()) {
        array.optJSONObject(i)?.let(action)
    }
}

fun formatRating(value: Int): String = String.format(Locale.US, "%,d", value)

fun percentText(value: Double): String = when {
    value % 1.0 == 0.0 -> String.format(Locale.US, "%.0f%%", value)
    else -> String.format(Locale.US, "%.1f%%", value)
}
