package app.lightdo

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily

val AppFont: FontFamily = FontFamily.Monospace
var DotFont: FontFamily = FontFamily.Monospace

/** Uses assets/led_dot_matrix.ttf when present, otherwise monospace. */
fun loadDotFont(context: Context) {
    runCatching { DotFont = FontFamily(Typeface.createFromAsset(context.assets, "led_dot_matrix.ttf")) }
}
