package com.maimai.favpoc.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Pink
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class ToolboxIconKind {
    ALIAS_LOOKUP,
    TARGET_RATING,
    IMAGINARY_B50,
    RATING_CALC,
    RANDOM_SONG,
    SKILL_ANALYSIS,
    MY_B50,
    QR_SYNC,
    CABINET_SYNC,
    LXNS_CLOUD,
    LOCAL_BACKUP,
    SYNC_PREP,
}

@Composable
fun ToolboxAppIcon(
    kind: ToolboxIconKind,
    size: Dp = 58.dp,
    modifier: Modifier = Modifier,
) {
    val spec = iconSpec(kind)
    val shape = RoundedCornerShape(size * 0.275f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(spec.background)
            .then(
                if (spec.borderAlpha > 0f) {
                    Modifier.border(BorderStroke(0.8.dp, Line.copy(alpha = spec.borderAlpha)), shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (kind) {
                ToolboxIconKind.ALIAS_LOOKUP -> drawAliasTag()
                ToolboxIconKind.TARGET_RATING -> drawTargetBullseye()
                ToolboxIconKind.IMAGINARY_B50 -> drawBlueprintB50()
                ToolboxIconKind.RATING_CALC -> drawBraunCalculator()
                ToolboxIconKind.RANDOM_SONG -> drawFivePipDie()
                ToolboxIconKind.SKILL_ANALYSIS -> drawRadarPentagon()
                ToolboxIconKind.MY_B50 -> drawB50ScoreSheet()
                ToolboxIconKind.QR_SYNC -> drawQrViewfinder()
                ToolboxIconKind.CABINET_SYNC -> drawCabinetRingSync()
                ToolboxIconKind.LXNS_CLOUD -> drawCloudSync()
                ToolboxIconKind.LOCAL_BACKUP -> drawArchiveBox()
                ToolboxIconKind.SYNC_PREP -> drawPrepShield()
            }
        }
    }
}

private data class IconSurfaceSpec(
    val background: Color,
    val borderAlpha: Float,
)

private fun iconSpec(kind: ToolboxIconKind): IconSurfaceSpec = when (kind) {
    ToolboxIconKind.ALIAS_LOOKUP -> IconSurfaceSpec(Color.White, 0.08f)
    ToolboxIconKind.TARGET_RATING -> IconSurfaceSpec(Color(0xFF0F766E), 0f)
    ToolboxIconKind.IMAGINARY_B50 -> IconSurfaceSpec(Color(0xFF1E3A8A), 0f)
    ToolboxIconKind.RATING_CALC -> IconSurfaceSpec(Color(0xFF1E293B), 0f)
    ToolboxIconKind.RANDOM_SONG -> IconSurfaceSpec(Color(0xFFFFFBF2), 0.08f)
    ToolboxIconKind.SKILL_ANALYSIS -> IconSurfaceSpec(Color.White, 0.08f)
    ToolboxIconKind.MY_B50 -> IconSurfaceSpec(Color(0xFFFFFBEB), 0.08f)
    ToolboxIconKind.QR_SYNC -> IconSurfaceSpec(Color.White, 0.08f)
    ToolboxIconKind.CABINET_SYNC -> IconSurfaceSpec(Color(0xFF0284C7), 0f)
    ToolboxIconKind.LXNS_CLOUD -> IconSurfaceSpec(Color(0xFFEFF6FF), 0.08f)
    ToolboxIconKind.LOCAL_BACKUP -> IconSurfaceSpec(Color(0xFFF8FAFC), 0.08f)
    ToolboxIconKind.SYNC_PREP -> IconSurfaceSpec(Color(0xFFECFDF5), 0.08f)
}

private fun DrawScope.drawAliasTag() {
    val w = size.width
    val h = size.height
    rotate(degrees = -12f, pivot = Offset(w * 0.5f, h * 0.5f)) {
        val tagLeft = w * 0.22f
        val tagTop = h * 0.25f
        val tagW = w * 0.56f
        val tagH = h * 0.50f
        val path = Path().apply {
            moveTo(tagLeft + tagW * 0.28f, tagTop)
            lineTo(tagLeft + tagW - w * 0.06f, tagTop)
            quadraticTo(tagLeft + tagW, tagTop, tagLeft + tagW, tagTop + h * 0.06f)
            lineTo(tagLeft + tagW, tagTop + tagH - h * 0.06f)
            quadraticTo(tagLeft + tagW, tagTop + tagH, tagLeft + tagW - w * 0.06f, tagTop + tagH)
            lineTo(tagLeft + tagW * 0.28f, tagTop + tagH)
            lineTo(tagLeft, tagTop + tagH * 0.5f)
            close()
        }
        drawPath(path, color = Color(0xFFF43F5E))

        // Eyelet hole
        drawCircle(
            color = Color.White,
            radius = w * 0.048f,
            center = Offset(tagLeft + tagW * 0.24f, tagTop + tagH * 0.5f),
        )

        // Two crisp alias label lines on the right side of the tag
        val lineX1 = tagLeft + tagW * 0.46f
        val lineX2 = tagLeft + tagW * 0.84f
        drawLine(
            color = Color.White,
            start = Offset(lineX1, tagTop + tagH * 0.37f),
            end = Offset(lineX2, tagTop + tagH * 0.37f),
            strokeWidth = w * 0.055f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.78f),
            start = Offset(lineX1, tagTop + tagH * 0.63f),
            end = Offset(lineX2 - w * 0.06f, tagTop + tagH * 0.63f),
            strokeWidth = w * 0.055f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawTargetBullseye() {
    val w = size.width
    val h = size.height
    val center = Offset(w * 0.48f, h * 0.52f)
    val stroke = w * 0.055f

    drawCircle(
        color = Color.White.copy(alpha = 0.24f),
        radius = w * 0.31f,
        center = center,
        style = Stroke(width = stroke),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.62f),
        radius = w * 0.19f,
        center = center,
        style = Stroke(width = stroke),
    )
    drawCircle(
        color = Color(0xFF5EEAD4),
        radius = w * 0.07f,
        center = center,
    )

    // Clean dart shaft pointing into the bullseye from top-right
    val tip = Offset(center.x + w * 0.03f, center.y - h * 0.03f)
    val tail = Offset(w * 0.78f, h * 0.22f)
    drawLine(
        color = Color.White,
        start = tip,
        end = tail,
        strokeWidth = w * 0.058f,
        cap = StrokeCap.Round,
    )
    // Dart fletching fins
    drawLine(
        color = Color(0xFF99F6E4),
        start = tail,
        end = Offset(tail.x - w * 0.10f, tail.y - h * 0.01f),
        strokeWidth = w * 0.05f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color(0xFF99F6E4),
        start = tail,
        end = Offset(tail.x + w * 0.01f, tail.y + h * 0.10f),
        strokeWidth = w * 0.05f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawBlueprintB50() {
    val w = size.width
    val h = size.height

    // Subtle drafting grid
    val gridColor = Color.White.copy(alpha = 0.12f)
    val gridStroke = w * 0.014f
    listOf(0.25f, 0.50f, 0.75f).forEach { frac ->
        drawLine(gridColor, Offset(w * frac, 0f), Offset(w * frac, h), strokeWidth = gridStroke)
        drawLine(gridColor, Offset(0f, h * frac), Offset(w, h * frac), strokeWidth = gridStroke)
    }

    // Blueprint frame
    val padX = w * 0.18f
    val padY = h * 0.22f
    val cardW = w - padX * 2f
    val cardH = h - padY * 2f
    drawRoundRect(
        color = Color.White.copy(alpha = 0.88f),
        topLeft = Offset(padX, padY),
        size = Size(cardW, cardH),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
        style = Stroke(width = w * 0.042f),
    )

    // 3x2 mini B50 slots inside blueprint
    val cols = 3
    val rows = 2
    val innerPadX = padX + w * 0.07f
    val innerPadY = padY + h * 0.08f
    val gap = w * 0.045f
    val cellW = (cardW - w * 0.14f - gap * (cols - 1)) / cols
    val cellH = (cardH - h * 0.16f - gap * (rows - 1)) / rows
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            val isAccent = r == 0 && c == 2
            drawRoundRect(
                color = if (isAccent) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.38f),
                topLeft = Offset(innerPadX + c * (cellW + gap), innerPadY + r * (cellH + gap)),
                size = Size(cellW, cellH),
                cornerRadius = CornerRadius(w * 0.025f, w * 0.025f),
            )
        }
    }
}

private fun DrawScope.drawBraunCalculator() {
    val w = size.width
    val h = size.height

    // Top LCD window
    val lcdLeft = w * 0.20f
    val lcdTop = h * 0.19f
    val lcdW = w * 0.60f
    val lcdH = h * 0.19f
    drawRoundRect(
        color = Color(0xFFD1FAE5),
        topLeft = Offset(lcdLeft, lcdTop),
        size = Size(lcdW, lcdH),
        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
    )
    // Display bar inside LCD
    drawLine(
        color = Color(0xFF065F46),
        start = Offset(lcdLeft + lcdW * 0.45f, lcdTop + lcdH * 0.5f),
        end = Offset(lcdLeft + lcdW * 0.85f, lcdTop + lcdH * 0.5f),
        strokeWidth = w * 0.048f,
        cap = StrokeCap.Round,
    )

    // 3x2 tactile keycaps
    val cols = 3
    val rows = 2
    val gap = w * 0.06f
    val startY = h * 0.46f
    val btnW = (lcdW - gap * (cols - 1)) / cols
    val btnH = (h * 0.34f - gap) / rows
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            val isEquals = r == 1 && c == 2
            drawRoundRect(
                color = if (isEquals) Color(0xFFFB923C) else Color(0xFF475569),
                topLeft = Offset(lcdLeft + c * (btnW + gap), startY + r * (btnH + gap)),
                size = Size(btnW, btnH),
                cornerRadius = CornerRadius(w * 0.045f, w * 0.045f),
            )
        }
    }
}

