package app.lightdo

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.service.quicksettings.TileService
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate

const val ADD_ACTION = "app.lightdo.ADD"

private val rows = intArrayOf(R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5, R.id.row6)

private fun openApp(context: Context, action: String?, code: Int): PendingIntent =
    PendingIntent.getActivity(context, code, Intent(context, MainActivity::class.java).setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)

/** Home screen list of what is due today; tapping a row completes it. */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "app.lightdo.TICK") return super.onReceive(context, intent)
        if (Lock.enabled(context)) return
        val store = Store.get(context)
        val id = intent.getLongExtra("id", 0)
        store.tasks.firstOrNull { it.id == id }?.let { store.update(it.copy(done = true)) }
    }
}

object Widgets {
    fun refresh(context: Context) {
        HabitWidget.refresh(context)
        CalendarWidget.refresh(context)
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        val today = LocalDate.now().toEpochDay()
        // With a PIN set, task titles stay off the home screen.
        val locked = Lock.enabled(context)
        val tasks = if (locked) emptyList() else Store.get(context).tasks
            .filter { !it.done && it.due != null && it.due <= today && it.list != WONT_DO }
            .sortedBy { it.due }
        views.setTextViewText(R.id.widget_title, if (locked) "Light Do is locked" else "Today (${tasks.size})")
        rows.forEachIndexed { i, row ->
            val task = tasks.getOrNull(i)
            views.setViewVisibility(row, if (task == null) View.GONE else View.VISIBLE)
            if (task != null) {
                views.setTextViewText(row, "○  ${task.title}")
                val tick = Intent(context, TodayWidget::class.java).setAction("app.lightdo.TICK")
                    .setData(Uri.parse("lightdo://tick/${task.id}")).putExtra("id", task.id)
                views.setOnClickPendingIntent(row, PendingIntent.getBroadcast(context, 0, tick,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
        }
        views.setOnClickPendingIntent(R.id.widget_title, openApp(context, null, 0))
        views.setOnClickPendingIntent(R.id.widget_add, openApp(context, ADD_ACTION, 1))
        manager.updateAppWidget(ids, views)
    }
}

/** Quick Settings button that opens the new-task box. */
class AddTile : TileService() {
    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(openApp(this, ADD_ACTION, 1))
        else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(Intent(this, MainActivity::class.java).setAction(ADD_ACTION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
    }
}
