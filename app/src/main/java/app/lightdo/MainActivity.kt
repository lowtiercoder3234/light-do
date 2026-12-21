package app.lightdo

import android.os.Bundle
import android.graphics.Color as AndroidColor

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.enableEdgeToEdge
import androidx.activity.compose.setContent

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge system bars
        val bar = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        enableEdgeToEdge(bar, bar)

        val store = Store(applicationContext)

        // Typography configuration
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

            // Titles: judul task dan judul notes
            titleLarge = defaultTypography.titleLarge.copy(
                fontFamily = AppFont
            ),
            titleMedium = defaultTypography.titleMedium.copy(
                fontFamily = AppFont
            ),
            titleSmall = defaultTypography.titleSmall.copy(
                fontFamily = AppFont
            ),

            // Body: font standar
            // Untuk deskripsi task dan isi notes
            bodyLarge = defaultTypography.bodyLarge.copy(
                fontFamily = FontFamily.Default
            ),
            bodyMedium = defaultTypography.bodyMedium.copy(
                fontFamily = FontFamily.Default
            ),
            bodySmall = defaultTypography.bodySmall.copy(
                fontFamily = FontFamily.Default
            ),

            // Labels dan buttons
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
