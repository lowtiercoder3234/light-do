package app.lightdo

import android.Manifest
import android.widget.RemoteViews
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

const val OPEN = "[ ] "
const val CHECKED = "[x] "
const val WONT_DO = "Won't Do"
/** Separates a checklist line from its reminder time (epoch millis). */
const val AT = "\u001F"
/** Page names that a folder may not take. */
val reservedNames = listOf("All Tasks", "Today", "Reminders", "Habits", "Focus", "Countdown", "Trash", "Settings")

data class Task(
    val id: Long,
    val title: String,
    val list: String,
    val due: Long?,
    val done: Boolean = false,
    /** Eisenhower quadrant 1..4, or 0 when unsorted. */
    val quadrant: Int = 0,
    val remind: Long? = null,
    val pinned: Boolean = false,
    val tags: String = "",
    val subtasks: String = "",
    /** One picture per line, see [Picture]. */
    val images: String = "",
    /** Ids of mentioned notes, comma separated. Notes read these to list their tasks. */
    val links: String = "",
    val desc: String = "",
    /** See [repeatRule]; empty when the task happens once. */
    val repeat: String = "",
    /** First day of a task that spans several, for the timeline. */
    val start: Long? = null,
    /** One attachment per line: stored file name, "|", shown name. */
    val files: String = "",
    /** "latitude,longitude" for a reminder on arrival, or empty. */
    val place: String = "",
    /** Started but not finished; the middle Kanban column. */
    val doing: Boolean = false,
    /** When it went to the trash. */
    val deleted: Long? = null,
)

data class Note(val id: Long, val title: String, val body: String, val updated: Long = System.currentTimeMillis(), val tags: String = "",
    val images: String = "", val marks: String = "",
    val links: String = "", val deleted: Long? = null,
    /** "argb;pattern" background of the editor, and the order a pinned note is shown in (0 = not pinned). */
    val bg: String = "", val pinned: Long = 0,
    val folder: Long = 0, val ink: String = "")

data class Habit(
    val id: Long,
    val name: String,
    val emoji: String = "✅",
    /** ISO weekdays, 1 = Monday. */
    val weekdays: Set<Int> = (1..7).toSet(),
    /** Epoch days on which it was done. */
    val done: Set<Long> = emptySet(),
    /** Reminder as minutes after midnight. */
    val remind: Int? = null,
    /** Wanted check-ins per week, sessions per day, 0-2 low to high, index into the colour list. */
    val target: Int = 7,
    val goal: Int = 1,
    val priority: Int = 1,
    val color: Int = 0,
    /** Snooze: 0 none, 1 period (daily until done), 2 exact time; snoozeUntil is epoch millis. */
    val snoozeUntil: Long = 0,
    val snoozeMode: Int = 0,
)

data class Countdown(val id: Long, val title: String, val day: Long, val yearly: Boolean = false)

data class SmartList(
    val id: Long,
    val name: String,
    val tag: String = "",
    /** Eisenhower quadrants to include; empty means any. */
    val quadrants: Set<Int> = emptySet(),
    /** "any", "overdue", "today", "week" or "none". */
    val due: String = "any",
    /** Folder name, or empty for all. */
    val folder: String = "",
) {
    fun matches(task: Task, today: Long = LocalDate.now().toEpochDay()) =
        task.list != WONT_DO &&
            (tag.isEmpty() || tag in tagList(task.tags)) &&
            (quadrants.isEmpty() || task.quadrant in quadrants) &&
            (folder.isEmpty() || task.list == folder) &&
            when (due) {
                "overdue" -> task.due != null && task.due < today && !task.done
                "today" -> task.due == today
                "week" -> task.due != null && task.due in today..today + 6
                "none" -> task.due == null
                else -> true
            }
}

class Store private constructor(private val context: Context) {
    companion object {
        private var instance: Store? = null

        /** One copy for the app, the widget and notification buttons, so they never overwrite each other. */
        fun get(context: Context): Store =
            instance ?: Store(context.applicationContext).also { instance = it }

        /** Drops the copy in memory after a restore. */
        fun reload() { instance = null }
    }

