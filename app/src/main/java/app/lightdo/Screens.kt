@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.lightdo

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import java.time.YearMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DangerRed = androidx.compose.ui.graphics.Color(0xFFE5484D)
private val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

/** A selectable pill. */
@Composable
fun Chip(label: String, on: Boolean, click: () -> Unit) =
    Text(label, Modifier.clip(CircleShape).background(if (on) Blue else Raised).clickable(onClick = click)
        .padding(horizontal = 14.dp, vertical = 8.dp),
        color = if (on) androidx.compose.ui.graphics.Color.White else Ink, fontSize = 13.sp)

@Composable
fun ChipRow(content: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun NewButton(label: String, click: () -> Unit) =
    Row(Modifier.fillMaxWidth().dashed().clickable(onClick = click).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ion.Add, null, Modifier.size(22.dp), tint = Blue)
        Text(label, Modifier.padding(start = 12.dp), color = Blue, fontWeight = FontWeight.SemiBold)
    }

private fun clockLabel(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60)

// ---- habits ----

@Composable
fun HabitsScreen(store: Store) {
    var editing by remember { mutableStateOf<Habit?>(null) }
    val today = LocalDate.now()
    Title("Habits")
    if (store.habits.isEmpty()) Text("Build a habit: add one and tick it each day.", color = Gray)
    store.habits.forEachIndexed { index, habit ->
        Group {
            Column(Modifier.clickable { editing = habit }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Emoji(habit.emoji, 36.dp)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(habit.name.uppercase(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LedFlame(20.dp, streak(habit.done, habit.weekdays, today) > 0)
                            Text(" Streak ${streak(habit.done, habit.weekdays, today)} • total ${habit.done.size}", color = Gray, fontSize = 14.sp)
                        }
                    }
                    habit.remind?.let { Text(clockLabel(it), color = Gray, fontSize = 12.sp) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (6L downTo 0L).forEach { back ->
                        val date = today.minusDays(back)
                        val day = date.toEpochDay()
                        val on = day in habit.done
                        val scheduled = date.dayOfWeek.value in habit.weekdays
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(dayLetters[date.dayOfWeek.value - 1], color = Gray, fontSize = 11.sp)
                            Box(
                                Modifier.size(38.dp).clip(CircleShape).background(if (on) Raised else Color.Transparent)
                                    .border(1.dp, if (on) Color.Transparent else if (scheduled) Color(0xFF555555) else Line, CircleShape)
                                    .clickable { store.putHabit(habit.copy(done = if (on) habit.done - day else habit.done + day)) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${date.dayOfMonth}", fontSize = 13.sp, color = if (scheduled || on) Ink else Gray)
                                if (on) Box(Modifier.align(Alignment.TopEnd).size(8.dp).background(habitColors[habit.color.coerceIn(0, 4)].second, CircleShape))
                            }
                        }
                    }
                }
            }
        }
        if (index == 0) HabitStats(store, today)
    }
    if (store.habits.isNotEmpty()) HabitMatrix(store, today)
    NewButton("New habit") { editing = Habit(store.newId(), "") }
    editing?.let { HabitDialog(store, it) { editing = null } }
}

private fun longestRun(done: Set<Long>): Int {
    var best = 0
    for (day in done) if (day - 1 !in done) {
        var n = 0
        while (day + n in done) n++
        best = maxOf(best, n)
    }
    return best
}

