package com.salman.herbalencyclopedia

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
import com.salman.herbalencyclopedia.data.update.UpdateNotifier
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

    override fun onResume() {
        super.onResume()
        pingTarget?.pingDeviceIfDue()
    }

    private val pendingDeepLink = mutableStateOf<String?>(null)

    @Volatile
    private var prefsReady = false

    override fun attachBaseContext(newBase: Context) {
        val languageCode = PreferencesRepository.getSavedLanguageCode(newBase)
        super.attachBaseContext(LocaleManager.wrapContext(newBase, languageCode))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink.value = intent.getStringExtra(UpdateNotifier.EXTRA_OPEN_SCREEN)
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

        pendingDeepLink.value = intent?.getStringExtra(UpdateNotifier.EXTRA_OPEN_SCREEN)

        val container = (application as HerbalApp).container

        lifecycleScope.launch {
            withTimeoutOrNull(1200L) { runCatching { container.preferencesRepository.darkMode.first() } }
            prefsReady = true
        }

        setContent {
            val appViewModel: AppViewModel = viewModel(factory = AppViewModelFactory(container))
            androidx.compose.runtime.SideEffect {
                pingTarget = appViewModel
                appViewModel.pingDeviceIfDue()
            }
            val darkModePref by container.preferencesRepository.darkMode.collectAsState(initial = null)
            val dynamicColorPref by container.preferencesRepository.dynamicColor.collectAsState(initial = false)
            val fontScale by container.preferencesRepository.fontScale.collectAsState(initial = 0)
            val glassLevel by container.preferencesRepository.glassLevel.collectAsState(initial = 3)
            val themePalette by container.preferencesRepository.themePalette.collectAsState(
                initial = com.salman.herbalencyclopedia.ui.theme.ThemePalette.HERBAL
            )
            val performanceMode by container.preferencesRepository.performanceMode.collectAsState(
                initial = PerformanceMode.HIGH_QUALITY
            )
            val appLanguage by container.preferencesRepository.appLanguage.collectAsState(
                initial = AppLanguage.ARABIC
            )
            val useDark = darkModePref ?: isSystemInDarkTheme()
            val deepLink by pendingDeepLink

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
                    fontScale = fontScale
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
                                preferencesRepository = container.preferencesRepository,
                                pendingDeepLink = deepLink,
                                onDeepLinkHandled = { pendingDeepLink.value = null }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MaintenanceScreen(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Filled.Build,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Text(
                tr("التطبيق قيد الصيانة حالياً"),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Text(
                message.ifBlank { tr("نعمل على تحسين التطبيق حالياً، عودوا خلال وقت قصير.") },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