    private val prefs = context.getSharedPreferences("lightdo", Context.MODE_PRIVATE)
    val tasks = mutableStateListOf<Task>()
    val notes = mutableStateListOf<Note>()
    val trashedTasks = mutableStateListOf<Task>()
    val trashedNotes = mutableStateListOf<Note>()
    val habits = mutableStateListOf<Habit>()
    val countdowns = mutableStateListOf<Countdown>()
    val smartLists = mutableStateListOf<SmartList>()
    private val customLists = mutableStateListOf<String>()
    private var lastId = 0L
    /** Set right after a delete so the screen can offer Undo. */
    var undo by mutableStateOf<(() -> Unit)?>(null)

    val userLists: List<Pair<String, String>>
        get() = customLists.map { emojiFor(it) to it }
    val allLists: List<Pair<String, String>>
        get() = listOf("📥" to "Inbox") + userLists +
            (if (tasks.any { it.list == WONT_DO }) listOf("❎" to WONT_DO) else emptyList())

    var matrixView by mutableStateOf(prefs.getBoolean("matrixView", false))
        private set
    var noteRows by mutableStateOf(prefs.getBoolean("noteRows", false))
    val noteFolders = mutableStateListOf<NoteFolder>()
    var noteFilter by mutableStateOf(0L)
    var showHidden by mutableStateOf(false)
    var noteColumns by mutableStateOf(prefs.getInt("noteColumns", 2))
    var noteHeight by mutableStateOf(prefs.getInt("noteHeight", 200))
        private set

    fun toggleMatrixView() {
        matrixView = !matrixView
        prefs.edit().putBoolean("matrixView", matrixView).apply()
    }

    var toolOrder by mutableStateOf(prefs.getString("toolOrder", "") ?: "")
        private set

    fun saveToolOrder(order: String) {
        toolOrder = order
        prefs.edit().putString("toolOrder", order).apply()
    }

    var layout by mutableStateOf(prefs.getString("layout", "List") ?: "List")
        private set
    var hideDone by mutableStateOf(prefs.getBoolean("hideDone", false))
        private set

    fun pickLayout(value: String) {
        layout = value
        prefs.edit().putString("layout", value).apply()
    }

    fun toggleHideDone() {
        hideDone = !hideDone
        prefs.edit().putBoolean("hideDone", hideDone).apply()
    }

    // ---- settings ----

    var swipeRight by mutableStateOf(prefs.getString("swipeRight", "Complete") ?: "Complete")
        private set
    var swipeLeft by mutableStateOf(prefs.getString("swipeLeft", "Delete") ?: "Delete")
        private set
    var showDeviceCalendar by mutableStateOf(prefs.getBoolean("deviceCalendar", false))
        private set
    var focusMinutes by mutableStateOf(prefs.getInt("focusMinutes", 25))
        private set
    var breakMinutes by mutableStateOf(prefs.getInt("breakMinutes", 5))
        private set

    fun setSwipe(right: Boolean, action: String) {
        if (right) swipeRight = action else swipeLeft = action
        prefs.edit().putString(if (right) "swipeRight" else "swipeLeft", action).apply()
    }

    fun setDeviceCalendar(on: Boolean) {
        showDeviceCalendar = on
        prefs.edit().putBoolean("deviceCalendar", on).apply()
    }

    fun setDurations(focus: Int, rest: Int) {
        focusMinutes = focus.coerceIn(1, 180)
        breakMinutes = rest.coerceIn(1, 60)
        prefs.edit().putInt("focusMinutes", focusMinutes).putInt("breakMinutes", breakMinutes).apply()
    }

    // ---- folders ----

    fun setEmoji(name: String, emoji: String) {
        prefs.edit().putString("emoji:$name", emoji).apply()
        val i = customLists.indexOf(name)
        if (i >= 0) {
            customLists.removeAt(i)
            customLists.add(i, name)
        }
    }

    fun renameList(old: String, new: String): Boolean {
        val i = customLists.indexOf(old)
        if (i < 0 || new.isBlank() || new in reservedNames || new.startsWith("Smart:") ||
            allLists.any { it.second.equals(new, ignoreCase = true) }
        ) return false
        prefs.edit().putString("emoji:$new", emojiFor(old)).remove("emoji:$old").apply()
        customLists[i] = new
        tasks.indices.forEach { if (tasks[it].list == old) tasks[it] = tasks[it].copy(list = new) }
        smartLists.indices.forEach { if (smartLists[it].folder == old) smartLists[it] = smartLists[it].copy(folder = new) }
        save()
        return true
    }

