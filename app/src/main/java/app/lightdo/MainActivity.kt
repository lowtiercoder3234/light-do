
package app.lightdo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bar = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bar, bar)
        loadDotFont(applicationContext)

        val store = Store(applicationContext)

        val appTypography = Typography().let { default ->
            Typography(
                displayLarge = default.displayLarge.copy(fontFamily = AppFont),
                displayMedium = default.displayMedium.copy(fontFamily = AppFont),
                displaySmall = default.displaySmall.copy(fontFamily = AppFont),

                headlineLarge = default.headlineLarge.copy(fontFamily = AppFont),
                headlineMedium = default.headlineMedium.copy(fontFamily = AppFont),
                headlineSmall = default.headlineSmall.copy(fontFamily = AppFont),

                titleLarge = default.titleLarge.copy(fontFamily = AppFont),
                titleMedium = default.titleMedium.copy(fontFamily = AppFont),
                titleSmall = default.titleSmall.copy(fontFamily = AppFont),

                bodyLarge = default.bodyLarge.copy(fontFamily = AppFont),
                bodyMedium = default.bodyMedium.copy(fontFamily = AppFont),
                bodySmall = default.bodySmall.copy(fontFamily = AppFont),

                labelLarge = default.labelLarge.copy(fontFamily = AppFont),
                labelMedium = default.labelMedium.copy(fontFamily = AppFont),
                labelSmall = default.labelSmall.copy(fontFamily = AppFont)
            )
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Blue,
                    background = Background,
                    surface = Card,
                    onPrimary = androidx.compose.ui.graphics.Color.White,
                    onBackground = Ink,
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
