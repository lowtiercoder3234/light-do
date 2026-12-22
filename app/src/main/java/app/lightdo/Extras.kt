package app.lightdo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.RecognizerIntent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale

fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

/** Returns a function that asks for notification permission if needed, then runs the block. */
@Composable
fun rememberNotificationPermission(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.invoke()
        pending = null
    }
    return { block ->
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pending = block
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else block()
    }
}

// ---- voice input ----

@Composable
fun rememberVoiceInput(heard: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(heard)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { latest(it) }
    }
    return {
        runCatching {
            launcher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag()))
        }.onFailure { toast(context, "No voice input on this phone") }
    }
}

// ---- attachments and recordings ----

fun attachmentFile(context: Context, name: String) = File(File(context.filesDir, "files").apply { mkdirs() }, name)

fun addFile(files: String, stored: String, shown: String): String {
    val line = stored + "|" + shown.replace('|', ' ').replace('\n', ' ')
    return if (files.isEmpty()) line else "$files\n$line"
}

private fun importFile(context: Context, uri: Uri): Pair<String, String>? = runCatching {
    var shown = "file"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) shown = it.getString(0) ?: shown
    }
    val extension = shown.substringAfterLast('.', "").filter { it.isLetterOrDigit() }
    val stored = "att-${System.currentTimeMillis()}" + if (extension.isEmpty()) "" else ".$extension"
    context.contentResolver.openInputStream(uri)!!.use { input ->
        attachmentFile(context, stored).outputStream().use { input.copyTo(it) }
    }
    stored to shown
}.getOrNull()

@Composable
fun rememberFilePicker(picked: (String, String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(picked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { importFile(context, it) }?.let { latest(it.first, it.second) }
    }
    return { launcher.launch("*/*") }
}

/** Opens an attachment in another app through [ShareProvider]. */
private fun openFile(context: Context, stored: String, shown: String) {
    val folder = File(context.cacheDir, "share").apply { mkdirs() }
    val name = File(shown).name.ifBlank { stored }
    attachmentFile(context, stored).copyTo(File(folder, name), overwrite = true)
    val uri = Uri.Builder().scheme("content").authority("app.lightdo.share").appendPath(name).build()
    val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "*/*"
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }.onFailure { toast(context, "No app can open this file") }
}

@Composable
fun Attachments(files: String, change: (String) -> Unit) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf("") }
    fun halt() {
        player?.release()
        player = null
        playing = ""
    }
    DisposableEffect(Unit) { onDispose { player?.release() } }
    val lines = files.split("\n").filter { it.isNotEmpty() }
    lines.forEach { line ->
        val stored = line.substringBefore("|")
        val shown = line.substringAfter("|")
        val audio = stored.startsWith("rec-")
        Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text((if (audio) "🎙 " else "📎 ") + shown, Modifier.weight(1f).clickable {
                if (!audio) openFile(context, stored, shown)
                else if (playing == stored) halt()
                else {
                    halt()
                    runCatching {
                        player = MediaPlayer().apply {
                            setDataSource(attachmentFile(context, stored).path)
                            setOnCompletionListener { halt() }
                            prepare()
                            start()
                        }
                        playing = stored
                    }.onFailure { toast(context, "Could not play this recording") }
                }
            }.padding(vertical = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (playing == stored) Text("Playing", color = Blue)
            IconButton(onClick = { halt(); change((lines - line).joinToString("\n")) }) {
                Icon(Ion.Close, "Remove", tint = Gray)
            }
        }
    }
}

/** Records speech into an attachment; the dialog shows while the microphone is on. */
@Composable
fun rememberRecorder(recorded: (String, String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(recorded)
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var name by remember { mutableStateOf("") }

    fun start() {
        name = "rec-${System.currentTimeMillis()}.m4a"
        @Suppress("DEPRECATION")
        val next = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        runCatching {
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setOutputFile(attachmentFile(context, name).path)
            next.prepare()
            next.start()
            recorder = next
        }.onFailure { next.release(); toast(context, "Could not start recording") }
    }
    fun finish(keep: Boolean) {
        val current = recorder ?: return
        recorder = null
        // stop() throws when nothing was captured.
        val ok = runCatching { current.stop() }.isSuccess
        current.release()
        if (keep && ok) latest(name, "Recording.m4a") else attachmentFile(context, name).delete()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) start() }
    DisposableEffect(Unit) { onDispose { finish(true) } }
    if (recorder != null) AlertDialog(
        onDismissRequest = { finish(true) },
        title = { Text("Recording…") },
        confirmButton = { TextButton(onClick = { finish(true) }) { Text("Stop and save") } },
        dismissButton = { TextButton(onClick = { finish(false) }) { Text("Discard") } },
    )
    return {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
}

// ---- arrival reminders ----

private fun currentLocation(context: Context, found: (Location?) -> Unit) {
    val manager = context.getSystemService(LocationManager::class.java)
    val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        .firstOrNull { manager.isProviderEnabled(it) } ?: return found(null)
    try {
        if (Build.VERSION.SDK_INT >= 30) {
            manager.getCurrentLocation(provider, CancellationSignal(), context.mainExecutor) { found(it) }
        } else found(manager.getLastKnownLocation(provider))
    } catch (e: SecurityException) {
        found(null)
    }
}

/** Returns a function that saves the current spot as "latitude,longitude". */
@Composable
fun rememberPlacePicker(picked: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(picked)
    var explain by remember { mutableStateOf(false) }
    val notifications = rememberNotificationPermission()
    fun has(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    fun capture() = currentLocation(context) { spot ->
        if (spot == null) toast(context, "Location unavailable. Turn location on and try again.")
        else notifications { latest("${spot.latitude},${spot.longitude}") }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (has(Manifest.permission.ACCESS_FINE_LOCATION)) {
            if (Build.VERSION.SDK_INT >= 29 && !has(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) explain = true
            else capture()
        } else toast(context, "Precise location is needed for this reminder")
    }
    if (explain) AlertDialog(
        onDismissRequest = { explain = false },
        title = { Text("Allow location all the time") },
        text = { Text("In app settings choose Permissions, Location, Allow all the time. Then tap the location reminder again.") },
        confirmButton = {
            TextButton(onClick = {
                explain = false
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")))
            }) { Text("Open settings") }
        },
        dismissButton = { TextButton(onClick = { explain = false }) { Text("Cancel") } },
    )
    return {
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) {
            permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else if (Build.VERSION.SDK_INT >= 29 && !has(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
            explain = true
        } else capture()
    }
}