    /** Removes a folder; its tasks move to Inbox. */
    fun deleteList(name: String) {
        if (!customLists.remove(name)) return
        prefs.edit().remove("emoji:$name").apply()
        tasks.indices.forEach { if (tasks[it].list == name) tasks[it] = tasks[it].copy(list = "Inbox") }
        save()
    }

    fun toggleNoteRows() {
        noteRows = !noteRows
        prefs.edit().putBoolean("noteRows", noteRows).apply()
    }

    fun setNoteLayout(columns: Int, height: Int) {
        noteColumns = columns
        noteHeight = height
        prefs.edit().putInt("noteColumns", columns).putInt("noteHeight", height).apply()
    }

    init {
        array("tasks").forEachObject { tasks.add(readTask(it)) }
        array("trashTasks").forEachObject { trashedTasks.add(readTask(it)) }
        array("notes").forEachObject { notes.add(readNote(it)) }
        array("noteFolders").forEachObject { noteFolders.add(NoteFolder(it.getLong("id"), it.getString("name"), it.optInt("color"), it.optBoolean("hidden"))) }
        array("trashNotes").forEachObject { trashedNotes.add(readNote(it)) }
        // Checklists used to be saved with box symbols; they are now plain "[ ]" and "[x]".
        fun plainChecks(text: String) = text.split("\n").joinToString("\n") {
            if (it.startsWith("☐ ")) OPEN + it.drop(2) else if (it.startsWith("☑ ")) CHECKED + it.drop(2) else it
        }
        notes.indices.forEach { notes[it] = notes[it].copy(body = plainChecks(notes[it].body)) }
        tasks.indices.forEach { tasks[it] = tasks[it].copy(subtasks = plainChecks(tasks[it].subtasks)) }
        array("habits").forEachObject {
            habits.add(Habit(it.getLong("id"), it.getString("name"), it.optString("emoji", "✅"),
                numbers(it.optString("weekdays")).map { n -> n.toInt() }.toSet(), numbers(it.optString("done")).toSet(),
                if (it.has("remind")) it.getInt("remind") else null,
                it.optInt("target", 7), it.optInt("goal", 1), it.optInt("priority", 1), it.optInt("color", 0),
                it.optLong("snoozeUntil", 0), it.optInt("snoozeMode", 0)))
        }
        array("countdowns").forEachObject {
            countdowns.add(Countdown(it.getLong("id"), it.getString("title"), it.getLong("day"), it.optBoolean("yearly")))
        }
        array("smartLists").forEachObject {
            smartLists.add(SmartList(it.getLong("id"), it.getString("name"), it.optString("tag"),
                numbers(it.optString("quadrants")).map { n -> n.toInt() }.toSet(), it.optString("due", "any"),
                it.optString("folder")))
        }
        val saved = array("lists")
        for (i in 0 until saved.length()) customLists.add(saved.getString(i))
        // Keep lists that existing tasks still belong to.
        tasks.map { it.list }.distinct().forEach {
            if (it != "Inbox" && it != WONT_DO && it !in customLists) customLists.add(it)
        }
    }

    private fun array(key: String) = JSONArray(prefs.getString(key, "[]"))

    private fun numbers(value: String) = value.split(",").mapNotNull { it.toLongOrNull() }

    private fun JSONObject.longOrNull(key: String) = if (has(key)) getLong(key) else null

    private fun readTask(it: JSONObject) = Task(it.getLong("id"), it.getString("title"), it.getString("list"),
        it.longOrNull("due"), it.getBoolean("done"),
        it.optInt("quadrant", if (it.optBoolean("flag")) 1 else 0),
        it.longOrNull("remind"),
        it.optBoolean("pinned"), it.optString("tags"), it.optString("subtasks"),
        it.optString("images"), it.optString("links"), it.optString("desc"),
        it.optString("repeat"), it.longOrNull("start"), it.optString("files"), it.optString("place"),
        it.optBoolean("doing"), it.longOrNull("deleted"))