@Composable
private fun HabitStats(store: Store, today: LocalDate) {
    var hit = 0
    var total = 0
    store.habits.forEach { habit ->
        for (back in 0L..6L) {
            val date = today.minusDays(back)
            if (date.dayOfWeek.value in habit.weekdays) { total++; if (date.toEpochDay() in habit.done) hit++ }
        }
    }
    val rate = if (total == 0) 0 else hit * 100 / total
    Group {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("COMPLETION RATE", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DotRing(rate, 56.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("$rate%", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("Last 7 days: $hit/$total", color = Gray, fontSize = 12.sp)
                    }
                }
            }
            Box(Modifier.padding(horizontal = 14.dp).width(1.dp).height(64.dp).background(Line))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("STREAK SUMMARY", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("LONGEST: ${store.habits.maxOfOrNull { longestRun(it.done) } ?: 0} DAYS", color = Gray, fontSize = 12.sp)
                Text("TOTAL CHECKS: ${store.habits.sumOf { it.done.size }}", color = Gray, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun HabitMatrix(store: Store, today: LocalDate) {
    val month = YearMonth.from(today)
    val any = store.habits.flatMap { it.done }.toSet()
    val tracked = (1..today.dayOfMonth).count { month.atDay(it).toEpochDay() in any }
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("MONTHLY STREAK MATRIX", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (col in 0 until 16) {
                    val n = row * 16 + col + 1
                    if (n > month.lengthOfMonth()) { Spacer(Modifier.weight(1f)); continue }
                    val date = month.atDay(n)
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(3.dp))
                        .background(when { date.toEpochDay() in any -> Ink; date <= today -> Color(0xFF333333); else -> Color.Transparent })
                        .border(1.dp, Line, RoundedCornerShape(3.dp)))
                }
            }
            Text("${month.month.name} ${month.year} • $tracked DAYS TRACKED", color = Gray, fontSize = 12.sp)
        }
    }
}

private val habitColors = listOf(
    "Red" to Color(0xFFFF3B30), "White" to Color(0xFFEDEDED), "Green" to Color(0xFF34C759),
    "Blue" to Color(0xFF3B82F6), "Yellow" to Color(0xFFFFCC00),
)
private val priorityNames = listOf("Low", "Medium", "High")
private val priorityDots = listOf(Color(0xFF8E8E93), Color(0xFFFFCC00), Color(0xFFFF3B30))

