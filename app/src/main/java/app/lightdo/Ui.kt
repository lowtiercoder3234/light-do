@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package app.lightdo

import androidx.compose.foundation.horizontalScroll
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.ContextThemeWrapper
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.*
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.emoji2.emojipicker.EmojiPickerView
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Red = Color(0xFFE5484D)

/** Rounded surface with a soft, optionally tinted shadow. */
private fun Modifier.raised(radius: Dp, glow: Color = Color(0x40000000), elevation: Dp = 8.dp) =
    clip(RoundedCornerShape(radius)).border(1.dp, Line, RoundedCornerShape(radius))

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", LedIcon.Home),
    Lists("Folders", LedIcon.Lists),
    Notes("Notes", LedIcon.Notes),
    Calendar("Calendar", LedIcon.Calendar),
    Search("Search", LedIcon.Search),
}

fun dueLabel(day: Long): String {
    val date = LocalDate.ofEpochDay(day)
    val today = LocalDate.now()
    return when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> date.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))
    }
}

@Composable
fun LightDoApp(store: Store, restored: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var openList by rememberSaveable { mutableStateOf<String?>(null) }
    var noteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var taskId by rememberSaveable { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var day by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Vault.generation) {
        if (Vault.generation > 0) {
            if (openList == "Vault") openList = null
            if (Vault.editing) noteId = null
        }
    }
    LaunchedEffect(noteId) { if (noteId == null) Vault.editing = false }

    val editingNote = noteId
    val editingTask = store.tasks.firstOrNull { it.id == taskId }
    if (editingNote != null) {
        key(editingNote) {
            Entrance {
                NoteEditor(store, editingNote, { noteId = null }, { id -> noteId = id }) { id -> noteId = null; taskId = id }
            }
        }
        return
    }
    if (editingTask != null) {
        key(editingTask.id) {
            Entrance { TaskDetail(store, editingTask, { taskId = null }, { id -> taskId = id }) { id -> noteId = id } }
        }
        return
    }

    LaunchedEffect(incoming) {
        if (incoming != null) { noteId = null; taskId = null; adding = true }
    }

    NavPrefs.load(LocalContext.current)
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    fun go(next: Tab) { tab = next; openList = null; tagFilter = null }
    BackHandler(enabled = openList != null || tab != Tab.Home) {
        if (openList != null) openList = null else tab = Tab.Home
    }
    val onNotes = tab == Tab.Notes && openList == null
    val openTask: (Long) -> Unit = { taskId = it }

    ModalNavigationDrawer(drawerContent = { SideBar { openList = it; scope.launch { drawer.close() } } }, drawerState = drawer) {
    Box(Modifier.fillMaxSize().background(Background)) {
        Crossfade(targetState = tab to openList, label = "page") { (page, list) ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .statusBarsPadding().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    list == "Reminders" -> {
                        Title(list)
                        TaskGroup(store, store.tasks.filter { it.remind != null && !it.done }.sortedBy { it.remind }, openTask)
                    }
                    list == "Habits" -> HabitsScreen(store)
                    list == "Focus" -> FocusScreen(store)
                    list == "Countdown" -> CountdownScreen(store)
                    list == "Trash" -> TrashScreen(store)
                    list == "Settings" -> SettingsScreen(store, restored)
                    list == "Profile" -> ProfileScreen(store, restored)
                    list == "Vault" -> VaultScreen(store, { noteId = it }) { openList = null }
                    list != null && list.startsWith("Smart:") ->
                        SmartPage(store, list.removePrefix("Smart:").toLong(), openTask) { openList = null }
                    list != null -> FolderPage(store, list, tagFilter, { tagFilter = it }, openTask, { adding = true }) {
                        openList = it
                    }
                    page == Tab.Home -> Home(store, { openList = it }, { go(Tab.Notes) }, { go(Tab.Search) }, { scope.launch { drawer.open() } })
                    page == Tab.Lists -> {
                        Title("Folders")
                        Group { Row2("All Tasks", "Everything in one place") { openList = "All Tasks" } }
                        ListGroup(store, store.allLists) { openList = it }
                        AddList(store)
                        SmartLists(store) { openList = it }
                    }
                    page == Tab.Notes -> Notes(store, { go(Tab.Search) }) { noteId = it }
                    page == Tab.Calendar -> CalendarScreen(store, day, { day = it }, tagFilter, { tagFilter = it }, openTask)
                    else -> SearchScreen(store, openTask, { noteId = it }) { openList = "Vault" }
                }
                Spacer(Modifier.navigationBarsPadding().height(150.dp))
            }
        }

        Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.End) {
            UndoBar(store)
            if (openList !in listOf("Habits", "Focus", "Countdown", "Trash", "Settings", "Profile", "Vault")) FloatingActionButton(
                { if (onNotes) noteId = store.newId() else adding = true },
                modifier = Modifier.padding(end = 20.dp, bottom = 12.dp).size(64.dp),
                containerColor = Blue, contentColor = Color.White, shape = CircleShape,
            ) { Icon(if (onNotes) Ion.Compose else Ion.Add, if (onNotes) "New note" else "Add task") }
            HorizontalDivider(color = Line)
            Row(Modifier.fillMaxWidth().background(Card).navigationBarsPadding()) {
                NavPrefs.items.mapNotNull { id -> NavPrefs.all.find { it.id == id } }.forEach { d ->
                    val target = Tab.entries.find { it.label == d.id }
                    val selected = if (target != null) tab == target && openList !in listOf("Habits", "Focus", "Countdown") else openList == d.id
                    val color = if (selected) Ink else Gray
                    Column(Modifier.weight(1f).clickable { if (target != null) go(target) else openList = d.id }.padding(bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(40.dp, 3.dp).background(if (selected) Blue else Color.Transparent))
                        Icon(d.icon, null, Modifier.padding(top = 9.dp, bottom = 4.dp).size(22.dp), tint = color)
                        Text(d.label.uppercase(), color = color, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
    }

    if (adding) {
        val initial = incoming ?: ""
        val start = openList?.takeIf { name -> store.allLists.any { it.second == name } } ?: "Inbox"
        val startDue = when {
            openList == "Today" -> LocalDate.now().toEpochDay()
            openList == null && tab == Tab.Calendar -> day
            else -> null
        }
        QuickAdd(store, initial, start, startDue, { adding = false; incoming = null }) { id, expand ->
            adding = false
            incoming = null
            if (expand) taskId = id
        }
    }
}

/** Slides and fades its content in. */
@Composable
private fun UndoBar(store: Store) {
    val undo = store.undo ?: return
    LaunchedEffect(undo) {
        kotlinx.coroutines.delay(5000)
        if (store.undo === undo) store.undo = null
    }
    Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(Raised).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Moved to Trash", Modifier.weight(1f))
        TextButton(onClick = { undo(); store.undo = null }) { Text("Undo") }
    }
}

@Composable
private fun Entrance(content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    Box(Modifier.fillMaxSize().background(Background)) {
        AnimatedVisibility(state, enter = fadeIn() + slideInHorizontally { it / 4 }) { content() }
    }
}

@Composable
fun Title(text: String) =
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text.uppercase(), fontSize = 34.sp, fontFamily = DotFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("LIGHT DO // UTILITY", Modifier.background(Card, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 3.dp), fontSize = 11.sp)
    }

@Composable
fun Header(text: String) =
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.padding(start = 12.dp).weight(1f).height(18.dp).dotGrid())
    }

