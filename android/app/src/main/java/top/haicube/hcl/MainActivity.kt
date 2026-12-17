package top.haicube.hcl

import android.content.Intent
import android.net.Uri
import android.os.Build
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
import top.haicube.hcl.ui.AppNavigation
import top.haicube.hcl.ui.HclApp
import top.haicube.hcl.ui.theme.HclTheme

class MainActivity : ComponentActivity() {
    private val viewModel: HclViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            if (intent?.getBooleanExtra(EXTRA_OPEN_UPDATE, false) == true) {
                viewModel.onOpenUpdateIntent()
            }
            if (intent?.getBooleanExtra(EXTRA_RETURN_HOME, false) == true) {
                AppNavigation.requestHome()
            }
            handleSharedModpack(intent)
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
            HclTheme(
                darkTheme = darkTheme,
                accentId = settings.accent,
                pureBlack = settings.pureBlack,
            ) {
                HclApp(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_UPDATE, false)) {
            viewModel.onOpenUpdateIntent()
        }
        if (intent.getBooleanExtra(EXTRA_RETURN_HOME, false)) {
            AppNavigation.requestHome()
        }
        handleSharedModpack(intent)
    }

    /** Opens a .mrpack/.zip shared or opened with HCL as a modpack import. */
    private fun handleSharedModpack(intent: Intent?) {
        if (intent == null) return
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            }
            else -> null
        } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        if (uri != null) viewModel.importModpack(uri)
    }

    companion object {
        private const val EXTRA_OPEN_UPDATE = "open_update"
        const val EXTRA_RETURN_HOME = "return_home"
    }
}
