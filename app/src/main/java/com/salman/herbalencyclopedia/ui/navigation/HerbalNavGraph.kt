package com.salman.herbalencyclopedia.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.salman.herbalencyclopedia.ui.components.LocalBottomBarVisibility
import com.salman.herbalencyclopedia.ui.components.nestedScrollConnection
import com.salman.herbalencyclopedia.ui.components.rememberBottomBarVisibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.navigation.*
import androidx.navigation.compose.*
import com.salman.herbalencyclopedia.data.ai.AiConfig
import com.salman.herbalencyclopedia.data.repository.PreferencesRepository
import com.salman.herbalencyclopedia.ui.AppViewModel
import com.salman.herbalencyclopedia.ui.components.GlassBackdropState
import com.salman.herbalencyclopedia.ui.components.LocalBottomBarInset
import com.salman.herbalencyclopedia.ui.components.LocalGlassBackdrop
import com.salman.herbalencyclopedia.ui.components.OneUiFloatingNavBar
import com.salman.herbalencyclopedia.ui.components.OneUiNavItem
import com.salman.herbalencyclopedia.ui.components.OneUiNavigationRail
import com.salman.herbalencyclopedia.ui.components.glassBackdropSource
import com.salman.herbalencyclopedia.ui.components.LocalSharedTransitionScope
import com.salman.herbalencyclopedia.ui.components.ProvideNavScope
import com.salman.herbalencyclopedia.ui.components.categoryAccent
import kotlinx.coroutines.flow.first
import com.salman.herbalencyclopedia.ui.util.rememberWindowSizeInfo
import com.salman.herbalencyclopedia.ui.screens.admin.*
import com.salman.herbalencyclopedia.ui.screens.allherbs.AllHerbsScreen
import com.salman.herbalencyclopedia.ui.screens.auth.LoginScreen
import com.salman.herbalencyclopedia.ui.screens.blends.BlendDetailScreen
import com.salman.herbalencyclopedia.ui.screens.blends.BlendsScreen
import com.salman.herbalencyclopedia.ui.screens.category.CategoryHerbsScreen
import com.salman.herbalencyclopedia.ui.screens.semo.SemoAssistantScreen
import com.salman.herbalencyclopedia.ui.screens.favorites.FavoritesScreen
import com.salman.herbalencyclopedia.ui.screens.feedback.SendFeedbackScreen
import com.salman.herbalencyclopedia.ui.screens.help.HelpScreen
import com.salman.herbalencyclopedia.ui.screens.herbdetail.HerbDetailScreen
import com.salman.herbalencyclopedia.ui.screens.home.HomeScreen
import com.salman.herbalencyclopedia.ui.screens.onboarding.WelcomeScreen
import com.salman.herbalencyclopedia.ui.screens.search.SearchScreen
import com.salman.herbalencyclopedia.ui.screens.settings.AccountActions
import com.salman.herbalencyclopedia.ui.screens.settings.AdminActions
import com.salman.herbalencyclopedia.ui.screens.settings.AppearanceActions
import com.salman.herbalencyclopedia.ui.screens.settings.DataActions
import com.salman.herbalencyclopedia.ui.screens.settings.InfoActions
import com.salman.herbalencyclopedia.ui.screens.settings.SettingsActions
import com.salman.herbalencyclopedia.ui.screens.settings.SettingsScreen
import com.salman.herbalencyclopedia.ui.screens.splash.SplashScreen
import com.salman.herbalencyclopedia.ui.screens.terms.TermsScreen
import com.salman.herbalencyclopedia.ui.screens.tools.AdminToolsScreen
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed
import kotlinx.coroutines.launch

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun HerbalNavGraph(
    appViewModel: AppViewModel,
    preferencesRepository: PreferencesRepository,
    navController: NavHostController = rememberNavController()
) {

    val smoothMotionAllowed = rememberSmoothMotionAllowed()
    val uiState by appViewModel.uiState.collectAsState()
    val favoriteIds by appViewModel.favoriteIds.collectAsState()
    val webHerbsState by appViewModel.webHerbs.collectAsState()
    val darkMode by preferencesRepository.darkMode.collectAsState(initial = preferencesRepository.themeSnapshot.darkMode)

    val termsAccepted by preferencesRepository.termsAccepted.collectAsState(initial = null)

    val semoIntroSeen by preferencesRepository.semoIntroSeen.collectAsState(initial = null)
    val dynamicColor by preferencesRepository.dynamicColor.collectAsState(initial = preferencesRepository.themeSnapshot.dynamicColor)
    val fontScale by preferencesRepository.fontScale.collectAsState(initial = preferencesRepository.themeSnapshot.fontScale)
    val glassLevel by preferencesRepository.glassLevel.collectAsState(initial = preferencesRepository.themeSnapshot.glassLevel)
    val amoled by preferencesRepository.amoled.collectAsState(initial = preferencesRepository.themeSnapshot.amoled)
    val themePalette by preferencesRepository.themePalette.collectAsState(
        initial = com.salman.herbalencyclopedia.ui.theme.ThemePalette.HERBAL
    )
    val performanceMode by preferencesRepository.performanceMode.collectAsState(
        initial = com.salman.herbalencyclopedia.ui.theme.PerformanceMode.HIGH_QUALITY
    )
    val appLanguage by preferencesRepository.appLanguage.collectAsState(
        initial = com.salman.herbalencyclopedia.ui.util.AppLanguage.ARABIC
    )

    val aiSimilarityThreshold by preferencesRepository.aiSimilarityThreshold.collectAsState(
        initial = AiConfig.defaultSimilarityThreshold.toFloat()
    )
    val aiSearchThreshold by preferencesRepository.aiSearchThreshold.collectAsState(
        initial = AiConfig.defaultSearchThreshold.toFloat()
    )
    val aiExtraStopWords by preferencesRepository.aiExtraStopWords.collectAsState(initial = emptySet())
    val aiSynonyms by preferencesRepository.aiSynonyms.collectAsState(initial = emptyMap())
    val aiTrainedExamples by preferencesRepository.aiTrainedExamples.collectAsState(initial = emptyList())
    val aiTrainedThreshold by preferencesRepository.aiTrainedThreshold.collectAsState(
        initial = AiConfig.defaultTrainedThreshold.toFloat()
    )

    val aiAutoLearnedExamples by preferencesRepository.aiAutoLearnedExamples.collectAsState(initial = emptyList())
    val aiAutoLearnEnabled by preferencesRepository.aiAutoLearnEnabled.collectAsState(
        initial = AiConfig.defaultAutoLearnEnabled
    )
    LaunchedEffect(
        aiSimilarityThreshold, aiSearchThreshold, aiExtraStopWords, aiSynonyms,
        aiTrainedExamples, aiTrainedThreshold, aiAutoLearnedExamples, aiAutoLearnEnabled
    ) {
        AiConfig.similarityThreshold = aiSimilarityThreshold.toDouble()
        AiConfig.searchThreshold = aiSearchThreshold.toDouble()
        AiConfig.extraStopWords = aiExtraStopWords
        AiConfig.synonyms = aiSynonyms
        AiConfig.trainedExamples = aiTrainedExamples
        AiConfig.trainedMatchThreshold = aiTrainedThreshold.toDouble()
        AiConfig.autoLearnedExamples = aiAutoLearnedExamples
        AiConfig.autoLearnEnabled = aiAutoLearnEnabled
    }
    val backStack by navController.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    val topRoutes = setOf(Screen.Home.route, Screen.AllHerbs.route, Screen.Favorites.route, Screen.Settings.route)
    val scope = rememberCoroutineScope()
    val bottomNavHomeLabel = com.salman.herbalencyclopedia.ui.util.tr("الرئيسية")
    val bottomNavHerbsLabel = com.salman.herbalencyclopedia.ui.util.tr("الأعشاب")
    val bottomNavFavoritesLabel = com.salman.herbalencyclopedia.ui.util.tr("المفضلة")
    val bottomNavSettingsLabel = com.salman.herbalencyclopedia.ui.util.tr("الإعدادات")
    val bottomNavItems = remember(bottomNavHomeLabel, bottomNavHerbsLabel, bottomNavFavoritesLabel, bottomNavSettingsLabel) {
        listOf(
            OneUiNavItem(bottomNavHomeLabel, Icons.Outlined.Home, Screen.Home.route, Icons.Filled.Home),
            OneUiNavItem(bottomNavHerbsLabel, Icons.Outlined.MenuBook, Screen.AllHerbs.route, Icons.Filled.MenuBook),
            OneUiNavItem(bottomNavFavoritesLabel, Icons.Outlined.FavoriteBorder, Screen.Favorites.route, Icons.Filled.Favorite),
            OneUiNavItem(bottomNavSettingsLabel, Icons.Outlined.Settings, Screen.Settings.route, Icons.Filled.Settings)
        )
    }

    val windowInfo = rememberWindowSizeInfo()
    val onNavItemClick: (OneUiNavItem) -> Unit = { item ->
        navController.navigate(item.route) {
            popUpTo(Screen.Home.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val showNav = current in topRoutes

    val glassBackdrop = remember { GlassBackdropState() }

    var navBarHeightPx by remember { mutableStateOf(0) }
    val bottomBarVisibility = rememberBottomBarVisibility()
    val bottomBarConnection = remember(bottomBarVisibility) { bottomBarVisibility.nestedScrollConnection() }
    LaunchedEffect(current) { bottomBarVisibility.show() }

    Scaffold(

        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { inner ->
        Row(Modifier.padding(inner).fillMaxSize()) {

            if (showNav && windowInfo.useNavigationRail) {
                OneUiNavigationRail(
                    items = bottomNavItems,
                    currentRoute = current,
                    onItemClick = onNavItemClick
                )
            }
        Box(Modifier.weight(1f).fillMaxSize()) {
          val floatingBarActive = showNav && !windowInfo.useNavigationRail
          val navBarHeightDp = with(androidx.compose.ui.platform.LocalDensity.current) { navBarHeightPx.toDp() }

          CompositionLocalProvider(
              LocalGlassBackdrop provides glassBackdrop,

              LocalBottomBarInset provides if (floatingBarActive) navBarHeightDp else 0.dp,
              LocalBottomBarVisibility provides bottomBarVisibility
          ) {
            com.salman.herbalencyclopedia.ui.components.AmbientBackground(
                modifier = Modifier.glassBackdropSource(glassBackdrop)
            )

            androidx.compose.animation.SharedTransitionLayout(modifier = Modifier.fillMaxSize().nestedScroll(bottomBarConnection)) {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavHost(
                navController = navController,
                startDestination = Screen.Splash.route,
                enterTransition = {
                    if (!smoothMotionAllowed) androidx.compose.animation.EnterTransition.None else
                    androidx.compose.animation.fadeIn(com.salman.herbalencyclopedia.ui.theme.AppMotion.smooth(200)) +
                        androidx.compose.animation.slideInHorizontally(
                            com.salman.herbalencyclopedia.ui.theme.AppMotion.silky(260)
                        ) { it / 6 }
                },
                exitTransition = {
                    if (!smoothMotionAllowed) androidx.compose.animation.ExitTransition.None else
                    androidx.compose.animation.fadeOut(
                        com.salman.herbalencyclopedia.ui.theme.AppMotion.smooth(
                            com.salman.herbalencyclopedia.ui.theme.AppMotion.Quick
                        )
                    )
                },
                popEnterTransition = {
                    if (!smoothMotionAllowed) androidx.compose.animation.EnterTransition.None else
                    androidx.compose.animation.fadeIn(com.salman.herbalencyclopedia.ui.theme.AppMotion.smooth(200))
                },
                popExitTransition = {
                    if (!smoothMotionAllowed) androidx.compose.animation.ExitTransition.None else
                    androidx.compose.animation.fadeOut(com.salman.herbalencyclopedia.ui.theme.AppMotion.smooth(180)) +
                        androidx.compose.animation.slideOutHorizontally(
                            com.salman.herbalencyclopedia.ui.theme.AppMotion.silky(260)
                        ) { it / 6 }
                }
            ) {
                composable(Screen.Splash.route) {
                    val syncProgress by appViewModel.syncProgress.collectAsState()
                    SplashScreen(
                        isDataReady = !uiState.isLoading,
                        hasData = uiState.herbs.isNotEmpty(),
                        syncProgress = syncProgress,
                        onRetry = appViewModel::refresh,
                        onImportFile = appViewModel::importCatalogFromJson,
                        onFinished = {
                            val destination = if (termsAccepted == true) Screen.Home.route else Screen.Welcome.route
                            navController.navigate(destination) {
                                popUpTo(Screen.Splash.route) { inclusive = true }
                            }
                        }
                    )
                }
                composable(Screen.Welcome.route) {
                    WelcomeScreen(
                        currentLanguage = appLanguage,
                        onLanguageChange = { language -> scope.launch { preferencesRepository.setAppLanguage(language) } },
                        onViewFullPrivacyPolicy = { navController.navigate(Screen.PrivacyPolicy.route) },
                        onAgree = {
                            scope.launch {
                                preferencesRepository.setTermsAccepted(true)
                                navController.navigate(Screen.Home.route) {
                                    popUpTo(Screen.Welcome.route) { inclusive = true }
                                }
                            }
                        }
                    )
                }
                composable(Screen.Home.route) {
                    ProvideNavScope {
                        val recentIds by preferencesRepository.recentHerbIds.collectAsState(initial = emptyList())
                        val searchHits by appViewModel.searchHits.collectAsState()
                        HomeScreen(
                            categories = uiState.categories,
                            herbs = uiState.herbs,
                            favoriteIds = favoriteIds,
                            recentIds = recentIds,
                            searchHits = searchHits,
                            isLoading = uiState.isLoading,
                            error = uiState.error,
                            isAdmin = appViewModel.isAdmin,
                            onRetry = appViewModel::refresh,
                            onImportCatalogFile = appViewModel::importCatalogFromJson,
                            onHerbClick = { h -> navController.navigate(Screen.HerbDetail.createRoute(h.id)) },
                            onBrowseCategories = {
                                scope.launch {
                                    preferencesRepository.setHerbsTab(0)
                                    navController.navigate(Screen.AllHerbs.route) { popUpTo(Screen.Home.route); launchSingleTop = true }
                                }
                            },
                            onSearchClick = { navController.navigate(Screen.Search.route) },
                            onFavoritesClick = { navController.navigate(Screen.Favorites.route) },
                            onSettingsClick = { navController.navigate(Screen.Settings.route) },
                            onAdminClick = { navController.navigate(Screen.Admin.route) },
                            onSemoClick = { navController.navigate(Screen.SemoAssistant.route) },
                            onBlendsClick = { navController.navigate(Screen.Blends.route) },
                            onSupportClick = { navController.navigate(Screen.Support.route) },
                            onToggleFavorite = appViewModel::toggleFavorite,
                            onCategoryClick = { c -> navController.navigate(Screen.CategoryHerbs.createRoute(c.id, c.name)) },
                            onViewAllRecent = { navController.navigate(Screen.AllHerbs.route) { popUpTo(Screen.Home.route); launchSingleTop = true } }
                        )
                    }
                }
                composable(Screen.AllHerbs.route) {
                    ProvideNavScope {
                        var autoRefreshTried by remember { mutableStateOf(false) }
                        LaunchedEffect(uiState.isLoading, uiState.herbs.isEmpty()) {
                            if (!autoRefreshTried && uiState.herbs.isEmpty() && !uiState.isLoading) { autoRefreshTried = true; appViewModel.refresh() }
                        }
                        var startTab by remember { mutableStateOf<Int?>(null) }
                        LaunchedEffect(Unit) { startTab = preferencesRepository.herbsTab.first() }
                        startTab?.let { tab ->
                            AllHerbsScreen(
                                herbs = uiState.herbs,
                                categories = uiState.categories,
                                favoriteIds = favoriteIds,
                                onHerbClick = { h -> navController.navigate(Screen.HerbDetail.createRoute(h.id)) },
                                onCategoryClick = { c -> navController.navigate(Screen.CategoryHerbs.createRoute(c.id, c.name)) },
                                onToggleFavorite = appViewModel::toggleFavorite,
                                initialTab = tab,
                                onTabChange = { t -> scope.launch { preferencesRepository.setHerbsTab(t) } },
                                isRefreshing = uiState.isLoading,
                                onRefresh = appViewModel::refresh,
                                isLoading = uiState.isLoading
                            )
                        }
                    }
                }
                composable(Screen.Favorites.route) { ProvideNavScope { FavoritesScreen(remember(uiState.herbs, favoriteIds) { uiState.herbs.filter { it.id in favoriteIds } }, { h -> navController.navigate(Screen.HerbDetail.createRoute(h.id)) }, appViewModel::toggleFavorite, { navController.navigate(Screen.AllHerbs.route) { popUpTo(Screen.Home.route); launchSingleTop = true } }) } }
                composable(Screen.Settings.route) {
                    SettingsScreen(
                        isLoggedIn = appViewModel.isLoggedIn,
                        isAdmin = appViewModel.isAdmin,
                        darkMode = darkMode,
                        dynamicColor = dynamicColor,
                        fontScale = fontScale,
                        themePalette = themePalette,
                        performanceMode = performanceMode,
                        appLanguage = appLanguage,
                        glassLevel = glassLevel,
                        amoled = amoled,
                        actions = SettingsActions(
                            onBack = { navController.popBackStack() },
                            appearance = AppearanceActions(
                                onDarkModeChange = { scope.launch { preferencesRepository.setDarkMode(it) } },
                                onDynamicColorChange = { scope.launch { preferencesRepository.setDynamicColor(it) } },
                                onFontScaleChange = { scope.launch { preferencesRepository.setFontScale(it) } },
                                onThemePaletteChange = { scope.launch { preferencesRepository.setThemePalette(it) } },
                                onPerformanceModeChange = { scope.launch { preferencesRepository.setPerformanceMode(it) } },
                                onAppLanguageChange = { preferencesRepository.setAppLanguage(it) },
                                onGlassLevelChange = { scope.launch { preferencesRepository.setGlassLevel(it) } },
                                onAmoledChange = { scope.launch { preferencesRepository.setAmoled(it) } }
                            ),
                            account = AccountActions(
                                onLoginClick = { navController.navigate(Screen.Login.route) },
                                onLogoutClick = { appViewModel.logout() }
                            ),
                            info = InfoActions(
                                onHelpClick = { navController.navigate(Screen.Help.route) },
                                onSupportClick = { navController.navigate(Screen.Support.route) },
                                onPrivacyPolicyClick = { navController.navigate(Screen.PrivacyPolicy.route) },
                                onTermsClick = { navController.navigate(Screen.Terms.route) }
                            ),
                            admin = AdminActions(
                                onAdminToolsClick = { if (appViewModel.isAdmin) navController.navigate(Screen.AdminTools.route) },
                                onAdminFeedbackClick = { if (appViewModel.isAdmin) navController.navigate(Screen.AdminFeedback.route) }
                            ),
                            data = DataActions(
                                onFavoritesClick = { navController.navigate(Screen.Favorites.route) },
                                onSemoClick = { navController.navigate(Screen.SemoAssistant.route) },
                                onClearFavorites = { appViewModel.clearFavorites() }
                            )
                        )
                    )
                }
                composable(Screen.Search.route) {
                    SearchScreen(
                        herbs = uiState.herbs,
                        blends = uiState.blends,
                        categories = uiState.categories,
                        favoriteIds = favoriteIds,
                        onBack = { navController.popBackStack() },
                        onHerbClick = { h ->
                            appViewModel.recordSearchHit(h.id)
                            navController.navigate(Screen.HerbDetail.createRoute(h.id))
                        },
                        onBlendClick = { b -> navController.navigate(Screen.BlendDetail.createRoute(b.id)) },
                        onCategoryClick = { c -> navController.navigate(Screen.CategoryHerbs.createRoute(c.id, c.name)) },
                        onToggleFavorite = appViewModel::toggleFavorite
                    )
                }
                composable(Screen.SemoAssistant.route) {

                    if (semoIntroSeen == false) {
                        com.salman.herbalencyclopedia.ui.screens.semo.SemoIntroScreen(
                            onAccept = { scope.launch { preferencesRepository.setSemoIntroSeen(true) } }
                        )
                    } else if (semoIntroSeen == true) {
                        SemoAssistantScreen(
                            herbs = uiState.herbs,
                            blends = uiState.blends,
                            onBack = { navController.popBackStack() },
                            onAutoLearnedExamplesChange = { list -> scope.launch { preferencesRepository.setAiAutoLearnedExamples(list) } },

                            onFeedbackRecorded = { question, answer, helpful ->
                                if (helpful) appViewModel.contributeSemoLearning(question, answer)
                                else appViewModel.demoteSemoLearning(question)
                            },

                            conversation = appViewModel.semoConversation,
                            webHerbs = webHerbsState,
                            onWebHerbLearned = { appViewModel.contributeWebHerb(it) },
                            onUnanswered = { appViewModel.logUnansweredQuestion(it) },
                            onOpenHerb = { id -> navController.navigate(Screen.HerbDetail.createRoute(id)) }

                        )
                    }
                }
                composable(Screen.Help.route) { HelpScreen { navController.popBackStack() } }
                composable(Screen.Support.route) {
                    com.salman.herbalencyclopedia.ui.screens.support.SupportScreen { navController.popBackStack() }
                }
                composable(Screen.PrivacyPolicy.route) {
                    com.salman.herbalencyclopedia.ui.screens.privacy.PrivacyPolicyScreen { navController.popBackStack() }
                }
                composable(Screen.Terms.route) {
                    TermsScreen { navController.popBackStack() }
                }
                composable(Screen.CategoryHerbs.route, arguments=listOf(navArgument("categoryId"){type=NavType.StringType},navArgument("categoryName"){type=NavType.StringType})) { e -> ProvideNavScope { val id=e.arguments?.getString("categoryId") ?: ""; val name=e.arguments?.getString("categoryName") ?: ""; CategoryHerbsScreen(name, remember(uiState.herbs, id) { uiState.herbs.filter { it.categoryId==id } }, favoriteIds, {navController.popBackStack()}, {h->navController.navigate(Screen.HerbDetail.createRoute(h.id))}, appViewModel::toggleFavorite, accent = uiState.categories.firstOrNull { it.id==id }?.let { categoryAccent(it) } ?: androidx.compose.material3.MaterialTheme.colorScheme.primary) } }
                composable(
                    Screen.HerbDetail.route,
                    arguments = listOf(navArgument("herbId") { type = NavType.StringType }),
                    enterTransition = {
                        if (!smoothMotionAllowed) androidx.compose.animation.EnterTransition.None else
                        androidx.compose.animation.fadeIn(com.salman.herbalencyclopedia.ui.theme.AppMotion.smooth(200))
                    },
                    exitTransition = {
                        if (!smoothMotionAllowed) androidx.compose.animation.ExitTransition.None else
                        androidx.compose.animation.fadeOut(
                            com.salman.herbalencyclopedia.ui.theme.AppMotion.smooth(com.salman.herbalencyclopedia.ui.theme.AppMotion.Quick)
                        )
                    },
                    popEnterTransition = {
                        if (!smoothMotionAllowed) androidx.compose.animation.EnterTransition.None else
                        androidx.compose.animation.fadeIn(com.salman.herbalencyclopedia.ui.theme.AppMotion.smooth(200))
                    },
                    popExitTransition = {
                        if (!smoothMotionAllowed) androidx.compose.animation.ExitTransition.None else
                        androidx.compose.animation.fadeOut(com.salman.herbalencyclopedia.ui.theme.AppMotion.smooth(180))
                    }
                ) { e ->
                    ProvideNavScope {
                        uiState.herbs.firstOrNull { it.id == e.arguments?.getString("herbId") }?.let { h ->
                            LaunchedEffect(h.id) { preferencesRepository.addRecentHerb(h.id) }
                            HerbDetailScreen(
                                herb = h,
                                isFavorite = h.id in favoriteIds,
                                onBack = { navController.popBackStack() },
                                onToggleFavorite = { appViewModel.toggleFavorite(h.id) },
                                onReportIssue = { navController.navigate(Screen.SendFeedback.createRoute("herb", h.id, h.name)) },
                                relatedHerbs = uiState.herbs.filter { it.id != h.id && !h.categoryId.isNullOrBlank() && it.categoryId == h.categoryId }.take(12),
                                onRelatedClick = { r -> navController.navigate(Screen.HerbDetail.createRoute(r.id)) },
                                onAskSimo = { navController.navigate(Screen.SemoAssistant.route) }
                            )
                        }
                    }
                }
                composable(Screen.Login.route) { LoginScreen({ navController.popBackStack() }, appViewModel::login) { navController.popBackStack() } }
                composable(Screen.Admin.route) { if (appViewModel.isAdmin) AdminListScreen(
                    herbs = uiState.herbs,
                    onBack = { navController.popBackStack() },
                    onAddNew = { navController.navigate(Screen.AdminEdit.createRoute(Screen.AdminEdit.NEW)) },
                    onEdit = { h -> navController.navigate(Screen.AdminEdit.createRoute(h.id)) },
                    onDelete = { h -> appViewModel.deleteHerb(h.id) { _, _ -> } },
                    onTools = { navController.navigate(Screen.AdminTools.route) },
                    categories = uiState.categories,
                    onAddCategory = { n, cb -> appViewModel.addCategory(n, cb) },
                    onUpdateCategory = { id, n, cb -> appViewModel.updateCategory(id, n, cb) },
                    onDeleteCategory = { id, cb -> appViewModel.deleteCategory(id, cb) }
                ) }
                composable(Screen.AdminTools.route) {
                    if (appViewModel.isAdmin) AdminToolsScreen(
                        categories = uiState.categories,
                        herbs = uiState.herbs,
                        blends = uiState.blends,
                        onMigrateImages = { cb -> appViewModel.migrateInlineImages(cb) },
                        onBack = { navController.popBackStack() },
                        onRefresh = appViewModel::refresh,
                        onAddCategory = { n, cb -> appViewModel.addCategory(n, cb) },
                        onUpdateCategory = { id, n, cb -> appViewModel.updateCategory(id, n, cb) },
                        onDeleteCategory = { id, cb -> appViewModel.deleteCategory(id, cb) },
                        onDeleteAllHerbs = { cb -> appViewModel.deleteAllHerbs(cb) },
                        onDeleteAllData = { cb -> appViewModel.deleteAllData(cb) },
                        onTestConnection = { cb -> appViewModel.testConnection(cb) },
                        onClearFavorites = { appViewModel.clearFavorites() },
                        onRestoreBackup = { json, cb -> appViewModel.restoreBackup(json, cb) },
                        aiSimilarityThreshold = aiSimilarityThreshold,
                        aiSearchThreshold = aiSearchThreshold,
                        aiExtraStopWords = aiExtraStopWords,
                        onSetAiSimilarityThreshold = { v -> scope.launch { preferencesRepository.setAiSimilarityThreshold(v) } },
                        onSetAiSearchThreshold = { v -> scope.launch { preferencesRepository.setAiSearchThreshold(v) } },
                        onSetAiExtraStopWords = { w -> scope.launch { preferencesRepository.setAiExtraStopWords(w) } },
                        onResetAiSettings = { scope.launch { preferencesRepository.resetAiSettings() } },
                        onOpenTrainedCases = { navController.navigate(Screen.AdminTrainedCases.route) },
                        onOpenSemoLearning = { navController.navigate(Screen.AdminSemoLearning.route) },
                        onOpenSemoWeb = { navController.navigate(Screen.AdminSemoWeb.route) },
                        deviceStatsLoading = appViewModel.deviceStatsLoading,
                        deviceStatsTotal = appViewModel.deviceStatsTotal,
                        deviceStatsActive7d = appViewModel.deviceStatsActive7d,
                        deviceStatsError = appViewModel.deviceStatsError,
                        onRefreshDeviceStats = { appViewModel.refreshDeviceStats() },
                        deviceGrowthLoading = appViewModel.deviceGrowthLoading,
                        deviceGrowth = appViewModel.deviceGrowth,
                        deviceGrowthError = appViewModel.deviceGrowthError,
                        onRefreshDeviceGrowth = { appViewModel.refreshDeviceGrowth() },
                        crashLogsLoading = appViewModel.crashLogsLoading,
                        crashLogs = appViewModel.crashLogs,
                        crashLogsError = appViewModel.crashLogsError,
                        onRefreshCrashLogs = { appViewModel.refreshCrashLogs() },
                        onClearCrashLogs = { cb -> appViewModel.clearCrashLogs(cb) },
                        maintenanceEnabled = appViewModel.maintenanceAdminStatusEnabled,
                        maintenanceMessage = appViewModel.maintenanceAdminStatusMessage,
                        onSaveMaintenanceConfig = { enabled, message, cb -> appViewModel.saveMaintenanceConfig(enabled, message, cb) }
                    )
                }
                composable(Screen.AdminTrainedCases.route) {
                    if (appViewModel.isAdmin) {
                        com.salman.herbalencyclopedia.ui.screens.tools.SemoTrainedCasesScreen(
                            onBack = { navController.popBackStack() },
                            synonyms = aiSynonyms,
                            trainedExamples = aiTrainedExamples,
                            trainedThreshold = aiTrainedThreshold,
                            onSynonymsChange = { m -> scope.launch { preferencesRepository.setAiSynonyms(m) } },
                            onTrainedExamplesChange = { list ->
                                scope.launch { preferencesRepository.setAiTrainedExamples(list) }
                                appViewModel.publishTrainedExamples(list)
                            },
                            onTrainedThresholdChange = { v -> scope.launch { preferencesRepository.setAiTrainedThreshold(v) } }
                        )
                    }
                }
                composable(Screen.AdminSemoWeb.route) {
                    if (appViewModel.isAdmin) {
                        val unansweredList by appViewModel.unansweredQuestions.collectAsState()
                        com.salman.herbalencyclopedia.ui.screens.tools.SemoWebKnowledgeScreen(
                            onBack = { navController.popBackStack() },
                            webHerbs = webHerbsState,
                            unanswered = unansweredList,
                            onPromote = { w -> appViewModel.promoteWebHerb(w) { _, _ -> } },
                            onApprove = { id -> appViewModel.approveWebHerb(id) },
                            onDeleteWebHerb = { id -> appViewModel.deleteWebHerb(id) },
                            onDeleteUnanswered = { id -> appViewModel.deleteUnanswered(id) }
                        )
                    }
                }
                composable(Screen.AdminSemoLearning.route) {
                    if (appViewModel.isAdmin) {
                        com.salman.herbalencyclopedia.ui.screens.tools.SemoSelfLearningScreen(
                            onBack = { navController.popBackStack() },
                            autoLearnedExamples = aiAutoLearnedExamples,
                            autoLearnEnabled = aiAutoLearnEnabled,
                            trainedExamples = aiTrainedExamples,
                            onAutoLearnedExamplesChange = { list -> scope.launch { preferencesRepository.setAiAutoLearnedExamples(list) } },
                            onAutoLearnEnabledChange = { v -> scope.launch { preferencesRepository.setAiAutoLearnEnabled(v) } },
                            onDemoteLearnedExample = { question -> appViewModel.demoteSemoLearning(question) },
                            onLoadRemoteLearned = { cb -> appViewModel.loadRemoteLearned(cb) },
                            onDeleteLearnedForever = { id, pattern, cb -> appViewModel.deleteLearnedForever(id, pattern, cb) },
                            onModerateLearned = { id, approve, cb -> appViewModel.moderateLearned(id, approve, cb) },
                            onWipeLearned = { cb -> appViewModel.wipeLearned(cb) },
                            onWipeTrained = { cb -> appViewModel.wipeTrained(cb) },
                            onWipeWebKnowledge = { cb -> appViewModel.wipeWebKnowledge(cb) },
                            onWipeAll = { cb -> appViewModel.wipeAllSemoMemory(cb) },
                            onPromoteToTrained = { example ->
                                val updatedTrained = aiTrainedExamples + example
                                scope.launch { preferencesRepository.setAiTrainedExamples(updatedTrained) }
                                appViewModel.publishTrainedExamples(updatedTrained)
                                scope.launch { preferencesRepository.setAiAutoLearnedExamples(aiAutoLearnedExamples - example) }
                                appViewModel.demoteSemoLearning(example.pattern)
                            }
                        )
                    }
                }
                composable(Screen.AdminEdit.route, arguments=listOf(navArgument("herbId"){type=NavType.StringType})) { e -> if (appViewModel.isAdmin) { val id=e.arguments?.getString("herbId"); val existing=uiState.herbs.firstOrNull {it.id==id}; AdminEditHerbScreen(existing, uiState.categories, {navController.popBackStack()}, {h,cb->if(existing==null) appViewModel.addHerb(h,cb) else appViewModel.updateHerb(h,cb)}) } }

                composable(Screen.Blends.route) {
                    BlendsScreen(
                        blends = uiState.blends,
                        isAdmin = appViewModel.isAdmin,
                        onBack = { navController.popBackStack() },
                        onBlendClick = { b -> navController.navigate(Screen.BlendDetail.createRoute(b.id)) },
                        onAddNew = { navController.navigate(Screen.AdminEditBlend.createRoute(Screen.AdminEditBlend.NEW)) }
                    )
                }
                composable(Screen.BlendDetail.route, arguments = listOf(navArgument("blendId") { type = NavType.StringType })) { e ->
                    val blend = uiState.blends.firstOrNull { it.id == e.arguments?.getString("blendId") }
                    blend?.let { b ->
                        BlendDetailScreen(
                            blend = b,
                            ingredientHerbs = uiState.herbs.filter { it.id in b.herbIds },
                            isAdmin = appViewModel.isAdmin,
                            onBack = { navController.popBackStack() },
                            onIngredientClick = { h -> navController.navigate(Screen.HerbDetail.createRoute(h.id)) },
                            onEdit = { navController.navigate(Screen.AdminEditBlend.createRoute(b.id)) },
                            onDelete = { appViewModel.deleteBlend(b.id) { success, _ -> if (success) navController.popBackStack() } },
                            onReportIssue = { navController.navigate(Screen.SendFeedback.createRoute("blend", b.id, b.name)) }
                        )
                    }
                }
                composable(Screen.AdminEditBlend.route, arguments = listOf(navArgument("blendId") { type = NavType.StringType })) { e ->
                    if (appViewModel.isAdmin) {
                        val id = e.arguments?.getString("blendId")
                        val existing = uiState.blends.firstOrNull { it.id == id }
                        AdminEditBlendScreen(existing, uiState.herbs, { navController.popBackStack() }, { b, cb -> if (existing == null) appViewModel.addBlend(b, cb) else appViewModel.updateBlend(b, cb) })
                    }
                }

                composable(
                    Screen.SendFeedback.route,
                    arguments = listOf(
                        navArgument("targetType") { type = NavType.StringType },
                        navArgument("targetId") { type = NavType.StringType },
                        navArgument("targetName") { type = NavType.StringType }
                    )
                ) { e ->
                    val targetType = e.arguments?.getString("targetType") ?: "herb"
                    val targetId = e.arguments?.getString("targetId") ?: ""
                    val targetName = e.arguments?.getString("targetName") ?: ""
                    SendFeedbackScreen(
                        targetName = targetName,
                        onBack = { navController.popBackStack() },
                        onSubmit = { senderName, message, cb ->
                            appViewModel.submitFeedback(targetType, targetId, targetName, message, senderName, cb)
                        }
                    )
                }
                composable(Screen.AdminFeedback.route) {
                    if (appViewModel.isAdmin) {
                        LaunchedEffect(Unit) {
                            appViewModel.loadFeedback()
                            appViewModel.loadBlockedUsers()
                        }
                        val feedbackList by appViewModel.feedbackList.collectAsState()
                        val feedbackLoading by appViewModel.feedbackLoading.collectAsState()
                        val feedbackError by appViewModel.feedbackError.collectAsState()
                        val blockedUsers by appViewModel.blockedUsers.collectAsState()
                        AdminFeedbackScreen(
                            feedback = feedbackList,
                            isLoading = feedbackLoading,
                            error = feedbackError,
                            onBack = { navController.popBackStack() },
                            onDelete = { f -> appViewModel.deleteFeedback(f.id) },
                            blockedUsers = blockedUsers,
                            onBlock = { uid, name -> appViewModel.blockUser(uid, name) },
                            onUnblock = { uid -> appViewModel.unblockUser(uid) }
                        )
                    }
                }
            }
            }
            }

            if (floatingBarActive) {
                OneUiFloatingNavBar(
                    items = bottomNavItems,
                    currentRoute = current,
                    onItemClick = onNavItemClick,
                    visible = bottomBarVisibility.visible,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { navBarHeightPx = it.height }
                )
            }
          }
        }
        }
    }
}