@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().raised(18.dp).background(Card).screws().animateContentSize(), content = content)

@Composable
private fun Row2(title: String, subtitle: String, emoji: String? = null, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (emoji != null) {
            Emoji(emoji, 28.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Gray, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

@Composable
private fun Home(store: Store, openList: (String) -> Unit, openNotes: () -> Unit, search: () -> Unit, menu: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        IconButton(onClick = menu) { Icon(LedIcon.Menu, "Menu", Modifier.size(28.dp)) }
        Box(Modifier.weight(1f)) { Title("Tasks") }
        IconButton(onClick = search) { Icon(LedIcon.Search, "Search", Modifier.size(28.dp)) }
        IconButton(onClick = { openList("Reminders") }) { Icon(LedIcon.Bell, "Reminders", Modifier.size(28.dp)) }
    }
    val focus = store.tasks.filter { !it.done && it.list != WONT_DO }.minByOrNull { it.due ?: Long.MAX_VALUE }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).dotGrid()
            .border(2.dp, Color(0xFF9A9A9A), RoundedCornerShape(24.dp)).screws()
            .clickable { focus?.let { openList(it.list) } }.padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(Blue, CircleShape))
            Text("  TODAY'S FOCUS", fontWeight = FontWeight.Bold)
        }
        Text(focus?.title ?: "All clear", fontSize = 34.sp, lineHeight = 42.sp, fontFamily = DotFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val late = focus?.due?.let { it < LocalDate.now().toEpochDay() } == true
        Text(focus?.let { it.list + (it.due?.let { d -> " • " + dueLabel(d) } ?: "") } ?: "Nothing left to do", color = Gray)
        Text(if (focus == null) "● STATUS: CLEAR" else if (late) "● STATUS: OVERDUE" else "● STATUS: PENDING",
            color = if (late) Pink else Gray, fontSize = 12.sp,
            modifier = Modifier.background(Line, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp))
        // Open tasks due on each of the next 14 days.
        val from = LocalDate.now().toEpochDay()
        Spark(List(14) { n -> store.tasks.count { !it.done && it.due == from + n && it.list != WONT_DO } },
            Modifier.align(Alignment.End))
    }

    Header("Quick Lists")
    val today = LocalDate.now().toEpochDay()
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        QuickCard("Today", store.tasks.count { !it.done && it.due != null && it.due <= today && it.list != WONT_DO },
            listOf(Card, Card), LedIcon.Calendar, Modifier.weight(1f)) { openList("Today") }
        QuickCard("Inbox", store.tasks.count { !it.done && it.list == "Inbox" },
            listOf(Card, Card), LedIcon.Tray, Modifier.weight(1f)) { openList("Inbox") }
    }
    Group {
        Row(Modifier.fillMaxWidth().clickable(onClick = openNotes).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(LedIcon.Notes, null, Modifier.size(36.dp))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Notes", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text("Quick Notes & Ideas", color = Gray, fontSize = 13.sp)
            }
            Icon(Ion.Next, null, Modifier.size(18.dp), tint = Color(0xFF555555))
        }
    }
    Header("My Folders")
    if (store.userLists.isNotEmpty()) ListGroup(store, store.userLists, openList)
    AddList(store)
}

@Composable
private fun QuickCard(
    title: String,
    count: Int,
    colors: kotlin.collections.List<Color>,
    icon: ImageVector,
    modifier: Modifier,
    onClick: () -> Unit,
) =
    Row(
        modifier.raised(22.dp, colors.first(), 12.dp).background(Brush.linearGradient(colors))
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(if (count == 1) "1 task" else "$count tasks", color = Gray)
        }
        Icon(icon, null, Modifier.size(28.dp), tint = Ink)
    }

@Composable
private fun ListGroup(store: Store, lists: List<Pair<String, String>>, open: (String) -> Unit) {
    var options by remember { mutableStateOf<String?>(null) }
    Group {
    lists.forEachIndexed { i, (emoji, name) ->
        if (i > 0) HorizontalDivider(Modifier.padding(start = 50.dp), color = Background)
        val custom = store.userLists.any { it.second == name }
        Row(Modifier.fillMaxWidth()
            .combinedClickable(onClick = { open(name) }, onLongClick = { if (custom) options = name })
            .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Emoji(emoji)
            Spacer(Modifier.width(12.dp))
            Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            val count = store.tasks.count { it.list == name && !it.done }
            if (count > 0) Text("$count", color = Gray)
            if (custom) Icon(Ion.More, "Folder options", Modifier.padding(start = 8.dp).clip(CircleShape)
                .clickable { options = name }.padding(4.dp).size(18.dp), tint = Gray)
        }
    }
}
    options?.let { FolderOptions(store, it, { options = null }, {}) { folder, _ -> open(folder) } }
}

