package app.lightdo

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class NoteFolder(val id: Long, val name: String, val color: Int = 0xFF3B82F6.toInt(), val hidden: Boolean = false)

private val folderColors = listOf(0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF3B82F6, 0xFFAF52DE, 0xFFEDEDED).map { it.toInt() }

fun visibleNote(store: Store, note: Note) =
    note.folder == 0L || store.showHidden || store.noteFolders.none { it.id == note.folder && it.hidden }

/** Cards keep the dark look: a note background only shows on the card when it is dark. */
fun noteCardColor(note: Note): Color =
    note.bg.substringBefore(";").toIntOrNull()?.let { Color(it) }?.takeIf { it.luminance() < 0.5f } ?: Card

/**
 * Locked folders. Their notes live only in one AES-256-GCM encrypted file (vault/vault.bin, key from the secret
 * code via PBKDF2). Folder names, note text, tags and drawings are all inside it, so a file explorer or a backup
 * shows only random bytes. The code is never stored, and the vault closes when the app leaves the screen.
 */
object Vault {
    private const val MAGIC = "LDV1"
    private var key: SecretKey? = null
    private var salt = ByteArray(16)
    var isOpen by mutableStateOf(false); private set
    var generation by mutableStateOf(0); private set
    var editing = false
    var currentFolder = 0L
    val folders = mutableStateListOf<NoteFolder>()
    val notes = mutableStateListOf<Note>()

    private fun file(c: Context) = File(File(c.filesDir, "vault").apply { mkdirs() }, "vault.bin")
    fun exists(c: Context) = file(c).exists()
    fun owns(folder: Long) = isOpen && folders.any { it.id == folder }
    fun has(id: Long) = isOpen && notes.any { it.id == id }

    private fun derive(code: String, salt: ByteArray) = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(code.toCharArray(), salt, 60_000, 256)).encoded, "AES")

    private fun decrypt(k: SecretKey, data: ByteArray): String? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, data.copyOfRange(20, 32)))
        String(cipher.doFinal(data, 32, data.size - 32), Charsets.UTF_8)
    }.getOrNull()

    /** The key when [code] is right, else null. Opens nothing. */
    fun verify(c: Context, code: String): SecretKey? {
        val data = file(c).takeIf { it.exists() }?.readBytes() ?: return null
        if (data.size < 33 || String(data, 0, 4) != MAGIC) return null
        return derive(code, data.copyOfRange(4, 20)).takeIf { decrypt(it, data) != null }
    }

    fun open(c: Context, k: SecretKey) {
        val data = file(c).readBytes()
        val json = JSONObject(decrypt(k, data) ?: return)
        salt = data.copyOfRange(4, 20)
        key = k
        folders.clear(); notes.clear()
        json.getJSONArray("folders").let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { folders.add(NoteFolder(it.getLong("id"), it.getString("name"), it.optInt("color"))) } }
        json.getJSONArray("notes").let { a -> for (i in 0 until a.length()) notes.add(noteOf(a.getJSONObject(i))) }
        isOpen = true
    }

    fun create(c: Context, code: String) {
        salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        key = derive(code, salt)
        folders.clear(); notes.clear()
        isOpen = true
        write(c)
    }

    fun lock() { key = null; folders.clear(); notes.clear(); isOpen = false; generation++ }

    private fun noteOf(o: JSONObject) = Note(o.getLong("id"), o.getString("title"), o.getString("body"), o.getLong("updated"),
        o.optString("tags"), "", o.optString("marks"), o.optString("links"), null, o.optString("bg"), o.optLong("pinned"), o.optLong("folder"), o.optString("ink"))

    private fun write(c: Context) {
        val k = key ?: return
        val json = JSONObject()
            .put("folders", JSONArray().also { a -> folders.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color)) } })
            .put("notes", JSONArray().also { a ->
                notes.forEach { n ->
                    a.put(JSONObject().put("id", n.id).put("title", n.title).put("body", n.body).put("updated", n.updated).put("tags", n.tags)
                        .put("marks", n.marks).put("links", n.links).put("bg", n.bg).put("pinned", n.pinned).put("folder", n.folder).put("ink", n.ink))
                }
            })
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)) }
        val out = MAGIC.toByteArray() + salt + iv + cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        val target = file(c)
        val temp = File(target.parentFile, "vault.tmp")
        temp.writeBytes(out)
        if (!temp.renameTo(target)) { target.writeBytes(out); temp.delete() }
    }

    fun put(c: Context, note: Note) {
        val i = notes.indexOfFirst { it.id == note.id }
        if (note.title.isBlank() && note.body.isBlank() && note.ink.isBlank()) { if (i >= 0) notes.removeAt(i) }
        else if (i >= 0) notes[i] = note else notes.add(0, note)
        write(c)
    }

    fun delete(c: Context, id: Long) { notes.removeAll { it.id == id }; write(c) }

    fun putFolder(c: Context, folder: NoteFolder) {
        val i = folders.indexOfFirst { it.id == folder.id }
        if (i >= 0) folders[i] = folder else folders.add(folder)
        write(c)
    }

    /** Moves a folder and its notes into the vault. False when a note has pictures, which are not encrypted. */
    fun lockFolder(c: Context, store: Store, folder: NoteFolder): Boolean {
        if (!isOpen || store.notes.any { it.folder == folder.id && it.images.isNotBlank() }) return false
        val moved = store.takeNotes(folder.id)
        store.removeFolder(folder.id)
        folders.removeAll { it.id == folder.id }
        folders.add(folder.copy(hidden = false))
        notes.addAll(moved)
        write(c)
        return true
    }

    fun unlockFolder(c: Context, store: Store, folder: NoteFolder) {
        val back = notes.filter { it.folder == folder.id }
        notes.removeAll(back)
        folders.removeAll { it.id == folder.id }
        write(c)
        store.putFolder(folder)
        store.addNotes(back)
    }
}

