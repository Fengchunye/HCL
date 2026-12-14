package top.haicube.hcm

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.haicube.hcm.ui.HcmApp
import top.haicube.hcm.ui.theme.HcmTheme

class MainActivity : ComponentActivity() {
    private val viewModel: HcmViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null
            && intent?.getBooleanExtra(EXTRA_OPEN_UPDATE, false) == true
        ) {
            viewModel.onOpenUpdateIntent()
        }
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.theme) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
            HcmTheme(darkTheme = darkTheme, accentId = settings.accent) {
                HcmApp(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_UPDATE, false)) {
            viewModel.onOpenUpdateIntent()
        }
    }

    companion object {
        private const val EXTRA_OPEN_UPDATE = "open_update"
    }
}
