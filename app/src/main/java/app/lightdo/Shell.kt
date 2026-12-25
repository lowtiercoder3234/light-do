package app.lightdo

import android.content.Context
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

class Dest(val id: String, val label: String, val icon: ImageVector)

/** Which destinations sit in the bottom bar, and in what order. Saved on the phone. */
object NavPrefs {
    val all = listOf(
        Dest("Home", "Home", LedIcon.Home), Dest("Folders", "Folders", LedIcon.Lists),
        Dest("Notes", "Notes", LedIcon.Notes), Dest("Calendar", "Calendar", LedIcon.Calendar),
        Dest("Search", "Search", LedIcon.Search), Dest("Habits", "Habits", LedIcon.Check),
        Dest("Focus", "Focus", LedIcon.Timer), Dest("Countdown", "Countdown", LedIcon.Calendar),
    )
    val items = mutableStateListOf<String>()
    private var loaded = false

    fun reload(context: Context) { loaded = false; items.clear(); load(context) }

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val saved = context.getSharedPreferences("nav", Context.MODE_PRIVATE).getString("items", null)
            ?.split(",")?.filter { id -> all.any { it.id == id } }
        items.addAll(if (saved.isNullOrEmpty()) listOf("Home", "Folders", "Notes", "Calendar", "Search") else saved)
    }

    fun save(context: Context) {
        context.getSharedPreferences("nav", Context.MODE_PRIVATE).edit().putString("items", items.joinToString(",")).apply()
    }
}

object ProfilePrefs {
    var name by mutableStateOf("")
    var avatar by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    private var loaded = false
    private fun file(context: Context) = java.io.File(java.io.File(context.filesDir, "profile"), "avatar.jpg")
    fun reload(context: Context) { loaded = false; load(context) }
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        name = context.getSharedPreferences("profile", Context.MODE_PRIVATE).getString("name", "") ?: ""
        avatar = file(context).takeIf { it.exists() }?.let { android.graphics.BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
    }
    fun setAvatar(context: Context, uri: android.net.Uri) {
        val source = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return
        val scale = 512f / maxOf(source.width, source.height)
        val bitmap = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(source, (source.width * scale).toInt(), (source.height * scale).toInt(), true) else source
        file(context).also { it.parentFile?.mkdirs() }.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        avatar = bitmap.asImageBitmap()
    }
    fun set(context: Context, value: String) {
        name = value
        context.getSharedPreferences("profile", Context.MODE_PRIVATE).edit().putString("name", value).apply()
    }
    val display get() = name.ifBlank { "You" }
}

@Composable
private fun Avatar(size: Dp, click: (() -> Unit)? = null) = Box(
    Modifier.size(size).clip(CircleShape).border(1.5.dp, Blue, CircleShape).then(if (click != null) Modifier.clickable(onClick = click) else Modifier),
    Alignment.Center,
) {
    val picture = ProfilePrefs.avatar
    if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Text(ProfilePrefs.display.take(1).uppercase(), fontFamily = DotFont, fontSize = (size.value * 0.5f).sp)
}

@Composable
fun SideBar(open: (String) -> Unit) {
    ProfilePrefs.load(LocalContext.current)
    ModalDrawerSheet(Modifier.width((LocalConfiguration.current.screenWidthDp / 2).dp), drawerContainerColor = Card, drawerContentColor = Ink) {
        Column(Modifier.statusBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, Line, RoundedCornerShape(18.dp))
                .clickable { open("Profile") }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(52.dp)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(ProfilePrefs.display.uppercase(), fontFamily = DotFont, fontSize = 20.sp, maxLines = 1)
                    Text("View profile", color = Gray, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            listOf(Dest("Habits", "Habits", LedIcon.Check), Dest("Focus", "Focus", LedIcon.Timer),
                Dest("Countdown", "Countdown", LedIcon.Calendar), Dest("Trash", "Trash", LedIcon.Trash),
                Dest("Settings", "Settings", LedIcon.Gear)).forEach {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { open(it.id) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(it.icon, null, Modifier.size(24.dp), tint = Ink)
                    Text(it.label.uppercase(), Modifier.padding(start = 16.dp), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
            }
        }
    }
}

/** Settings block: pick up to five bottom-bar destinations and reorder them. */
@Composable
fun NavSettings() {
    val context = LocalContext.current
    NavPrefs.load(context)
    val items = NavPrefs.items
    Header("Navigation bar")
    ChipRow {
        NavPrefs.all.forEach { d ->
            Chip(d.label, d.id in items) {
                if (d.id in items) { if (items.size > 2) items.remove(d.id) } else if (items.size < 5) items.add(d.id)
                NavPrefs.save(context)
            }
        }
    }
    items.toList().forEachIndexed { i, id ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${i + 1}. ${id.uppercase()}", Modifier.weight(1f))
            Chip("↑", false) { if (i > 0) { items.add(i - 1, items.removeAt(i)); NavPrefs.save(context) } }
            Chip("↓", false) { if (i < items.size - 1) { items.add(i + 1, items.removeAt(i)); NavPrefs.save(context) } }
        }
    }
}

@Composable
fun ProfileScreen(store: Store, restored: () -> Unit) {
    val context = LocalContext.current
    ProfilePrefs.load(context)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) ProfilePrefs.setAvatar(context, uri) }
    Title("Profile")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Avatar(72.dp) { pick.launch("image/*") }
        OutlinedTextField(ProfilePrefs.name, { ProfilePrefs.set(context, it) }, Modifier.weight(1f),
            label = { Text("Name") }, singleLine = true)
    }
    Header("Overview")
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tasks done: ${store.tasks.count { it.done }} / ${store.tasks.size}")
            Text("Notes: ${store.notes.size}")
            Row(verticalAlignment = Alignment.CenterVertically) {
                val best = store.habits.maxOfOrNull { streak(it.done, it.weekdays, java.time.LocalDate.now()) } ?: 0
                LedFlame(22.dp, best > 0)
                Text("  Habit streak: $best days")
            }
            Text("Focus sessions: ${store.pomoLog.split(",").count { it.isNotBlank() }}")
        }
    }
    Header("Backup")
    BackupSettings(restored)
    AutoBackup.Settings()
    Header("Security")
    LockSettings()
}