@Composable
fun TaskGroup(
    store: Store,
    tasks: kotlin.collections.List<Task>,
    open: (Long) -> Unit,
    selected: Set<Long>? = null,
) {
    if (tasks.isEmpty()) {
        Text("No tasks yet", color = Gray)
        return
    }
    Group {
        tasks.sortedWith(compareBy<Task> { it.done }.thenByDescending { it.pinned }).forEach { task ->
            key(task.id) {
                SwipeRow(store, task, enabled = selected == null) {
                Row(
                    Modifier.fillMaxWidth().clickable { open(task.id) }.padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected != null) RoundCheck(task.id in selected) { open(task.id) }
                    else RoundCheck(task.done) { store.update(task.copy(done = it)) }
                    Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (task.pinned) Emoji("📌", 16.dp)
                            Text(task.title, textDecoration = if (task.done) TextDecoration.LineThrough else null,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (task.desc.isNotBlank()) {
                            Text(task.desc.replace('\n', ' '), color = Gray, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                        if (task.subtasks.isNotEmpty()) {
                            val lines = task.subtasks.split("\n")
                            Text("${lines.count { it.startsWith(CHECKED) }}/${lines.size} subtasks", color = Blue, fontSize = 12.sp)
                        }
                        if (task.repeat.isNotEmpty()) Text("↻ " + repeatLabel(task.repeat), color = Gray, fontSize = 12.sp)
                        val tags = tagList(task.tags)
                        if (tags.isNotEmpty() || task.images.isNotEmpty()) {
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                tags.forEach { Icon(Ion.Tag, it, Modifier.size(15.dp), tint = tagColor(it)) }
                                if (task.images.isNotEmpty()) Icon(Ion.Picture, "Has picture", Modifier.size(15.dp), tint = Gray)
                            }
                        }
                    }
                    UrgencyBadge(task)
                }
                }
            }
        }
    }
}

