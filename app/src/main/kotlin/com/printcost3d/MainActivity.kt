package com.printcost3d

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.printcost3d.data.AppSettings
import com.printcost3d.data.SettingsRepository
import com.printcost3d.importer.PendingImport
import com.printcost3d.ui.components.HoloBackground
import com.printcost3d.ui.components.LocalHapticsEnabled
import com.printcost3d.ui.components.LocalMoney
import com.printcost3d.ui.components.LocalTilt
import com.printcost3d.ui.components.MoneyFormat
import com.printcost3d.ui.components.rememberTiltState
import com.printcost3d.ui.navigation.AppNavigation
import com.printcost3d.ui.theme.LocalReduceMotion
import com.printcost3d.ui.theme.PrintCostTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var pendingImport: PendingImport

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            PrintCostTheme(mode = settings.theme, reduceMotionSetting = settings.reduceMotion, textScale = settings.textScale) {
                val tilt = rememberTiltState(settings.parallax && !LocalReduceMotion.current)
                CompositionLocalProvider(
                    LocalMoney provides MoneyFormat(settings.currencySymbol),
                    LocalTilt provides if (settings.parallax) tilt else null,
                    LocalHapticsEnabled provides settings.haptics
                ) {
                    HoloBackground {
                        AppNavigation(pendingImport)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
        if (uri != null) pendingImport.offer(uri)
    }
}
