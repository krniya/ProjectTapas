package app.tapas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import app.tapas.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.data.Settings
import app.tapas.data.ThemeMode
import app.tapas.ui.theme.TapasTheme

class MainActivity : ComponentActivity() {
    companion object {
        /** Which tab to open, e.g. from the Heatmap widget. */
        const val EXTRA_TAB = "tab"
        const val TAB_HISTORY = "history"
    }

    private val container get() = (application as TapasApp).container
    private var openTab by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        openTab = intent.getStringExtra(EXTRA_TAB)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openTab = intent.getStringExtra(EXTRA_TAB)
        enableEdgeToEdge()
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(Settings())
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Keep status/navigation bar icons legible when the app theme differs from the system's.
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            // null while DataStore loads, so the welcome screen never flashes for returning users.
            val welcomed by container.settings.welcomed.collectAsStateWithLifecycle(null)
            val scope = rememberCoroutineScope()
            TapasTheme(darkTheme = dark) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (welcomed) {
                        null -> Unit
                        false -> WelcomeScreen(onBegin = { scope.launch { container.settings.setWelcomed() } })
                        true -> MainNavigation(openTab = openTab, onTabOpened = { openTab = null })
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The phone may have slept through midnight; make sure "today" is current.
        container.dayTicker.refresh()
    }
}
