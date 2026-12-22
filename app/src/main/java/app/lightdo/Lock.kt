package app.lightdo

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.security.MessageDigest
import java.util.UUID

/** A PIN that keeps others out of the screen. It does not encrypt the data. */
object Lock {
    /** Kept apart from the main data, so a backup never carries the PIN. */
    private fun prefs(context: Context) = context.getSharedPreferences("lock", Context.MODE_PRIVATE)

    private fun hash(salt: String, pin: String) = MessageDigest.getInstance("SHA-256")
        .digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    fun enabled(context: Context) = prefs(context).contains("hash")

    fun set(context: Context, pin: String?) {
        if (pin == null) prefs(context).edit().clear().apply()
        else {
            val salt = UUID.randomUUID().toString()
            prefs(context).edit().putString("salt", salt).putString("hash", hash(salt, pin)).apply()
        }
        Widgets.refresh(context)
    }

    fun check(context: Context, pin: String) =
        hash(prefs(context).getString("salt", "") ?: "", pin) == prefs(context).getString("hash", null)

    var locked by mutableStateOf(false)
    private var leftAt = 0L
    private var started = false

    fun onStart(context: Context) {
        val away = System.currentTimeMillis() - leftAt
        // A short grace period, so photo, file and voice pickers do not lock the app.
        if (enabled(context) && (!started || away > 60_000)) locked = true
        started = true
    }

    fun onStop() { leftAt = System.currentTimeMillis() }
}

@Composable
private fun PinField(value: String, change: (String) -> Unit, hint: String) =
    OutlinedTextField(value, { change(it.filter(Char::isDigit).take(8)) }, singleLine = true,
        placeholder = { Text(hint) }, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))

@Composable
fun LockScreen() {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Background).systemBarsPadding().imePadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text("LIGHT DO", fontSize = 34.sp, fontFamily = DotFont)
        PinField(pin, { pin = it; wrong = false }, "PIN")
        if (wrong) Text("Wrong PIN", color = Pink)
        Button(onClick = {
            if (Lock.check(context, pin)) Lock.locked = false else { wrong = true; pin = "" }
        }) { Text("Unlock") }
    }
}

@Composable
fun LockSettings() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(Lock.enabled(context)) }
    var asking by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    Chip(if (enabled) "Turn off PIN lock" else "Set PIN lock", enabled) { pin = ""; asking = true }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(if (enabled) "Enter current PIN" else "New PIN (4–8 digits)") },
        text = {
            Column {
                PinField(pin, { pin = it }, "PIN")
                if (!enabled) Text("A forgotten PIN can only be cleared by clearing the app's data.", color = Gray)
            }
        },
        confirmButton = {
            TextButton(enabled = pin.length >= 4, onClick = {
                if (!enabled) Lock.set(context, pin)
                else if (Lock.check(context, pin)) Lock.set(context, null)
                else toast(context, "Wrong PIN")
                enabled = Lock.enabled(context)
                asking = false
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
    )
}