fun noteDate(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun NoteGrid(notes: kotlin.collections.List<Note>, columns: Int, cardHeight: Int, selected: List<Long>, stripe: (Note) -> Color?, toggle: (Note) -> Unit, hold: (Note) -> Unit, open: (Long) -> Unit) {
    notes.chunked(columns).forEach { pair ->
        Row(Modifier.fillMaxWidth(pair.size / columns.toFloat()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            pair.forEach { note ->
                Column(Modifier.weight(1f).combinedClickable(onClick = { if (selected.isEmpty()) open(note.id) else toggle(note) }, onLongClick = { hold(note) }),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(
                        Modifier.fillMaxWidth().height(cardHeight.dp).clip(RoundedCornerShape(16.dp))
                            .background(noteCardColor(note)).then(stripe(note)?.let { c -> Modifier.drawBehind { drawRect(c, size = androidx.compose.ui.geometry.Size(size.width, 6.dp.toPx())) } } ?: Modifier).border(2.dp, if (note.id in selected) Blue else Color.Transparent, RoundedCornerShape(16.dp)).padding(14.dp),
                    ) {
                        pictures(note.images).firstOrNull()?.let { picture ->
                            val context = LocalContext.current
                            val bitmap = remember(picture.file) {
                                BitmapFactory.decodeFile(Images.file(context, picture.file).path,
                                    BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
                            }
                            if (bitmap != null) {
                                Image(bitmap, null, Modifier.fillMaxWidth().height(80.dp).padding(bottom = 6.dp)
                                    .clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                            }
                        }
                        note.body.split("\n").take(8).forEach {
                            Text(it, fontSize = 14.sp, color = if (it.startsWith(CHECKED)) Gray else Color.Unspecified,
                                textDecoration = if (it.startsWith(CHECKED)) TextDecoration.LineThrough else null,
                                maxLines = if (isChecklist(note.body)) 1 else 8, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text(note.title.ifBlank { "Text note" }, Modifier.padding(top = 8.dp), fontFamily = DotFont,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(noteDate(note.updated), color = Gray, fontSize = 13.sp)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Notes(store: Store, search: () -> Unit, open: (Long) -> Unit) {
    var selected by remember { mutableStateOf(listOf<Long>()) }
    var moving by remember { mutableStateOf(false) }
    fun toggle(note: Note) { selected = if (note.id in selected) selected - note.id else selected + note.id }
    val count = store.notes.size
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Title("All notes")
            Text(if (count == 1) "1 note" else "$count notes", color = Gray)
        }
        TextButton(onClick = { store.toggleNoteRows() }) { Text(if (store.noteRows) "Grid" else "List") }
        IconButton(onClick = search) { Icon(Ion.Search, "Search") }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Card).dotGrid().padding(20.dp),
    ) {
        Text("Recent Notes • Overview", color = Ink, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Emoji("🗒️", 28.dp)
            Text(if (count == 1) " 1 Note Saved" else " $count Notes Saved",
                color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        store.notes.maxOfOrNull { it.updated }?.let {
            Text("Last updated ${noteDate(it)}", color = Ink, fontSize = 13.sp)
        }
    }
    FolderBar(store)
    val sorted = store.notes.filter { if (store.noteFilter == 0L) visibleNote(store, it) else it.folder == store.noteFilter }.sortedWith(compareBy<Note>({ if (it.pinned > 0) 0 else 1 }, { it.pinned }).thenByDescending { it.updated })
    if (selected.isNotEmpty()) {
        val margin = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.roundToPx() }
        androidx.compose.ui.window.Popup(
            popupPositionProvider = object : androidx.compose.ui.window.PopupPositionProvider {
                override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                    layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize) =
                    androidx.compose.ui.unit.IntOffset((windowSize.width - popupContentSize.width) / 2, windowSize.height - popupContentSize.height - margin)
            },
            properties = androidx.compose.ui.window.PopupProperties(focusable = false),
        ) {
        Column(Modifier.width(330.dp).clip(RoundedCornerShape(20.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${selected.size} selected".uppercase(), fontFamily = DotFont, fontSize = 20.sp)
            ChipRow {
                Chip("Select all", false) { selected = sorted.map { it.id } }
                Chip("Deselect all", false) { selected = emptyList() }
            }
            ChipRow {
                val picked = sorted.filter { it.id in selected }
                val allPinned = picked.all { it.pinned > 0 }
                Chip(if (allPinned) "Unpin" else "Pin", false) {
                    val base = System.currentTimeMillis()
                    selected.mapNotNull { id -> picked.firstOrNull { it.id == id } }.forEachIndexed { i, note ->
                        store.putNote(note.copy(pinned = if (allPinned) 0 else base + i))
                    }
                    selected = emptyList()
                }
                Chip("Move", false) { moving = true }
                Chip("Delete", false) { selected.forEach { store.deleteNote(it) }; selected = emptyList() }
            }
        }
        }
    }
    if (moving) FolderPicker(store, { moving = false }) { folder -> store.moveNotes(selected, folder); selected = emptyList(); moving = false }
    if (!store.noteRows) {
        NoteGrid(sorted, store.noteColumns, store.noteHeight, selected, { n -> store.noteFolders.firstOrNull { it.id == n.folder }?.let { Color(it.color) } }, { toggle(it) }, { if (selected.isEmpty()) selected = listOf(it.id) else toggle(it) }, open)
    } else if (sorted.isNotEmpty()) {
        Group {
            sorted.forEach { note ->
                Column(Modifier.fillMaxWidth().background(if (note.id in selected) Raised else Color.Transparent)
                    .combinedClickable(onClick = { if (selected.isEmpty()) open(note.id) else toggle(note) },
                        onLongClick = { if (selected.isEmpty()) selected = listOf(note.id) else toggle(note) })
                    .padding(16.dp)) {
                    Text(note.title.ifBlank { "Text note" }, fontFamily = DotFont, fontSize = 18.sp, maxLines = 1)
                    Text(noteDate(note.updated) + "  " + note.tags.ifBlank { note.body.replace('\n', ' ') }, color = Gray, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun CalendarScreen(
    store: Store,
    selected: Long,
    select: (Long) -> Unit,
    tag: String?,
    pickTag: (String?) -> Unit,
    open: (Long) -> Unit,
) {
    val today = LocalDate.now()
    val chosenDate = LocalDate.ofEpochDay(selected)
    val month = YearMonth.from(chosenDate)
    fun show(target: YearMonth) =
        select((if (target == YearMonth.from(today)) today else target.atDay(1)).toEpochDay())
    val dated = store.tasks
        .filter { it.due != null && it.list != WONT_DO && (tag == null || tag in tagList(it.tags)) }
        .groupBy { it.due!! }
    // Always six full weeks, so the card never changes height.
    var weekly by rememberSaveable { mutableStateOf(false) }
    val first = if (weekly) chosenDate else month.atDay(1)
    val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
    val weeks = if (weekly) 1 else 6
    val context = LocalContext.current
    val events = remember(start, weeks, store.showDeviceCalendar) {
        if (store.showDeviceCalendar) deviceEvents(context, start.toEpochDay(), start.toEpochDay() + weeks * 7 - 1)
        else emptyList()
    }.groupBy { it.day }

    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.weight(1f)) { Title("Calendar") }
        if (chosenDate != today) TextButton(onClick = { select(today.toEpochDay()) }) { Text("Today") }
        TagFilter(store, tag, pickTag)
    }
    ChipRow {
        Chip("Month", !weekly) { weekly = false }
        Chip("Week", weekly) { weekly = true }
    }
    Group {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.padding(start = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)),
                    Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                listOf(Triple(Ion.Prev, "Previous month", -1L), Triple(Ion.Next, "Next month", 1L)).forEach { (icon, label, step) ->
                    Box(
                        Modifier.padding(start = 8.dp).size(34.dp).clip(CircleShape).background(Background)
                            .clickable {
                                if (weekly) select(chosenDate.plusWeeks(step).toEpochDay()) else show(month.plusMonths(step))
                            },
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, label, Modifier.size(16.dp), tint = Blue) }
                }
            }
            Row {
                listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN").forEach {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(it, color = Gray, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            for (week in 0 until weeks) {
                Row {
                    for (weekday in 0 until 7) {
                        val date = start.plusDays((week * 7 + weekday).toLong())
                        val epoch = date.toEpochDay()
                        val chosen = epoch == selected
                        val inMonth = YearMonth.from(date) == month
                        Column(
                            Modifier.weight(1f).height(46.dp).clickable { select(epoch) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Box(
                                Modifier.size(34.dp).clip(CircleShape).background(
                                    Color.Transparent).border(1.5.dp, if (chosen) Blue else Color.Transparent, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${date.dayOfMonth}", fontSize = 15.sp,
                                    fontWeight = if (chosen || date == today) FontWeight.Bold else FontWeight.Normal,
                                    color = when {
                                        chosen -> Ink
                                        date == today -> Pink
                                        inMonth -> Ink
                                        else -> Color(0xFF555555)
                                    })
                            }
                            val hasTask = dated[epoch]?.any { !it.done } == true || epoch in events
                            Box(Modifier.size(5.dp).background(if (hasTask) Pink else Color.Transparent, CircleShape))
                        }
                    }
                }
            }
        }
    }
    if (weekly) {
        for (n in 0..6) {
            val day = start.toEpochDay() + n
            if (day in dated || day in events) {
                Header(dueLabel(day))
                EventList(events[day].orEmpty())
                if (day in dated) TaskGroup(store, dated.getValue(day), open)
            }
        }
    } else {
        Header(dueLabel(selected))
        EventList(events[selected].orEmpty())
        TaskGroup(store, dated[selected].orEmpty(), open)
    }
}

@Composable
private fun SearchScreen(store: Store, openTask: (Long) -> Unit, openNote: (Long) -> Unit, openVault: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    var vaultKey by remember { mutableStateOf<javax.crypto.SecretKey?>(null) }
    // The secret code only shows a button once it is typed in full; nothing is saved or suggested.
    LaunchedEffect(query) {
        vaultKey = null
        if (query.length >= 4 && Vault.exists(context)) {
            kotlinx.coroutines.delay(300)
            vaultKey = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Vault.verify(context, query) }
        }
    }
    Title("Search")
    val speak = rememberVoiceInput { query = it }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
        placeholder = { Text("Tasks and notes") },
        trailingIcon = { TextButton(onClick = speak) { Text("🎙") } })
    vaultKey?.let { found -> Chip("Locked notes", true) { query = ""; Vault.open(context, found); openVault() } }
    if (query.isNotBlank()) {
        TaskGroup(store, store.tasks.filter {
            (it.title + "\n" + it.tags + "\n" + it.desc + "\n" + withoutTimes(it.subtasks) + "\n" + it.files)
                .contains(query, ignoreCase = true)
        }, openTask)
        NoteGrid(store.notes.filter { visibleNote(store, it) && (it.title + "\n" + it.body + "\n" + it.tags).contains(query, ignoreCase = true) },
            store.noteColumns, store.noteHeight, emptyList(), { store.noteFolders.firstOrNull { f -> f.id == it.folder }?.let { f -> Color(f.color) } }, {}, {}, openNote)
    }
}

fun isChecklist(text: String) = text.startsWith(OPEN) || text.startsWith(CHECKED)

@Composable
fun plainField() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
)

/** Each line of [text] is one item, prefixed with OPEN or CHECKED. */
@Composable
fun Checklist(text: String, remindable: Boolean = false, onChange: (String) -> Unit) {
    val lines = if (text.isEmpty()) emptyList() else text.split("\n")
    var focusLine by remember { mutableStateOf(-1) }
    fun replace(change: MutableList<String>.() -> Unit) = onChange(lines.toMutableList().apply(change).joinToString("\n"))
    fun insert(at: Int) {
        replace { add(at, OPEN) }
        focusLine = at
    }

    lines.forEachIndexed { i, line ->
        val checked = line.startsWith(CHECKED)
        val prefix = if (checked) CHECKED else OPEN
        val rest = line.removePrefix(CHECKED).removePrefix(OPEN)
        val content = rest.substringBefore(AT)
        val at = rest.substringAfter(AT, "").toLongOrNull()
        val suffix = if (at == null) "" else AT + at
        val ask = rememberReminderPicker { time ->
            replace { set(i, prefix + content + (if (time == null) "" else AT + time)) }
        }
        val focus = remember { FocusRequester() }
        LaunchedEffect(focusLine) {
            if (focusLine == i) {
                focus.requestFocus()
                focusLine = -1
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundCheck(checked) { on -> replace { set(i, (if (on) CHECKED else OPEN) + rest) } }
            BasicTextField(
                value = content,
                onValueChange = { value -> replace { set(i, prefix + value.replace("\n", " ") + suffix) } },
                modifier = Modifier.weight(1f).focusRequester(focus),
                singleLine = true,
               textStyle = TextStyle(fontFamily = AppFont, fontSize = 16.sp, color = if (checked) Gray else Ink,
                    textDecoration = if (checked) TextDecoration.LineThrough else null),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { insert(i + 1) }),
            )
            if (remindable) {
                TextButton(onClick = { ask(at) }) {
                    if (at == null) Icon(Ion.Alarm, "Reminder", Modifier.size(18.dp), tint = Gray)
                    else Text(timeLabel(at), fontSize = 12.sp)
                }
            }
            IconButton(onClick = { replace { removeAt(i) } }) { Icon(Ion.Close, "Remove", tint = Gray) }
        }
    }
    TextButton(onClick = { insert(lines.size) }) { Text("+ Add item") }
}

@Composable
fun DueDialog(current: Long?, dismiss: () -> Unit, pick: (Long?) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = current?.let { it * 86_400_000L })
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            TextButton(onClick = { pick(state.selectedDateMillis?.let { it / 86_400_000L }) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = { pick(null) }) { Text("No date") } },
    ) { DatePicker(state) }
}

@Composable
private fun MoveSheet(store: Store, current: String, dismiss: () -> Unit, pick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

    GlassSheet(dismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Move to", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.size(32.dp).clip(CircleShape).background(Raised).clickable(onClick = dismiss),
                contentAlignment = Alignment.Center) { Icon(Ion.Close, "Close", Modifier.size(14.dp), tint = Gray) }
        }
        SheetField(query, { query = it }, "Search", Ion.Search)
        Group {
            val matches = store.allLists.filter { it.second.contains(query, ignoreCase = true) }
            matches.forEachIndexed { i, (emoji, name) ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 52.dp), color = Background)
                Row(Modifier.fillMaxWidth().background(if (name == current) Color(0x22E31B23) else Color.Transparent)
                    .clickable { pick(name) }.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Emoji(emoji)
                    Spacer(Modifier.width(14.dp))
                    Text(name, Modifier.weight(1f))
                    if (name == current) Icon(Ion.Check, "Selected", Modifier.size(20.dp), tint = Blue)
                }
            }
            TextButton(onClick = { creating = true }, Modifier.padding(8.dp)) { Text("+ Add Folder") }
        }
    }
    if (creating) NewListDialog(store) { creating = false }
}

@Composable
private fun QuickAdd(
    store: Store,
    initial: String,
    startList: String,
    startDue: Long?,
    dismiss: () -> Unit,
    added: (Long, Boolean) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(initial) }
    var smart by rememberSaveable { mutableStateOf(true) }
    var list by rememberSaveable { mutableStateOf(startList) }
    var due by rememberSaveable { mutableStateOf(startDue) }
    var quadrant by rememberSaveable { mutableStateOf(0) }
    var pickDate by remember { mutableStateOf(false) }
    var pickList by remember { mutableStateOf(false) }
    var images by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var tagName by rememberSaveable { mutableStateOf("") }
    var tagging by remember { mutableStateOf(false) }
    var remindAt by rememberSaveable { mutableStateOf<Long?>(null) }
    val askReminder = rememberReminderPicker { remindAt = it }
    val pickImage = rememberImagePicker { images = addPicture(images, it) }
    val focus = remember { FocusRequester() }
    val speak = rememberVoiceInput { title = if (title.isBlank()) it else "$title $it" }
    val notifications = rememberNotificationPermission()
    val parsed = if (smart) parseQuickAdd(title, LocalDate.now()) else Parsed(title.trim())
    val found = listOfNotNull(
        parsed.due?.let { dueLabel(it.toEpochDay()) },
        parsed.time?.toString(),
        parsed.repeat.takeIf { it.isNotEmpty() }?.let { repeatLabel(it) },
        parsed.quadrant.takeIf { it > 0 }?.let { "!$it" },
    ) + parsed.tags.map { "#$it" }

    fun submit(expand: Boolean) {
        if (parsed.title.isBlank()) return
        val day = parsed.due ?: due?.let { LocalDate.ofEpochDay(it) }
        val remind = parsed.time?.let {
            (day ?: LocalDate.now()).atTime(it).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } ?: remindAt
        fun create() {
            val id = store.addTask(parsed.title, list, day, if (parsed.quadrant > 0) parsed.quadrant else quadrant)
            store.tasks.firstOrNull { it.id == id }?.let {
                store.update(it.copy(images = images, desc = desc.trim(), remind = remind, repeat = parsed.repeat,
                    tags = (parsed.tags + listOfNotNull(tagName.ifBlank { null })).joinToString(" ")))
            }
            added(id, expand)
        }
        if (remind != null) notifications { create() } else create()
    }

    @Composable
    fun OutlinePill(click: () -> Unit, content: @Composable RowScope.() -> Unit) = Row(
        Modifier.clip(CircleShape).border(1.dp, Color(0xFF555555), CircleShape).clickable(onClick = click)
            .padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, content = content)

    ModalBottomSheet(onDismissRequest = dismiss, containerColor = Card, dragHandle = null) {
        Column(Modifier.padding(16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("What would you like to do?", Modifier.padding(start = 16.dp), color = Gray, fontSize = 13.sp)
                    TextField(title, { title = it }, Modifier.fillMaxWidth().focusRequester(focus), colors = plainField(),
                        textStyle = androidx.compose.material3.LocalTextStyle.current.copy(fontFamily = DotFont, fontSize = 22.sp))
                }
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Raised)
                    .clickable(enabled = title.isNotBlank()) { submit(true) }, Alignment.Center) {
                    Icon(LedIcon.Expand, "Full screen", Modifier.size(24.dp), tint = Ink)
                }
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
            Column {
                Text("Description", Modifier.padding(start = 16.dp), color = Gray, fontSize = 13.sp)
                TextField(desc, { desc = it }, Modifier.fillMaxWidth(), colors = plainField(), maxLines = 3)
            }
            if (found.isNotEmpty()) {
                Text("Detected: " + found.joinToString(" · ") + "  ✕", Modifier.clickable { smart = false }
                    .padding(start = 16.dp), color = Blue, fontSize = 13.sp)
            }
            Row(Modifier.clickable { pickList = true }.padding(start = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(list + pictures(images).size.let { if (it > 0) " • $it image" else "" }, color = Gray)
                Icon(Ion.Down, null, tint = Gray)
            }
            Box(Modifier.padding(start = 4.dp)) {
                OutlinePill({ tagging = true }) {
                    Icon(Ion.Tag, null, Modifier.size(18.dp), tint = Ink)
                    Text("  Tag: " + (tagName.ifBlank { parsed.tags.firstOrNull() } ?: "none"), fontSize = 14.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    OutlinePill({ pickDate = true }) {
                        Icon(LedIcon.Calendar, null, Modifier.size(20.dp), tint = Ink)
                        Text("  " + (due?.let { dueLabel(it) } ?: "Date"), fontSize = 14.sp, maxLines = 1)
                    }
                    FlagButton(quadrant) { quadrant = it }
                    IconButton(onClick = { pickList = true }) { Icon(LedIcon.Lists, "Move", Modifier.size(24.dp), tint = Gray) }
                    IconButton(onClick = speak) { Icon(LedIcon.Mic, "Voice", Modifier.size(24.dp), tint = Gray) }
                    OutlinePill({ askReminder(remindAt) }) {
                        Icon(LedIcon.Bell, null, Modifier.size(20.dp), tint = Ink)
                        Text("  " + (remindAt?.let { timeLabel(it) } ?: "Remind"), fontSize = 14.sp, maxLines = 1)
                    }
                }
                Box(Modifier.padding(start = 8.dp).size(52.dp).clip(CircleShape).background(Blue).clickable { submit(false) },
                    contentAlignment = Alignment.Center) { Icon(Ion.Add, "Add task", tint = Color.White) }
            }
        }
    }
    if (tagging) AlertDialog(
        onDismissRequest = { tagging = false },
        confirmButton = { TextButton(onClick = { tagging = false }) { Text("OK") } },
        title = { Text("Tag") },
        text = { OutlinedTextField(tagName, { tagName = it.filter { c -> !c.isWhitespace() } }, singleLine = true, label = { Text("Tag name") }) },
    )
    if (pickDate) DueDialog(due, { pickDate = false }) { due = it; pickDate = false }
    if (pickList) MoveSheet(store, list, { pickList = false }) { list = it; pickList = false }
}

@Composable
private fun ActionTile(label: String, icon: ImageVector, color: Color, onClick: () -> Unit) =
    Column(Modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(color.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = color) }
        Text(label, Modifier.padding(top = 6.dp), fontSize = 13.sp)
    }

@Composable
private fun TaskDetail(
    store: Store,
    task: Task,
    close: () -> Unit,
    openTask: (Long) -> Unit,
    openNote: (Long) -> Unit,
) {
    var title by rememberSaveable(task.id) { mutableStateOf(task.title) }
    var pickDate by remember { mutableStateOf(false) }
    var pickList by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var tagging by remember { mutableStateOf(false) }
    var mentioning by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var desc by rememberSaveable(task.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(task.desc, TextRange(task.desc.length)))
    }
    val pickImage = rememberImagePicker { store.update(task.copy(images = addPicture(task.images, it))) }
    val mentioned = mentionables(store, task.id).filter { it.id in linkIds(task.links) }.map { it.id to it.name }
    fun link(id: Long) = store.update(
        (store.tasks.firstOrNull { it.id == task.id } ?: task).let {
            it.copy(links = (linkIds(it.links) + id).distinct().joinToString(","))
        },
    )
    BackHandler(onBack = close)
    val askReminder = rememberReminderPicker { store.update(task.copy(remind = it)) }

    var pickStart by remember { mutableStateOf(false) }
    var repeating by remember { mutableStateOf(false) }
    fun current() = store.tasks.firstOrNull { it.id == task.id } ?: task
    val pickFile = rememberFilePicker { stored, shown ->
        store.update(current().copy(files = addFile(current().files, stored, shown)))
    }
    val record = rememberRecorder { stored, shown ->
        store.update(current().copy(files = addFile(current().files, stored, shown)))
    }
    val pickPlace = rememberPlacePicker { store.update(current().copy(place = it)) }

    fun addSubtask() = store.update(task.copy(
        subtasks = if (task.subtasks.isEmpty()) OPEN else task.subtasks + "\n" + OPEN))

    Column(Modifier.fillMaxSize().background(Background).systemBarsPadding().imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Ion.Back, "Back") }
            TextButton(onClick = { pickList = true }) {
                Text(task.list, color = Ink, fontWeight = FontWeight.SemiBold)
                Icon(Ion.Down, null, tint = Gray)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { tagging = true }) {
                Icon(Ion.Tag, "Tags", Modifier.size(22.dp),
                    tint = tagList(task.tags).firstOrNull()?.let { tagColor(it) } ?: Gray)
            }
            FlagButton(task.quadrant) { store.update(task.copy(quadrant = it)) }
            IconButton(onClick = { menu = true }) { Icon(Ion.More, "More") }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Group {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundCheck(task.done) { store.update(task.copy(done = it)) }
                    Text(task.due?.let { dueLabel(it) } ?: "Date", Modifier.weight(1f).clickable { pickDate = true }
                        .padding(vertical = 14.dp), color = if (task.due != null) Blue else Gray)
                }
                TextButton(onClick = { askReminder(task.remind) }, Modifier.padding(start = 8.dp)) {
                    Icon(Ion.Alarm, null, Modifier.size(18.dp))
                    Text("  " + (task.remind?.let { timeLabel(it) } ?: "Add reminder"))
                }
                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                    ChipRow {
                        Chip(if (task.repeat.isEmpty()) "Repeat" else "↻ " + repeatLabel(task.repeat),
                            task.repeat.isNotEmpty()) { repeating = true }
                        Chip(task.start?.let { "Starts " + dueLabel(it) } ?: "Start date", task.start != null) { pickStart = true }
                        Chip(if (task.place.isEmpty()) "Remind here" else "Location set ✕", task.place.isNotEmpty()) {
                            if (task.place.isEmpty()) pickPlace() else store.update(task.copy(place = ""))
                        }
                        Chip("Attach", false) { pickFile() }
                        Chip("Record", false) { record() }
                    }
                }
                TextField(title, {
                    title = it
                    if (it.isNotBlank()) store.update(task.copy(title = it))
                }, Modifier.fillMaxWidth(), colors = plainField(),
                    textStyle = TextStyle(fontFamily = AppFont, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    placeholder = { Text("What would you like to do?") })
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Background)
                TextField(desc, { desc = it; store.update(task.copy(desc = it.text)) }, Modifier.fillMaxWidth(),
                    colors = plainField(), placeholder = { Text("Add note or description… (@ to mention)", color = Gray) })
                mentionQuery(desc)?.let { (start, query) ->
                    MentionSuggestions(mentionables(store, task.id), query) { mention ->
                        desc = insertMention(desc, start, mention)
                        store.update(task.copy(desc = desc.text, links = (linkIds(task.links) + mention.id).distinct().joinToString(",")))
                    }
                }
                if (tagList(task.tags).isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().clickable { tagging = true }.padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        tagList(task.tags).forEach {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Ion.Tag, null, Modifier.size(16.dp), tint = tagColor(it))
                                Text(" $it", fontSize = 13.sp, color = Gray)
                            }
                        }
                    }
                }
                MentionChips(mentioned, { id -> if (store.tasks.any { it.id == id }) openTask(id) else openNote(id) }) { id ->
                    store.update(task.copy(links = (linkIds(task.links) - id).joinToString(",")))
                }
                Pictures(task.images) { store.update(task.copy(images = it)) }
                Attachments(task.files) { store.update(task.copy(files = it)) }
                if (task.subtasks.isNotEmpty()) {
                    Checklist(task.subtasks, remindable = true) { store.update(task.copy(subtasks = it)) }
                }
            }
        }

        Row(Modifier.shadow(6.dp, CircleShape).background(Card, CircleShape).padding(horizontal = 8.dp)) {
            IconButton(onClick = { tagging = true }) { Icon(Ion.Tag, "Tags", tint = Gray) }
            IconButton(onClick = pickImage) { Icon(Ion.Picture, "Add image", tint = Gray) }
            IconButton(onClick = { mentioning = true }) { Icon(Ion.At, "Mention note", tint = Gray) }
            IconButton(onClick = ::addSubtask) { Icon(Ion.Lists, "Add subtask", tint = Gray) }
        }
    }

    if (tagging) TagDialog(store, task.tags, { store.update(task.copy(tags = it)) }) { tagging = false }
    if (mentioning) {
        MentionSheet(mentionables(store, task.id), { mentioning = false }) {
            link(it.id)
            mentioning = false
        }
    }
    if (sharing) {
        ShareDialog(Document(task.title, listOf(task.desc, withoutTimes(task.subtasks)).filter { it.isNotBlank() }
            .joinToString("\n"), task.images)) { sharing = false }
    }
    if (pickDate) DueDialog(task.due, { pickDate = false }) { store.update(task.copy(due = it)); pickDate = false }
    if (pickList) MoveSheet(store, task.list, { pickList = false }) { store.update(task.copy(list = it)); pickList = false }
    if (pickStart) DueDialog(task.start, { pickStart = false }) { store.update(task.copy(start = it)); pickStart = false }
    if (repeating) {
        val day = task.due?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
        fun set(rule: String) {
            // A repeating task needs a date to count from.
            store.update(task.copy(repeat = rule, due = task.due ?: if (rule.isEmpty()) null else day.toEpochDay()))
            repeating = false
        }
        var every by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { repeating = false },
            title = { Text("Repeat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(every, { every = it.filter(Char::isDigit).take(3) }, singleLine = true,
                        label = { Text("Every") },
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                    val n = every.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    ChipRow {
                        listOf("d" to "Days", "w" to "Weeks", "m" to "Months", "y" to "Years").forEach { (unit, label) ->
                            Chip(label, task.repeat.startsWith("$unit:")) { set(repeatRule(unit, n, day)) }
                        }
                        Chip("Weekdays", task.repeat.startsWith("wd:")) { set(repeatRule("wd", 1, day)) }
                        Chip("No repeat", task.repeat.isEmpty()) { set("") }
                    }
                    Text("The next one is created when you complete this one.", color = Gray, fontSize = 13.sp)
                }
            },
            confirmButton = { TextButton(onClick = { repeating = false }) { Text("Close") } },
        )
    }
    if (menu) {
        ModalBottomSheet(onDismissRequest = { menu = false }, containerColor = Background) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ActionTile(if (task.pinned) "Unpin" else "Pin", Ion.Pin, Color(0xFFF59E0B)) {
                        store.update(task.copy(pinned = !task.pinned)); menu = false
                    }
                    ActionTile("Share", Ion.Share, Color(0xFF10B981)) { sharing = true; menu = false }
                    ActionTile("Won't Do", Ion.Close, Color(0xFF6366F1)) {
                        store.update(task.copy(list = WONT_DO)); menu = false; close()
                    }
                    ActionTile("Delete", Ion.Trash, Red) { menu = false; close(); store.delete(task) }
                }
                Group {
                    Row2("Add Subtask", "Break it into smaller steps") { addSubtask(); menu = false }
                    Row2("Convert to Note", "Move this task to Notes") {
                        val id = store.newId()
                        store.putNote(Note(id, task.title, listOf(task.desc, withoutTimes(task.subtasks)).filter { it.isNotBlank() }
                            .joinToString("\n"), tags = task.tags, images = task.images))
                        store.remove(task)
                        openNote(id)
                    }
                    Row2("Tags", "Label this task") { tagging = true; menu = false }
                }
            }
        }
    }
}