    private fun write(it: Task) = JSONObject().put("id", it.id).put("title", it.title).put("list", it.list)
        .put("due", it.due).put("done", it.done).put("quadrant", it.quadrant).put("remind", it.remind).put("pinned", it.pinned)
        .put("tags", it.tags).put("subtasks", it.subtasks)
        .put("images", it.images).put("links", it.links).put("desc", it.desc)
        .put("repeat", it.repeat).put("start", it.start).put("files", it.files).put("place", it.place)
        .put("doing", it.doing).put("deleted", it.deleted)

    private fun readNote(it: JSONObject): Note {
        val id = it.getLong("id")
        return Note(id, it.getString("title"), it.getString("body"), it.optLong("updated", id), it.optString("tags"),
            it.optString("images"), it.optString("marks"), it.optString("links"), it.longOrNull("deleted"), it.optString("bg"), it.optLong("pinned", 0), it.optLong("folder", 0), it.optString("ink"))
    }

    private fun write(it: Note) = JSONObject().put("id", it.id).put("title", it.title).put("body", it.body)
        .put("updated", it.updated).put("tags", it.tags)
        .put("bg", it.bg).put("pinned", it.pinned).put("folder", it.folder).put("ink", it.ink).put("images", it.images).put("marks", it.marks).put("links", it.links).put("deleted", it.deleted)

    fun newId(): Long {
        lastId = maxOf(System.currentTimeMillis(), lastId + 1)
        return lastId
    }

    // ---- tasks ----

    fun addTask(title: String, list: String, due: LocalDate?, quadrant: Int): Long {
        val task = Task(newId(), title, list, due?.toEpochDay(), quadrant = quadrant)
        tasks.add(task)
        save()
        return task.id
    }

    fun update(task: Task) {
        val i = tasks.indexOfFirst { it.id == task.id }
        if (i < 0) return
        val old = tasks[i]
        tasks[i] = task
        if (!old.done && task.done && task.repeat.isNotEmpty()) spawnNext(i, task)
        save()
    }

    /** Completing a repeating task leaves it ticked and adds the next occurrence. */
    private fun spawnNext(index: Int, task: Task) {
        val today = LocalDate.now()
        val due = task.due?.let { LocalDate.ofEpochDay(it) } ?: today
        val next = nextDue(task.repeat, due, today) ?: return
        val shift = next.toEpochDay() - due.toEpochDay()
        fun later(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).plusDays(shift)
            .toInstant().toEpochMilli()
        val subtasks = task.subtasks.split("\n").joinToString("\n") {
            val line = if (it.startsWith(CHECKED)) OPEN + it.removePrefix(CHECKED) else it
            val at = line.substringAfter(AT, "").toLongOrNull()
            if (at == null) line else line.substringBefore(AT) + AT + later(at)
        }
        tasks[index] = task.copy(repeat = "")
        tasks.add(task.copy(id = newId(), done = false, doing = false, due = next.toEpochDay(),
            start = task.start?.plus(shift), remind = task.remind?.let { later(it) }, subtasks = subtasks))
    }

    /** Moves a task to the trash. */
    fun delete(task: Task) {
        val current = tasks.firstOrNull { it.id == task.id } ?: return
        tasks.remove(current)
        trashedTasks.add(0, current.copy(deleted = System.currentTimeMillis()))
        undo = { restore(current.id) }
        save()
    }

    /** Removes a task for good, without a trash copy. */
    fun remove(task: Task) {
        tasks.removeAll { it.id == task.id }
        save()
    }

    fun restore(id: Long) {
        trashedTasks.firstOrNull { it.id == id }?.let {
            trashedTasks.remove(it)
            if (it.list != "Inbox" && it.list != WONT_DO && it.list !in customLists) customLists.add(it.list)
            tasks.add(it.copy(deleted = null))
        }
        trashedNotes.firstOrNull { it.id == id }?.let {
            trashedNotes.remove(it)
            notes.add(0, it.copy(deleted = null))
        }
        save()
    }

    fun purge(id: Long) {
        trashedTasks.removeAll { it.id == id }
        trashedNotes.removeAll { it.id == id }
        save()
    }

    fun emptyTrash() {
        trashedTasks.clear()
        trashedNotes.clear()
        undo = null
        save()
    }

