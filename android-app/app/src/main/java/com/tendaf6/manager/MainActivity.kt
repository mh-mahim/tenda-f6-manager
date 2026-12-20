package com.tendaf6.manager

import android.Manifest
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tendaf6.manager.automation.NotificationHelper
import com.tendaf6.manager.data.AppSettings
import com.tendaf6.manager.engine.AppUpdateChecker
import com.tendaf6.manager.engine.UPDATE_CHECK_INTERVAL_MS
import com.tendaf6.manager.ui.screens.automation.AutomationScreen
import com.tendaf6.manager.ui.screens.devices.DevicesScreen
import com.tendaf6.manager.ui.screens.home.HomeScreen
import com.tendaf6.manager.ui.screens.home.NetworkTrafficScreen
import com.tendaf6.manager.ui.screens.more.AboutAppScreen
import com.tendaf6.manager.ui.screens.more.AdminPasswordOnlyScreen
import com.tendaf6.manager.ui.screens.more.AppSettingsScreen
import com.tendaf6.manager.ui.screens.more.AppUpdateScreen
import com.tendaf6.manager.ui.screens.more.BackupFirmwareOnlyScreen
import com.tendaf6.manager.ui.screens.more.DdnsOnlyScreen
import com.tendaf6.manager.ui.screens.more.DmzOnlyScreen
import com.tendaf6.manager.ui.screens.more.GuestWifiOnlyScreen
import com.tendaf6.manager.ui.screens.more.LanDhcpOnlyScreen
import com.tendaf6.manager.ui.screens.more.MacFilterScreen
import com.tendaf6.manager.ui.screens.more.MoreHubScreen
import com.tendaf6.manager.ui.screens.more.MoreRoute
import com.tendaf6.manager.ui.screens.more.ParentalControlsScreen
import com.tendaf6.manager.ui.screens.more.PortForwardScreen
import com.tendaf6.manager.ui.screens.more.RebootResetOnlyScreen
import com.tendaf6.manager.ui.screens.more.RemoteWebOnlyScreen
import com.tendaf6.manager.ui.screens.more.SecurityFlagsOnlyScreen
import com.tendaf6.manager.ui.screens.more.StaticIpScreen
import com.tendaf6.manager.ui.screens.more.TimeZoneOnlyScreen
import com.tendaf6.manager.ui.screens.more.WanParamsOnlyScreen
import com.tendaf6.manager.ui.screens.more.WifiAdvancedOnlyScreen
import com.tendaf6.manager.ui.screens.more.WifiScheduleOnlyScreen
import com.tendaf6.manager.ui.screens.more.WifiSetupOnlyScreen
import com.tendaf6.manager.ui.screens.network.NetworkScreen
import com.tendaf6.manager.ui.screens.setup.OpeningSplashScreen
import com.tendaf6.manager.ui.screens.setup.SetupScreen
import com.tendaf6.manager.ui.theme.AppPastels
import com.tendaf6.manager.ui.theme.TendaF6Theme
import kotlinx.coroutines.launch

private enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Outlined.Home),
    DEVICES("Devices", Icons.Outlined.Devices),
    AUTO("Auto", Icons.Outlined.AutoAwesome),
    SETTINGS("Settings", Icons.Outlined.Settings),
}

private sealed interface RootScreen {
    data object Setup : RootScreen
    data object MainTabs : RootScreen
    data object Traffic : RootScreen
    data class MoreDetail(val route: MoreRoute) : RootScreen

    val depth: Int
        get() = when (this) {
            Setup -> -1
            MainTabs -> 0
            Traffic, is MoreDetail -> 1
        }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        val app = application as TendaF6App
        setContent {
            val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
            TendaF6Theme(themeMode = settings.themeMode) {
                TendaF6Root(app = app, settings = settings)
            }
        }
    }
}

