package app.lightdo

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import java.io.File

/** Copies the stack trace of an uncaught crash to the clipboard and to crash.txt, then crashes as usual. */
object CrashReport {
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val text = "Light Do crash on thread ${thread.name}\n" + Log.getStackTraceString(error)
                File(app.getExternalFilesDir(null) ?: app.filesDir, "crash.txt").writeText(text)
                val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("crash", text.take(20000)))
            }
            previous?.uncaughtException(thread, error)
        }
    }
}