private fun DrawScope.drawFivePipDie() {
    val w = size.width
    val h = size.height
    rotate(degrees = -7f, pivot = Offset(w * 0.5f, h * 0.5f)) {
        val left = w * 0.23f
        val top = h * 0.23f
        val side = w * 0.54f
        val radius = CornerRadius(w * 0.11f, w * 0.11f)

        // Subtle base thickness
        drawRoundRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(left, top + h * 0.04f),
            size = Size(side, side),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(left, top),
            size = Size(side, side),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = InkText,
            topLeft = Offset(left, top),
            size = Size(side, side),
            cornerRadius = radius,
            style = Stroke(width = w * 0.048f),
        )

        val pipRadius = w * 0.045f
        val inset = side * 0.27f
        val corners = listOf(
            Offset(left + inset, top + inset),
            Offset(left + side - inset, top + inset),
            Offset(left + inset, top + side - inset),
            Offset(left + side - inset, top + side - inset),
        )
        corners.forEach { pos ->
            drawCircle(color = InkText, radius = pipRadius, center = pos)
        }
        drawCircle(
            color = Pink,
            radius = pipRadius * 1.12f,
            center = Offset(left + side * 0.5f, top + side * 0.5f),
        )
    }
}

private fun DrawScope.drawRadarPentagon() {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.52f
    val outerR = w * 0.32f
    val innerR = w * 0.17f
    val spokeCount = 5

    fun vertex(radius: Float, index: Int): Offset {
        val angle = (-90.0 + index * (360.0 / spokeCount)) * PI / 180.0
        return Offset(
            x = cx + (radius * cos(angle)).toFloat(),
            y = cy + (radius * sin(angle)).toFloat(),
        )
    }

    fun polygonPath(radii: List<Float>): Path = Path().apply {
        radii.forEachIndexed { idx, r ->
            val p = vertex(r, idx)
            if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
        close()
    }

    val webColor = Color(0xFFCBD5E1)
    val webStroke = w * 0.024f
    drawPath(polygonPath(List(5) { outerR }), color = webColor, style = Stroke(width = webStroke))
    drawPath(polygonPath(List(5) { innerR }), color = webColor, style = Stroke(width = webStroke))
    for (i in 0 until spokeCount) {
        drawLine(webColor, Offset(cx, cy), vertex(outerR, i), strokeWidth = webStroke)
    }

    val skillRadii = listOf(outerR * 0.88f, outerR * 0.62f, outerR * 0.94f, outerR * 0.56f, outerR * 0.78f)
    val skillPath = polygonPath(skillRadii)
    val violet = Color(0xFF7C3AED)
    drawPath(skillPath, color = violet.copy(alpha = 0.22f))
    drawPath(
        skillPath,
        color = violet,
        style = Stroke(width = w * 0.044f, join = StrokeJoin.Round),
    )
    skillRadii.forEachIndexed { idx, r ->
        drawCircle(color = violet, radius = w * 0.036f, center = vertex(r, idx))
    }
}

private fun DrawScope.drawB50ScoreSheet() {
    val w = size.width
    val h = size.height
    val left = w * 0.20f
    val top = h * 0.20f
    val cardW = w * 0.60f
    val cardH = h * 0.60f

    // Crisp card frame
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(left, top),
        size = Size(cardW, cardH),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
    )
    drawRoundRect(
        color = Color(0xFFD97706).copy(alpha = 0.35f),
        topLeft = Offset(left, top),
        size = Size(cardW, cardH),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
        style = Stroke(width = w * 0.032f),
    )

    // Gold top header ribbon
    drawRoundRect(
        color = Color(0xFFF59E0B),
        topLeft = Offset(left + w * 0.06f, top + h * 0.07f),
        size = Size(cardW - w * 0.12f, h * 0.12f),
        cornerRadius = CornerRadius(w * 0.035f, w * 0.035f),
    )

    // Three ranked score bars
    val barX = left + w * 0.06f
    val barH = h * 0.075f
    val barStartY = top + h * 0.25f
    val barGap = h * 0.11f
    val specs = listOf(
        0.80f to Pink,
        0.65f to Color(0xFF0EA5E9),
        0.52f to Color(0xFF10B981),
    )
    specs.forEachIndexed { idx, (widthRatio, color) ->
        drawRoundRect(
            color = color,
            topLeft = Offset(barX, barStartY + idx * barGap),
            size = Size((cardW - w * 0.12f) * widthRatio, barH),
            cornerRadius = CornerRadius(w * 0.035f, w * 0.035f),
        )
    }
}