    private fun emojiFor(name: String): String = prefs.getString("emoji:$name", null) ?: when (name) {
        "Learning" -> "📖"
        "Satgas" -> "🔴"
        "Event Kampus" -> "🎉"
        "Angkatan 2024" -> "🎖️"
        "Personal" -> "🏠"
        "Fitness" -> "🏃"
        else -> "📋"
    }

    fun addList(name: String, emoji: String = "📋") {
        if (name !in reservedNames && !name.startsWith("Smart:") && allLists.none { it.second.equals(name, ignoreCase = true) }) {
            prefs.edit().putString("emoji:$name", emoji).apply()
            customLists.add(name)
        }
        save()
    }

    // ---- notes ----

    /** Saves a note; a completely empty note is removed. */
    fun findNote(id: Long): Note? = notes.firstOrNull { it.id == id } ?: Vault.notes.firstOrNull { it.id == id }

    fun putFolder(folder: NoteFolder) {
        val i = noteFolders.indexOfFirst { it.id == folder.id }
        if (i >= 0) noteFolders[i] = folder else noteFolders.add(folder)
        save()
    }

    fun removeFolder(id: Long) {
        noteFolders.removeAll { it.id == id }
        notes.indices.forEach { if (notes[it].folder == id) notes[it] = notes[it].copy(folder = 0) }
        if (noteFilter == id) noteFilter = 0
        save()
    }

    fun moveNotes(ids: List<Long>, folder: Long) {
        notes.indices.forEach { if (notes[it].id in ids) notes[it] = notes[it].copy(folder = folder) }
        save()
    }

    fun takeNotes(folder: Long): List<Note> = notes.filter { it.folder == folder }.also { notes.removeAll(it); save() }
    fun addNotes(list: List<Note>) { notes.addAll(list); save() }

    fun putNote(note: Note) {
        if (Vault.owns(note.folder)) { Vault.put(context, note); return }
        val i = notes.indexOfFirst { it.id == note.id }
        if (note.title.isBlank() && note.body.isBlank() && note.images.isBlank() && note.ink.isBlank()) {
            if (i >= 0) notes.removeAt(i)
        } else if (i >= 0) notes[i] = note else notes.add(0, note)
        save()
    }

    fun deleteNote(id: Long) {
        if (Vault.has(id)) { Vault.delete(context, id); return }
        val note = notes.firstOrNull { it.id == id } ?: return
        notes.remove(note)
        trashedNotes.add(0, note.copy(deleted = System.currentTimeMillis()))
        undo = { restore(id) }
        save()
    }

    // ---- habits, countdowns, smart lists ----

    fun putHabit(habit: Habit) {
        val i = habits.indexOfFirst { it.id == habit.id }
        if (i >= 0) habits[i] = habit else habits.add(habit)
        save()
    }

    fun deleteHabit(id: Long) {
        habits.removeAll { it.id == id }
        save()
    }

    fun putCountdown(item: Countdown) {
        val i = countdowns.indexOfFirst { it.id == item.id }
        if (i >= 0) countdowns[i] = item else countdowns.add(item)
        save()
    }

    fun deleteCountdown(id: Long) {
        countdowns.removeAll { it.id == id }
        save()
    }

    fun putSmartList(item: SmartList) {
        val i = smartLists.indexOfFirst { it.id == item.id }
        if (i >= 0) smartLists[i] = item else smartLists.add(item)
        save()
    }

    fun deleteSmartList(id: Long) {
        smartLists.removeAll { it.id == id }
        save()
    }

    // ---- focus timer ----

    var pomoEnd by mutableStateOf(prefs.getLong("pomoEnd", 0))
        private set
    var pomoBreak by mutableStateOf(prefs.getBoolean("pomoBreak", false))
        private set
    /** "epochDay:minutes" per finished focus session. */
    var pomoLog by mutableStateOf(prefs.getString("pomoLog", "") ?: "")
        private set

    fun startPomo(rest: Boolean) {
        val minutes = if (rest) breakMinutes else focusMinutes
        pomoBreak = rest
        pomoEnd = System.currentTimeMillis() + minutes * 60_000L
        prefs.edit().putBoolean("pomoBreak", rest).putLong("pomoEnd", pomoEnd).putInt("pomoLength", minutes).apply()
        scheduleReminders()
    }