@Composable
fun FolderChip(label: String, color: Color?, selected: Boolean, click: () -> Unit) {
    Row(Modifier.clip(CircleShape).background(if (selected) Color(0xFF2A2A2A) else Color.Transparent)
        .border(1.dp, if (selected) Color(0xFF888888) else Line, CircleShape).clickable(onClick = click)
        .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (color != null) Box(Modifier.padding(end = 8.dp).size(10.dp).background(color, CircleShape))
        Text(label, fontSize = 14.sp, maxLines = 1, color = if (selected) Ink else Gray)
    }
}

@Composable
fun FolderBar(store: Store) {
    var editing by remember { mutableStateOf<NoteFolder?>(null) }
    var creating by remember { mutableStateOf(false) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FolderChip("All", null, store.noteFilter == 0L) { store.noteFilter = 0L }
        store.noteFolders.filter { !it.hidden || store.showHidden }.forEach { f ->
            FolderChip(f.name, Color(f.color), store.noteFilter == f.id) { if (store.noteFilter == f.id) editing = f else store.noteFilter = f.id }
        }
        FolderChip("+ Folder", null, false) { creating = true }
        if (store.noteFolders.any { it.hidden }) FolderChip(if (store.showHidden) "Hide hidden" else "Show hidden", null, false) { store.showHidden = !store.showHidden }
    }
    if (creating) FolderDialog(store, null, false) { creating = false }
    editing?.let { FolderDialog(store, it, false) { editing = null } }
}

@Composable
fun FolderDialog(store: Store, folder: NoteFolder?, inVault: Boolean, dismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(folder?.name ?: "") }
    var color by remember { mutableStateOf(folder?.color ?: folderColors[4]) }
    var hidden by remember { mutableStateOf(folder?.hidden ?: false) }
    var lock by remember { mutableStateOf(inVault) }
    var asking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    fun target() = (folder ?: NoteFolder(store.newId(), "")).copy(name = name.trim(), color = color, hidden = hidden)

    fun finish(f: NoteFolder) {
        when {
            inVault && lock -> Vault.putFolder(context, f)
            inVault -> Vault.unlockFolder(context, store, f)
            lock -> if (!Vault.lockFolder(context, store, f)) { error = "Notes with pictures cannot be locked. Remove the pictures first."; return }
            else -> store.putFolder(f)
        }
        dismiss()
    }
    fun save() {
        if (name.isBlank()) return
        val f = target()
        if (lock && !Vault.isOpen) asking = true else finish(f)
    }

    AlertDialog(
        onDismissRequest = dismiss, title = { Text(if (folder == null) "New folder" else "Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") })
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    folderColors.forEach { c ->
                        Box(Modifier.size(32.dp).clip(CircleShape).background(Color(c)).border(2.dp, if (c == color) Ink else Color.Transparent, CircleShape).clickable { color = c })
                    }
                }
                if (!inVault) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Hide folder", Modifier.weight(1f)); Switch(hidden, { hidden = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Lock (encrypted, found by secret code)", Modifier.weight(1f)); Switch(lock, { lock = it })
                }
                if (error.isNotEmpty()) Text(error, color = Color(0xFFFF3B30), fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton(onClick = { save() }) { Text("Save") } },
        dismissButton = {
            Row {
                if (folder != null && !inVault) TextButton(onClick = { store.removeFolder(folder.id); dismiss() }) { Text("Delete", color = Color(0xFFFF3B30)) }
                TextButton(onClick = dismiss) { Text("Cancel") }
            }
        },
    )
    if (asking) CodeDialog({ asking = false }) { asking = false; finish(target()) }
}

