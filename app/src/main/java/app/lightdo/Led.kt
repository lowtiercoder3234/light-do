package app.lightdo

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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

val Line = Color(0xFF3A3A3A)

fun Modifier.dotGrid(color: Color = Color(0x26FFFFFF)) = drawBehind {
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
package app.lightdo

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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

val Line = Color(0xFF3A3A3A)

fun Modifier.dotGrid(color: Color = Color(0x26FFFFFF)) = drawBehind {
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
package app.lightdo

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val Line = Color(0xFF2E2E2E)

fun Modifier.dotGrid(color: Color = Color(0x26FFFFFF)) = drawBehind {
    val step = 6.dp.toPx()
    var x = step
    while (x < size.width) {
        var y = step
        while (y < size.height) { drawCircle(color, 1.dp.toPx(), Offset(x, y)); y += step }
        x += step
    }
}

fun Modifier.dashed(radius: Int = 18) = drawBehind {
    drawRoundRect(Color(0xFF6A6A6A), cornerRadius = CornerRadius(radius.dp.toPx()),
        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))))
}

/** Builds a dot-matrix icon from rows where '#' is a lit LED. */
private fun led(vararg rows: String) = ImageVector.Builder("led", 24.dp, 24.dp, 9f, 9f).apply {
    rows.forEachIndexed { y, row ->
        row.forEachIndexed { x, c ->
            if (c == '#') path(fill = SolidColor(Color.Black)) {
                moveTo(x + 0.08f, y + 0.5f)
                arcToRelative(0.42f, 0.42f, 0f, true, true, 0.84f, 0f)
                arcToRelative(0.42f, 0.42f, 0f, true, true, -0.84f, 0f)
            }
        }
    }
}.build()

object LedIcon {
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
                val light = (android.graphics.Color.red(p) * 0.3f + android.graphics.Color.green(p) * 0.59f +
                    android.graphics.Color.blue(p) * 0.11f) / 255f
                drawCircle(Ink.copy(alpha = 0.25f + 0.75f * light), cell * 0.42f,
                    Offset((i % grid + 0.5f) * cell, (i / grid + 0.5f) * cell))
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
                drawCircle(if (v == 0) Color(0xFF666666) else Ink, 2.dp.toPx(),
                    Offset(x * step + step / 2, size.height - y * step - step / 2))
            }
        }
    }
}

fun Modifier.screws() = drawWithContent {
    drawContent()
    val d = 10.dp.toPx()
    listOf(Offset(d, d), Offset(size.width - d, d), Offset(d, size.height - d), Offset(size.width - d, size.height - d))
        .forEach { drawCircle(Color(0xFF555555), 2.5.dp.toPx(), it) }
}