@Composable
private fun Pill(label: String, dot: Color, selected: Boolean = false, click: () -> Unit = {}) {
    Row(Modifier.clip(CircleShape).background(Color(0xFF2A2A2A))
        .border(1.5.dp, if (selected) Ink else Color.Transparent, CircleShape)
        .clickable(onClick = click).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(dot, CircleShape))
        Text(label, Modifier.padding(start = 8.dp), fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
private fun HabitDialog(store: Store, habit: Habit, dismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(habit.name) }
    var emoji by remember { mutableStateOf(habit.emoji) }
    var weekdays by remember { mutableStateOf(habit.weekdays) }
    var remind by remember { mutableStateOf(habit.remind) }
    var target by remember { mutableStateOf(habit.target) }
    var goal by remember { mutableStateOf(habit.goal) }
    var priority by remember { mutableStateOf(habit.priority.coerceIn(0, 2)) }
    var color by remember { mutableStateOf(habit.color.coerceIn(0, 4)) }
    var picking by remember { mutableStateOf(false) }
    val askNotifications = rememberNotificationPermission()
    val exists = store.habits.any { it.id == habit.id }
    val tint = habitColors[color].second
    val onTint = if (color == 1 || color == 4) Color.Black else Color.White
    Dialog(onDismissRequest = dismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xFF1E1E1E)).padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("HABIT", fontFamily = DotFont, fontSize = 34.sp)
                Icon(Ion.Compose, null, tint = Gray)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (exists) "EDIT HABIT" else "NEW HABIT", color = Gray, fontSize = 12.sp)
                Text("// DETAILS", color = Gray, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable { picking = true }.padding(8.dp)) { Emoji(emoji, 44.dp) }
                OutlinedTextField(name, { name = it }, Modifier.weight(1f).padding(start = 8.dp), singleLine = true,
                    placeholder = { Text("Name") }, shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Ink, unfocusedBorderColor = Line))
            }
            Text("REPEAT DAYS", color = Gray, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                dayLetters.forEachIndexed { i, letter ->
                    val on = i + 1 in weekdays
                    Box(Modifier.size(38.dp).then(if (on) Modifier.shadow(8.dp, CircleShape, ambientColor = tint, spotColor = tint) else Modifier)
                        .clip(CircleShape).background(if (on) tint else Color.Transparent)
                        .border(1.dp, if (on) tint else Line, CircleShape)
                        .clickable { weekdays = if (on) weekdays - (i + 1) else weekdays + (i + 1) }, Alignment.Center) {
                        Text(letter, fontWeight = FontWeight.Bold, color = if (on) onTint else Gray)
                    }
                }
            }
            Text(if (weekdays.size == 7) "Daily • 7 days selected" else "${weekdays.size} days selected", color = Gray, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("REMINDER", color = Gray, fontSize = 13.sp)
                Switch(remind != null, { on -> if (on) askNotifications { remind = remind ?: 420 } else remind = null },
                    colors = SwitchDefaults.colors(checkedTrackColor = tint, checkedThumbColor = Color.White))
            }
            if (remind != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.clip(CircleShape).border(1.dp, Gray, CircleShape).clickable {
                    android.app.TimePickerDialog(context, { _, h, m -> remind = h * 60 + m }, remind!! / 60, remind!! % 60, true).show()
                }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text(clockLabel(remind!!)) }
                Text(if (weekdays.size == 7) "Daily" else "Selected days", color = Gray)
            }
            Text("GOAL / TARGET", color = Gray, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("TARGET: ${target}x / week")
                    Text("DAILY GOAL: $goal session${if (goal > 1) "s" else ""}", Modifier.clickable { goal = goal % 5 + 1 })
                }
                Row(Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, Line, RoundedCornerShape(12.dp))) {
                    Text("−", Modifier.clickable { target = maxOf(1, target - 1) }.padding(horizontal = 18.dp, vertical = 10.dp), fontSize = 20.sp)
                    Text("+", Modifier.clickable { target = minOf(7, target + 1) }.padding(horizontal = 18.dp, vertical = 10.dp), fontSize = 20.sp)
                }
            }
            Text("STREAK & PRIORITY", color = Gray, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Priority: ${priorityNames[priority]}", priorityDots[priority]) { priority = (priority + 1) % 3 }
                Pill("Streak: ${streak(habit.done, weekdays, LocalDate.now())} days", Color(0xFFFF9500))
            }
            Text("COLOR / ICON", color = Gray, fontSize = 13.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                habitColors.forEachIndexed { i, (label, c) -> Pill(label, c, i == color) { color = i } }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (exists) Text("DELETE HABIT", Modifier.weight(1f).clickable { store.deleteHabit(habit.id); dismiss() },
                    color = Color(0xFFFF3B30), fontFamily = DotFont, fontSize = 15.sp)
                else Spacer(Modifier.weight(1f))
                OutlinedButton(dismiss) { Text("CANCEL") }
                Button({
                    if (name.isNotBlank() && weekdays.isNotEmpty()) {
                        store.putHabit(habit.copy(name = name.trim(), emoji = emoji, weekdays = weekdays, remind = remind,
                            target = target, goal = goal, priority = priority, color = color))
                        dismiss()
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = tint, contentColor = onTint)) { Text("SAVE", fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (picking) EmojiDialog({ picking = false }, { emoji = it; picking = false })
}

@Composable
fun FocusScreen(store: Store) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val askNotifications = rememberNotificationPermission()
    val running = store.pomoEnd > 0
    LaunchedEffect(store.pomoEnd) {
        while (store.pomoEnd > 0) {
            now = System.currentTimeMillis()
            store.finishPomo()
            delay(500)
        }
    }
    val left = if (running) ((store.pomoEnd - now + 999) / 1000).coerceAtLeast(0) else store.focusMinutes * 60L
    Title("Focus")
    Group {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(if (running && store.pomoBreak) "BREAK" else "FOCUS", color = Gray)
            Text("%02d:%02d".format(left / 60, left % 60), fontSize = 64.sp, lineHeight = 76.sp, fontFamily = DotFont)
            if (running) {
                Button(onClick = { store.stopPomo() }) { Text("Stop") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { askNotifications { store.startPomo(false) } }) { Text("Start focus") }
                    OutlinedButton(onClick = { askNotifications { store.startPomo(true) } }) { Text("Start break") }
                }
            }
        }
    }
    Header("Length (minutes)")
    ChipRow {
        listOf(15, 25, 45, 60).forEach { Chip("Focus $it", store.focusMinutes == it) { store.setDurations(it, store.breakMinutes) } }
        listOf(5, 10, 15).forEach { Chip("Break $it", store.breakMinutes == it) { store.setDurations(store.focusMinutes, it) } }
    }
    val log = store.pomoLog.split(",").mapNotNull {
        val p = it.split(":")
        if (p.size == 2) p[0].toLong() to p[1].toInt() else null
    }
    val today = LocalDate.now().toEpochDay()
    Header("Statistics")
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Today: ${log.count { it.first == today }} sessions, ${log.filter { it.first == today }.sumOf { it.second }} min")
            Text("Last 7 days: ${log.count { it.first > today - 7 }} sessions, ${log.filter { it.first > today - 7 }.sumOf { it.second }} min")
            Text("All time: ${log.size} sessions, ${log.sumOf { it.second }} min", color = Gray)
            Spark(List(14) { n -> log.count { it.first == today - 13 + n } }, Modifier.align(Alignment.End))
        }
    }
}

