package app.lightdo

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/** Text to pre-fill the new-task box with, set by the share sheet, widget or Quick Settings tile. */
var incoming by mutableStateOf<String?>(null)

class MainActivity : ComponentActivity() {
    private fun read(intent: Intent?) {
        when (intent?.action) {
            ADD_ACTION -> incoming = ""
            Intent.ACTION_SEND -> incoming = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    override fun onStop() {
        super.onStop()
        Vault.lock()
    }

    override fun onStart() {
        super.onStart()
        Lock.onStart(this)
        AutoBackup.runIfDue(applicationContext)
        // With a PIN set, keep the content out of screenshots and the recent apps list.
        if (Lock.enabled(this)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // Exact-alarm access or location may have been granted while away.
        Store.get(this).scheduleReminders()
    }

    override fun onStop() {
        Lock.onStop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Theme.load(applicationContext)
        if (savedInstanceState == null) read(intent)
        val defaultTypography = Typography()

        val appTypography = Typography(
            displayLarge = defaultTypography.displayLarge.copy(fontFamily = AppFont),
            displayMedium = defaultTypography.displayMedium.copy(fontFamily = AppFont),
            displaySmall = defaultTypography.displaySmall.copy(fontFamily = AppFont),
            headlineLarge = defaultTypography.headlineLarge.copy(fontFamily = AppFont),
            headlineMedium = defaultTypography.headlineMedium.copy(fontFamily = AppFont),
            headlineSmall = defaultTypography.headlineSmall.copy(fontFamily = AppFont),
            titleLarge = defaultTypography.titleLarge.copy(fontFamily = AppFont),
            titleMedium = defaultTypography.titleMedium.copy(fontFamily = AppFont),
            titleSmall = defaultTypography.titleSmall.copy(fontFamily = AppFont),
            bodyLarge = defaultTypography.bodyLarge.copy(fontFamily = FontFamily.Default),
            bodyMedium = defaultTypography.bodyMedium.copy(fontFamily = FontFamily.Default),
            bodySmall = defaultTypography.bodySmall.copy(fontFamily = FontFamily.Default),
            labelLarge = defaultTypography.labelLarge.copy(fontFamily = AppFont),
            labelMedium = defaultTypography.labelMedium.copy(fontFamily = AppFont),
            labelSmall = defaultTypography.labelSmall.copy(fontFamily = AppFont),
        )

        setContent {
            val bar = if (Theme.light) {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            } else SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            LaunchedEffect(Theme.light) { enableEdgeToEdge(bar, bar) }
            val base = if (Theme.light) lightColorScheme() else darkColorScheme()
            val colors = base.copy(
                primary = Blue,
                onPrimary = Color.White,
                secondary = Pink,
                background = Background,
                onBackground = Ink,
                surface = Card,
                onSurface = Ink,
                surfaceVariant = Raised,
                onSurfaceVariant = Ink,
                surfaceContainer = Card,
                surfaceContainerLow = Card,
                surfaceContainerHigh = Raised,
                surfaceContainerHighest = Raised,
                outlineVariant = Line,
            )
            // Bumped after a restore so every screen reads the new data.
            var generation by remember { mutableStateOf(0) }
            MaterialTheme(colorScheme = colors, typography = appTypography) {
                // Surface menetapkan warna konten default agar Text yang tidak
                // memiliki parameter color tetap tampil terang di tema gelap.
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Background,
                    contentColor = Ink,
                ) {
                    val holder = rememberSaveableStateHolder()
                    if (Lock.locked) LockScreen()
                    else key(generation) {
                        holder.SaveableStateProvider("app$generation") {
                            LightDoApp(Store.get(applicationContext)) { generation++ }
                        }
                    }
                }
            }
        }
    }
}
