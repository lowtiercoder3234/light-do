package app.lightdo

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Scheduled backups into Documents/LightDo. Settings live in the "autobackup" prefs, which the backup itself carries. */
object AutoBackup {
    val units = listOf("hour", "day", "week", "month")
    private fun prefs(context: Context) = context.getSharedPreferences("autobackup", Context.MODE_PRIVATE)

    private fun millis(amount: Int, unit: String) = amount * when (unit) {
        "hour" -> 3_600_000L
        "week" -> 7 * 86_400_000L
        "month" -> 30 * 86_400_000L
        else -> 86_400_000L
    }

    /** Runs when the app opens; a backup is written only once the chosen interval has passed. */
    fun runIfDue(context: Context) {
        val p = prefs(context)
        if (!p.getBoolean("on", false) || Build.VERSION.SDK_INT < 29) return
        val now = System.currentTimeMillis()
        if (now - p.getLong("last", 0) < millis(p.getInt("amount", 1), p.getString("unit", "day") ?: "day")) return
        Thread {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "lightdo-auto-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".zip")
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/LightDo")
                }
                val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)!!
                Backup.write(context, uri)
                p.edit().putLong("last", now).apply()
            }
        }.start()
    }

    @Composable
    fun Settings() {
        val context = LocalContext.current
        val p = remember { prefs(context) }
        var on by remember { mutableStateOf(p.getBoolean("on", false)) }
        var amount by remember { mutableStateOf(p.getInt("amount", 1)) }
        var unit by remember { mutableStateOf(p.getString("unit", "day") ?: "day") }
        fun save() = p.edit().putBoolean("on", on).putInt("amount", amount).putString("unit", unit).apply()
        Header("Auto backup")
        ChipRow {
            Chip(if (on) "On" else "Off", on) { on = !on; save() }
            Chip("−", false) { amount = maxOf(1, amount - 1); save() }
            Chip("$amount", false) {}
            Chip("+", false) { amount = minOf(99, amount + 1); save() }
        }
        ChipRow { units.forEach { Chip(it, unit == it) { unit = it; save() } } }
        Text("Every $amount;$unit • saved to Documents/LightDo when the app opens", color = Gray, fontSize = 12.sp)
    }
}
