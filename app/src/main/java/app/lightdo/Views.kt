package app.lightdo

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

val swipeActions = listOf("Complete", "Delete", "Pin", "Tomorrow", "None")

private fun swipe(store: Store, task: Task, action: String) {
    when (action) {
        "Complete" -> store.update(task.copy(done = !task.done))
        "Delete" -> store.delete(task)
        "Pin" -> store.update(task.copy(pinned = !task.pinned))
        "Tomorrow" -> store.update(task.copy(due = LocalDate.now().toEpochDay() + 1))
    }
}

/** Lets a row be dragged sideways to run the action chosen in Settings. */
@Composable
fun SwipeRow(store: Store, task: Task, enabled: Boolean = true, content: @Composable () -> Unit) {
    if (!enabled) return content()
    var offset by remember(task.id) { mutableStateOf(0f) }
    val latest by rememberUpdatedState(task)
    Box {
        val action = if (offset > 0) store.swipeRight else store.swipeLeft
        if (offset != 0f && action != "None") {
            Text(action, Modifier.align(if (offset > 0) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 18.dp), color = Blue, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.offset { IntOffset(offset.roundToInt(), 0) }.pointerInput(task.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val threshold = size.width * 0.3f
                        if (offset > threshold) swipe(store, latest, store.swipeRight)
                        else if (offset < -threshold) swipe(store, latest, store.swipeLeft)
                        offset = 0f
                    },
                    onDragCancel = { offset = 0f },
                ) { change, amount ->
                    change.consume()
                    offset += amount
                }
            },
        ) { content() }
    }
}

/** Three columns; the buttons on each card move it along. */
@Composable
fun Kanban(store: Store, tasks: List<Task>, open: (Long) -> Unit) {
    val columns = listOf(
        "To do" to tasks.filter { !it.done && !it.doing },
        "Doing" to tasks.filter { !it.done && it.doing },
        "Done" to tasks.filter { it.done },
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        columns.forEachIndexed { column, (name, items) ->
            Column(Modifier.width(230.dp).heightIn(min = 200.dp).clip(RoundedCornerShape(16.dp)).background(Card).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$name  ${items.size}", fontWeight = FontWeight.Bold)
                items.forEach { task ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Raised)
                        .clickable { open(task.id) }.padding(10.dp)) {
                        Text(task.title, maxLines = 3, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        task.due?.let { Text(dueLabel(it), color = Gray, fontSize = 12.sp) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf(-1, 1).forEach { step ->
                                val target = column + step
                                if (target in 0..2) {
                                    Text(if (step < 0) "‹ ${columns[target].first}" else "${columns[target].first} ›",
                                        Modifier.clickable {
                                            store.update(task.copy(done = target == 2, doing = target == 1))
                                        }.padding(top = 8.dp), color = Blue, fontSize = 12.sp)
                                } else Spacer(Modifier.width(1.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A light Gantt chart over three weeks, one bar from start date to due date. */
@Composable
fun Timeline(tasks: List<Task>, open: (Long) -> Unit) {
    var first by remember { mutableStateOf(LocalDate.now().toEpochDay() - 2) }
    val days = 21
    val cell = 34.dp
    val dated = tasks.filter { it.due != null }.sortedBy { it.start ?: it.due }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { first -= 7 }) { Text("‹ Week") }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { first += 7 }) { Text("Week ›") }
    }
    if (dated.isEmpty()) Text("Give tasks a date to see them here", color = Gray)
    Column(Modifier.horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            repeat(days) {
                val date = LocalDate.ofEpochDay(first + it)
                Column(Modifier.width(cell), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)), color = Gray, fontSize = 10.sp)
                    Text("${date.dayOfMonth}", color = if (date == LocalDate.now()) Blue else Ink, fontSize = 13.sp)
                }
            }
        }
        dated.forEach { task ->
            val due = task.due!!
            val from = (minOf(task.start ?: due, due) - first).coerceAtLeast(0)
            val to = (due - first).coerceAtMost(days - 1L)
            Column(Modifier.width(cell * days).clickable { open(task.id) }) {
                Text(task.title + "  " + dueLabel(due), fontSize = 12.sp, maxLines = 1)
                Box(Modifier.fillMaxWidth().height(10.dp)) {
                    if (to >= from) {
                        Box(Modifier.offset(x = cell * from.toInt()).width(cell * (to - from + 1).toInt()).fillMaxHeight()
                            .clip(CircleShape).background(if (task.done) Gray else Blue))
                    }
                }
            }
        }
    }
}

// ---- events from the phone's calendars ----

data class Event(val id: Long, val title: String, val day: Long, val time: String)

fun deviceEvents(context: Context, from: Long, to: Long): List<Event> {
    if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return emptyList()
    val zone = ZoneId.systemDefault()
    fun millis(day: Long) = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(uri, millis(from))
    ContentUris.appendId(uri, millis(to + 1))
    val columns = arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY)
    val result = mutableListOf<Event>()
    runCatching {
        context.contentResolver.query(uri.build(), columns, null, null, CalendarContract.Instances.BEGIN)?.use {
            while (it.moveToNext()) {
                val allDay = it.getInt(3) == 1
                // All-day events are stored at midnight UTC.
                val begin = Instant.ofEpochMilli(it.getLong(2)).atZone(if (allDay) ZoneOffset.UTC else zone)
                result.add(Event(it.getLong(0), it.getString(1) ?: "(no title)", begin.toLocalDate().toEpochDay(),
                    if (allDay) "All day" else begin.format(DateTimeFormatter.ofPattern("HH:mm"))))
            }
        }
    }
    return result
}

@Composable
fun DeviceCalendarSetting(store: Store) {
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        store.setDeviceCalendar(it)
    }
    Chip("Show phone calendar events", store.showDeviceCalendar) {
        if (store.showDeviceCalendar) store.setDeviceCalendar(false)
        else permission.launch(Manifest.permission.READ_CALENDAR)
    }
}

@Composable
fun EventList(events: List<Event>) {
    if (events.isEmpty()) return
    val context = LocalContext.current
    Group {
        events.forEach { event ->
            Row(Modifier.fillMaxWidth().clickable {
                runCatching {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                        ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id)))
                }
            }.padding(14.dp)) {
                Text(event.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(event.time, color = Gray, fontSize = 13.sp)
            }
        }
    }
}