/** Sets the secret code the first time, otherwise asks for it. */
@Composable
fun CodeDialog(dismiss: () -> Unit, done: () -> Unit) {
    val context = LocalContext.current
    val first = remember { !Vault.exists(context) }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(if (first) "Set a secret code" else "Secret code") },
        text = {
            Column {
                if (first) Text("Needed to open locked notes. It is not stored and cannot be recovered.", color = Gray, fontSize = 13.sp)
                OutlinedTextField(code, { code = it }, singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("Code (4+ characters)") })
                if (error.isNotEmpty()) Text(error, color = Color(0xFFFF3B30), fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (code.length < 4) { error = "At least 4 characters"; return@TextButton }
                if (first) { Vault.create(context, code); done() }
                else Vault.verify(context, code)?.let { Vault.open(context, it); done() } ?: run { error = "Wrong code" }
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

/** Custom in-app list for "move to folder". */
@Composable
fun FolderPicker(store: Store, dismiss: () -> Unit, pick: (Long) -> Unit) {
    Dialog(onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("MOVE TO", fontFamily = DotFont, fontSize = 24.sp)
            FolderChip("No folder", null, false) { pick(0L) }
            store.noteFolders.forEach { f -> FolderChip(f.name, Color(f.color), false) { pick(f.id) } }
            if (store.noteFolders.isEmpty()) Text("Create a folder first with + Folder.", color = Gray, fontSize = 13.sp)
        }
    }
}

@Composable
fun VaultScreen(store: Store, openNote: (Long) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    if (!Vault.isOpen) return
    LaunchedEffect(Unit) { if (Vault.folders.isEmpty()) Vault.putFolder(context, NoteFolder(store.newId(), "Locked")) }
    var current by remember { mutableStateOf(0L) }
    var editing by remember { mutableStateOf<NoteFolder?>(null) }
    var creating by remember { mutableStateOf(false) }
    val folder = Vault.folders.firstOrNull { it.id == current } ?: Vault.folders.firstOrNull()
    Vault.currentFolder = folder?.id ?: 0L
    Title("Locked notes")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Vault.folders.forEach { f -> FolderChip(f.name, Color(f.color), f.id == folder?.id) { if (f.id == folder?.id) editing = f else current = f.id } }
        FolderChip("+ Folder", null, false) { creating = true }
    }
    ChipRow {
        Chip("New note", false) { if (folder != null) { Vault.editing = true; openNote(store.newId()) } }
        Chip("Lock now", false) { Vault.lock(); close() }
    }
    val inFolder = Vault.notes.filter { it.folder == folder?.id }.sortedByDescending { it.updated }
    if (inFolder.isEmpty()) Text("No locked notes here.", color = Gray)
    else Group {
        inFolder.forEach { note ->
            Column(Modifier.fillMaxWidth().clickable { Vault.editing = true; openNote(note.id) }.padding(16.dp)) {
                Text(note.title.ifBlank { "Text note" }, fontFamily = DotFont, fontSize = 18.sp, maxLines = 1)
                Text(noteDate(note.updated) + "  " + note.body.replace('\n', ' '), color = Gray, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
    if (creating) FolderDialog(store, null, true) { creating = false }
    editing?.let { FolderDialog(store, it, true) { editing = null } }
}
