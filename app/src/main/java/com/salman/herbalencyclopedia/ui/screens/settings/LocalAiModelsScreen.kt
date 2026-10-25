package com.salman.herbalencyclopedia.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.data.ai.local.LocalLlmGate
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.ui.components.GlassIconButton
import com.salman.herbalencyclopedia.ui.components.GlassTopBar
import com.salman.herbalencyclopedia.ui.components.LocalBottomBarInset
import com.salman.herbalencyclopedia.ui.theme.PerformanceMode
import com.salman.herbalencyclopedia.ui.util.ResponsiveScreenContent
import com.salman.herbalencyclopedia.ui.util.rememberWindowSizeInfo
import com.salman.herbalencyclopedia.ui.util.tr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalAiModelsScreen(
    performanceMode: PerformanceMode,
    isAdmin: Boolean,
    herbs: List<Herb>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val available = remember(performanceMode) {
        LocalLlmGate.isAvailable(context, !performanceMode.isHighQuality)
    }
    LaunchedEffect(available) {
        if (!available) onBack()
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            GlassTopBar(
                title = { Text(tr("نماذج سيمو المحلي")) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("رجوع"))
                    }
                }
            )
        }
    ) { padding ->
        ResponsiveScreenContent(
            windowInfo = rememberWindowSizeInfo(),
            modifier = Modifier.padding(padding)
        ) {
            if (available) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp, top = 16.dp, end = 16.dp,
                        bottom = 16.dp + LocalBottomBarInset.current
                    ),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    item(key = "local_ai_section") {
                        LocalAiSettingsSection(
                            performanceMode = performanceMode,
                            isAdmin = isAdmin,
                            herbs = herbs
                        )
                    }
                }
            }
        }
    }
}
