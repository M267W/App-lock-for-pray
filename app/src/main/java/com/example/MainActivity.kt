package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.blocker.BlockConfirmationContent
import com.example.blocker.BlockOverlayActivity
import com.example.data.LocaleHelper
import com.example.data.PendingPrayerState
import com.example.data.PreferencesStore
import com.example.ui.SalahLockViewModel
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.LanguageSelectionScreen
import com.example.ui.screens.PrayersScreen
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.screens.ThemeScreen
import com.example.ui.theme.SalahLockTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SalahLockViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        val lang = PreferencesStore(newBase).getLanguageFast()
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = PreferencesStore(applicationContext)
        val initialLang = prefs.getLanguageFast()
        val initialLanguageSelected = prefs.getLanguageSelectedFast()
        val isRtl = LocaleHelper.isRtl(initialLang, this)
        val isArabic = LocaleHelper.isArabicScript(initialLang, this)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            var selectedTab by rememberSaveable { mutableIntStateOf(0) }
            var showThemeScreen by rememberSaveable { mutableStateOf(false) }
            var showQiblaScreen by rememberSaveable { mutableStateOf(false) }
            var confirmModalPending by remember { mutableStateOf<PendingPrayerState?>(null) }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.refreshPermissions()
                        viewModel.loadInstalledApps()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                SalahLockTheme(
                    themeOption = state.settings.theme,
                    isArabicScript = isArabic,
                ) {
                    val activeModal = confirmModalPending
                    val showLanguageFirst = if (!state.loaded) !initialLanguageSelected else state.showLanguagePicker
                    if (activeModal != null) {
                        BackHandler { confirmModalPending = null }
                        BlockConfirmationContent(
                            prayerName = stringResource(activeModal.prayer.labelRes),
                            buttonEnabled = true,
                            onConfirm = {
                                viewModel.confirmPendingPrayer(activeModal)
                                confirmModalPending = null
                            },
                            onGoHome = { confirmModalPending = null },
                        )
                    } else if (showLanguageFirst) {
                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            containerColor = MaterialTheme.colorScheme.background,
                        ) { innerPadding ->
                            LanguageSelectionScreen(
                                selectedLanguage = state.settings.language,
                                onSelectLanguage = { lang ->
                                    viewModel.setLanguage(lang) {
                                        recreate()
                                    }
                                },
                                modifier = Modifier.padding(innerPadding),
                            )
                        }
                    } else if (!state.loaded) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    } else if (showQiblaScreen) {
                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            containerColor = MaterialTheme.colorScheme.background,
                        ) { innerPadding ->
                            QiblaScreen(
                                state = state,
                                onRefreshLocation = viewModel::fetchGpsLocation,
                                onBack = { showQiblaScreen = false },
                                modifier = Modifier.padding(innerPadding),
                            )
                        }
                    } else if (showThemeScreen) {
                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            containerColor = MaterialTheme.colorScheme.background,
                        ) { innerPadding ->
                            ThemeScreen(
                                selectedTheme = state.settings.theme,
                                onSelectTheme = viewModel::setTheme,
                                onBack = { showThemeScreen = false },
                                modifier = Modifier.padding(innerPadding),
                            )
                        }
                    } else if (state.showSetupGuide) {
                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            containerColor = MaterialTheme.colorScheme.background,
                        ) { innerPadding ->
                            SetupScreen(
                                permissions = state.permissions,
                                onRefreshPermissions = viewModel::refreshPermissions,
                                onLocationGranted = viewModel::fetchGpsLocation,
                                onFinish = viewModel::completeOnboarding,
                                modifier = Modifier.padding(innerPadding),
                            )
                        }
                    } else {
                        val tabs = listOf(
                            NavTab(
                                labelRes = R.string.nav_prayers,
                                selectedIcon = Icons.Filled.Schedule,
                                unselectedIcon = Icons.Outlined.Schedule,
                            ),
                            NavTab(
                                labelRes = R.string.nav_apps,
                                selectedIcon = Icons.Filled.Apps,
                                unselectedIcon = Icons.Outlined.Apps,
                            ),
                            NavTab(
                                labelRes = R.string.nav_settings,
                                selectedIcon = Icons.Filled.Settings,
                                unselectedIcon = Icons.Outlined.Settings,
                            ),
                        )

                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            containerColor = MaterialTheme.colorScheme.background,
                            bottomBar = {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 4.dp,
                                ) {
                                    tabs.forEachIndexed { index, tab ->
                                        val selected = selectedTab == index
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { selectedTab = index },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = stringResource(tab.labelRes),
                                                )
                                            },
                                            label = {
                                                Text(text = stringResource(tab.labelRes))
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                        )
                                    }
                                }
                            },
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                            ) {
                                when (selectedTab) {
                                    0 -> PrayersScreen(
                                        state = state,
                                        onRefreshLocation = viewModel::fetchGpsLocation,
                                        onOpenSetup = viewModel::openSetupGuide,
                                        onOpenAppsTab = { selectedTab = 1 },
                                        onOpenQibla = { showQiblaScreen = true },
                                        onRequestConfirmPrayer = { confirmModalPending = it },
                                    )
                                    1 -> AppsScreen(
                                        state = state,
                                        getAppIcon = viewModel::getAppIcon,
                                        onSearchChanged = viewModel::updateSearchQuery,
                                        onToggleApp = viewModel::toggleAppBlocked,
                                        onClearAll = viewModel::clearAllBlockedApps,
                                    )
                                    2 -> SettingsScreen(
                                        state = state,
                                        onSelectCalcMethod = viewModel::setCalcMethod,
                                        onSelectAsrMethod = viewModel::setAsrMethod,
                                        onSelectLanguage = { lang ->
                                            viewModel.setLanguage(lang) {
                                                recreate()
                                            }
                                        },
                                        onOpenTheme = { showThemeScreen = true },
                                        onRefreshLocation = viewModel::fetchGpsLocation,
                                        onSaveManualLocation = viewModel::saveManualLocation,
                                        onOpenSetup = viewModel::openSetupGuide,
                                        onPreviewOverlay = {
                                            startActivity(BlockOverlayActivity.previewIntent(this@MainActivity))
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class NavTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)
