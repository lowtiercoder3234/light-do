package app.lightdo

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun Modifier.dotGrid(color: Color = Dots) = drawBehind {
    val step = 6.dp.toPx()
    var x = step
    while (x < size.width) {
        var y = step
        while (y < size.height) {
            drawCircle(color, 1.dp.toPx(), Offset(x, y))
            y += step
        }
        x += step
    }
}

fun Modifier.dashed(radius: Int = 18) = drawBehind {
    drawRoundRect(
        Color(0xFF858585),
        cornerRadius = CornerRadius(radius.dp.toPx()),
        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))),
    )
}

/** Builds a dot-matrix icon from rows where '#' is a lit LED. */
private fun led(vararg rows: String) = ImageVector.Builder("led", 24.dp, 24.dp, 9f, 9f).apply {
    rows.forEachIndexed { y, row ->
        row.forEachIndexed { x, c ->
            if (c == '#') path(fill = SolidColor(Color.White)) {
                moveTo(x + 0.08f, y + 0.5f)
                arcToRelative(0.42f, 0.42f, 0f, true, true, 0.84f, 0f)
                arcToRelative(0.42f, 0.42f, 0f, true, true, -0.84f, 0f)
            }
        }
    }
}.build()

object LedIcon {
    val Undo = led("..#......", ".##......", "#######..", ".##...##.", "..#....#.", ".......#.", "......##.", ".#####...", ".........")
    val Redo = led("......#..", "......##.", "..#######", ".##...##.", "#....#...", "#........", ".##......", "...#####.", ".........")
    val Tag = led(".........", "..######.", ".#......#", "#..##...#", "#..##...#", ".#......#", "..######.", ".........", ".........")
    val Share = led(".....##..", ".....##..", "....#....", "##.#.....", "##.......", "##.#.....", "....#....", ".....##..", ".....##..")
    val Expand = led("###...###", "#.......#", "#.......#", ".........", ".........", ".........", "#.......#", "#.......#", "###...###")
    val Flag = led("##.......", "#####....", "#######..", "#######..", "#####....", "#........", "#........", "#........", "#........")
    val Mic = led("...###...", "..#####..", "..#####..", "..#####..", "#.#####.#", "#..###..#", ".#######.", "....#....", "...###...")
    val Menu = led(".........", "#########", ".........", "#########", ".........", "#########", ".........", ".........", ".........")
    val Check = led(".........", "........#", ".......#.", "#.....#..", ".#...#...", "..#.#....", "...#.....", ".........", ".........")
    val Timer = led("..#####..", ".#.....#.", "#...#...#", "#...#...#", "#...##..#", "#.......#", ".#.....#.", "..#####..", ".........")
    val Trash = led(".#######.", "#########", "..#...#..", "..#.#.#..", "..#.#.#..", "..#.#.#..", "..#.#.#..", "..#####..", ".........")
    val Gear = led("...###...", ".#.###.#.", "..#####..", "###...###", "###...###", "###...###", "..#####..", ".#.###.#.", "...###...")
    val Folder = led(".........", "####.....", "#...#####", "#.......#", "#########", "#.......#", "#.......#", "#########", ".........")
    val Home = led("....#....", "...#.#...", "..#...#..", ".#.....#.", "#########", ".#.....#.", ".#.###.#.", ".#.#.#.#.", ".###.###.")
    val Lists = led(".........", "#.######.", ".........", ".........", "#.######.", ".........", ".........", "#.######.", ".........")
    val Notes = led(".######..", ".#....##.", ".#.....#.", ".#.###.#.", ".#.....#.", ".#.###.#.", ".#.....#.", ".#.....#.", ".#######.")
    val Calendar = led("..#...#..", "#########", "#########", "#.......#", "#.#.#.#.#", "#.......#", "#.#.#.#.#", "#.......#", "#########")
    val Search = led("..###....", ".#...#...", "#.....#..", "#.....#..", "#.....#..", ".#...#...", "..###.#..", ".......#.", "........#")
    val Tray = led(".........", "..#####..", ".#.....#.", "#.......#", "###...###", "#..###..#", "#.......#", "#########", ".........")
    val Bell = led("....#....", "..#####..", "..#...#..", ".#.....#.", ".#.....#.", ".#.....#.", "#########", ".........", "...###...")
}

