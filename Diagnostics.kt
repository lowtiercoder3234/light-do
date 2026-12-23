package app.lightdo

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Date

/** Installs the crash handler as early as possible (set android:name=".LightDoApp" on <application>). */
class LightDoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReport.install(this)
    }
}

/** Plain-views log screen: no Compose, no custom font, so it opens even when the main app crashes. */
class CrashViewer : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val log = StringBuilder()
        val file = File(getExternalFilesDir(null) ?: filesDir, "crash.txt")
        log.append(if (file.exists()) file.readText()
            else "(no crash.txt: the crash is native or happened before the handler was installed)")
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(packageName, 0, 5).forEach { info ->
                val name = when (info.reason) { 4 -> "JAVA CRASH"; 5 -> "NATIVE CRASH"; 6 -> "ANR"; else -> "reason ${info.reason}" }
                log.append("\n\n--- ${Date(info.timestamp)}  $name  status=${info.status}\n${info.description}")
                info.traceInputStream?.bufferedReader()?.use { log.append("\n").append(it.readText().take(6000)) }
            }
        }
        val text = log.toString()
        val pad = (20 * resources.displayMetrics.density).toInt()
        val copy = Button(this).apply {
            this.text = "Copy log"
            setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("log", text.take(30000)))
                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
            }
        }
        val body = TextView(this).apply { this.text = text; textSize = 11f; setTextIsSelectable(true) }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
            addView(copy)
            addView(ScrollView(context).apply { addView(body) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        })
    }
}