    fun stopPomo() {
        pomoEnd = 0
        prefs.edit().putLong("pomoEnd", 0).apply()
        scheduleReminders()
    }

    /** Records a finished session. Safe to call twice: the second call finds no timer. */
    fun finishPomo() {
        if (pomoEnd == 0L || System.currentTimeMillis() < pomoEnd - 1000) return
        if (!pomoBreak) {
            val entry = "${LocalDate.now().toEpochDay()}:${prefs.getInt("pomoLength", focusMinutes)}"
            pomoLog = if (pomoLog.isEmpty()) entry else "$pomoLog,$entry"
            prefs.edit().putString("pomoLog", pomoLog).apply()
        }
        stopPomo()
    }

    private fun save() {
        fun <T> json(items: List<T>, map: (T) -> Any) = JSONArray().also { a -> items.forEach { a.put(map(it)) } }.toString()
        prefs.edit()
            .putString("tasks", json(tasks) { write(it) })
            .putString("trashTasks", json(trashedTasks) { write(it) })
            .putString("notes", json(notes) { write(it) })
            .putString("trashNotes", json(trashedNotes) { write(it) })
            .putString("noteFolders", json(noteFolders) { JSONObject().put("id", it.id).put("name", it.name).put("color", it.color).put("hidden", it.hidden) })
            .putString("habits", json(habits) {
                JSONObject().put("id", it.id).put("name", it.name).put("emoji", it.emoji)
                    .put("weekdays", it.weekdays.joinToString(",")).put("done", it.done.joinToString(",")).put("remind", it.remind)
                    .put("target", it.target).put("goal", it.goal).put("priority", it.priority).put("color", it.color).put("snoozeUntil", it.snoozeUntil).put("snoozeMode", it.snoozeMode)
            })
            .putString("countdowns", json(countdowns) {
                JSONObject().put("id", it.id).put("title", it.title).put("day", it.day).put("yearly", it.yearly)
            })
            .putString("smartLists", json(smartLists) {
                JSONObject().put("id", it.id).put("name", it.name).put("tag", it.tag)
                    .put("quadrants", it.quadrants.joinToString(",")).put("due", it.due).put("folder", it.folder)
            })
            .putString("lists", json(customLists) { it })
            .apply()
        scheduleReminders()
        Widgets.refresh(context)
    }

    /** Sets every alarm and arrival alert again from the saved data. */
    fun scheduleReminders() {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val alarms = JSONArray()
        fun add(key: String, at: Long?, text: String) {
            if (at != null && at > now) alarms.put(JSONObject().put("key", key).put("at", at).put("text", text))
        }
        val open = tasks.filter { !it.done && it.list != WONT_DO }
        open.forEach { task ->
            add("t:${task.id}", task.remind, task.title)
            task.subtasks.split("\n").forEachIndexed { i, line ->
                if (line.startsWith(OPEN)) {
                    val text = line.removePrefix(OPEN).substringBefore(AT)
                    add("s:${task.id}:$i", line.substringAfter(AT, "").toLongOrNull(), "$text (${task.title})")
                }
            }
        }
        habits.forEach { habit ->
            val label = "${habit.emoji} ${habit.name}"
            val snoozing = habit.snoozeMode != 0 && habit.snoozeUntil > now
            if (habit.snoozeMode == 2 && snoozing) add("h:${habit.id}:s", habit.snoozeUntil, label)
            val minute = habit.remind ?: return@forEach
            val time = LocalTime.of(minute / 60, minute % 60)
            val next = (0L..40L).map { LocalDateTime.of(LocalDate.now().plusDays(it), time) }.firstOrNull {
                val at = it.atZone(zone).toInstant().toEpochMilli()
                val inPeriod = snoozing && habit.snoozeMode == 1 && at <= habit.snoozeUntil
                at > now && it.toLocalDate().toEpochDay() !in habit.done &&
                    (it.dayOfWeek.value in habit.weekdays || inPeriod) &&
                    !(snoozing && habit.snoozeMode == 2 && at < habit.snoozeUntil)
            }
            add("h:${habit.id}", next?.atZone(zone)?.toInstant()?.toEpochMilli(), label)
        }
        add("pomo", pomoEnd.takeIf { it > 0 }, if (pomoBreak) "Break is over" else "Focus session finished")
        Reminders.replace(context, alarms)
        Places.replace(context, open.filter { it.place.isNotEmpty() })
    }