@Composable
private fun TendaF6Root(app: TendaF6App, settings: AppSettings) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var isConfigured by remember { mutableStateOf(app.repository.isConfigured()) }
    var showOpeningSplash by remember { mutableStateOf(true) }
    var showSetupOverlay by remember { mutableStateOf(false) }
    var showTrafficScreen by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    var moreRoute by remember { mutableStateOf(MoreRoute.HUB) }
    val trafficSamples = remember { mutableStateListOf<Double>() }

    // Hoisted scroll states — preserved across every tab switch & back navigation!
    val homeListState = rememberLazyListState()
    val devicesListState = rememberLazyListState()
    val autoListState = rememberLazyListState()
    val moreHubListState = rememberLazyListState()

    val linkState by app.wifiGuard.linkState.collectAsState()
    val connectivity by app.repository.connectivity.collectAsState()
    val hasUpdateAvailable = settings.latestReleaseTag.isNotBlank() &&
        AppUpdateChecker.isNewerVersion(settings.latestReleaseTag, BuildConfig.VERSION_NAME)

    // Silent 7-day GitHub release check (independent of router connection)
    LaunchedEffect(Unit) {
        val current = app.preferences.getSettings()
        val now = System.currentTimeMillis()
        if (now - current.lastUpdateCheckMs >= UPDATE_CHECK_INTERVAL_MS) {
            AppUpdateChecker.fetchLatestRelease(BuildConfig.VERSION_NAME)
                .onSuccess { info ->
                    app.preferences.saveUpdateCheckResult(
                        checkedAtMs = now,
                        tag = info.tagName,
                        apkUrl = info.apkDownloadUrl,
                        pageUrl = info.releasePageUrl,
                        notes = info.releaseNotes,
                        sizeBytes = info.apkSizeBytes,
                    )
                }
                .onFailure {
                    // Wait until next launch/retry if offline; don't spam errors silently
                }
        }
    }

    // Instant <500ms reaction to Wi-Fi switch, disconnect, or reconnect
    LaunchedEffect(linkState, isConfigured) {
        if (isConfigured && !showSetupOverlay) {
            app.repository.handleWifiLinkChange(linkState)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, settings.autoLogoutOnBackground, isConfigured) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && isConfigured) {
                app.wifiGuard.refreshNow()
                scope.launch { app.repository.handleWifiLinkChange(app.wifiGuard.linkState.value) }
            }
            if (event == Lifecycle.Event.ON_STOP && settings.autoLogoutOnBackground) {
                scope.launch { runCatching { app.apiClient.logout() } }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(isConfigured) {
        if (isConfigured && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(app)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun showMessage(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    BackHandler(enabled = showSetupOverlay && isConfigured) { showSetupOverlay = false }
    BackHandler(enabled = showTrafficScreen) { showTrafficScreen = false }
    BackHandler(enabled = !showTrafficScreen && selectedTab == MainTab.SETTINGS && moreRoute != MoreRoute.HUB) {
        moreRoute = MoreRoute.HUB
    }
    BackHandler(enabled = !showTrafficScreen && selectedTab != MainTab.HOME && !(selectedTab == MainTab.SETTINGS && moreRoute != MoreRoute.HUB)) {
        selectedTab = MainTab.HOME
    }

    val currentScreen = when {
        !isConfigured || showSetupOverlay -> RootScreen.Setup
        showTrafficScreen -> RootScreen.Traffic
        selectedTab == MainTab.SETTINGS && moreRoute != MoreRoute.HUB -> RootScreen.MoreDetail(moreRoute)
        else -> RootScreen.MainTabs
    }

    // Overlay the sleek animated opening screen while the app initializes underneath
    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (currentScreen == RootScreen.MainTabs) 96.dp else 16.dp),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(top = padding.calculateTopPadding())
                .consumeWindowInsets(padding),
        ) {
            // Live instant offline / reconnecting banner
            AnimatedVisibility(
                visible = currentScreen != RootScreen.Setup && !connectivity.isOnline,
                enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(180)),
            ) {
                Surface(
                    color = AppPastels.coral,
                    contentColor = AppPastels.onPastel,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WifiOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (connectivity.isChecking) "Reconnecting to router..." else (connectivity.offlineReason ?: "Router is offline"),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                app.wifiGuard.refreshNow()
                                scope.launch { app.repository.handleWifiLinkChange(app.wifiGuard.linkState.value) }
                            },
                        ) {
                            Text("Retry", color = AppPastels.onPastel, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                // Native Android push/pop slide + fade transitions across screens
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        val pushing = targetState.depth > initialState.depth
                        val specInt = tween<androidx.compose.ui.unit.IntOffset>(260, easing = FastOutSlowInEasing)
                        val specFade = tween<Float>(220, easing = FastOutSlowInEasing)
                        if (pushing) {
                            (slideInHorizontally(specInt) { it / 3 } + fadeIn(specFade)) togetherWith
                                (slideOutHorizontally(specInt) { -it / 6 } + fadeOut(tween(180)))
                        } else {
                            (slideInHorizontally(specInt) { -it / 6 } + fadeIn(specFade)) togetherWith
                                (slideOutHorizontally(specInt) { it / 3 } + fadeOut(tween(180)))
                        }
                    },
                    label = "rootNavigation",
                ) { screen ->
                    when (screen) {
                        RootScreen.Setup -> SetupScreen(
                            app = app,
                            onSetupComplete = {
                                isConfigured = true
                                showSetupOverlay = false
                                selectedTab = MainTab.HOME
                                moreRoute = MoreRoute.HUB
                                app.wifiGuard.refreshNow()
                                scope.launch { app.repository.handleWifiLinkChange(app.wifiGuard.linkState.value) }
                            },
                            onCancel = if (isConfigured) ({ showSetupOverlay = false }) else null,
                        )

                        RootScreen.Traffic -> NetworkTrafficScreen(
                            app = app,
                            trafficSamplesKbps = trafficSamples.toList(),
                            onBack = { showTrafficScreen = false },
                            onShowMessage = ::showMessage,
                        )

                        is RootScreen.MoreDetail -> {
                            val backToHub = { moreRoute = MoreRoute.HUB }
                            when (screen.route) {
                                MoreRoute.WIFI_SETUP -> WifiSetupOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.GUEST_WIFI -> GuestWifiOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.WIFI_ADVANCED -> WifiAdvancedOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.WIFI_SCHEDULE -> WifiScheduleOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.INTERNET_MODE -> NetworkScreen(app = app, initialSubTab = 1, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.MAC_FILTER -> MacFilterScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.PARENTAL_CONTROLS -> ParentalControlsScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.STATIC_IP -> StaticIpScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.PORT_FORWARD -> PortForwardScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.DDNS -> DdnsOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.DMZ -> DmzOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.NETWORK_FLAGS -> SecurityFlagsOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.ADMIN_PASSWORD -> AdminPasswordOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.LAN_DHCP -> LanDhcpOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.WAN_PARAMS -> WanParamsOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.REMOTE_WEB -> RemoteWebOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.TIME_ZONE -> TimeZoneOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.BACKUP_RESTORE -> BackupFirmwareOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.REBOOT_RESET -> RebootResetOnlyScreen(app, onBack = backToHub, onShowMessage = ::showMessage)
                                MoreRoute.APP_SETTINGS -> AppSettingsScreen(
                                    app = app,
                                    onBack = backToHub,
                                    onLoggedOut = {
                                        isConfigured = false
                                        showSetupOverlay = false
                                    },
                                    onShowMessage = ::showMessage,
                                )
                                MoreRoute.APP_UPDATE -> AppUpdateScreen(
                                    app = app,
                                    onBack = backToHub,
                                    onShowMessage = ::showMessage,
                                )
                                MoreRoute.ABOUT -> AboutAppScreen(
                                    app = app,
                                    onBack = backToHub,
                                    onOpenUpdates = { moreRoute = MoreRoute.APP_UPDATE },
                                    onShowMessage = ::showMessage,
                                )
                                MoreRoute.HUB -> Unit
                            }
                        }

                        RootScreen.MainTabs -> {
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    val forward = targetState.ordinal >= initialState.ordinal
                                    val shift = tween<androidx.compose.ui.unit.IntOffset>(200, easing = FastOutSlowInEasing)
                                    val fade = tween<Float>(180)
                                    if (forward) {
                                        (slideInHorizontally(shift) { it / 14 } + fadeIn(fade)) togetherWith
                                            (slideOutHorizontally(shift) { -it / 14 } + fadeOut(tween(120)))
                                    } else {
                                        (slideInHorizontally(shift) { -it / 14 } + fadeIn(fade)) togetherWith
                                            (slideOutHorizontally(shift) { it / 14 } + fadeOut(tween(120)))
                                    }
                                },
                                label = "mainTabTransition",
                            ) { tab ->
                                when (tab) {
                                    MainTab.HOME -> HomeScreen(
                                        app = app,
                                        onNavigateToDevices = { selectedTab = MainTab.DEVICES },
                                        onNavigateToAuto = { selectedTab = MainTab.AUTO },
                                        onOpenTraffic = { showTrafficScreen = true },
                                        onOpenWifiSetup = {
                                            selectedTab = MainTab.SETTINGS
                                            moreRoute = MoreRoute.WIFI_SETUP
                                        },
                                        onTrafficSample = { sample ->
                                            trafficSamples.add(sample)
                                            if (trafficSamples.size > 24) trafficSamples.removeAt(0)
                                        },
                                        onShowMessage = ::showMessage,
                                        listState = homeListState,
                                    )
                                    MainTab.DEVICES -> DevicesScreen(
                                        app = app,
                                        onShowMessage = ::showMessage,
                                        listState = devicesListState,
                                    )
                                    MainTab.AUTO -> AutomationScreen(
                                        app = app,
                                        onShowMessage = ::showMessage,
                                        listState = autoListState,
                                    )
                                    MainTab.SETTINGS -> MoreHubScreen(
                                        onNavigate = { moreRoute = it },
                                        onOpenRouterLogs = { selectedTab = MainTab.AUTO },
                                        onReconfigureRouter = { showSetupOverlay = true },
                                        hasUpdateAvailable = hasUpdateAvailable,
                                        listState = moreHubListState,
                                    )
                                }
                            }
                        }
                    }
                }

                // Stitch Detached Floating White Pill Navigation Dock with smooth slide in/out
                androidx.compose.animation.AnimatedVisibility(
                    visible = currentScreen == RootScreen.MainTabs,
                    enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(180)),
                    exit = slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    FloatingPillNavBar(
                        selectedTab = selectedTab,
                        hasUpdateBadge = hasUpdateAvailable,
                        onSelect = { tab ->
                            selectedTab = tab
                            if (tab == MainTab.SETTINGS) moreRoute = MoreRoute.HUB
                        },
                    )
                }
            }
        }
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = showOpeningSplash,
        enter = fadeIn(tween(100)),
        exit = fadeOut(tween(340, easing = FastOutSlowInEasing)),
    ) {
        OpeningSplashScreen(onFinished = { showOpeningSplash = false })
    }
    }
}

@Composable
private fun FloatingPillNavBar(
    selectedTab: MainTab,
    hasUpdateBadge: Boolean = false,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pastels = AppPastels
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 18.dp,
                shape = CircleShape,
                ambientColor = Color(0xFF15161A).copy(alpha = 0.08f),
                spotColor = Color(0xFF15161A).copy(alpha = 0.10f),
            ),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.92f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
                    label = "tabScale",
                )
                val bg by animateColorAsState(
                    targetValue = if (isSelected) pastels.lavender else Color.Transparent,
                    animationSpec = tween(200),
                    label = "navBg",
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) pastels.onPastel else pastels.slateLabel,
                    animationSpec = tween(200),
                    label = "navFg",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(bg)
                        .clickable(interactionSource = interactionSource, indication = null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(tab)
                        }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = fg,
                            modifier = Modifier.size(20.dp),
                        )
                        if (tab == MainTab.SETTINGS && hasUpdateBadge) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(pastels.statusAlert),
                            )
                        }
                    }
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
