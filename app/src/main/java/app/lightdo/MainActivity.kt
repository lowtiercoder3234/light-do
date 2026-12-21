package app.lightdo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val bar = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bar, bar)

        val store = Store(applicationContext)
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

        val colors = darkColorScheme(
            primary = Blue,
            onPrimary = Color.White,
            primaryContainer = Color(0xFF173B70),
            onPrimaryContainer = Color(0xFFEAF2FF),
            secondary = Pink,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF57203F),
            onSecondaryContainer = Color(0xFFFFE8F3),
            background = Background,
            onBackground = Ink,
            surface = Card,
            onSurface = Ink,
            surfaceVariant = Color(0xFF242424),
            onSurfaceVariant = Color(0xFFD0D0D0),
            surfaceContainer = Card,
            surfaceContainerHigh = Color(0xFF202020),
            surfaceContainerHighest = Color(0xFF292929),
            outline = Color(0xFF777777),
            outlineVariant = Color(0xFF4A4A4A),
            error = Color(0xFFFF6B6B),
            onError = Color(0xFF240000),
        )

        setContent {
            MaterialTheme(colorScheme = colors, typography = appTypography) {
                // Surface menetapkan warna konten default agar Text yang tidak
                // memiliki parameter color tetap tampil terang di tema gelap.
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Background,
                    contentColor = Ink,
                ) {
                    LightDoApp(store)
                }
            }
        }
    }
}
package app.lightdo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val bar = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bar, bar)

        val store = Store(applicationContext)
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

        val colors = darkColorScheme(
            primary = Blue,
            onPrimary = Color.White,
            primaryContainer = Color(0xFF173B70),
            onPrimaryContainer = Color(0xFFEAF2FF),
            secondary = Pink,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF57203F),
            onSecondaryContainer = Color(0xFFFFE8F3),
            background = Background,
            onBackground = Ink,
            surface = Card,
            onSurface = Ink,
            surfaceVariant = Color(0xFF242424),
            onSurfaceVariant = Color(0xFFD0D0D0),
            surfaceContainer = Card,
            surfaceContainerHigh = Color(0xFF202020),
            surfaceContainerHighest = Color(0xFF292929),
            outline = Color(0xFF777777),
            outlineVariant = Color(0xFF4A4A4A),
            error = Color(0xFFFF6B6B),
            onError = Color(0xFF240000),
        )

        setContent {
            MaterialTheme(colorScheme = colors, typography = appTypography) {
                // Surface menetapkan warna konten default agar Text yang tidak
                // memiliki parameter color tetap tampil terang di tema gelap.
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Background,
                    contentColor = Ink,
                ) {
                    LightDoApp(store)
                }
            }
        }
    }
}
package app.lightdo

import android.os.Bundle

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge
        val bar = SystemBarStyle.dark(
            android.graphics.Color.TRANSPARENT
        )

        enableEdgeToEdge(bar, bar)

        val store = Store(applicationContext)

        // Typography
        val defaultTypography = Typography()

        val appTypography = Typography(

            // Display
            displayLarge = defaultTypography.displayLarge.copy(
                fontFamily = AppFont
            ),
            displayMedium = defaultTypography.displayMedium.copy(
                fontFamily = AppFont
            ),
            displaySmall = defaultTypography.displaySmall.copy(
                fontFamily = AppFont
            ),

            // Headlines
            headlineLarge = defaultTypography.headlineLarge.copy(
                fontFamily = AppFont
            ),
            headlineMedium = defaultTypography.headlineMedium.copy(
                fontFamily = AppFont
            ),
            headlineSmall = defaultTypography.headlineSmall.copy(
                fontFamily = AppFont
            ),

            // Titles
            titleLarge = defaultTypography.titleLarge.copy(
                fontFamily = AppFont
            ),
            titleMedium = defaultTypography.titleMedium.copy(
                fontFamily = AppFont
            ),
            titleSmall = defaultTypography.titleSmall.copy(
                fontFamily = AppFont
            ),

            // Body - Default font
            bodyLarge = defaultTypography.bodyLarge.copy(
                fontFamily = FontFamily.Default
            ),
            bodyMedium = defaultTypography.bodyMedium.copy(
                fontFamily = FontFamily.Default
            ),
            bodySmall = defaultTypography.bodySmall.copy(
                fontFamily = FontFamily.Default
            ),

            // Labels
            labelLarge = defaultTypography.labelLarge.copy(
                fontFamily = AppFont
            ),
            labelMedium = defaultTypography.labelMedium.copy(
                fontFamily = AppFont
            ),
            labelSmall = defaultTypography.labelSmall.copy(
                fontFamily = AppFont
            )
        )

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Blue,
                    onPrimary = Color.White,

                    secondary = Pink,
                    onSecondary = Color.White,

                    background = Background,
                    onBackground = Ink,

                    surface = Card,
                    onSurface = Ink,

                    surfaceContainer = Card,
                    surfaceContainerHigh = Card
                ),
                typography = appTypography
            ) {
                LightDoApp(store)
            }
        }
    }
}
