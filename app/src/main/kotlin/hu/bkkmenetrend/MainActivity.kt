package hu.bkkmenetrend

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.ui.nav.AppRoot
import hu.bkkmenetrend.ui.theme.BkkTheme
import hu.bkkmenetrend.ui.theme.isDark

class MainActivity : ComponentActivity() {
    companion object { const val EXTRA_ROUTE = "route" }

    /** Értesítésből érkező célképernyő. */
    val pendingRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingRoute.value = intent?.getStringExtra(EXTRA_ROUTE)
        setContent {
            val settings by container.settings.flow.collectAsStateWithLifecycle(initialValue = null as Settings?)
            val s = settings ?: return@setContent
            BkkTheme(dark = isDark(s.theme), appearance = s.appearance) {
                AppRoot(settings = s, pendingRoute = pendingRoute)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_ROUTE)?.let { pendingRoute.value = it }
    }
}
