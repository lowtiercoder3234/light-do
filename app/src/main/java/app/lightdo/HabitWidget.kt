package app.lightdo

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import java.time.LocalDate

/** Habit widget: one row per habit with the last 7 days; tap a row to tick or untick today. */
class HabitWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == TOGGLE && !Lock.enabled(context)) {
            val store = Store.get(context)
            val day = LocalDate.now().toEpochDay()
            store.habits.find { it.id == intent.getLongExtra("id", 0) }?.let {
                store.putHabit(it.copy(done = if (day in it.done) it.done - day else it.done + day))
            }
            refresh(context)
        } else super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    companion object {
        private const val TOGGLE = "app.lightdo.HABIT_TOGGLE"
        private val rowIds = intArrayOf(R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5, R.id.row6)

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, HabitWidget::class.java))
            if (ids.isEmpty()) return
            val views = RemoteViews(context.packageName, R.layout.widget_today)
            val today = LocalDate.now()
            val accent = Blue.toArgb()
            val habits = if (Lock.enabled(context)) emptyList() else Store.get(context).habits.take(rowIds.size)
            val due = habits.filter { today.dayOfWeek.value in it.weekdays }
            views.setTextViewText(R.id.widget_title, if (Lock.enabled(context)) "Light Do is locked"
                else "HABITS • ${due.count { today.toEpochDay() in it.done }}/${due.size}")
            views.setViewVisibility(R.id.widget_add, View.GONE)
            views.setOnClickPendingIntent(R.id.widget_title, PendingIntent.getActivity(context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            rowIds.forEachIndexed { i, row ->
                val habit = habits.getOrNull(i)
                views.setViewVisibility(row, if (habit == null) View.GONE else View.VISIBLE)
                if (habit == null) return@forEachIndexed
                val text = SpannableStringBuilder()
                fun add(part: String, vararg spans: Any) {
                    val start = text.length
                    text.append(part)
                    spans.forEach { text.setSpan(it, start, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
                }
                add(habit.name.uppercase().take(8).padEnd(9), TypefaceSpan("monospace"), StyleSpan(Typeface.BOLD))
                for (back in 6L downTo 0L) {
                    val date = today.minusDays(back)
                    val mark = when {
                        date.toEpochDay() in habit.done -> "● "
                        date.dayOfWeek.value in habit.weekdays -> "○ "
                        else -> "· "
                    }
                    if (back == 0L) add(mark, TypefaceSpan("monospace"), ForegroundColorSpan(accent))
                    else add(mark, TypefaceSpan("monospace"))
                }
                add(" ${streak(habit.done, habit.weekdays, today)}d", ForegroundColorSpan(0xFF8E8E93.toInt()))
                views.setTextViewText(row, text)
                views.setTextViewTextSize(row, TypedValue.COMPLEX_UNIT_SP, 12f)
                views.setOnClickPendingIntent(row, PendingIntent.getBroadcast(context, (habit.id % 100000).toInt(),
                    Intent(context, HabitWidget::class.java).setAction(TOGGLE).putExtra("id", habit.id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}
