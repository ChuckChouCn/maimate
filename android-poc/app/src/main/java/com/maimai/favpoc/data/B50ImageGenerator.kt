package com.maimai.favpoc.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.TextPaint
import android.text.TextUtils
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * 1:1 复刻 Salt BOT（基于 Yuri-YuzuChaN 2200×2400 布局改版）B50 成绩图。
 */
object B50ImageGenerator {
    private const val WIDTH = 2200f
    private const val HEIGHT = 2400f
    private const val COLS = 5
    private const val START_X = 70f
    private const val DX_STEP = 416f
    private const val DY_STEP = 170f
    private const val CARD_W = 396f
    private const val CARD_H = 152f
    private const val TAB_W = 144f
    private const val TAB_H = 160f
    private const val B35_Y = 431f
    private const val B15_Y = 1671f

    private val CARD_FILL_COLORS = intArrayOf(
        Color.rgb(34, 187, 91),   // Basic
        Color.rgb(245, 166, 21),  // Advanced
        Color.rgb(192, 32, 56),   // Expert (Salt BOT crimson)
        Color.rgb(104, 20, 141),  // Master (#68148D per user color picker)
        Color.rgb(142, 44, 212),  // Re:Master outer frame & tab (#8E2CD4)
    )

    private val CARD_BORDER_COLORS = intArrayOf(
        Color.rgb(28, 165, 80),
        Color.rgb(220, 145, 16),
        Color.rgb(172, 28, 50),
        Color.rgb(104, 20, 141),
        Color.rgb(122, 34, 188),
    )

    private val DIFF_TEXT_COLORS = intArrayOf(
        Color.WHITE,
        Color.WHITE,
        Color.WHITE,
        Color.WHITE,
        Color.rgb(86, 17, 108),   // Re:Master plum-purple text on white card panel
    )

    private val RANK_FILENAMES = mapOf(
        "d" to "D",
        "c" to "C",
        "b" to "B",
        "bb" to "BB",
        "bbb" to "BBB",
        "a" to "A",
        "aa" to "AA",
        "aaa" to "AAA",
        "s" to "S",
        "sp" to "Sp",
        "s+" to "Sp",
        "ss" to "SS",
        "ssp" to "SSp",
        "ss+" to "SSp",
        "sss" to "SSS",
        "sssp" to "SSSp",
        "sss+" to "SSSp",
    )

    private val FC_FILENAMES = mapOf(
        "fc" to "FC",
        "fcp" to "FCp",
        "fc+" to "FCp",
        "ap" to "AP",
        "app" to "APp",
        "ap+" to "APp",
    )

    private val FS_FILENAMES = mapOf(
        "sync" to "Sync",
        "fs" to "FS",
        "fsp" to "FSp",
        "fs+" to "FSp",
        "fsd" to "FSD",
        "fdx" to "FSD",
        "fsdp" to "FSDp",
        "fdxp" to "FSDp",
        "fdx+" to "FSDp",
    )