private val quadrants = listOf(
    "No flag" to Color(0xFF8E8E93),
    "Urgent & important" to Color(0xFFE5484D),
    "Important, not urgent" to Color(0xFFF59E0B),
    "Urgent, not important" to Color(0xFF0A7AFF),
    "Neither" to Color(0xFF10B981),
)

@Composable
private fun FlagButton(quadrant: Int, pick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(LedIcon.Flag, "Flag", Modifier.size(24.dp), tint = quadrants[quadrant].second) }
        DropdownMenu(open, { open = false }) {
            quadrants.forEachIndexed { i, (label, color) ->
                DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(LedIcon.Flag, null, Modifier.size(20.dp), tint = color) },
                    onClick = { pick(i); open = false })
            }
        }
    }
}

@Composable
fun Matrix(store: Store, tasks: kotlin.collections.List<Task>, open: (Long) -> Unit) {
    listOf(1, 2, 3, 4).chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { q ->
                Column(
                    Modifier.weight(1f).heightIn(min = 180.dp).clip(RoundedCornerShape(16.dp))
                        .background(Card).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(quadrants[q].first, color = quadrants[q].second, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    tasks.filter { it.quadrant == q && !it.done }.forEach { task ->
                        Text(task.title, Modifier.fillMaxWidth().clickable { open(task.id) },
                            maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                    }
                }
            }
        }
    }
    Header("Unsorted & done")
    TaskGroup(store, tasks.filter { it.quadrant == 0 || it.done }, open)
}

