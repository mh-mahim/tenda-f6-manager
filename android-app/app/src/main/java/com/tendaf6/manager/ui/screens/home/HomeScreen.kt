package com.tendaf6.manager.ui.screens.home

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.core.router.QosResponse
import com.tendaf6.manager.core.router.StatusResponse
import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.core.router.WifiResponse
import com.tendaf6.manager.data.AppSettings
import com.tendaf6.manager.ui.components.BannerAlert
import com.tendaf6.manager.ui.components.CircleIconButton
import com.tendaf6.manager.ui.screens.network.WifiQrDialog
import com.tendaf6.manager.ui.theme.AppPastels
import com.tendaf6.manager.ui.theme.MonoTextStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    app: TendaF6App,
    onNavigateToDevices: () -> Unit,
    onNavigateToAuto: () -> Unit,
    onOpenTraffic: () -> Unit,
    onOpenWifiSetup: () -> Unit,
    onTrafficSample: (Double) -> Unit,
    onShowMessage: (String) -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember { mutableStateOf(true) }

    var status by remember { mutableStateOf(app.repository.statusCache.value) }
    var wifiState by remember { mutableStateOf(app.repository.wifiCache.value) }
    var qosState by remember { mutableStateOf(app.repository.qosCache.value) }
    var isLoading by remember { mutableStateOf(status == null) }
    var isActionBusy by remember { mutableStateOf(false) }
    var fairModeActive by remember { mutableStateOf(qosState?.onlineList?.any { it.isLimited } == true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showQrDialog by remember { mutableStateOf(false) }

    val breakerState by app.apiClient.safetyBreaker.state.collectAsState()
    val connectivity by app.repository.connectivity.collectAsState()
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
    val recentLogs by app.database.automationLogDao().observeRecent().collectAsState(initial = emptyList())
    val hasAlert = recentLogs.any { it.category == "UNKNOWN_DEVICE" }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isForeground = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    suspend fun refreshStatus(userInitiated: Boolean = false) {
        if (!connectivity.isOnline && !userInitiated) return
        try {
            val s = app.apiClient.getStatus(userInitiated = userInitiated)
            status = s
            errorMsg = null
            val dlKbps = s.deviceStatistics.statusDownSpeed.toDoubleOrNull() ?: 0.0
            onTrafficSample(dlKbps)
            runCatching { app.repository.trackWanState(s) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = e.message ?: "Failed to read router status."
        } finally {
            isLoading = false
        }
    }

    suspend fun refreshExtras() {
        runCatching { wifiState = app.apiClient.getWifi(userInitiated = true) }
        runCatching {
            val q = app.apiClient.getQos(userInitiated = true)
            qosState = q
            fairModeActive = q.onlineList.any { it.isLimited }
        }
    }

    LaunchedEffect(Unit) {
        refreshStatus(userInitiated = true)
        if (app.repository.connectivity.value.isOnline) {
            refreshExtras()
            delay(800L)
            runCatching { app.repository.prewarmSettingsCacheIfNeeded() }
        }
    }

    // Instantly re-sync when Wi-Fi monitor detects the router is back online
    LaunchedEffect(connectivity.isOnline, connectivity.lastOnlineMs) {
        if (connectivity.isOnline && isForeground && !isActionBusy) {
            errorMsg = null
            refreshStatus(userInitiated = true)
            if (wifiState == null || qosState == null) {
                refreshExtras()
            }
            runCatching { app.repository.prewarmSettingsCacheIfNeeded() }
        }
    }

    LaunchedEffect(isForeground, settings.refreshInterval, connectivity.isOnline) {
        while (isActive && isForeground && connectivity.isOnline) {
            delay(settings.refreshInterval.millis)
            if (isForeground && !isActionBusy && connectivity.isOnline) {
                refreshStatus(userInitiated = false)
            }
        }
    }

    if (showQrDialog && wifiState != null) {
        WifiQrDialog(wifi = wifiState!!, onDismiss = { showQrDialog = false })
    }

    val pastels = AppPastels
    val wanInfo = status?.internetStatus?.wanConnectStatus?.let { TendaSerializers.decodeWanStatus(it) }
    val stats = status?.deviceStatistics
    val sys = status?.systemInfo
    val connected = wanInfo?.isConnected == true
    val dlKbps = stats?.statusDownSpeed?.toDoubleOrNull() ?: 0.0
    val upKbps = stats?.statusUpSpeed?.toDoubleOrNull() ?: 0.0
    val onlineCount = stats?.statusOnlineNumber ?: "0"
    val wifiRate = stats?.wifiRate?.takeIf { it.isNotBlank() } ?: "0"
    val guestEnabled = wifiState?.multiSSID?.multiWifiEnable == "1"
    val currentSsid = status?.wifiBasicCfg?.wifiSSID?.ifBlank { "Tenda F6" } ?: "Tenda F6"
    val secShort = when (status?.wifiBasicCfg?.wifiSecurityMode) {
        "none" -> "Open"
        "wpa-psk" -> "WPA"
        "wpa2-psk" -> "WPA2"
        else -> "WPA2"
    }
    val topDevice = qosState?.onlineList
        ?.maxByOrNull { it.downSpeedKbps + it.upSpeedKbps }
        ?.takeIf { (it.downSpeedKbps + it.upSpeedKbps) > 0.5 }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Stitch Top Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(modifier = Modifier.size(44.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Router,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.background)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(if (connectivity.isOnline && (connected || status == null)) pastels.statusOnline else pastels.statusAlert),
                        )
                    }
                    Column {
                        Text("Tenda F6", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = currentSsid,
                            style = MaterialTheme.typography.bodySmall,
                            color = pastels.slateLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircleIconButton(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Refresh router status",
                        onClick = {
                            scope.launch {
                                refreshStatus(userInitiated = true)
                                refreshExtras()
                            }
                        },
                    )
                    CircleIconButton(
                        icon = Icons.Outlined.Notifications,
                        contentDescription = "Activity notifications",
                        showAlertDot = hasAlert,
                        onClick = onNavigateToAuto,
                    )
                }
            }
        }

        if (breakerState.isOpen()) {
            item {
                BannerAlert(
                    message = "Router seems busy — auto-polling paused for ${breakerState.remainingSeconds()}s.",
                    actionLabel = "Retry",
                    onAction = {
                        app.apiClient.safetyBreaker.reset()
                        scope.launch { refreshStatus(userInitiated = true) }
                    },
                )
            }
        }

        errorMsg?.let { msg -> item { BannerAlert(message = msg, isError = true) } }

        if (isLoading && status == null) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else {
            // Stitch Hero Bento Card (Soft Lavender + Signalwave Motif + Circular Gauge)
            item {
                val heroText = pastels.onPastel
                val heroMuted = pastels.onPastelMuted
                val cardBg = if (connected) pastels.lavender else pastels.coral
                val dlDisplayNum = if (dlKbps >= 1024) String.format("%.1f", dlKbps / 1024.0) else String.format("%.0f", dlKbps)
                val dlDisplayUnit = if (dlKbps >= 1024) "MB/s" else "KB/s"
                val ringFrac = (dlKbps / 10240.0).toFloat().coerceIn(0.06f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(cardBg),
                ) {
                    // Signalwave background motif matching Stitch SVG
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val center = Offset(size.width * 0.78f, size.height * 0.43f)
                        val white = Color.White
                        drawCircle(white.copy(alpha = 0.28f), radius = size.minDimension * 0.28f, center = center, style = Stroke(1.5.dp.toPx()))
                        drawCircle(white.copy(alpha = 0.20f), radius = size.minDimension * 0.40f, center = center, style = Stroke(1.5.dp.toPx()))
                        drawCircle(white.copy(alpha = 0.13f), radius = size.minDimension * 0.54f, center = center, style = Stroke(1.5.dp.toPx()))
                        val waveFill = Path().apply {
                            moveTo(0f, size.height * 0.66f)
                            cubicTo(
                                size.width * 0.22f, size.height * 0.50f,
                                size.width * 0.42f, size.height * 0.78f,
                                size.width * 0.65f, size.height * 0.60f,
                            )
                            cubicTo(
                                size.width * 0.82f, size.height * 0.46f,
                                size.width * 0.92f, size.height * 0.58f,
                                size.width, size.height * 0.50f,
                            )
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(waveFill, white.copy(alpha = 0.16f))
                    }

                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        // Top Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                                }
                                Column {
                                    Text(
                                        text = if (connected) "Internet Connected" else (wanInfo?.message ?: "Disconnected"),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = heroText,
                                    )
                                    Text(
                                        text = "${TendaSerializers.modeDisplayName(status?.wifiRelay?.wifiRelayType.orEmpty())} • ${sys?.wanType?.uppercase().orEmpty()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = heroMuted,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircleIconButton(
                                    icon = Icons.Outlined.QrCode2,
                                    contentDescription = "Wi-Fi QR Code",
                                    size = 36.dp,
                                    iconSize = 18.dp,
                                    onClick = { if (wifiState != null) showQrDialog = true else onShowMessage("Wi-Fi info loading...") },
                                )
                                CircleIconButton(
                                    icon = Icons.Outlined.Speed,
                                    contentDescription = "Open speedtest.net",
                                    size = 36.dp,
                                    iconSize = 18.dp,
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.speedtest.net/")))
                                        }
                                    },
                                )
                            }
                        }

                        // Center Row: Status Headline + Uptime Pill + Ring Gauge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (connected) "Online" else "Offline",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = heroText,
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.clickable { onOpenTraffic() },
                                ) {
                                    Text(
                                        text = "Uptime ${TendaSerializers.formatDuration(sys?.wanConnectTime?.toLongOrNull() ?: 0L)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(110.dp)
                                    .clickable { onOpenTraffic() },
                                contentAlignment = Alignment.Center,
                            ) {
                                val track = pastels.surfaceMuted
                                val ring = pastels.primaryRing
                                val ringBg = MaterialTheme.colorScheme.surfaceContainer
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stroke = 7.dp.toPx()
                                    val inset = stroke / 2f + 2.dp.toPx()
                                    drawCircle(color = ringBg, radius = (size.minDimension / 2f) - inset)
                                    drawArc(
                                        color = track,
                                        startAngle = -90f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = Size(size.width - inset * 2, size.height - inset * 2),
                                        style = Stroke(stroke, cap = StrokeCap.Round),
                                    )
                                    drawArc(
                                        color = ring,
                                        startAngle = -90f,
                                        sweepAngle = 360f * ringFrac,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = Size(size.width - inset * 2, size.height - inset * 2),
                                        style = Stroke(stroke, cap = StrokeCap.Round),
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = dlDisplayNum,
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = dlDisplayUnit,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = pastels.slateLabel,
                                    )
                                }
                                // Tiny Peach Bolt Badge
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 0.dp, end = 8.dp)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(pastels.peachCream),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.Bolt, contentDescription = null, tint = pastels.onPastel, modifier = Modifier.size(14.dp))
                                }
                            }
                        }

                        // Bottom 4-Column Stat Row
                        HorizontalDivider(color = Color.White.copy(alpha = if (pastels.isDark) 0.16f else 0.9f), thickness = 1.dp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            HeroStatCell("Download", TendaSerializers.formatSpeedKbps(dlKbps), heroMuted, heroText)
                            HeroStatCell("Upload", TendaSerializers.formatSpeedKbps(upKbps), heroMuted, heroText)
                            HeroStatCell("Devices", "$onlineCount Online", heroMuted, heroText)
                            HeroStatCell("Link Rate", "$wifiRate Mb", heroMuted, heroText)
                        }
                    }
                }
            }

            // Stitch Network Topology Flow Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TopologyNode(Icons.Outlined.Public, "Internet", pastels.mintAqua, pastels.onPastel)
                        Column(
                            modifier = Modifier.weight(1f).padding(bottom = 18.dp, start = 4.dp, end = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(if (connected) pastels.statusOnline else pastels.statusAlert))
                                Text(
                                    text = if (connected) "Connected" else "Offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.fillMaxWidth().height(2.dp).background(if (connected) pastels.mintAqua else pastels.coral))
                        }
                        TopologyNode(Icons.Outlined.Router, "Tenda F6", pastels.lavender, pastels.onPastel)
                        Column(
                            modifier = Modifier.weight(1f).padding(bottom = 18.dp, start = 4.dp, end = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "$onlineCount active",
                                style = MaterialTheme.typography.labelSmall,
                                color = pastels.slateLabel,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.fillMaxWidth().height(2.dp).background(pastels.lavender))
                        }
                        TopologyNode(Icons.Outlined.Devices, "Devices", pastels.peachCream, pastels.onPastel)
                    }
                }
            }

            // Stitch 2x2 Pastel Bento Quick Action Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PastelBentoActionCard(
                            title = "Fair Mode",
                            subtitle = "Limit other devices with 1 tap",
                            footer = if (fairModeActive) "Active • On" else "Active • Off",
                            icon = Icons.Outlined.Balance,
                            containerColor = pastels.peachCream,
                            contentColor = pastels.onPastel,
                            mutedColor = pastels.onPastelMuted,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = {
                                if (isActionBusy) return@PastelBentoActionCard
                                scope.launch {
                                    isActionBusy = true
                                    if (fairModeActive) {
                                        runCatching { app.repository.applyUnlimitedMode() }
                                            .onSuccess {
                                                fairModeActive = false
                                                onShowMessage("Restored unlimited speed.")
                                            }
                                            .onFailure { onShowMessage(it.message ?: "Failed.") }
                                    } else {
                                        runCatching { app.repository.applyFairMode() }
                                            .onSuccess {
                                                fairModeActive = it > 0
                                                onShowMessage("Fair Mode applied to $it device(s).")
                                            }
                                            .onFailure { onShowMessage(it.message ?: "Failed.") }
                                    }
                                    isActionBusy = false
                                }
                            },
                        )
                        PastelBentoActionCard(
                            title = "Guest Wi-Fi",
                            subtitle = "Isolated 2.4GHz network for visitors",
                            footer = if (guestEnabled) "On • 2.4GHz" else "Off",
                            icon = Icons.Outlined.WifiTethering,
                            containerColor = pastels.coral,
                            contentColor = pastels.onPastel,
                            mutedColor = pastels.onPastelMuted,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = {
                                val multi = wifiState?.multiSSID ?: return@PastelBentoActionCard
                                if (isActionBusy) return@PastelBentoActionCard
                                scope.launch {
                                    isActionBusy = true
                                    runCatching {
                                        app.apiClient.toggleGuestWifi(
                                            enabled = !guestEnabled,
                                            ssid = multi.multiWifiSSID.ifBlank { "Tenda-Guest" },
                                            password = multi.multiWifiPwd.ifBlank { "12345678" },
                                        )
                                        refreshExtras()
                                    }.onSuccess {
                                        onShowMessage(if (!guestEnabled) "Guest Wi-Fi enabled." else "Guest Wi-Fi disabled.")
                                    }.onFailure {
                                        onShowMessage(it.message ?: "Failed.")
                                    }
                                    isActionBusy = false
                                }
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PastelBentoActionCard(
                            title = "Connected Devices",
                            subtitle = if (topDevice != null) {
                                "$onlineCount active • ${topDevice.displayName} top (${TendaSerializers.formatSpeedKbps(topDevice.downSpeedKbps + topDevice.upSpeedKbps)})"
                            } else {
                                "$onlineCount active right now"
                            },
                            footer = "Manage",
                            icon = Icons.Outlined.Devices,
                            containerColor = pastels.mintAqua,
                            contentColor = pastels.onPastel,
                            mutedColor = pastels.onPastelMuted,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = onNavigateToDevices,
                        )
                        PastelBentoActionCard(
                            title = "Wi-Fi Setup",
                            subtitle = "$currentSsid • $secShort",
                            footer = "Edit",
                            icon = Icons.Outlined.Wifi,
                            containerColor = pastels.lavender,
                            contentColor = pastels.onPastel,
                            mutedColor = pastels.onPastelMuted,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = onOpenWifiSetup,
                        )
                    }
                }
            }

            // Stitch Router Details Pill
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Router Details", style = MaterialTheme.typography.titleMedium)
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().clickable { onOpenTraffic() },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "WAN IP: ${sys?.statusWanIP?.ifBlank { "-" } ?: "-"}",
                                style = MonoTextStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "View System Info →",
                                style = MaterialTheme.typography.labelMedium,
                                color = pastels.slateLabel,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatCell(label: String, value: String, labelColor: Color, valueColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = labelColor)
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun TopologyNode(icon: ImageVector, label: String, bg: Color, fg: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(21.dp))
        }
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PastelBentoActionCard(
    title: String,
    subtitle: String,
    footer: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier.padding(16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = contentColor,
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                    )
                    Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(footer, style = MaterialTheme.typography.labelMedium, color = contentColor)
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
            }
        }
    }
}