    suspend fun generate(
        context: Context,
        prober: ProberRow?,
        summary: B50Summary,
        songsById: Map<Int, Song>,
        headerTag: String? = null,
    ): Bitmap = withContext(Dispatchers.Default) {
        val appContext = context.applicationContext
        val allScores = (summary.b35 + summary.b15).distinctBy { it.songId }

        val coverMap = loadCoversInParallel(appContext, allScores, songsById)
        val avatarBitmap = MaiAssets.lxnsIcon(prober?.iconId)?.let {
            loadCoilBitmap(appContext, it, 280)
        }
        val remotePlateBitmap = MaiAssets.lxnsPlate(prober?.plateId)?.let {
            loadCoilBitmap(appContext, it, 1420)
        }

        val logoBitmap = decodeAsset(appContext, "mai/b50/logo.png")
        val nameBgBitmap = decodeAsset(appContext, "mai/b50/Name.png")
        val shougouRainbowBitmap = decodeAsset(appContext, "mai/b50/shougou/UI_CMN_Shougou_Rainbow.png")
        val defaultPlateBitmap = if (remotePlateBitmap == null) {
            decodeAsset(appContext, "mai/b50/UI_Plate_550101.png")
        } else {
            null
        }
        val defaultIconBitmap = if (avatarBitmap == null) {
            decodeAsset(appContext, "mai/b50/UI_Icon_509506.png")
        } else {
            null
        }
        val ratingPlateBitmap = decodeAssetPath(appContext, MaiAssets.ratingPlate(summary.totalRating))
        val digits = (0..9).mapNotNull { d ->
            decodeAsset(appContext, "mai/rating/num/$d.png")?.let { d to it }
        }.toMap()
        val dxMark = decodeAsset(appContext, "mai/b50/DX.png")
        val stdMark = decodeAsset(appContext, "mai/b50/SD.png")
        val courseBmp = MaiAssets.courseBadge(prober?.courseRank ?: 0)?.let { decodeAssetPath(appContext, it) }
        val classBmp = MaiAssets.classBadge(prober?.classRank)?.let { decodeAssetPath(appContext, it) }

        val dxStarMap = (1..5).mapNotNull { star ->
            decodeAsset(appContext, "mai/b50/dx_star/UI_GAM_Gauge_DXScoreIcon_0$star.png")?.let { star to it }
        }.toMap()

        val rankBitmaps = (summary.b35 + summary.b15)
            .mapNotNull { RANK_FILENAMES[it.rate.trim().lowercase()] }
            .distinct()
            .mapNotNull { name ->
                decodeAsset(appContext, "mai/b50/rank/UI_TTR_Rank_$name.png")?.let { name to it }
            }
            .toMap()

        val fcBitmaps = (summary.b35 + summary.b15)
            .mapNotNull { it.fc?.trim()?.lowercase()?.let(FC_FILENAMES::get) }
            .distinct()
            .mapNotNull { name ->
                decodeAsset(appContext, "mai/b50/icon/UI_MSS_MBase_Icon_$name.png")?.let { name to it }
            }
            .toMap()

        val fsBitmaps = (summary.b35 + summary.b15)
            .mapNotNull { it.fs?.trim()?.lowercase()?.let(FS_FILENAMES::get) }
            .distinct()
            .mapNotNull { name ->
                decodeAsset(appContext, "mai/b50/icon/UI_MSS_MBase_Icon_$name.png")?.let { name to it }
            }
            .toMap()

        val torusTypeface = runCatching {
            Typeface.createFromAsset(appContext.assets, "mai/b50/font/TorusSemiBold.otf")
        }.getOrDefault(Typeface.DEFAULT_BOLD)
        val cjkTypeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

        val b35Rows = max(7, ceil(summary.b35.size / COLS.toDouble()).toInt())
        val b15Rows = max(3, ceil(summary.b15.size / COLS.toDouble()).toInt())
        val b15Top = max(B15_Y, B35_Y + b35Rows * DY_STEP + 50f)
        val totalHeight = max(HEIGHT, b15Top + b15Rows * DY_STEP + 220f)

        val output = Bitmap.createBitmap(WIDTH.toInt(), totalHeight.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        try {
            drawBackdrop(canvas, totalHeight)
            drawHeader(
                canvas = canvas,
                prober = prober,
                summary = summary,
                logoBitmap = logoBitmap,
                plateBmp = remotePlateBitmap ?: defaultPlateBitmap,
                iconBmp = avatarBitmap ?: defaultIconBitmap,
                nameBgBitmap = nameBgBitmap,
                shougouRainbowBitmap = shougouRainbowBitmap,
                ratingPlateBitmap = ratingPlateBitmap,
                digits = digits,
                courseBmp = courseBmp,
                classBmp = classBmp,
                headerTag = headerTag,
                torusTypeface = torusTypeface,
                cjkTypeface = cjkTypeface,
            )

            drawGrid(
                canvas = canvas,
                initialY = B35_Y,
                scores = summary.b35,
                songsById = songsById,
                coverMap = coverMap,
                dxMark = dxMark,
                stdMark = stdMark,
                rankBitmaps = rankBitmaps,
                fcBitmaps = fcBitmaps,
                fsBitmaps = fsBitmaps,
                dxStarMap = dxStarMap,
                torusTypeface = torusTypeface,
                cjkTypeface = cjkTypeface,
            )

            drawGrid(
                canvas = canvas,
                initialY = b15Top,
                scores = summary.b15,
                songsById = songsById,
                coverMap = coverMap,
                dxMark = dxMark,
                stdMark = stdMark,
                rankBitmaps = rankBitmaps,
                fcBitmaps = fcBitmaps,
                fsBitmaps = fsBitmaps,
                dxStarMap = dxStarMap,
                torusTypeface = torusTypeface,
                cjkTypeface = cjkTypeface,
            )

            val footerY = totalHeight - 36f
            val footerText = if (headerTag.isNullOrBlank()) {
                "Designed by Yuri-YuzuChaN & BlueDeer233 & YuLuo | Generated by mai搭子"
            } else {
                "Designed by Yuri-YuzuChaN & BlueDeer233 & YuLuo | Generated by mai搭子 · $headerTag"
            }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 7f
                strokeJoin = Paint.Join.ROUND
                color = Color.rgb(0, 74, 130)
                textSize = 34f
                typeface = cjkTypeface
                textAlign = Paint.Align.CENTER
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 34f
                typeface = cjkTypeface
                textAlign = Paint.Align.CENTER
            }
            drawTextCenter(canvas, footerText, WIDTH / 2f, footerY, strokePaint)
            drawTextCenter(canvas, footerText, WIDTH / 2f, footerY, fillPaint)

            return@withContext output
        } finally {
            logoBitmap?.recycle()
            nameBgBitmap?.recycle()
            shougouRainbowBitmap?.recycle()
            defaultPlateBitmap?.recycle()
            defaultIconBitmap?.recycle()
            ratingPlateBitmap?.recycle()
            digits.values.forEach { it.recycle() }
            dxMark?.recycle()
            stdMark?.recycle()
            courseBmp?.recycle()
            classBmp?.recycle()
            dxStarMap.values.forEach { it.recycle() }
            rankBitmaps.values.forEach { it.recycle() }
            fcBitmaps.values.forEach { it.recycle() }
            fsBitmaps.values.forEach { it.recycle() }
        }
    }