private val categories = listOf(
    Triple("😀", "Smileys & emotions", listOf(0x1F600..0x1F64F, 0x1F910..0x1F92F, 0x1F970..0x1F97A)),
    Triple("🧍", "People & gestures", listOf(0x1F446..0x1F450, 0x1F466..0x1F487, 0x1F9D1..0x1F9DD)),
    Triple("🐶", "Animals & nature", listOf(0x1F400..0x1F43F, 0x1F980..0x1F9AE, 0x1F331..0x1F344)),
    Triple("🍎", "Food & drink", listOf(0x1F345..0x1F37F, 0x1F950..0x1F96F)),
    Triple("🚗", "Travel & places", listOf(0x1F680..0x1F6C5, 0x1F3E0..0x1F3F0)),
    Triple("⚽", "Activities", listOf(0x1F380..0x1F3CA, 0x1F3CB..0x1F3CE)),
    Triple("💡", "Objects", listOf(0x1F4A1..0x1F4FF, 0x1F527..0x1F52E)),
    Triple("❤", "Symbols", listOf(0x1F493..0x1F49F, 0x2600..0x2615, 0x2648..0x2653, 0x2B50..0x2B55)),
)

/** Phone emoji, drawn as LED dots. Picking still returns the normal emoji. */
@Composable
fun EmojiDialog(dismiss: () -> Unit, pick: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("emoji", Context.MODE_PRIVATE) }
    var recent by remember { mutableStateOf((prefs.getString("recent", "") ?: "").split(" ").filter { it.isNotEmpty() }) }
    var tab by remember { mutableStateOf(0) }
    val paint = remember { android.graphics.Paint() }
    val list = remember(tab) {
        categories[tab].third.flatMap { range -> range.map { String(Character.toChars(it)) } }.filter { paint.hasGlyph(it) }
    }
    fun choose(emoji: String) {
        recent = (listOf(emoji) + recent.filter { it != emoji }).take(14)
        prefs.edit().putString("recent", recent.joinToString(" ")).apply()
        pick(emoji)
    }
    Dialog(onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth().height(460.dp).clip(RoundedCornerShape(24.dp)).background(Card)
            .border(1.dp, Line, RoundedCornerShape(24.dp))) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                categories.forEachIndexed { i, c ->
                    Column(Modifier.weight(1f).clickable { tab = i }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        DotEmoji(c.first, 22.dp)
                        Box(Modifier.padding(top = 5.dp).size(4.dp).background(if (i == tab) Blue else Color.Transparent, CircleShape))
                    }
                }
            }
            HorizontalDivider(color = Line)
            LazyVerticalGrid(GridCells.Fixed(7), Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text("RECENTLY USED", Modifier.padding(top = 12.dp, bottom = 6.dp), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 13.sp) }
                if (recent.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("No icons used yet", color = Gray) }
                items(recent) { EmojiCell(it) { choose(it) } }
                item(span = { GridItemSpan(maxLineSpan) }) { Text(categories[tab].second.uppercase(), Modifier.padding(top = 16.dp, bottom = 6.dp), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 13.sp) }
                items(list) { EmojiCell(it) { choose(it) } }
            }
        }
    }
}

@Composable
private fun EmojiCell(emoji: String, click: () -> Unit) =
    Box(Modifier.aspectRatio(1f).padding(3.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1C1C1C)).clickable(onClick = click), Alignment.Center) {
        DotEmoji(emoji, 32.dp)
    }
