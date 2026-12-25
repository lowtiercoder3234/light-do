package app.lightdo

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A backup is a zip: data.json (all settings and items) plus the images/ and files/ folders. */
object Backup {
    private val folders = listOf("images", "files", "profile", "vault")
    /** Extra preference files that belong to features added later. Add every new prefs file here. */
    private val extraPrefs = listOf("nav", "profile", "autobackup")

    private fun dump(prefs: SharedPreferences) = JSONObject().also { json ->
        prefs.all.forEach { (key, value) ->
            val type = when (value) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; else -> "s" }
            json.put(key, JSONObject().put("t", type).put("v", value))
        }
    }

    private fun restore(prefs: SharedPreferences, json: JSONObject) {
        val edit = prefs.edit().clear()
        json.keys().forEach { key ->
            if (key == "__prefs") return@forEach
            val item = json.getJSONObject(key)
            when (item.getString("t")) {
                "b" -> edit.putBoolean(key, item.getBoolean("v"))
                "i" -> edit.putInt(key, item.getInt("v"))
                "l" -> edit.putLong(key, item.getLong("v"))
                else -> edit.putString(key, item.getString("v"))
            }
        }
        edit.commit()
    }

    fun write(context: Context, uri: Uri) {
        val data = dump(context.getSharedPreferences("lightdo", Context.MODE_PRIVATE))
        data.put("__prefs", JSONObject().also { extra ->
            extraPrefs.forEach { extra.put(it, dump(context.getSharedPreferences(it, Context.MODE_PRIVATE))) }
        })
        context.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("data.json"))
                zip.write(data.toString().toByteArray())
                zip.closeEntry()
                folders.forEach { folder ->
                    File(context.filesDir, folder).listFiles()?.forEach { file ->
                        zip.putNextEntry(ZipEntry("$folder/${file.name}"))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        }
    }

    /** Replaces everything with the backup. Throws, leaving data alone, if it is not a Light Do backup. */
    fun read(context: Context, uri: Uri) {
        var data: JSONObject? = null
        context.contentResolver.openInputStream(uri)!!.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val folder = entry.name.substringBefore('/')
                    // Only the last part of the name is used, so an entry cannot escape its folder.
                    val name = File(entry.name).name
                    if (entry.name == "data.json") data = JSONObject(zip.readBytes().decodeToString())
                    else if (folder in folders && !entry.isDirectory && name != ".." && name.isNotEmpty()) {
                        val target = File(File(context.filesDir, folder).apply { mkdirs() }, name)
                        target.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
        }
        val saved = data ?: error("Not a Light Do backup")
        require(saved.has("tasks") || saved.has("notes")) { "Not a Light Do backup" }
        restore(context.getSharedPreferences("lightdo", Context.MODE_PRIVATE), saved)
        saved.optJSONObject("__prefs")?.let { extra ->
            extraPrefs.forEach { name -> extra.optJSONObject(name)?.let { restore(context.getSharedPreferences(name, Context.MODE_PRIVATE), it) } }
        }
        Vault.lock()
        Store.reload()
        Theme.load(context)
        ProfilePrefs.reload(context)
        NavPrefs.reload(context)
        Widgets.refresh(context)
    }
}

@Composable
fun BackupSettings(restored: () -> Unit) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<Uri?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) runCatching { Backup.write(context, uri) }
            .onSuccess { toast(context, "Backup saved") }
            .onFailure { toast(context, "Backup failed: ${it.message}") }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { confirm = it }
    Chip("Back up to a file", false) { save.launch("lightdo-${LocalDate.now()}.zip") }
    Chip("Restore from a file", false) { open.launch(arrayOf("application/zip", "application/octet-stream")) }
    confirm?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Restore backup?") },
            text = { Text("Everything in the app is replaced by the backup.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    runCatching { Backup.read(context, uri) }
                        .onSuccess { toast(context, "Restored"); restored() }
                        .onFailure { toast(context, "Restore failed: ${it.message}") }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}