    private fun drawBackdrop(canvas: Canvas, totalHeight: Float) {
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, totalHeight,
                intArrayOf(
                    Color.rgb(138, 174, 249),
                    Color.rgb(160, 209, 242),
                    Color.rgb(206, 247, 230),
                    Color.rgb(218, 252, 238),
                ),
                floatArrayOf(0f, 0.28f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, WIDTH, totalHeight, skyPaint)

        // Top vertical prism ribbons inspired by Salt BOT 2026 header sky
        val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val ribbonColors = intArrayOf(
            Color.argb(46, 178, 245, 234),
            Color.argb(42, 214, 188, 250),
            Color.argb(44, 144, 205, 244),
            Color.argb(38, 251, 207, 232),
        )
        var rx = -40f
        var ri = 0
        while (rx < WIDTH + 80f) {
            val rw = 90f + (ri % 3) * 35f
            val rh = 240f + (ri % 4) * 55f
            val c = ribbonColors[ri % ribbonColors.size]
            ribbonPaint.shader = LinearGradient(
                rx, 0f, rx, rh,
                intArrayOf(c, Color.argb(0, Color.red(c), Color.green(c), Color.blue(c))),
                null,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(rx, 0f, rx + rw, rh, ribbonPaint)
            rx += rw + 18f
            ri++
        }

        // Translucent polka-dot sky pattern
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(34, 255, 255, 255)
        }
        val step = 36f
        var rowIdx = 0
        var dy = 16f
        while (dy < totalHeight - 160f) {
            val offsetX = if (rowIdx % 2 == 0) 16f else 34f
            var dx = offsetX
            while (dx < WIDTH) {
                canvas.drawCircle(dx, dy, 5f, dotPaint)
                dx += step
            }
            dy += step
            rowIdx++
        }

        // Bottom coastal wave & teal band framing the watermark
        val sandTop = totalHeight - 175f
        val sandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, sandTop, 0f, totalHeight - 70f,
                intArrayOf(Color.rgb(252, 232, 214), Color.rgb(252, 208, 190)),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        val sandWave = Path().apply {
            moveTo(0f, sandTop + 18f)
            var wx = 0f
            while (wx < WIDTH) {
                quadTo(wx + 55f, sandTop - 12f, wx + 110f, sandTop + 18f)
                wx += 110f
            }
            lineTo(WIDTH, totalHeight)
            lineTo(0f, totalHeight)
            close()
        }
        canvas.drawPath(sandWave, sandPaint)

        val seaTop = totalHeight - 92f
        val seaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 224, 224)
        }
        val seaFoamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = Color.rgb(224, 255, 255)
        }
        val seaPath = Path().apply {
            moveTo(0f, seaTop + 10f)
            var sx = 0f
            while (sx < WIDTH) {
                quadTo(sx + 40f, seaTop - 14f, sx + 80f, seaTop + 10f)
                sx += 80f
            }
            lineTo(WIDTH, totalHeight)
            lineTo(0f, totalHeight)
            close()
        }
        canvas.drawPath(seaPath, seaPaint)
        canvas.drawPath(seaPath, seaFoamPaint)
    }

    private fun drawHeader(
        canvas: Canvas,
        prober: ProberRow?,
        summary: B50Summary,
        logoBitmap: Bitmap?,
        plateBmp: Bitmap?,
        iconBmp: Bitmap?,
        nameBgBitmap: Bitmap?,
        shougouRainbowBitmap: Bitmap?,
        ratingPlateBitmap: Bitmap?,
        digits: Map<Int, Bitmap>,
        courseBmp: Bitmap?,
        classBmp: Bitmap?,
        headerTag: String?,
        torusTypeface: Typeface,
        cjkTypeface: Typeface,
    ) {
        if (!headerTag.isNullOrBlank()) {
            val tagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 27f
                typeface = cjkTypeface
                textAlign = Paint.Align.CENTER
            }
            val clippedTag = TextUtils.ellipsize(headerTag, tagPaint, 900f, TextUtils.TruncateAt.END).toString()
            val textWidth = tagPaint.measureText(clippedTag)
            val pillW = (textWidth + 64f).coerceIn(260f, 980f)
            val pillRect = RectF(WIDTH / 2f - pillW / 2f, 26f, WIDTH / 2f + pillW / 2f, 78f)
            canvas.drawRoundRect(
                pillRect, 26f, 26f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                        intArrayOf(Color.rgb(255, 77, 147), Color.rgb(155, 107, 255)),
                        null,
                        Shader.TileMode.CLAMP,
                    )
                },
            )
            canvas.drawRoundRect(
                pillRect, 26f, 26f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                    color = Color.argb(200, 255, 255, 255)
                },
            )
            drawTextCenter(canvas, clippedTag, pillRect.centerX(), pillRect.centerY(), tagPaint)
        }
        logoBitmap?.let {
            canvas.drawBitmap(it, null, RectF(40f, 108f, 360f, 295f), bitmapPaint())
        }

        // Plate card matching 2200x2400 header geometry: (390, 100) size (1420, 230)
        val plateRect = RectF(390f, 100f, 390f + 1420f, 100f + 230f)
        val plateBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.argb(180, 255, 255, 255)
        }
        val clipSave = canvas.save()
        val plateClip = Path().apply { addRoundRect(plateRect, 20f, 20f, Path.Direction.CW) }
        canvas.clipPath(plateClip)
        if (plateBmp != null) {
            canvas.drawBitmap(plateBmp, null, plateRect, bitmapPaint())
        } else {
            canvas.drawColor(Color.rgb(244, 210, 224))
        }
        canvas.restoreToCount(clipSave)
        canvas.drawRoundRect(plateRect, 20f, 20f, plateBorderPaint)

        // Avatar frame at (405, 112), size (206, 206)
        val avatarFrame = RectF(403f, 110f, 613f, 320f)
        canvas.drawRoundRect(avatarFrame, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val avatarRect = RectF(407f, 114f, 609f, 316f)
        val avatarSave = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(avatarRect, 11f, 11f, Path.Direction.CW) })
        iconBmp?.let { canvas.drawBitmap(it, null, avatarRect, bitmapPaint()) }
        canvas.restoreToCount(avatarSave)

        // DX Rating plate at (620, 120) size (300, 59) + official digit sprites
        ratingPlateBitmap?.let {
            canvas.drawBitmap(it, null, RectF(620f, 120f, 620f + 300f, 120f + 59f), bitmapPaint())
        }
        val ratingPadded = String.format(Locale.US, "%05d", summary.totalRating.coerceIn(0, 99999))
        ratingPadded.forEachIndexed { idx, ch ->
            val bmp = ch.digitToIntOrNull()?.let(digits::get) ?: return@forEachIndexed
            val dx = 760f + 23f * idx
            val dy = 134f
            canvas.drawBitmap(bmp, null, RectF(dx, dy, dx + 26f, dy + 32f), bitmapPaint())
        }

        // Class rank badge right of Rating (B5 / A5...)
        classBmp?.let {
            canvas.drawBitmap(it, null, RectF(926f, 105f, 926f + 144f, 105f + 87f), bitmapPaint())
        }

        // Official Name.png box at (620, 198) size (454, 70)
        val nameRect = RectF(620f, 198f, 620f + 454f, 198f + 70f)
        if (nameBgBitmap != null) {
            canvas.drawBitmap(nameBgBitmap, null, nameRect, bitmapPaint())
        } else {
            canvas.drawRoundRect(nameRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            canvas.drawRoundRect(
                nameRect, 14f, 14f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                    color = Color.rgb(212, 92, 24)
                },
            )
        }

        val playerName = prober?.nickname?.ifBlank { prober.playerName }?.ifBlank { "舞萌玩家" } ?: "舞萌玩家"
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 40f
            typeface = cjkTypeface
        }
        val maxNameWidth = if (courseBmp != null) 282f else 416f
        val clippedName = TextUtils.ellipsize(playerName, namePaint, maxNameWidth, TextUtils.TruncateAt.END).toString()
        drawTextMiddleLeft(canvas, clippedName, 638f, 233f, namePaint)

        // Official course_rank sprite (初学者/初心者/初段...) inside right end of Name box
        courseBmp?.let {
            canvas.drawBitmap(it, null, RectF(935f, 205f, 935f + 134f, 205f + 55f), bitmapPaint())
        }

        // B35 + B15 summary bar using official UI_CMN_Shougou_Rainbow.png at (620, 274) size (454, 50)
        val sumRect = RectF(620f, 274f, 620f + 454f, 274f + 50f)
        if (shougouRainbowBitmap != null) {
            canvas.drawBitmap(shougouRainbowBitmap, null, sumRect, bitmapPaint())
        } else {
            canvas.drawRoundRect(sumRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 248, 224) })
        }
        val sumText = "B35: ${summary.b35Sum} + B15: ${summary.b15Sum} = ${summary.totalRating}"
        val sumStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
            textSize = 27f
            typeface = torusTypeface
            textAlign = Paint.Align.CENTER
        }
        val sumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 27f
            typeface = torusTypeface
            textAlign = Paint.Align.CENTER
        }
        drawTextCenter(canvas, sumText, sumRect.centerX(), sumRect.centerY(), sumStrokePaint)
        drawTextCenter(canvas, sumText, sumRect.centerX(), sumRect.centerY(), sumPaint)
    }

    private fun drawGrid(
        canvas: Canvas,
        initialY: Float,
        scores: List<ScoreRow>,
        songsById: Map<Int, Song>,
        coverMap: Map<Int, Bitmap>,
        dxMark: Bitmap?,
        stdMark: Bitmap?,
        rankBitmaps: Map<String, Bitmap>,
        fcBitmaps: Map<String, Bitmap>,
        fsBitmaps: Map<String, Bitmap>,
        dxStarMap: Map<Int, Bitmap>,
        torusTypeface: Typeface,
        cjkTypeface: Typeface,
    ) {
        scores.forEachIndexed { num, info ->
            val row = num / COLS
            val col = num % COLS
            val x = START_X + col * DX_STEP
            val y = initialY + row * DY_STEP
            val lvl = info.levelIndex.coerceIn(0, 4)

            drawSaltCardShell(canvas, x, y, lvl)

            // Tight 136x136 cover at (x + 4, y + 4) inside left frame that rises 8px higher than right body
            val coverRect = RectF(x + 4f, y + 4f, x + 4f + 136f, y + 4f + 136f)
            val coverSave = canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(coverRect, 3.5f, 3.5f, Path.Direction.CW) })
            val cover = coverMap[info.songId]
            if (cover != null) {
                canvas.drawBitmap(cover, null, coverRect, bitmapPaint())
            } else {
                canvas.drawRect(coverRect, Paint().apply { color = Color.parseColor("#CBD5E1") })
            }
            canvas.restoreToCount(coverSave)

            val textColor = DIFF_TEXT_COLORS[lvl]
            val idColor = Color.WHITE

            // Bottom-left tab: song_id on colored frame + DX/SD badge
            val idPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = idColor
                textSize = 19f
                typeface = torusTypeface
                textAlign = Paint.Align.CENTER
            }
            drawTextCenter(canvas, info.songId.toString(), x + 38f, y + 149f, idPaint)

            val typeBmp = if (info.chartType == ChartType.DX) dxMark else stdMark
            typeBmp?.let {
                canvas.drawBitmap(it, null, RectF(x + 76f, y + 140f, x + 76f + 60f, y + 140f + 18f), bitmapPaint())
            }

            // Song title + subtle divider line
            val song = songsById[info.songId]
            val chart = song?.chart(info.chartType, info.levelIndex)
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 20.5f
                typeface = cjkTypeface
            }
            val rawTitle = song?.title ?: "#${info.songId}"
            val title = TextUtils.ellipsize(rawTitle, titlePaint, 232f, TextUtils.TruncateAt.END).toString()
            drawTextMiddleLeft(canvas, title, x + 153f, y + 22f, titlePaint)

            val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (lvl == 4) Color.rgb(138, 44, 208) else Color.argb(175, 255, 255, 255)
                strokeWidth = if (lvl == 4) 2f else 1.6f
            }
            canvas.drawLine(x + 146f, y + 36f, x + 391f, y + 36f, rulePaint)

            // Two-size baseline-aligned achievement percentage (e.g. large "99" + smaller ".8639%")
            val achFull = String.format(Locale.US, "%.4f%%", info.achievements)
            val dotIdx = achFull.indexOf('.')
            val intPart = if (dotIdx >= 0) achFull.substring(0, dotIdx) else achFull
            val decPart = if (dotIdx >= 0) achFull.substring(dotIdx) else ""
            val achBaseline = y + 63f
            val achIntPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 31f
                typeface = torusTypeface
            }
            val achDecPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 23f
                typeface = torusTypeface
            }
            canvas.drawText(intPart, x + 153f, achBaseline, achIntPaint)
            if (decPart.isNotEmpty()) {
                val intWidth = achIntPaint.measureText(intPart)
                canvas.drawText(decPart, x + 153f + intWidth, achBaseline, achDecPaint)
            }

            // DX score centered at x + 342 above DX stars (or aligned with DS -> RA when 0 stars)
            val maxDxScore = (chart?.notes?.sum() ?: 0) * 3
            val starCount = computeDxStarCount(info.dxScore, maxDxScore)
            val dxText = when {
                maxDxScore > 0 && info.dxScore > 0 -> "${info.dxScore}/$maxDxScore"
                info.dxScore > 0 -> info.dxScore.toString()
                else -> ""
            }
            if (dxText.isNotEmpty()) {
                val dxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColor
                    textSize = 17.5f
                    typeface = torusTypeface
                    textAlign = Paint.Align.CENTER
                }
                val dxY = if (starCount > 0) y + 59f else y + 83f
                drawTextCenter(canvas, dxText, x + 342f, dxY, dxPaint)
            }

            // DS -> RA (+ optional PC:N) + DX Stars
            val dsLabel = chart?.ds?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f", it) } ?: "?"
            val singleRating = info.displayRating()
            val dsRaText = if (info.playCount > 0) {
                "$dsLabel -> $singleRating  PC:${info.playCount}"
            } else {
                "$dsLabel -> $singleRating"
            }
            val dsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = if (info.playCount > 0) 19f else 21f
                typeface = torusTypeface
            }
            if (dsPaint.measureText(dsRaText) > 142f) {
                dsPaint.textSize = 17.5f
            }
            drawTextMiddleLeft(canvas, dsRaText, x + 153f, y + 83f, dsPaint)

            if (starCount > 0) {
                dxStarMap[starCount]?.let {
                    canvas.drawBitmap(it, null, RectF(x + 311f, y + 67f, x + 311f + 62f, y + 67f + 33f), bitmapPaint())
                }
            }

            // Bottom-right white rounded pill (or divider line inside Re:Master white interior)
            if (lvl == 4) {
                canvas.drawLine(
                    x + 146f, y + 101f, x + 391f, y + 101f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.rgb(138, 44, 208)
                        strokeWidth = 2f
                    },
                )
            } else {
                val pillRect = RectF(x + 146f, y + 101f, x + 391f, y + 143f)
                canvas.drawRoundRect(pillRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            }

            RANK_FILENAMES[info.rate.trim().lowercase()]?.let(rankBitmaps::get)?.let {
                canvas.drawBitmap(it, null, RectF(x + 153f, y + 101f, x + 153f + 90f, y + 101f + 42f), bitmapPaint())
            }

            val fcBmp = info.fc?.trim()?.lowercase()?.let(FC_FILENAMES::get)?.let(fcBitmaps::get)
            if (fcBmp != null) {
                canvas.drawBitmap(fcBmp, null, RectF(x + 263f, y + 102f, x + 263f + 40f, y + 102f + 40f), bitmapPaint())
            } else {
                drawEmptyBadgeCircle(canvas, x + 283f, y + 122f, CARD_FILL_COLORS[lvl])
            }

            val fsBmp = info.fs?.trim()?.lowercase()?.let(FS_FILENAMES::get)?.let(fsBitmaps::get)
            if (fsBmp != null) {
                canvas.drawBitmap(fsBmp, null, RectF(x + 321f, y + 102f, x + 321f + 40f, y + 102f + 40f), bitmapPaint())
            } else {
                drawEmptyBadgeCircle(canvas, x + 341f, y + 122f, CARD_FILL_COLORS[lvl])
            }
        }
    }

    private fun drawSaltCardShell(canvas: Canvas, x: Float, y: Float, lvl: Int) {
        val path = buildCardPath(x, y)
        val shadowSave = canvas.save()
        canvas.translate(0f, 3f)
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(45, 16, 24, 48) })
        canvas.restoreToCount(shadowSave)

        canvas.drawPath(
            path,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARD_FILL_COLORS[lvl] },
        )
        canvas.drawPath(
            path,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = CARD_BORDER_COLORS[lvl]
            },
        )
        if (lvl == 4) {
            val whitePanel = RectF(x + 145f, y + 12f, x + 392f, y + 146f)
            canvas.drawRoundRect(whitePanel, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        }
    }

    private fun buildCardPath(x: Float, y: Float): Path {
        val r = 10f
        val tr = 8f
        val stepTop = 8f
        val right = x + CARD_W
        val bodyTop = y + stepTop
        val bodyBottom = y + CARD_H
        val tabRight = x + TAB_W
        val tabBottom = y + TAB_H
        return Path().apply {
            moveTo(x + r, y)
            lineTo(tabRight - tr, y)
            quadTo(tabRight, y, tabRight, y + tr)
            lineTo(tabRight, bodyTop - tr)
            quadTo(tabRight, bodyTop, tabRight + tr, bodyTop)
            lineTo(right - r, bodyTop)
            quadTo(right, bodyTop, right, bodyTop + r)
            lineTo(right, bodyBottom - r)
            quadTo(right, bodyBottom, right - r, bodyBottom)
            lineTo(tabRight + tr, bodyBottom)
            quadTo(tabRight, bodyBottom, tabRight, bodyBottom + tr)
            lineTo(tabRight, tabBottom - tr)
            quadTo(tabRight, tabBottom, tabRight - tr, tabBottom)
            lineTo(x + r, tabBottom)
            quadTo(x, tabBottom, x, tabBottom - r)
            lineTo(x, y + r)
            quadTo(x, y, x + r, y)
            close()
        }
    }

    private fun drawEmptyBadgeCircle(canvas: Canvas, cx: Float, cy: Float, strokeColor: Int) {
        val r = 16.5f
        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(226, 228, 232) })
        canvas.drawCircle(
            cx, cy, r,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                color = strokeColor
            },
        )
    }

    private fun drawTextMiddleLeft(canvas: Canvas, text: String, x: Float, cy: Float, paint: Paint) {
        val fm = paint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, x, baseline, paint)
    }

    private fun drawTextCenter(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        val fm = paint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baseline, paint)
    }

    private fun computeDxStarCount(dxScore: Int, maxDxScore: Int): Int {
        if (dxScore <= 0 || maxDxScore <= 0) return 0
        val pct = floor((dxScore.toDouble() / maxDxScore) * 100.0).toInt()
        return when {
            pct >= 97 -> 5
            pct >= 95 -> 4
            pct >= 93 -> 3
            pct >= 90 -> 2
            pct >= 85 -> 1
            else -> 0
        }
    }

    private suspend fun loadCoversInParallel(
        context: Context,
        scores: List<ScoreRow>,
        songsById: Map<Int, Song>,
    ): Map<Int, Bitmap> = coroutineScope {
        val sem = Semaphore(8)
        scores.map { score ->
            async {
                sem.withPermit {
                    val song = songsById[score.songId]
                    val urls = coverUrls(score.songId, song)
                    for (url in urls) {
                        val bmp = loadCoilBitmap(context, url, 150)
                        if (bmp != null) return@withPermit score.songId to bmp
                    }
                    null
                }
            }
        }.awaitAll().filterNotNull().toMap()
    }

    private suspend fun loadCoilBitmap(context: Context, url: String, sizePx: Int): Bitmap? {
        return withTimeoutOrNull(6_000L) {
            runCatching {
                val loader = Coil.imageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .size(sizePx)
                    .allowHardware(false)
                    .build()
                val res = loader.execute(req)
                if (res is SuccessResult) {
                    (res.drawable as? BitmapDrawable)?.bitmap
                } else {
                    null
                }
            }.getOrNull()
        }
    }

    private fun decodeAssetPath(context: Context, assetUrl: String): Bitmap? =
        decodeAsset(context, assetUrl.removePrefix("file:///android_asset/"))

    private fun decodeAsset(context: Context, path: String): Bitmap? = runCatching {
        context.assets.open(path).use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    private fun bitmapPaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
}