private fun DrawScope.drawQrViewfinder() {
    val w = size.width
    val h = size.height
    val m = w * 0.21f
    val arm = w * 0.13f
    val stroke = w * 0.052f
    val bracketColor = InkText

    // 4 corner brackets
    // Top-left
    drawLine(bracketColor, Offset(m, m + arm), Offset(m, m), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(bracketColor, Offset(m, m), Offset(m + arm, m), strokeWidth = stroke, cap = StrokeCap.Round)
    // Top-right
    drawLine(bracketColor, Offset(w - m - arm, m), Offset(w - m, m), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(bracketColor, Offset(w - m, m), Offset(w - m, m + arm), strokeWidth = stroke, cap = StrokeCap.Round)
    // Bottom-left
    drawLine(bracketColor, Offset(m, h - m - arm), Offset(m, h - m), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(bracketColor, Offset(m, h - m), Offset(m + arm, h - m), strokeWidth = stroke, cap = StrokeCap.Round)
    // Bottom-right
    drawLine(bracketColor, Offset(w - m - arm, h - m), Offset(w - m, h - m), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(bracketColor, Offset(w - m, h - m - arm), Offset(w - m, h - m), strokeWidth = stroke, cap = StrokeCap.Round)

    // Minimalist QR finder blocks
    val block = w * 0.14f
    val inset = w * 0.31f
    val r = CornerRadius(w * 0.025f, w * 0.025f)
    drawRoundRect(InkText, Offset(inset, inset), Size(block, block), r)
    drawRoundRect(InkText, Offset(w - inset - block, inset), Size(block, block), r)
    drawRoundRect(InkText, Offset(inset, h - inset - block), Size(block, block), r)
    drawRoundRect(Color(0xFF64748B), Offset(w - inset - block * 0.85f, h - inset - block * 0.85f), Size(block * 0.85f, block * 0.85f), r)

    // Crisp pink scan beam
    drawLine(
        color = Pink,
        start = Offset(w * 0.24f, h * 0.50f),
        end = Offset(w * 0.76f, h * 0.50f),
        strokeWidth = w * 0.044f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawCabinetRingSync() {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val r = w * 0.26f
    val stroke = w * 0.062f

    // Opposing circular ring arcs evoking maimai's ring + sync cycle
    drawArc(
        color = Color.White,
        startAngle = -145f,
        sweepAngle = 125f,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
    drawArc(
        color = Color.White.copy(alpha = 0.82f),
        startAngle = 35f,
        sweepAngle = 125f,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
    drawCircle(
        color = Color.White,
        radius = w * 0.085f,
        center = Offset(cx, cy),
    )
}

private fun DrawScope.drawCloudSync() {
    val w = size.width
    val h = size.height
    val cloudColor = Color(0xFF2563EB)

    // Geometric cloud body
    drawCircle(cloudColor, radius = w * 0.145f, center = Offset(w * 0.46f, h * 0.44f))
    drawCircle(cloudColor, radius = w * 0.11f, center = Offset(w * 0.33f, h * 0.52f))
    drawCircle(cloudColor, radius = w * 0.115f, center = Offset(w * 0.64f, h * 0.515f))
    drawRoundRect(
        color = cloudColor,
        topLeft = Offset(w * 0.25f, h * 0.48f),
        size = Size(w * 0.50f, h * 0.15f),
        cornerRadius = CornerRadius(h * 0.075f, h * 0.075f),
    )

    // Crisp upward arrow inside cloud
    val arrowStroke = w * 0.044f
    val ax = w * 0.50f
    drawLine(Color.White, Offset(ax, h * 0.59f), Offset(ax, h * 0.42f), strokeWidth = arrowStroke, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(ax - w * 0.075f, h * 0.48f), Offset(ax, h * 0.41f), strokeWidth = arrowStroke, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(ax + w * 0.075f, h * 0.48f), Offset(ax, h * 0.41f), strokeWidth = arrowStroke, cap = StrokeCap.Round)
}

private fun DrawScope.drawArchiveBox() {
    val w = size.width
    val h = size.height
    val ink = Color(0xFF475569)
    val stroke = w * 0.046f

    // Lid
    drawRoundRect(
        color = Color(0xFFE2E8F0),
        topLeft = Offset(w * 0.21f, h * 0.25f),
        size = Size(w * 0.58f, h * 0.13f),
        cornerRadius = CornerRadius(w * 0.035f, w * 0.035f),
    )
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.21f, h * 0.25f),
        size = Size(w * 0.58f, h * 0.13f),
        cornerRadius = CornerRadius(w * 0.035f, w * 0.035f),
        style = Stroke(width = stroke),
    )

    // Box body
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.25f, h * 0.38f),
        size = Size(w * 0.50f, h * 0.37f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
    )
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.25f, h * 0.38f),
        size = Size(w * 0.50f, h * 0.37f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
        style = Stroke(width = stroke),
    )

    // Teal downward export/backup arrow inside box
    val teal = Color(0xFF0D9488)
    val cx = w * 0.50f
    drawLine(teal, Offset(cx, h * 0.47f), Offset(cx, h * 0.65f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(teal, Offset(cx - w * 0.08f, h * 0.58f), Offset(cx, h * 0.66f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(teal, Offset(cx + w * 0.08f, h * 0.58f), Offset(cx, h * 0.66f), strokeWidth = stroke, cap = StrokeCap.Round)
}

private fun DrawScope.drawPrepShield() {
    val w = size.width
    val h = size.height
    val shield = Path().apply {
        moveTo(w * 0.50f, h * 0.20f)
        lineTo(w * 0.76f, h * 0.29f)
        lineTo(w * 0.76f, h * 0.51f)
        quadraticTo(w * 0.76f, h * 0.70f, w * 0.50f, h * 0.80f)
        quadraticTo(w * 0.24f, h * 0.70f, w * 0.24f, h * 0.51f)
        lineTo(w * 0.24f, h * 0.29f)
        close()
    }
    drawPath(shield, color = Color(0xFF059669))

    val checkStroke = w * 0.056f
    val check = Path().apply {
        moveTo(w * 0.38f, h * 0.51f)
        lineTo(w * 0.47f, h * 0.60f)
        lineTo(w * 0.63f, h * 0.42f)
    }
    drawPath(
        check,
        color = Color.White,
        style = Stroke(width = checkStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