    private fun JSONArray.forEachObject(block: (JSONObject) -> Unit) {
        for (i in 0 until length()) block(getJSONObject(i))
    }

    // Must stay below every property it reads (pomoEnd etc.), or they are still null here.
    init {
        scheduleReminders()
    }
}

object Reminders {
    private fun pending(context: Context, key: String, text: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setData(Uri.parse("lightdo://reminder/$key"))
            .putExtra("text", text)
        return PendingIntent.getBroadcast(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Cancels the previously scheduled alarms and sets [alarms] instead. */
    fun replace(context: Context, alarms: JSONArray) {
        val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val old = prefs.getString("alarms", "[]") ?: "[]"
        if (old == alarms.toString()) return
        val manager = context.getSystemService(AlarmManager::class.java)
        val previous = JSONArray(old)
        for (i in 0 until previous.length()) {
            val a = previous.getJSONObject(i)
            manager.cancel(pending(context, a.getString("key"), a.getString("text")))
        }
        prefs.edit().putString("alarms", alarms.toString()).apply()
        set(context, alarms)
    }

    fun restore(context: Context) {
        val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        set(context, JSONArray(prefs.getString("alarms", "[]")))
    }

    private fun set(context: Context, alarms: JSONArray) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
        for (i in 0 until alarms.length()) {
            val a = alarms.getJSONObject(i)
            if (a.getLong("at") <= System.currentTimeMillis()) continue
            val intent = pending(context, a.getString("key"), a.getString("text"))
            if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.getLong("at"), intent)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.getLong("at"), intent)
        }
    }

    /** One-shot alarm [minutes] from now, e.g. the snooze button on a habit reminder. */
    fun snooze(context: Context, key: String, text: String, minutes: Int) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + minutes * 60_000L
        val intent = pending(context, key, text)
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    fun notify(context: Context, key: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("reminders", "Reminders", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(context, "reminders")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Reminder")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
        if (key.startsWith("h:")) {
            val habit = Store.get(context).habits.firstOrNull { it.id == key.split(":")[1].toLongOrNull() }
            val streak = habit?.let { streak(it.done, it.weekdays, LocalDate.now()) } ?: 0
            fun action(minutes: Int) = PendingIntent.getBroadcast(context, 0,
                Intent(context, ReminderReceiver::class.java).setAction("app.lightdo.ACT")
                    .setData(Uri.parse("lightdo://act/$key/$minutes")).putExtra("key", key).putExtra("minutes", minutes),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val showDone = habit == null || LocalDate.now().dayOfWeek.value in habit.weekdays ||
                (habit.snoozeMode != 0 && habit.snoozeUntil > System.currentTimeMillis() - 600_000L)
            val snoozeScreen = PendingIntent.getActivity(context, key.hashCode(),
                Intent(context, SnoozeActivity::class.java).putExtra("id", habit?.id ?: 0L).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val view = RemoteViews(context.packageName, R.layout.notif_habit).apply {
                setTextViewText(R.id.notif_title, "Reminder: Habit Time")
                setTextViewText(R.id.notif_habit, text)
                setTextViewText(R.id.notif_body, "Don't miss your streak! Ready for today's session?")
                setTextViewText(R.id.notif_chip, "●  Streak: $streak days • Target: ${habit?.target ?: 7}x/week")
                setOnClickPendingIntent(R.id.notif_done, action(0))
                setOnClickPendingIntent(R.id.notif_snooze, snoozeScreen)
                setTextViewText(R.id.notif_snooze, "⏰  Snooze…")
                if (!showDone) setViewVisibility(R.id.notif_done, android.view.View.GONE)
            }
            builder.setContentTitle("Reminder: Habit Time").setContentText(text)
                .setStyle(Notification.DecoratedCustomViewStyle())
                .setCustomContentView(view).setCustomBigContentView(view)
        } else if (key.startsWith("t:") || key.startsWith("s:")) {
            listOf("Done" to 0, "10 min" to 10, "1 hour" to 60).forEach { (label, minutes) ->
                val intent = Intent(context, ReminderReceiver::class.java)
                    .setAction("app.lightdo.ACT")
                    .setData(Uri.parse("lightdo://act/$key/$minutes"))
                    .putExtra("key", key).putExtra("minutes", minutes)
                val action = PendingIntent.getBroadcast(context, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                builder.addAction(Notification.Action.Builder(null, label, action).build())
            }
        }
        manager.notify(key.hashCode(), builder.build())
    }
}

/** Arrival alerts, using the phone's own proximity alerts. */
object Places {
    private fun pending(context: Context, id: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction("app.lightdo.PLACE")
            .setData(Uri.parse("lightdo://place/$id"))
            .putExtra("id", id)
        // The system adds the "entering" extra, so this one has to be mutable.
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
    }

    fun replace(context: Context, tasks: List<Task>, force: Boolean = false) {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val prefs = context.getSharedPreferences("places", Context.MODE_PRIVATE)
        val next = tasks.joinToString(";") { "${it.id}@${it.place}" }
        val old = prefs.getString("places", "") ?: ""
        if (old == next && !force) return
        val manager = context.getSystemService(LocationManager::class.java)
        old.split(";").forEach { entry ->
            entry.substringBefore("@").toLongOrNull()?.let { manager.removeProximityAlert(pending(context, it)) }
        }
        tasks.forEach { task ->
            val at = task.place.split(",").mapNotNull { it.toDoubleOrNull() }
            if (at.size == 2) runCatching { manager.addProximityAlert(at[0], at[1], 200f, -1, pending(context, task.id)) }
        }
        prefs.edit().putString("places", next).apply()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Reminders.restore(context)
                val store = Store.get(context)
                Places.replace(context, store.tasks.filter { !it.done && it.place.isNotEmpty() }, force = true)
                Widgets.refresh(context)
            }
            "app.lightdo.ACT" -> act(context, intent)
            "app.lightdo.PLACE" -> {
                if (!intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, false)) return
                val id = intent.getLongExtra("id", 0)
                Store.get(context).tasks.firstOrNull { it.id == id && !it.done }?.let {
                    Reminders.notify(context, "t:$id", "You arrived: ${it.title}")
                }
            }
            else -> {
                val key = intent.data?.path?.removePrefix("/") ?: return
                Reminders.notify(context, key, intent.getStringExtra("text") ?: "")
                val store = Store.get(context)
                if (key == "pomo") store.finishPomo()
                // Habit alarms are one-shot, so this books the next day.
                if (key.startsWith("h:")) store.scheduleReminders()
            }
        }
    }

    /** Done and snooze buttons on a notification. */
    private fun act(context: Context, intent: Intent) {
        val key = intent.getStringExtra("key") ?: return
        val minutes = intent.getIntExtra("minutes", 0)
        context.getSystemService(NotificationManager::class.java).cancel(key.hashCode())
        val parts = key.split(":")
        val store = Store.get(context)
        if (parts[0] == "h") {
            val habit = store.habits.firstOrNull { it.id == parts.getOrNull(1)?.toLongOrNull() } ?: return
            if (minutes == 0) store.putHabit(habit.copy(done = habit.done + LocalDate.now().toEpochDay(), snoozeMode = 0, snoozeUntil = 0))
            else Reminders.snooze(context, "h:${habit.id}:s", "${habit.emoji} ${habit.name}", minutes)
            return
        }
        val task = store.tasks.firstOrNull { it.id == parts.getOrNull(1)?.toLongOrNull() } ?: return
        val later = System.currentTimeMillis() + minutes * 60_000L
        if (parts[0] == "t") {
            store.update(if (minutes == 0) task.copy(done = true) else task.copy(remind = later))
        } else {
            val index = parts.getOrNull(2)?.toIntOrNull() ?: return
            val lines = task.subtasks.split("\n").toMutableList()
            val line = lines.getOrNull(index) ?: return
            val text = line.removePrefix(OPEN).removePrefix(CHECKED).substringBefore(AT)
            lines[index] = if (minutes == 0) CHECKED + text else OPEN + text + AT + later
            store.update(task.copy(subtasks = lines.joinToString("\n")))
        }
    }
}
