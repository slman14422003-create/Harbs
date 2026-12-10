package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.ui.screens.maintenance.MaintenanceScreen
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.salman.herbalencyclopedia.data.repository.PreferencesRepository
import com.salman.herbalencyclopedia.ui.AppViewModel
import com.salman.herbalencyclopedia.ui.AppViewModelFactory
import com.salman.herbalencyclopedia.ui.navigation.HerbalNavGraph
import com.salman.herbalencyclopedia.ui.theme.HerbalEncyclopediaTheme
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode
import com.salman.herbalencyclopedia.ui.theme.LocalRefreshRateTier
import com.salman.herbalencyclopedia.ui.theme.PerformanceMode
import com.salman.herbalencyclopedia.ui.theme.applyPreferredRefreshRate
import com.salman.herbalencyclopedia.ui.theme.currentRefreshRateHz
import com.salman.herbalencyclopedia.ui.theme.nearestRefreshRateTier
import com.salman.herbalencyclopedia.ui.theme.rememberEffectivePerformanceMode
import com.salman.herbalencyclopedia.ui.util.AppLanguage
import com.salman.herbalencyclopedia.ui.util.LocalAppLanguage
import com.salman.herbalencyclopedia.ui.util.LocaleManager
import com.salman.herbalencyclopedia.ui.util.tr

class MainActivity : ComponentActivity() {

    private var pingTarget: AppViewModel? = null

    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    override fun onResume() {
        super.onResume()
        pingTarget?.onNetworkAvailable()
    }

    override fun onStart() {
        super.onStart()
        if (networkCallback == null) {
            val callback = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    pingTarget?.onNetworkAvailable()
                }
            }
            val manager = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val registered = runCatching { manager?.registerDefaultNetworkCallback(callback) }.isSuccess
            if (registered) networkCallback = callback
        }
    }

    override fun onStop() {
        super.onStop()
        networkCallback?.let { callback ->
            val manager = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            runCatching { manager?.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
    }

    @Volatile
    private var prefsReady = false

    override fun attachBaseContext(newBase: Context) {
        val languageCode = PreferencesRepository.getSavedLanguageCode(newBase)
        super.attachBaseContext(LocaleManager.wrapContext(newBase, languageCode))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val systemSplash = installSplashScreen()
        systemSplash.setKeepOnScreenCondition { !prefsReady }
        super.onCreate(savedInstanceState)

        if (BuildConfig.FLAVOR != "full") {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val container = (application as HerbalApp).container

        // Load theme preferences once, before the first composition, so there is no default-then-real flicker.
        kotlinx.coroutines.runBlocking {
            withTimeoutOrNull(1200L) { runCatching { container.preferencesRepository.preloadTheme() } }
        }
        prefsReady = true

        setContent {
            val appViewModel: AppViewModel = viewModel(factory = AppViewModelFactory(container))
            androidx.compose.runtime.SideEffect {
                pingTarget = appViewModel
                appViewModel.pingDeviceIfDue()
            }
            val darkModePref by container.preferencesRepository.darkMode.collectAsState(initial = container.preferencesRepository.themeSnapshot.darkMode)
            val dynamicColorPref by container.preferencesRepository.dynamicColor.collectAsState(initial = container.preferencesRepository.themeSnapshot.dynamicColor)
            val fontScale by container.preferencesRepository.fontScale.collectAsState(initial = container.preferencesRepository.themeSnapshot.fontScale)
            val glassLevel by container.preferencesRepository.glassLevel.collectAsState(initial = container.preferencesRepository.themeSnapshot.glassLevel)
            val amoled by container.preferencesRepository.amoled.collectAsState(initial = container.preferencesRepository.themeSnapshot.amoled)
            val themePalette by container.preferencesRepository.themePalette.collectAsState(
                initial = com.salman.herbalencyclopedia.ui.theme.ThemePalette.HERBAL
            )
            val performanceMode by container.preferencesRepository.performanceMode.collectAsState(
                initial = com.salman.herbalencyclopedia.ui.theme.recommendedPerformanceMode(this@MainActivity)
            )
            val appLanguage by container.preferencesRepository.appLanguage.collectAsState(
                initial = AppLanguage.ARABIC
            )
            val useDark = darkModePref ?: isSystemInDarkTheme()

            val effectivePerformanceMode = rememberEffectivePerformanceMode(performanceMode)

            var refreshRateTier by remember { mutableIntStateOf(60) }
            LaunchedEffect(effectivePerformanceMode) {
                applyPreferredRefreshRate(this@MainActivity, effectivePerformanceMode)
                refreshRateTier = nearestRefreshRateTier(currentRefreshRateHz())
                kotlinx.coroutines.delay(500)
                refreshRateTier = nearestRefreshRateTier(currentRefreshRateHz())
            }

            LaunchedEffect(useDark) {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }

            CompositionLocalProvider(
                LocalAppLanguage provides appLanguage,
                LocalLayoutDirection provides if (appLanguage == AppLanguage.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                HerbalEncyclopediaTheme(
                    darkTheme = useDark,
                    dynamicColor = dynamicColorPref,
                    palette = themePalette,
                    fontScale = fontScale,
                    amoled = amoled
                ) {

                    CompositionLocalProvider(
                        LocalPerformanceMode provides effectivePerformanceMode,
                        com.salman.herbalencyclopedia.ui.components.LocalGlassLevel provides glassLevel,
                        LocalRefreshRateTier provides refreshRateTier
                    ) {

                        if (appViewModel.maintenanceEnabled) {
                            MaintenanceScreen(message = appViewModel.maintenanceMessage)
                        } else {
                            HerbalNavGraph(
                                appViewModel = appViewModel,
                                preferencesRepository = container.preferencesRepository
                            )
                        }
                    }
                }
            }
        }
    }
}