@Composable
private fun AddList(store: Store) {
    var creating by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().dashed()) {
        Row(Modifier.fillMaxWidth().clickable { creating = true }.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Ion.Add, null, Modifier.size(22.dp), tint = Blue)
            Text("New folder", Modifier.padding(start = 12.dp), color = Blue, fontWeight = FontWeight.SemiBold)
        }
    }
    if (creating) NewListDialog(store) { creating = false }
}

@Composable
private fun NewListDialog(store: Store, dismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var emoji by rememberSaveable { mutableStateOf("📋") }
    var picking by remember { mutableStateOf(false) }
    fun create() {
        if (name.isBlank()) return
        store.addList(name.trim(), emoji)
        dismiss()
    }
    Dialog(onDismissRequest = dismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Card).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("New Folder", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(Background).clickable { picking = true },
                contentAlignment = Alignment.Center,
            ) { Emoji(emoji, 48.dp) }
            Text("Tap to change emoji", color = Gray, fontSize = 12.sp)
            TextField(
                name, { name = it }, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)), singleLine = true,
                placeholder = { Text("Folder name") },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Background, unfocusedContainerColor = Background,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { create() }),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = dismiss, Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Background, contentColor = Ink),
                ) { Text("Cancel") }
                Button(onClick = { create() }, Modifier.weight(1f), enabled = name.isNotBlank()) { Text("Create") }
            }
        }
    }
    if (picking) EmojiDialog({ picking = false }) { emoji = it; picking = false }
}

