package app.lightdo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

val themes = listOf("Dark", "Black", "Light")
val accents = listOf(
    "Blue" to Color(0xFF3B82F6), "Purple" to Color(0xFF8B5CF6), "Green" to Color(0xFF10B981),
    "Orange" to Color(0xFFF97316), "Red" to Color(0xFFE5484D),
)

object Theme {
    var name by mutableStateOf("Dark")
        private set
    var accent by mutableStateOf("Blue")
        private set
    val light get() = name == "Light"

    fun load(context: Context) {
        val prefs = context.getSharedPreferences("lightdo", Context.MODE_PRIVATE)
        name = prefs.getString("theme", "Dark") ?: "Dark"
        accent = prefs.getString("accent", "Blue") ?: "Blue"
    }

    fun pick(context: Context, theme: String = name, color: String = accent) {
        name = theme
        accent = color
        context.getSharedPreferences("lightdo", Context.MODE_PRIVATE).edit()
            .putString("theme", theme).putString("accent", color).apply()
    }

    fun choose(dark: Long, black: Long, bright: Long) = Color(
        when (name) { "Light" -> bright; "Black" -> black; else -> dark })
}

val Background: Color get() = Theme.choose(0xFF0B0B0B, 0xFF000000, 0xFFF2F2F4)
val Card: Color get() = Theme.choose(0xFF161616, 0xFF0C0C0C, 0xFFFFFFFF)
/** A surface one step above [Card]: fields, chips and popups. */
val Raised: Color get() = Theme.choose(0xFF222222, 0xFF181818, 0xFFE6E6EA)
val Ink: Color get() = Theme.choose(0xFFF5F5F5, 0xFFF5F5F5, 0xFF141414)
val Line: Color get() = Theme.choose(0xFF3A3A3A, 0xFF2A2A2A, 0xFFCFCFD4)
val Dots: Color get() = Theme.choose(0x26FFFFFF, 0x1FFFFFFF, 0x1A000000)
val Blue: Color get() = accents.firstOrNull { it.first == Theme.accent }?.second ?: accents[0].second
val Pink = Color(0xFFEC4899)
val Gray = Color(0xFF8E8E93)