// ---- countdown ----

@Composable
fun CountdownScreen(store: Store) {
    var editing by remember { mutableStateOf<Countdown?>(null) }
    val today = LocalDate.now()
    Title("Countdown")
    store.countdowns.sortedBy { daysUntil(LocalDate.ofEpochDay(it.day), it.yearly, today) }.forEach { item ->
        val days = daysUntil(LocalDate.ofEpochDay(item.day), item.yearly, today)
        Group {
            Row(Modifier.fillMaxWidth().clickable { editing = item }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, fontWeight = FontWeight.SemiBold)
                    Text(LocalDate.ofEpochDay(item.day).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)) +
                        (if (item.yearly) " • yearly" else ""), color = Gray, fontSize = 13.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${kotlin.math.abs(days)}", fontSize = 32.sp, lineHeight = 40.sp, fontFamily = DotFont)
                    Text(if (days < 0) "days ago" else "days left", color = Gray, fontSize = 11.sp)
                }
            }
        }
    }
    NewButton("New countdown") { editing = Countdown(store.newId(), "", today.toEpochDay()) }
    editing?.let { item ->
        var title by remember(item.id) { mutableStateOf(item.title) }
        var day by remember(item.id) { mutableStateOf(item.day) }
        var yearly by remember(item.id) { mutableStateOf(item.yearly) }
        var picking by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Countdown") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, singleLine = true, placeholder = { Text("Title") })
                    TextButton(onClick = { picking = true }) { Text(dueLabel(day)) }
                    Chip("Repeats yearly", yearly) { yearly = !yearly }
                    if (store.countdowns.any { it.id == item.id }) {
                        TextButton(onClick = { store.deleteCountdown(item.id); editing = null }) { Text("Delete", color = DangerRed) }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = title.isNotBlank(), onClick = {
                    store.putCountdown(Countdown(item.id, title.trim(), day, yearly))
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
        if (picking) DueDialog(day, { picking = false }) { day = it ?: day; picking = false }
    }
}

// ---- trash ----

@Composable
fun TrashScreen(store: Store) {
    var confirm by remember { mutableStateOf(false) }
    Title("Trash")
    val items = (store.trashedTasks.map { Triple(it.id, it.title, "Task") } +
        store.trashedNotes.map { Triple(it.id, it.title.ifBlank { "Text note" }, "Note") })
    if (items.isEmpty()) Text("Trash is empty", color = Gray)
    else {
        Group {
            items.forEach { (id, title, kind) ->
                Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                        Text(title, maxLines = 1)
                        Text(kind, color = Gray, fontSize = 12.sp)
                    }
                    TextButton(onClick = { store.restore(id) }) { Text("Restore") }
                    IconButton(onClick = { store.purge(id) }) { Icon(Ion.Close, "Delete forever", tint = DangerRed) }
                }
            }
        }
        TextButton(onClick = { confirm = true }) { Text("Empty trash", color = DangerRed) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Empty trash?") },
        text = { Text("This cannot be undone.") },
        confirmButton = { TextButton(onClick = { store.emptyTrash(); confirm = false }) { Text("Delete", color = DangerRed) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

// ---- smart lists ----

@Composable
fun SmartLists(store: Store, open: (String) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    Header("Smart lists")
    if (store.smartLists.isNotEmpty()) Group {
        store.smartLists.forEach { item ->
            Row(Modifier.fillMaxWidth().clickable { open("Smart:${item.id}") }.padding(16.dp)) {
                Text(item.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text("${store.tasks.count { item.matches(it) && !it.done }}", color = Gray)
            }
        }
    }
    NewButton("New smart list") { creating = true }
    if (creating) SmartDialog(store, SmartList(store.newId(), "")) { creating = false }
}

@Composable
fun SmartPage(store: Store, id: Long, open: (Long) -> Unit, gone: () -> Unit) {
    val item = store.smartLists.firstOrNull { it.id == id } ?: return
    var editing by remember { mutableStateOf(false) }
    Title(item.name)
    TextButton(onClick = { editing = true }) { Text("Edit filter") }
    TaskGroup(store, store.tasks.filter { item.matches(it) && !(store.hideDone && it.done) }, open)
    if (editing) SmartDialog(store, item) {
        editing = false
        if (store.smartLists.none { it.id == id }) gone()
    }
}

@Composable
private fun SmartDialog(store: Store, item: SmartList, dismiss: () -> Unit) {
    var draft by remember { mutableStateOf(item) }
    val tags = store.tasks.flatMap { tagList(it.tags) }.distinct()
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Smart list") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(draft.name, { draft = draft.copy(name = it) }, singleLine = true, placeholder = { Text("Name") })
                Text("Date", color = Gray)
                ChipRow {
                    listOf("any" to "Any", "overdue" to "Overdue", "today" to "Today", "week" to "7 days", "none" to "No date")
                        .forEach { (key, label) -> Chip(label, draft.due == key) { draft = draft.copy(due = key) } }
                }
                Text("Priority", color = Gray)
                ChipRow {
                    listOf("Do", "Plan", "Delegate", "Drop").forEachIndexed { i, label ->
                        val q = i + 1
                        Chip(label, q in draft.quadrants) {
                            draft = draft.copy(quadrants = if (q in draft.quadrants) draft.quadrants - q else draft.quadrants + q)
                        }
                    }
                }
                Text("Folder", color = Gray)
                ChipRow {
                    Chip("All", draft.folder.isEmpty()) { draft = draft.copy(folder = "") }
                    store.allLists.forEach { (_, name) -> Chip(name, draft.folder == name) { draft = draft.copy(folder = name) } }
                }
                if (tags.isNotEmpty()) {
                    Text("Tag", color = Gray)
                    ChipRow {
                        Chip("Any", draft.tag.isEmpty()) { draft = draft.copy(tag = "") }
                        tags.forEach { Chip(it, draft.tag == it) { draft = draft.copy(tag = it) } }
                    }
                }
                if (store.smartLists.any { it.id == item.id }) {
                    TextButton(onClick = { store.deleteSmartList(item.id); dismiss() }) { Text("Delete smart list", color = DangerRed) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = draft.name.isNotBlank(), onClick = {
                store.putSmartList(draft.copy(name = draft.name.trim()))
                dismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

// ---- settings ----

@Composable
fun SettingsScreen(store: Store, restored: () -> Unit) {
    val context = LocalContext.current
    Title("Settings")
    Header("Theme")
    ChipRow { themes.forEach { Chip(it, Theme.name == it) { Theme.pick(context, theme = it) } } }
    ChipRow { accents.forEach { (name, _) -> Chip(name, Theme.accent == name) { Theme.pick(context, color = name) } } }
    listOf(true to "Swipe right", false to "Swipe left").forEach { (right, label) ->
        Header(label)
        ChipRow {
            swipeActions.forEach {
                Chip(it, (if (right) store.swipeRight else store.swipeLeft) == it) { store.setSwipe(right, it) }
            }
        }
    }
    Header("Calendar")
    DeviceCalendarSetting(store)
    Header("Notes layout")
    ChipRow { (1..4).forEach { Chip("$it per row", store.noteColumns == it) { store.setNoteLayout(it, store.noteHeight) } } }
    ChipRow { listOf("Short" to 120, "Medium" to 200, "Tall" to 280).forEach { (label, h) -> Chip(label, store.noteHeight == h) { store.setNoteLayout(store.noteColumns, h) } } }
    NavSettings()
}
