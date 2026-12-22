package com.maimai.favpoc.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.min

/** 称号稀有度：对应机台 UI_CMN_Shougou_*.png 五档底板。 */
enum class TitleRarity(val label: String, val assetName: String) {
    NORMAL("普通", "Normal"),
    BRONZE("铜", "Bronze"),
    SILVER("银", "Silver"),
    GOLD("金", "Gold"),
    RAINBOW("彩虹", "Rainbow");

    companion object {
        fun fromApi(raw: String?): TitleRarity {
            val value = raw.orEmpty().trim().lowercase()
            return entries.firstOrNull {
                value.contains(it.assetName.lowercase()) || value.contains(it.name.lowercase())
            } ?: NORMAL
        }
    }
}

data class ArcadeCardSpec(
    val nickname: String = "",
    val title: String = "",
    val titleRarity: TitleRarity = TitleRarity.NORMAL,
    val iconId: Int? = null,
    val plateId: Int? = null,
    val frameId: Int? = null,
    val rating: Int = 0,
    val classRank: Int? = null,
    val courseRank: Int? = null,
    val travelBuddies: List<TravelBuddySlot> = emptyList(),
)

/**
 * 机台上屏玩家名片渲染器。
 *
 * 布局、坐标与字号移植自开源项目 HoshinoStarry/maicard（MIT）的 generate_img.py，
 * 旅行伙伴槽位绘制移植自 ChiffonMai-Labs/ChiffonMai（MPL-2.0）的 SubMonitorPreviewCanvas。
 * 素材由落雪 CDN（背景 / 姓名框 / 头像）与 App 内置街机素材（Rating、段位、阶级、称号底板、
 * 旅行伙伴边框 / 星级）组合。
 * 输出尺寸与 maicard 一致：1080 × 477。
 */
object ArcadeCardRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 477
    private const val FRAME_HEIGHT = 452
    private const val CHARA_ASSET_DIR = "mai/card_studio/chara"

    private const val CARD_X = 25f
    private const val CARD_Y = 25f
    private const val CARD_W = 724f
    private const val CARD_H = 120f

    private const val TYPE_MEDIUM = "mai/card_studio/font/GenSenMaruGothicTW-Medium.ttf"
    private const val TYPE_BOLD = "mai/card_studio/font/GenSenMaruGothicTW-Bold.ttf"
    private const val SHOUGOU_DIR = "mai/b50/shougou"

    private val typefaces = mutableMapOf<Boolean, Typeface>()

    suspend fun render(context: Context, spec: ArcadeCardSpec): Bitmap = coroutineScope {
        val app = context.applicationContext

        val frameDeferred = async {
            spec.frameId?.let { id ->
                MaiAssets.lxnsFrame(id)?.let { loadRemoteBitmap(app, it, WIDTH) }
            }
        }
        val plateDeferred = async {
            spec.plateId?.let { id ->
                MaiAssets.lxnsPlate(id)?.let { loadRemoteBitmap(app, it, 720) }
            }
        }
        val iconDeferred = async {
            spec.iconId?.let { id ->
                MaiAssets.lxnsIcon(id)?.let { loadRemoteBitmap(app, it, 128) }
            }
        }
        val travelDeferred = List(5) { index ->
            async {
                spec.travelBuddies.getOrNull(index)
                    ?.characterId
                    ?.takeIf { it > 0 }
                    ?.let { loadTravelBuddyBitmap(app, it) }
            }
        }

        val frame = frameDeferred.await()
        val plate = plateDeferred.await()
        val icon = iconDeferred.await()
        val travelPortraits = travelDeferred.map { it.await() }

        val output = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val filterPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val themeColor = frame?.let { dominantColor(it) }
            ?.takeIf { it != 0 }
            ?: Color.rgb(255, 216, 102)
        canvas.drawColor(themeColor)

        if (frame != null) {
            canvas.drawBitmap(
                frame,
                null,
                RectF(0f, 0f, WIDTH.toFloat(), FRAME_HEIGHT.toFloat()),
                filterPaint,
            )
        } else {
            // 无背景素材时保持可读的机台底色。
            canvas.drawRect(
                0f,
                0f,
                WIDTH.toFloat(),
                FRAME_HEIGHT.toFloat(),
                Paint().apply { color = Color.rgb(255, 239, 178) },
            )
        }

        drawUserCard(
            context = app,
            canvas = canvas,
            spec = spec,
            plate = plate,
            icon = icon,
            filterPaint = filterPaint,
        )

        drawTravelPartners(
            context = app,
            canvas = canvas,
            slots = spec.travelBuddies,
            portraits = travelPortraits,
            filterPaint = filterPaint,
        )

        output
    }

    private fun drawUserCard(
        context: Context,
        canvas: Canvas,
        spec: ArcadeCardSpec,
        plate: Bitmap?,
        icon: Bitmap?,
        filterPaint: Paint,
    ) {
        canvas.save()
        canvas.translate(CARD_X, CARD_Y)

        // 姓名框：720 × 116，位于卡片 (0, 2)。
        if (plate != null) {
            drawResized(canvas, plate, 0f, 2f, 720f, 116f, filterPaint)
        }

        // 头像：100 × 100，位于 (8, 10)。
        if (icon != null) {
            drawResized(canvas, icon, 8f, 10f, 100f, 100f, filterPaint)
        }

        // DX RATING 底板：174 × 36，位于 (110, 6)。
        decodeAssetPath(context, MaiAssets.ratingPlate(spec.rating))?.let { ratingPlate ->
            drawResized(canvas, ratingPlate, 110f, 6f, 174f, 36f, filterPaint)
        }

        // Rating 数字位图：19 × 23，右对齐，间距 14，起点 y = 13。
        val ratingValue = spec.rating.coerceAtLeast(0)
        val digits = ratingValue.toString().take(5)
        val digitCount = digits.length.coerceAtMost(5)
        var pow10 = 1
        for (i in 0 until digitCount) {
            val digit = (ratingValue / pow10) % 10
            pow10 *= 10
            decodeAsset(context, "mai/rating/num/$digit.png")?.let { digitBmp ->
                val x = 250f - i * 14f
                drawResized(canvas, digitBmp, x, 13f, 19f, 23f, filterPaint)
            }
        }

        // 阶级徽章：100 × 60，位于 (284, -8)。
        spec.classRank?.takeIf { it in 0..25 }?.let { rank ->
            MaiAssets.classBadge(rank)?.let { path ->
                decodeAssetPath(context, path)?.let { badge ->
                    drawResized(canvas, badge, 284f, -8f, 100f, 60f, filterPaint)
                }
            }
        }

        // 昵称白底条：270 × 40，位于 (113, 44)。
        drawNickname(canvas, context, spec.nickname)

        // 段位徽章：94 × 44，位于 (290, 42)。
        spec.courseRank?.takeIf { it in 0..23 }?.let { rank ->
            MaiAssets.courseBadge(rank)?.let { path ->
                decodeAssetPath(context, path)?.let { badge ->
                    drawResized(canvas, badge, 290f, 42f, 94f, 44f, filterPaint)
                }
            }
        }

        // 称号底板：276 × 36，位于 (113, 83)。
        drawTitle(canvas, context, spec.title, spec.titleRarity)

        canvas.restore()
    }

    private fun drawNickname(canvas: Canvas, context: Context, nickname: String) {
        val left = 113f
        val top = 44f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(
            RectF(left, top, left + 270f, top + 40f),
            5f,
            5f,
            bgPaint,
        )

        val text = nickname.trim().ifBlank { "玩家" }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = Color.BLACK
            typeface = typeface(context, bold = false)
            textSize = 20f
        }
        val maxWidth = 256f
        var width = paint.measureText(text)
        if (width > maxWidth) {
            val scaled = (20f * maxWidth / width).coerceAtLeast(10f)
            paint.textSize = scaled
            width = paint.measureText(text)
        }
        val fitted = if (width > maxWidth) ellipsize(paint, text, maxWidth) else text
        val baseline = top + 8f - paint.fontMetrics.ascent
        canvas.drawText(fitted, left + 7f, baseline, paint)
    }

    private fun drawTitle(canvas: Canvas, context: Context, title: String, rarity: TitleRarity) {
        val left = 113f
        val top = 83f
        decodeAsset(context, "$SHOUGOU_DIR/UI_CMN_Shougou_${rarity.assetName}.png")?.let { banner ->
            canvas.drawBitmap(banner, left, top, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }

        val text = title.trim()
        if (text.isEmpty()) return

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = typeface(context, bold = true)
            textSize = 14f
        }
        val spacing = 1f
        val maxWidth = 246f

        fun totalWidth(size: Float): Float {
            paint.textSize = size
            var sum = 0f
            for (i in text.indices) {
                sum += paint.measureText(text[i].toString())
                if (i != text.lastIndex) sum += spacing
            }
            return sum
        }

        var width = totalWidth(14f)
        if (width > maxWidth) {
            val scaled = (14f * maxWidth / width).coerceAtLeast(8f)
            width = totalWidth(scaled)
        }

        val x0 = max(2f, (250f - width) / 2f)
        val baseline = top + 7f - paint.fontMetrics.ascent

        val strokePaint = Paint(paint).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = Color.BLACK
        }
        paint.color = Color.WHITE

        var x = left + x0
        for (char in text) {
            val s = char.toString()
            canvas.drawText(s, x, baseline, strokePaint)
            canvas.drawText(s, x, baseline, paint)
            x += paint.measureText(s) + spacing
        }
    }

    private fun ellipsize(paint: Paint, text: String, maxWidth: Float): String {
        val suffix = "…"
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + suffix) > maxWidth) {
            end--
        }
        return text.substring(0, end) + suffix
    }

    private fun typeface(context: Context, bold: Boolean): Typeface = synchronized(typefaces) {
        typefaces.getOrPut(bold) {
            runCatching {
                Typeface.createFromAsset(context.assets, if (bold) TYPE_BOLD else TYPE_MEDIUM)
            }.getOrDefault(if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
        }
    }

    private fun drawResized(
        canvas: Canvas,
        bitmap: Bitmap,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        paint: Paint,
    ) {
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + width, top + height), paint)
    }

    // ───────────────────────── 旅行伙伴（上屏下方） ─────────────────────────

    private val chromeCache = HashMap<String, Bitmap?>()

    private fun chromeBitmap(context: Context, name: String): Bitmap? = synchronized(chromeCache) {
        if (chromeCache.containsKey(name)) {
            chromeCache[name]
        } else {
            decodeAsset(context, "$CHARA_ASSET_DIR/$name").also { chromeCache[name] = it }
        }
    }

    private fun rect(left: Float, top: Float, width: Float, height: Float): RectF =
        RectF(left, top, left + width, top + height)

    private fun drawTravelPartners(
        context: Context,
        canvas: Canvas,
        slots: List<TravelBuddySlot>,
        portraits: List<Bitmap?>,
        filterPaint: Paint,
    ) {
        if (slots.isEmpty()) return
        canvas.save()
        canvas.clipRect(0f, 0f, WIDTH.toFloat(), FRAME_HEIGHT.toFloat())

        val memberPositions = arrayOf(
            floatArrayOf(189f, 177f),
            floatArrayOf(328f, 177f),
            floatArrayOf(466f, 177f),
            floatArrayOf(604f, 177f),
        )
        for (index in 4 downTo 1) {
            val slot = slots.getOrNull(index) ?: continue
            if ((slot.characterId ?: 0) <= 0) continue
            val position = memberPositions[index - 1]
            drawTravelMember(
                canvas = canvas,
                context = context,
                originX = position[0],
                originY = position[1],
                slot = slot,
                portrait = portraits.getOrNull(index),
                filterPaint = filterPaint,
            )
        }
        slots.getOrNull(0)?.takeIf { (it.characterId ?: 0) > 0 }?.let { leader ->
            drawTravelLeader(
                canvas = canvas,
                context = context,
                originX = -50f,
                originY = 145f,
                slot = leader,
                portrait = portraits.getOrNull(0),
                filterPaint = filterPaint,
            )
        }
        canvas.restore()
    }

    private fun drawTravelLeader(
        canvas: Canvas,
        context: Context,
        originX: Float,
        originY: Float,
        slot: TravelBuddySlot,
        portrait: Bitmap?,
        filterPaint: Paint,
    ) {
        canvas.save()
        canvas.translate(originX, originY)

        val suffix = slot.materialSuffix
        val p = slot.effectivePower
        val charaRect = rect(0f, 2.4f, 307.2f, 307.2f)
        val mask = chromeBitmap(context, "UI_CMN_Leader_RBase_Mask.png")
        if (mask != null) {
            canvas.saveLayer(charaRect, filterPaint)
            if (portrait != null) {
                drawCover(canvas, portrait, charaRect, filterPaint)
            } else {
                canvas.drawRect(charaRect, Paint().apply { color = 0x55223355 })
            }
            val maskPaint = Paint(filterPaint).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            canvas.drawBitmap(mask, null, charaRect, maskPaint)
            canvas.restore()
        } else if (portrait != null) {
            drawCover(canvas, portrait, charaRect, filterPaint)
        }

        drawChromeRect(
            canvas, context, "UI_CMN_Chara_LFrame_$suffix.png",
            rect(83.6f, 222f, 144f, 64f), filterPaint,
        )
        drawChromeRect(
            canvas, context, "UI_UPE_MBase_Lv.png",
            rect(98.3f, 234.4f, 36f, 19.2f), filterPaint,
        )
        drawFittedNum26pInBox(
            canvas, context, slot.clampedLevel.toString(),
            rect(135.1f, 231.25f, 84f, 25.5f), spacing = -10f, paint = filterPaint,
        )

        if (slot.clampedReborn > 0) {
            drawChromeRect(
                canvas, context, "UI_CMN_Chara_RebornStar.png",
                rect(51.4f, 214.8f, 50.4f, 50.4f), filterPaint,
            )
            drawOutlinedCenteredText(
                context = context,
                canvas = canvas,
                text = slot.clampedReborn.toString(),
                centerX = 64.45f + 25.2f / 2f,
                centerY = 231f + 18f / 2f,
                fontSize = 15f,
                maxWidth = 25f,
                fillColor = Color.rgb(0xC9, 0x9A, 0xD4),
                strokeColor = Color.WHITE,
                strokeWidth = 2.6f,
            )
        }

        val gaugeProgress = starGaugeProgress(p)
        val isMax = p >= 9999
        val bigStar = if (isMax) "UI_CMN_Chara_star_big_MAX.png" else "UI_CMN_Chara_Star.png"
        val smallStar = if (isMax) "UI_CMN_Chara_star_small_MAX.png" else "UI_CMN_Chara_Star.png"

        drawBigStarSlot(
            canvas, context,
            baseRect = rect(134.48f, 257.88f, 42.24f, 42.24f),
            iconSize = 34f,
            basePath = "UI_CMN_Chara_Star_$suffix.png",
            starPath = bigStar,
            lit = p >= 999,
            gaugeProgress = gaugeProgress,
            filterPaint = filterPaint,
        )
        drawSmallStarSlot(
            canvas, context,
            baseRect = rect(197.96f, 258.36f, 21.28f, 21.28f),
            iconSize = 15f,
            basePath = "UI_CMN_Chara_Star_S_$suffix.png",
            starPath = smallStar,
            lit = p >= 299,
            filterPaint = filterPaint,
        )
        drawSmallStarSlot(
            canvas, context,
            baseRect = rect(91.96f, 258.36f, 21.28f, 21.28f),
            iconSize = 15f,
            basePath = "UI_CMN_Chara_Star_S_$suffix.png",
            starPath = smallStar,
            lit = p >= 9,
            filterPaint = filterPaint,
        )
        drawSmallStarSlot(
            canvas, context,
            baseRect = rect(174.68f, 261.08f, 25.84f, 25.84f),
            iconSize = 20f,
            basePath = "UI_CMN_Chara_Star_S_$suffix.png",
            starPath = smallStar,
            lit = p >= 99,
            filterPaint = filterPaint,
        )
        drawSmallStarSlot(
            canvas, context,
            baseRect = rect(110.68f, 261.08f, 25.84f, 25.84f),
            iconSize = 20f,
            basePath = "UI_CMN_Chara_Star_S_$suffix.png",
            starPath = smallStar,
            lit = p >= 49,
            filterPaint = filterPaint,
        )

        canvas.restore()
    }

    private fun drawTravelMember(
        canvas: Canvas,
        context: Context,
        originX: Float,
        originY: Float,
        slot: TravelBuddySlot,
        portrait: Bitmap?,
        filterPaint: Paint,
    ) {
        canvas.save()
        canvas.translate(originX, originY)

        val suffix = slot.materialSuffix
        val p = slot.effectivePower
        val baseRect = rect(18f, 2f, 148f, 264f)

        drawChromeRect(
            canvas, context, "UI_CMN_Chara_RBase_$suffix.png",
            baseRect, filterPaint,
        )

        val mask = chromeBitmap(context, "UI_CMN_Chara_RBase_Mask.png")
        val charaRect = rect(-8.096f, 42.859f, 200.192f, 200.192f)
        if (mask != null) {
            canvas.saveLayer(baseRect, filterPaint)
            if (portrait != null) {
                drawCover(canvas, portrait, charaRect, filterPaint)
            } else {
                canvas.drawRect(baseRect, Paint().apply { color = 0x441B2D4F })
            }
            val maskPaint = Paint(filterPaint).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            canvas.drawBitmap(mask, null, baseRect, maskPaint)
            canvas.restore()
        } else if (portrait != null) {
            drawCover(canvas, portrait, charaRect, filterPaint)
        }

        drawChromeRect(
            canvas, context, "UI_CMN_Chara_RFrame_$suffix.png",
            rect(24f, 8f, 136f, 252f), filterPaint,
        )
        drawChromeRect(
            canvas, context, "UI_UPE_MBase_Lv.png",
            rect(42f, 17.4f, 36f, 19.2f), filterPaint,
        )
        drawFittedNum26pInBox(
            canvas, context, slot.clampedLevel.toString(),
            rect(67.5f, 11.25f, 84f, 25.5f), spacing = -10f, paint = filterPaint,
        )

        if (slot.clampedReborn > 0) {
            drawChromeRect(
                canvas, context, "UI_CMN_Chara_RebornStar.png",
                rect(20.6f, 34.3f, 40f, 40f), filterPaint,
            )
            drawOutlinedCenteredText(
                context = context,
                canvas = canvas,
                text = slot.clampedReborn.toString(),
                centerX = 28.35f + 27.5f / 2f,
                centerY = 48.05f + 12.5f / 2f,
                fontSize = 12.5f,
                maxWidth = 27f,
                fillColor = Color.rgb(0xC9, 0x9A, 0xD4),
                strokeColor = Color.WHITE,
                strokeWidth = 2.2f,
            )
        }

        val gaugeProgress = starGaugeProgress(p)
        val isMax = p >= 9999
        val bigStar = if (isMax) "UI_CMN_Chara_star_big_MAX.png" else "UI_CMN_Chara_Star_Big.png"
        val smallStar = if (isMax) "UI_CMN_Chara_star_small_MAX.png" else "UI_CMN_Chara_Star_Small.png"

        drawBigStarSlot(
            canvas, context,
            baseRect = rect(68.9f, 222.9f, 46.2f, 46.2f),
            iconSize = 38f,
            basePath = "UI_CMN_Chara_Star_$suffix.png",
            starPath = bigStar,
            lit = p >= 999,
            gaugeProgress = gaugeProgress,
            filterPaint = filterPaint,
            contentOffsetX = 1f,
            contentOffsetY = 1f,
        )
        drawSmallStarSlot(
            canvas, context,
            baseRect = rect(131.36f, 213.36f, 21.28f, 21.28f),
            iconSize = 15f,
            basePath = "UI_CMN_Chara_Star_S_$suffix.png",
            starPath = smallStar,
            lit = p >= 299,
            filterPaint = filterPaint,
        )
        drawSmallStarSlot(
            canvas, context,
            baseRect = rect(31.36f, 213.36f, 21.28f, 21.28f),
            iconSize = 15f,
            basePath = "UI_CMN_Chara_Star_S_$suffix.png",
            starPath = smallStar,
            lit = p >= 9,
            filterPaint = filterPaint,
        )
        drawSmallStarSlot(
            canvas, context,
            baseRect = rect(110.08f, 222.08f, 25.84f, 25.84f),
            iconSize = 19f,
            basePath = "UI_CMN_Chara_Star_S_$suffix.png",
            starPath = smallStar,
            lit = p >= 99,
            filterPaint = filterPaint,
        )
        drawSmallStarSlot(
            canvas, context,
            baseRect = rect(48.08f, 222.08f, 25.84f, 25.84f),
            iconSize = 19f,
            basePath = "UI_CMN_Chara_Star_S_$suffix.png",
            starPath = smallStar,
            lit = p >= 49,
            filterPaint = filterPaint,
        )

        canvas.restore()
    }

    private fun drawBigStarSlot(
        canvas: Canvas,
        context: Context,
        baseRect: RectF,
        iconSize: Float,
        basePath: String,
        starPath: String,
        lit: Boolean,
        gaugeProgress: Float,
        filterPaint: Paint,
        contentOffsetX: Float = 0f,
        contentOffsetY: Float = 0f,
    ) {
        drawChromeRect(canvas, context, basePath, baseRect, filterPaint)
        val half = iconSize / 2f
        val centerX = baseRect.centerX() + contentOffsetX
        val centerY = baseRect.centerY() + contentOffsetY
        val dst = RectF(centerX - half, centerY - half, centerX + half, centerY + half)
        if (lit) {
            drawChromeRect(canvas, context, starPath, dst, filterPaint)
            return
        }
        drawChromeRect(canvas, context, "UI_CMN_Chara_Star_Big_Gauge02.png", dst, filterPaint)
        if (gaugeProgress > 0f) {
            val fillHeight = dst.height() * gaugeProgress.coerceIn(0f, 1f)
            canvas.save()
            canvas.clipRect(dst.left, dst.bottom - fillHeight, dst.right, dst.bottom)
            drawChromeRect(canvas, context, "UI_CMN_Chara_Star_Big_Gauge01.png", dst, filterPaint)
            canvas.restore()
        }
    }

    private fun drawSmallStarSlot(
        canvas: Canvas,
        context: Context,
        baseRect: RectF,
        iconSize: Float,
        basePath: String,
        starPath: String,
        lit: Boolean,
        filterPaint: Paint,
    ) {
        drawChromeRect(canvas, context, basePath, baseRect, filterPaint)
        if (!lit) return
        val half = iconSize / 2f
        val dst = RectF(
            baseRect.centerX() - half,
            baseRect.centerY() - half,
            baseRect.centerX() + half,
            baseRect.centerY() + half,
        )
        drawChromeRect(canvas, context, starPath, dst, filterPaint)
    }

    private fun drawChromeRect(
        canvas: Canvas,
        context: Context,
        name: String,
        dst: RectF,
        filterPaint: Paint,
    ) {
        val bitmap = chromeBitmap(context, name) ?: return
        canvas.drawBitmap(bitmap, null, dst, filterPaint)
    }

    private val num26pGrid = mapOf(
        '0' to (0 to 0), '1' to (1 to 0), '2' to (2 to 0), '3' to (3 to 0),
        '4' to (0 to 1), '5' to (1 to 1), '6' to (2 to 1), '7' to (3 to 1),
        '8' to (0 to 2), '9' to (1 to 2),
    )

    private fun drawFittedNum26pInBox(
        canvas: Canvas,
        context: Context,
        digits: String,
        box: RectF,
        spacing: Float,
        paint: Paint,
    ) {
        val sheet = chromeBitmap(context, "UI_CMN_Num_26p.png") ?: return
        if (digits.isEmpty()) return
        val cells = digits.mapNotNull { num26pGrid[it] }
        if (cells.isEmpty()) return

        val cellW = 34f
        val cellH = 40f
        val rawW = cells.size * cellW + (cells.size - 1) * spacing
        val sf = min(box.width() / rawW, box.height() / cellH)
        val drawnW = cellW * sf
        val drawnH = cellH * sf
        val drawnSpacing = spacing * sf
        val totalW = rawW * sf

        var cursorX = box.left + (box.width() - totalW) / 2f
        val top = box.top + (box.height() - drawnH) / 2f
        for ((cellX, cellY) in cells) {
            val src = Rect(
                (cellX * cellW).toInt(),
                (cellY * cellH).toInt(),
                ((cellX + 1) * cellW).toInt(),
                ((cellY + 1) * cellH).toInt(),
            )
            val dst = RectF(cursorX, top, cursorX + drawnW, top + drawnH)
            canvas.drawBitmap(sheet, src, dst, paint)
            cursorX += drawnW + drawnSpacing
        }
    }

    private fun drawOutlinedCenteredText(
        context: Context,
        canvas: Canvas,
        text: String,
        centerX: Float,
        centerY: Float,
        fontSize: Float,
        maxWidth: Float,
        fillColor: Int,
        strokeColor: Int,
        strokeWidth: Float,
    ) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = typeface(context, bold = true)
            textAlign = Paint.Align.CENTER
            color = fillColor
            textSize = fontSize
        }
        val measured = fill.measureText(text)
        if (measured > maxWidth && measured > 0f) {
            fill.textSize = (fontSize * maxWidth / measured).coerceAtLeast(6f)
        }
        val stroke = Paint(fill).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = strokeColor
        }
        val baseline = centerY - (fill.fontMetrics.ascent + fill.fontMetrics.descent) / 2f
        canvas.drawText(text, centerX, baseline, stroke)
        canvas.drawText(text, centerX, baseline, fill)
    }

    private fun drawCover(
        canvas: Canvas,
        bitmap: Bitmap,
        dest: RectF,
        paint: Paint,
    ) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val dw = dest.width()
        val dh = dest.height()
        val scale = max(dw / bw, dh / bh)
        val sw = dw / scale
        val sh = dh / scale
        val srcLeft = ((bw - sw) / 2f).toInt().coerceAtLeast(0)
        val srcTop = ((bh - sh) / 2f).toInt().coerceAtLeast(0)
        val src = Rect(
            srcLeft,
            srcTop,
            (srcLeft + sw.toInt()).coerceAtMost(bitmap.width),
            (srcTop + sh.toInt()).coerceAtMost(bitmap.height),
        )
        canvas.drawBitmap(bitmap, src, dest, paint)
    }

    private fun starGaugeProgress(p: Int): Float = when {
        p >= 999 -> 1f
        p < 9 -> (p / 9f).coerceIn(0f, 1f)
        p < 49 -> ((p - 9) / 40f).coerceIn(0f, 1f)
        p < 99 -> ((p - 49) / 50f).coerceIn(0f, 1f)
        p < 299 -> ((p - 99) / 200f).coerceIn(0f, 1f)
        else -> ((p - 299) / 700f).coerceIn(0f, 1f)
    }

    private suspend fun loadTravelBuddyBitmap(context: Context, id: Int): Bitmap? {
        MaiAssets.travelBuddy(id)?.let { url ->
            loadRemoteBitmap(context, url, 512)?.let { return it }
        }
        return loadRemoteBitmap(context, MaiAssets.travelBuddyFallback(id), 512)
    }

    private suspend fun loadRemoteBitmap(
        context: Context,
        url: String,
        sizePx: Int,
    ): Bitmap? = withTimeoutOrNull(10_000L) {
        runCatching {
            val loader = Coil.imageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(sizePx)
                .allowHardware(false)
                .build()
            val result = loader.execute(request)
            if (result is SuccessResult) {
                (result.drawable as? BitmapDrawable)?.bitmap
            } else {
                null
            }
        }.getOrNull()
    }

    private fun decodeAssetPath(context: Context, assetUrl: String): Bitmap? =
        decodeAsset(context, assetUrl.removePrefix("file:///android_asset/"))

    private fun decodeAsset(context: Context, path: String): Bitmap? = runCatching {
        context.assets.open(path).use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    /** 移植自 maicard 的主色采样：取背景中饱和度较高、非高亮且出现最多的颜色。 */
    private fun dominantColor(source: Bitmap): Int {
        val targetW = 200
        val targetH = max(1, (source.height * targetW / max(1, source.width)))
        val thumb = runCatching {
            Bitmap.createScaledBitmap(source, targetW, targetH, false)
        }.getOrNull() ?: return 0

        val counts = HashMap<Int, Int>()
        for (y in 0 until thumb.height) {
            for (x in 0 until thumb.width) {
                val pixel = thumb.getPixel(x, y)
                val alpha = Color.alpha(pixel)
                if (alpha == 0) continue
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                if (r + g + b == 0) continue
                val key = Color.rgb(r, g, b)
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        if (thumb !== source) thumb.recycle()

        val hsv = FloatArray(3)
        var bestScore = 0f
        var bestColor = 0
        for ((color, count) in counts) {
            val r = Color.red(color)
            val g = Color.green(color)
            val b = Color.blue(color)
            Color.colorToHSV(color, hsv)
            val luma = min(
                ((r * 2104 + g * 4130 + b * 802 + 4096 + 131072) shr 13).toFloat(),
                235f,
            )
            val y = (luma - 16f) / (235f - 16f)
            if (y > 0.9f) continue
            val score = (hsv[1] + 0.1f) * count
            if (score > bestScore) {
                bestScore = score
                bestColor = color
            }
        }
        return bestColor
    }
}
