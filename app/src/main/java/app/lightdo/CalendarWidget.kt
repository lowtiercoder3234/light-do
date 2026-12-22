package app.lightdo

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Configurable calendar widget. Reuses widget_today.xml (title + six text rows), so the only other
 * edits are the two manifest entries shown in the instructions.
 */
private val rowIds = intArrayOf(R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5, R.id.row6)
private const val PREFS = "calwidget"

private class Cfg(val mode: String, val sources: Set<String>, val done: Boolean)
private class Item(val day: Long, val text: String)

private fun cfg(context: Context, id: Int): Cfg {
    val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    return Cfg(p.getString("mode$id", "month") ?: "month",
        (p.getString("src$id", "tasks,events,countdowns") ?: "").split(",").filter { it.isNotEmpty() }.toSet(),
        p.getBoolean("done$id", false))
}

private fun save(context: Context, id: Int, c: Cfg) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("mode$id", c.mode)
        .putString("src$id", c.sources.joinToString(",")).putBoolean("done$id", c.done).apply()
}

private fun SpannableStringBuilder.add(text: String, vararg spans: Any) {
    val start = length
    append(text)
    spans.forEach { setSpan(it, start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
}

private fun items(context: Context, c: Cfg, from: Long, to: Long): List<Item> {
    val list = mutableListOf<Item>()
    if ("tasks" in c.sources) Store.get(context).tasks.forEach {
        val due = it.due ?: return@forEach
        if (due in from..to && it.list != WONT_DO && (c.done || !it.done)) list.add(Item(due, it.title))
    }
    if ("events" in c.sources) deviceEvents(context, from, to).forEach {
        list.add(Item(it.day, if (it.time == "All day") it.title else "${it.time} ${it.title}"))
    }
    if ("countdowns" in c.sources) Store.get(context).countdowns.forEach {
        val n = daysUntil(LocalDate.ofEpochDay(it.day), it.yearly, LocalDate.ofEpochDay(from))
        if (n >= 0 && from + n <= to) list.add(Item(from + n, it.title))
    }
    return list.sortedBy { it.day }
}

private fun open(context: Context, code: Int, intent: Intent) = PendingIntent.getActivity(context, code, intent,
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

class CalendarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onDeleted(context: Context, ids: IntArray) {
        val edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        ids.forEach { edit.remove("mode$it").remove("src$it").remove("done$it") }
        edit.apply()
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            manager.getAppWidgetIds(ComponentName(context, CalendarWidget::class.java)).forEach { render(context, manager, it) }
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_today)
            val c = cfg(context, id)
            val today = LocalDate.now()
            val accent = Blue.toArgb()
            val gray = ForegroundColorSpan(0xFF8E8E93.toInt())
            val mono = { TypefaceSpan("monospace") }
            fun rows(texts: List<CharSequence>, size: Float) = rowIds.forEachIndexed { i, row ->
                val text = texts.getOrNull(i)
                views.setViewVisibility(row, if (text == null) View.GONE else View.VISIBLE)
                if (text != null) {
                    views.setTextViewText(row, text)
                    views.setTextViewTextSize(row, TypedValue.COMPLEX_UNIT_SP, size)
                    views.setOnClickPendingIntent(row, open(context, 10, Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)))
                }
            }

            if (Lock.enabled(context)) {
                views.setTextViewText(R.id.widget_title, "Light Do is locked")
                rows(emptyList(), 14f)
            } else if (c.mode == "agenda") {
                val list = items(context, c, today.toEpochDay(), today.toEpochDay() + 60).take(rowIds.size)
                views.setTextViewText(R.id.widget_title, "Agenda")
                rows(if (list.isEmpty()) listOf<CharSequence>("Nothing coming up") else list.map {
                    val date = LocalDate.ofEpochDay(it.day)
                    SpannableStringBuilder().also { s ->
                        s.add((if (date == today) "Today" else date.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault()))).padEnd(7),
                            ForegroundColorSpan(accent), StyleSpan(Typeface.BOLD))
                        s.append(it.text)
                    }
                }, 14f)
            } else {
                val month = YearMonth.from(today)
                val offset = month.atDay(1).dayOfWeek.value - 1
                val weeks = (offset + month.lengthOfMonth() + 6) / 7
                val start = month.atDay(1).minusDays(offset.toLong())
                val busy = items(context, c, start.toEpochDay(), start.toEpochDay() + weeks * 7 - 1).map { it.day }.toSet()
                views.setTextViewText(R.id.widget_title, SpannableStringBuilder().also { s ->
                    s.append(month.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()).uppercase() + " " + month.year + "\n")
                    s.add(DayOfWeek.values().joinToString("") { it.name.take(2) + " " }, mono(), RelativeSizeSpan(0.75f), gray)
                })
                rows(List(weeks) { w ->
                    SpannableStringBuilder().also { s ->
                        for (d in 0 until 7) {
                            val date = start.plusDays((w * 7 + d).toLong())
                            val mark = if (date.toEpochDay() in busy) "•" else " "
                            val style = when {
                                date == today -> arrayOf(ForegroundColorSpan(accent), StyleSpan(Typeface.BOLD))
                                date.month != month.month -> arrayOf(ForegroundColorSpan(0xFF5A5A5A.toInt()))
                                else -> emptyArray()
                            }
                            s.add("%2d".format(date.dayOfMonth), *style)
                            s.add(mark, ForegroundColorSpan(accent))
                        }
                        s.setSpan(mono(), 0, s.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }, 12f)
            }
            views.setTextViewText(R.id.widget_add, "⚙")
            views.setOnClickPendingIntent(R.id.widget_add, open(context, id, Intent(context, CalendarSettings::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).setData(Uri.parse("lightdo://calendar/$id"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
            views.setOnClickPendingIntent(R.id.widget_title, open(context, 11, Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)))
            manager.updateAppWidget(id, views)
        }
    }
}

/** Opened from the gear on the widget: choose the layout and what it shows. */
class CalendarSettings : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Theme.load(this)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        setContent {
            val first = remember { cfg(this, id) }
            var mode by remember { mutableStateOf(first.mode) }
            var sources by remember { mutableStateOf(first.sources) }
            var done by remember { mutableStateOf(first.done) }
            fun store() { save(this, id, Cfg(mode, sources, done)); CalendarWidget.refresh(this) }
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { store() }
            fun toggle(key: String) {
                sources = if (key in sources) sources - key else sources + key
                if (key == "events" && key in sources) permission.launch(Manifest.permission.READ_CALENDAR)
                store()
            }
            MaterialTheme(colorScheme = if (Theme.light) lightColorScheme() else darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Background) {
                    Column(Modifier.padding(24.dp)) {
                        Text("Calendar widget", fontSize = 24.sp, color = Ink)
                        Spacer(Modifier.height(20.dp))
                        Text("Layout", color = Gray)
                        Spacer(Modifier.height(8.dp))
                        ChipRow {
                            Chip("Month grid", mode == "month") { mode = "month"; store() }
                            Chip("Agenda list", mode == "agenda") { mode = "agenda"; store() }
                        }
                        Spacer(Modifier.height(20.dp))
                        Text("Show", color = Gray)
                        Spacer(Modifier.height(8.dp))
                        ChipRow {
                            Chip("Tasks", "tasks" in sources) { toggle("tasks") }
                            Chip("Phone calendar", "events" in sources) { toggle("events") }
                            Chip("Countdowns", "countdowns" in sources) { toggle("countdowns") }
                            Chip("Completed tasks", done) { done = !done; store() }
                        }
                        Spacer(Modifier.height(28.dp))
                        Button({ store(); finish() }) { Text("Done") }
                    }
                }
            }
        }
    }
}