/** Any emoji resampled into a grid of LEDs, so user-picked emoji match the theme. */
@Composable
fun DotEmoji(emoji: String, size: Dp) {
    val grid = 15
    val pixels = remember(emoji) {
        val big = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 96f; textAlign = Paint.Align.CENTER }
        android.graphics.Canvas(big).drawText(emoji, 60f, 60f - (paint.ascent() + paint.descent()) / 2, paint)
        val small = Bitmap.createScaledBitmap(big, grid, grid, true)
        IntArray(grid * grid) { small.getPixel(it % grid, it / grid) }
    }
    Canvas(Modifier.size(size)) {
        val cell = this.size.width / grid
        pixels.forEachIndexed { i, p ->
            val alpha = android.graphics.Color.alpha(p) / 255f
            if (alpha > 0.3f) {
                val light = (
                    android.graphics.Color.red(p) * 0.3f +
                        android.graphics.Color.green(p) * 0.59f +
                        android.graphics.Color.blue(p) * 0.11f
                    ) / 255f
                drawCircle(
                    Ink.copy(alpha = 0.25f + 0.75f * light),
                    cell * 0.42f,
                    Offset((i % grid + 0.5f) * cell, (i / grid + 0.5f) * cell),
                )
            }
        }
    }
}

/** Small dot chart: one column per value, up to five LEDs high. */
@Composable
fun Spark(values: List<Int>, modifier: Modifier = Modifier) {
    Canvas(modifier.size((values.size * 6).dp, 30.dp)) {
        val step = 6.dp.toPx()
        val top = maxOf(values.maxOrNull() ?: 0, 1)
        values.forEachIndexed { x, v ->
            val lit = if (v == 0) 1 else 1 + v * 4 / top
            repeat(lit) { y ->
                drawCircle(
                    if (v == 0) Color(0xFF777777) else Ink,
                    2.dp.toPx(),
                    Offset(x * step + step / 2, size.height - y * step - step / 2),
                )
            }
        }
    }
}

fun Modifier.screws() = drawWithContent {
    drawContent()
    val d = 10.dp.toPx()
    listOf(
        Offset(d, d),
        Offset(size.width - d, d),
        Offset(d, size.height - d),
        Offset(size.width - d, size.height - d),
    ).forEach { drawCircle(Color(0xFF777777), 2.5.dp.toPx(), it) }
}

/** Ring of 24 LEDs, lit clockwise from the top up to the given percentage. */
@Composable
fun DotRing(percent: Int, diameter: Dp) = Canvas(Modifier.size(diameter)) {
    val count = 24
    val lit = percent * count / 100
    val radius = this.size.minDimension / 2 - 3.dp.toPx()
    repeat(count) { i ->
        val angle = -Math.PI / 2 + 2 * Math.PI * i / count
        drawCircle(if (i < lit) Ink else Color(0xFF444444), 2.dp.toPx(),
            Offset(center.x + (radius * cos(angle)).toFloat(), center.y + (radius * sin(angle)).toFloat()))
    }
}

private val flames = listOf(
    listOf("....#....", "...##....", "...###...", "..#####..", "..#####..", ".#######.", ".###.###.", ".#######.", "..#####.."),
    listOf(".....#...", "....##...", "...###...", "..#####..", ".######..", ".#######.", ".###.###.", ".#######.", "..#####.."),
    listOf("...#.....", "...##....", "...###...", "..#####..", "..######.", ".#######.", ".###.###.", ".#######.", "..#####.."),
)

/** Streak flame made of LEDs that flickers; grey and still when there is no streak. */
@Composable
fun LedFlame(size: Dp, lit: Boolean = true) {
    val frame by androidx.compose.animation.core.rememberInfiniteTransition(label = "flame").animateFloat(
        0f, 3f, androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(540, easing = androidx.compose.animation.core.LinearEasing)), label = "frame")
    val rows = flames[if (lit) frame.toInt().coerceIn(0, 2) else 0]
    Canvas(Modifier.size(size)) {
        val cell = this.size.width / 9
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, c ->
                if (c == '#') drawCircle(
                    if (!lit) Color(0xFF555555) else if (y >= 5 && x in 3..5) Color(0xFFFFD60A) else Color(0xFFFF6B1A),
                    cell * 0.42f, Offset((x + 0.5f) * cell, (y + 0.5f) * cell))
            }
        }
    }
}

/** Paper pattern behind a note: "dots", "lines" or "grid". */
fun Modifier.notePattern(kind: String, color: Color) = if (kind.isEmpty()) this else drawBehind {
    val step = 26.dp.toPx()
    if (kind == "dots") {
        var y = step
        while (y < size.height) { var x = step; while (x < size.width) { drawCircle(color, 1.5.dp.toPx(), Offset(x, y)); x += step }; y += step }
    } else {
        var y = step
        while (y < size.height) { drawLine(color, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += step }
        if (kind == "grid") { var x = step; while (x < size.width) { drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()); x += step } }
    }
}
