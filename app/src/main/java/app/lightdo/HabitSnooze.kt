package app.lightdo

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Opened by the "Snooze..." button of a habit reminder. Exact time: one reminder then. Period: the reminder
 * repeats every day at the habit's time, on any weekday, until the habit is done or the period ends.
 */
class SnoozeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Theme.load(this)
        val store = Store.get(this)
        val habit = store.habits.firstOrNull { it.id == intent.getLongExtra("id", 0) } ?: return finish()
        val zone = ZoneId.systemDefault()
        fun exact(at: Long) { store.putHabit(habit.copy(snoozeMode = 2, snoozeUntil = at)); finish() }
        fun period(days: Int) {
            val end = LocalDate.now().plusDays(days.toLong()).atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
            store.putHabit(habit.copy(snoozeMode = 1, snoozeUntil = end)); finish()
        }
        setContent {
            MaterialTheme(colorScheme = if (Theme.light) lightColorScheme() else darkColorScheme()) {
                Dialog(onDismissRequest = { finish() }) {
                    Column(Modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFF1E1E1E)).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("SNOOZE", fontFamily = DotFont, fontSize = 30.sp)
                        Text("${habit.emoji} ${habit.name}", color = Gray)
                        Text("EXACT TIME (ONE REMINDER)", color = Gray, fontSize = 13.sp)
                        ChipRow {
                            Chip("+1 hour", false) { exact(System.currentTimeMillis() + 3_600_000L) }
                            Chip("+3 hours", false) { exact(System.currentTimeMillis() + 3 * 3_600_000L) }
                            Chip("Pick date and time", false) {
                                val now = LocalDate.now()
                                DatePickerDialog(this@SnoozeActivity, { _, y, m, d ->
                                    TimePickerDialog(this@SnoozeActivity, { _, h, min ->
                                        exact(LocalDateTime.of(y, m + 1, d, h, min).atZone(zone).toInstant().toEpochMilli())
                                    }, 18, 0, true).show()
                                }, now.year, now.monthValue - 1, now.dayOfMonth).show()
                            }
                        }
                        Text("PERIOD (DAILY UNTIL DONE)", color = Gray, fontSize = 13.sp)
                        ChipRow { listOf(1, 2, 3, 7).forEach { Chip(if (it == 7) "1 week" else "$it day${if (it > 1) "s" else ""}", false) { period(it) } } }
                    }
                }
            }
        }
    }
}