@Composable
private fun RoundCheck(checked: Boolean, change: (Boolean) -> Unit) =
    Box(Modifier.size(44.dp).clip(CircleShape).clickable { change(!checked) }, contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(22.dp).clip(CircleShape).background(if (checked) Blue else Color.Transparent)
                .border(1.5.dp, if (checked) Blue else Color(0xFF555555), CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (checked) Icon(Ion.Check, "Done", Modifier.size(16.dp), tint = Color.White) }
    }

fun withoutTimes(text: String) = text.split("\n").joinToString("\n") { it.substringBefore(AT) }

private fun timeLabel(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH))

private fun showDateTime(context: Context, current: Long?, pick: (Long?) -> Unit) {
    val start = current?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime() }
        ?: LocalDateTime.now().plusHours(1)
    val dialog = android.app.DatePickerDialog(context, { _, year, month, day ->
        android.app.TimePickerDialog(context, { _, hour, minute ->
            pick(LocalDateTime.of(year, month + 1, day, hour, minute)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        }, start.hour, start.minute, true).show()
    }, start.year, start.monthValue - 1, start.dayOfMonth)
    if (current != null) {
        dialog.setButton(android.content.DialogInterface.BUTTON_NEUTRAL, "Remove") { _, _ -> pick(null) }
    }
    dialog.show()
}

/** Returns a function that asks for notification permission if needed, then for date and time. */
@Composable
private fun rememberReminderPicker(pick: (Long?) -> Unit): (Long?) -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(pick)
    var pending by remember { mutableStateOf<Long?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        showDateTime(context, pending) { latest(it) }
    }
    return { current ->
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pending = current
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            showDateTime(context, current) { latest(it) }
        }
    }
}

/** Due date or urgency, coloured by the task's Eisenhower quadrant. */
@Composable
private fun UrgencyBadge(task: Task) {
    val due = task.due
    if (due == null && task.quadrant == 0) return
    val late = !task.done && due != null && due < LocalDate.now().toEpochDay()
    val color = if (task.quadrant == 0) Color(0xFF3A3A3A) else quadrants[task.quadrant].second
    val text = due?.let { dueLabel(it) } ?: listOf("", "DO", "PLAN", "DELEGATE", "DROP")[task.quadrant]
    Text((if (late) "! " else "") + text.uppercase(),
        Modifier.background(color, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        color = if (task.quadrant == 2 || task.quadrant == 4) Color.Black else Color.White,
        fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}
