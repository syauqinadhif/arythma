package com.arythma.mobile.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.arythma.mobile.R
import com.arythma.mobile.debug.DebugScreen
import com.arythma.mobile.debug.DebugViewModel
import com.arythma.mobile.ui.ecg.EcgListScreen
import com.arythma.mobile.ui.ecg.EcgListViewModel
import com.arythma.mobile.ui.ecg.EcgViewerScreen
import com.arythma.mobile.ui.ecg.EcgViewerViewModel
import com.arythma.mobile.ui.history.EpisodeDetailScreen
import com.arythma.mobile.ui.history.EpisodeDetailViewModel
import com.arythma.mobile.ui.history.HistoryScreen
import com.arythma.mobile.ui.history.HistoryViewModel
import com.arythma.mobile.ui.home.HomeScreen
import com.arythma.mobile.ui.home.HomeViewModel
import com.arythma.mobile.ui.onboarding.OnboardingScreen
import com.arythma.mobile.ui.settings.SettingsScreen
import com.arythma.mobile.ui.settings.SettingsViewModel
import java.io.File

private enum class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    HOME("home", R.string.nav_home, Icons.Filled.Home),
    HISTORY("history", R.string.nav_history, Icons.Filled.DateRange),
    ECG("ecg", R.string.nav_ecg, Icons.Filled.Favorite),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings)
}

private object Routes {
    const val EPISODE = "episode/{id}"
    const val ECG_VIEW = "ecg/{id}"
    const val DEBUG = "debug"
    const val INTRO = "intro"

    fun episode(id: Long) = "episode/$id"

    fun ecg(id: String) = "ecg/$id"
}

@Composable
fun AppRoot(openRoute: String? = null, onRouteOpened: () -> Unit = {}, viewModel: AppViewModel = hiltViewModel()) {
    val settings by viewModel.state.collectAsStateWithLifecycle()
    val current = settings ?: return
    if (!current.onboardingDone) {
        Scaffold(Modifier.fillMaxSize()) { padding ->
            OnboardingScreen(onDone = viewModel::completeOnboarding, modifier = Modifier.padding(padding))
        }
        return
    }
    val nav = rememberNavController()
    NotificationPermission()
    LaunchedEffect(openRoute) {
        if (openRoute != null) {
            nav.navigate(openRoute) { launchSingleTop = true }
            onRouteOpened()
        }
    }
    MainNav(nav)
}

@Composable
private fun NotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainNav(nav: NavHostController) {
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tab = Tab.entries.firstOrNull { it.route == route }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            if (tab == null && route != null) {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.nav_back)
                            )
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (tab != null) {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == tab,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(stringResource(t.label)) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(nav, startDestination = Tab.HOME.route, modifier = Modifier.padding(padding)) {
            composable(Tab.HOME.route) {
                val vm: HomeViewModel = hiltViewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                HomeScreen(
                    state = state,
                    onStart = vm::start,
                    onStop = vm::stop,
                    onRequestEcg = vm::requestEcg,
                    onOpenEpisode = { nav.navigate(Routes.episode(it)) }
                )
            }
            composable(Tab.HISTORY.route) {
                val vm: HistoryViewModel = hiltViewModel()
                val episodes by vm.episodes.collectAsStateWithLifecycle()
                HistoryScreen(episodes, onOpen = { nav.navigate(Routes.episode(it)) })
            }
            composable(Tab.ECG.route) {
                val vm: EcgListViewModel = hiltViewModel()
                val recordings by vm.recordings.collectAsStateWithLifecycle()
                EcgListScreen(recordings, onOpen = { nav.navigate(Routes.ecg(it)) })
            }
            composable(Tab.SETTINGS.route) {
                val vm: SettingsViewModel = hiltViewModel()
                val settings by vm.settings.collectAsStateWithLifecycle()
                SettingsScreen(
                    settings = settings,
                    onUpdate = vm::update,
                    onRereadIntro = { nav.navigate(Routes.INTRO) },
                    onOpenDebug = { nav.navigate(Routes.DEBUG) }
                )
            }
            composable(
                Routes.EPISODE,
                arguments = listOf(navArgument(EpisodeDetailViewModel.ARG_ID) { type = NavType.LongType })
            ) {
                val vm: EpisodeDetailViewModel = hiltViewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                EpisodeDetailScreen(state, onOpenEcg = { nav.navigate(Routes.ecg(it)) })
            }
            composable(
                Routes.ECG_VIEW,
                arguments = listOf(navArgument(EcgViewerViewModel.ARG_ID) { type = NavType.StringType })
            ) {
                val vm: EcgViewerViewModel = hiltViewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                val seconds by vm.secondsPerRow.collectAsStateWithLifecycle()
                EcgViewerScreen(state, seconds, onZoomIn = vm::zoomIn, onZoomOut = vm::zoomOut)
            }
            composable(Routes.INTRO) {
                OnboardingScreen(onDone = { nav.popBackStack() }, readOnly = true)
            }
            composable(Routes.DEBUG) { DebugRoute() }
        }
    }
}

@Composable
private fun DebugRoute() {
    val vm: DebugViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val replay by vm.replay.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(vm) { vm.shareRequests.collect { shareExport(context, it) } }
    DebugScreen(
        state = state,
        onStartContinuous = vm::startContinuous,
        onStartInterval = vm::startInterval,
        onStop = vm::stop,
        onRequestEcg = vm::requestEcg,
        onExport = vm::export,
        onResearchChange = vm::setResearch,
        replay = replay,
        onPlayReplay = vm::playReplay,
        onRefreshReplay = vm::refreshReplay,
        onClearReplay = vm::clearReplay
    )
}

private fun shareExport(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/zip")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.export_share_title)))
}
