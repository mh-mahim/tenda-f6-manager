package com.tendaf6.manager.ui.screens.network

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.core.router.WanResponse
import com.tendaf6.manager.core.router.WifiResponse
import com.tendaf6.manager.core.router.WifiScanItemDto
import com.tendaf6.manager.ui.components.BackendFeatureBadge
import com.tendaf6.manager.ui.components.BannerAlert
import com.tendaf6.manager.ui.components.CircleIconButton
import com.tendaf6.manager.ui.components.ConfirmActionDialog
import com.tendaf6.manager.ui.components.DropdownSelector
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.PasswordTextField
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.SettingSwitchRow
import com.tendaf6.manager.ui.components.StatusPill
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun NetworkScreen(
    app: TendaF6App,
    initialSubTab: Int = 1,
    onBack: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableStateOf(initialSubTab) } // 0 = Wi-Fi, 1 = Internet & Mode
    var wifiData by remember { mutableStateOf(app.repository.wifiCache.value) }
    var wanData by remember { mutableStateOf(app.repository.wanCache.value) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    suspend fun loadAll() {
        if (!app.repository.connectivity.value.isOnline) {
            isLoading = false
            return
        }
        isLoading = true
        try {
            if (subTab == 0 || wifiData == null) wifiData = app.apiClient.getWifi(userInitiated = true)
            wanData = app.apiClient.getWan(userInitiated = true)
            errorMsg = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (wanData == null) errorMsg = e.message ?: "Failed to load network settings."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadAll() }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                CircleIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onClick = onBack)
            }
            Text("Internet & Mode", style = MaterialTheme.typography.titleMedium)
            CircleIconButton(Icons.Outlined.Refresh, "Refresh", onClick = { scope.launch { loadAll() } })
        }

        errorMsg?.let {
            BannerAlert(
                message = it,
                isError = true,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (isLoading && wifiData == null && wanData == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (subTab == 0 && wifiData != null) {
            WifiSettingsTab(
                app = app,
                initial = wifiData!!,
                isSaving = isSaving,
                setSaving = { isSaving = it },
                onSaved = { scope.launch { loadAll() } },
                onShowMessage = onShowMessage,
            )
        } else if (subTab == 1 && wanData != null) {
            WanAndModeTab(
                app = app,
                initial = wanData!!,
                isSaving = isSaving,
                setSaving = { isSaving = it },
                onSaved = { scope.launch { loadAll() } },
                onShowMessage = onShowMessage,
            )
        }
    }
}

@Composable
private fun WifiSettingsTab(
    app: TendaF6App,
    initial: WifiResponse,
    isSaving: Boolean,
    setSaving: (Boolean) -> Unit,
    onSaved: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var wifiEn by remember(initial) { mutableStateOf(initial.wifiEn.wifiEn == "true") }
    var ssid by remember(initial) { mutableStateOf(initial.wifiBasicCfg.wifiSSID) }
    var hideSsid by remember(initial) { mutableStateOf(initial.wifiBasicCfg.wifiHideSSID == "true") }
    var secMode by remember(initial) { mutableStateOf(initial.wifiBasicCfg.wifiSecurityMode) }
    var wifiPwd by remember(initial) { mutableStateOf(initial.wifiBasicCfg.wifiPwd) }

    var multiEn by remember(initial) { mutableStateOf(initial.multiSSID.multiWifiEnable == "1") }
    var multiSsid by remember(initial) { mutableStateOf(initial.multiSSID.multiWifiSSID) }
    var multiPwd by remember(initial) { mutableStateOf(initial.multiSSID.multiWifiPwd) }

    var wifiPower by remember(initial) { mutableStateOf(initial.wifiPower.wifiPower.ifBlank { "high" }) }

    var timeEn by remember(initial) { mutableStateOf(initial.wifiTime.wifiTimeEn == "true") }
    val splitTime = remember(initial) { initial.wifiTime.wifiTimeClose.split("-") }
    var startTime by remember(initial) { mutableStateOf(splitTime.getOrElse(0) { "00:00" }) }
    var endTime by remember(initial) { mutableStateOf(splitTime.getOrElse(1) { "07:00" }) }
    var timeDate by remember(initial) { mutableStateOf(initial.wifiTime.wifiTimeDate.padEnd(8, '0').take(8)) }

    var wpsEn by remember(initial) { mutableStateOf(initial.wifiWPS.wpsEn == "true") }

    var wifiMode by remember(initial) { mutableStateOf(initial.wifiAdvCfg.wifiMode) }
    var wifiChannel by remember(initial) { mutableStateOf(initial.wifiAdvCfg.wifiChannel) }
    var wifiBandwidth by remember(initial) { mutableStateOf(initial.wifiAdvCfg.wifiBandwidth) }
    val maxChannel = initial.wifiAdvCfg.wifiMaxChannel.toIntOrNull() ?: 11
    val isRelayMode = initial.wifiTime.wifiRelayType == "wisp" || initial.wifiTime.wifiRelayType == "client+ap"

    var confirmSave by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var showOptimizer by remember { mutableStateOf(false) }

    if (showQr) {
        WifiQrDialog(wifi = initial, onDismiss = { showQr = false })
    }
    if (showOptimizer) {
        ChannelOptimizerDialog(
            app = app,
            currentChannel = initial.wifiAdvCfg.wifiChannelCurrent,
            maxChannel = maxChannel,
            onDismiss = { showOptimizer = false },
            onApplyChannel = { best ->
                wifiChannel = best.toString()
                showOptimizer = false
                onShowMessage("Selected Channel $best — tap Save Wi-Fi Settings to apply.")
            },
        )
    }

    fun submitWifi() {
        val params = linkedMapOf(
            "module1" to "wifiEn",
            "wifiEn" to if (wifiEn) "true" else "false",
            "module2" to "wifiBasicCfg",
            "wifiSSID" to ssid.trim(),
            "wifiSecurityMode" to secMode,
            "wifiPwd" to wifiPwd,
            "wifiHideSSID" to if (hideSsid) "true" else "false",
            "module6" to "wifiPower",
            "wifiPower" to wifiPower,
            "module7" to "multiSSID",
            "multiWifiEnable" to if (multiEn) "1" else "0",
            "multiWifiSSID" to multiSsid.trim(),
            "multiWifiPwd" to multiPwd,
        )
        if (!isRelayMode) {
            params["module3"] = "wifiTime"
            params["wifiTimeEn"] = if (timeEn) "true" else "false"
            params["wifiTimeClose"] = "$startTime-$endTime"
            params["wifiTimeDate"] = timeDate
            params["module4"] = "wifiAdvCfg"
            params["wifiMode"] = wifiMode
            params["wifiChannel"] = wifiChannel
            params["wifiBandwidth"] = wifiBandwidth
            params["module5"] = "wifiWPS"
            params["wpsEn"] = if (wpsEn) "true" else "false"
        }
        scope.launch {
            setSaving(true)
            runCatching {
                app.apiClient.setWifi(params)
                app.repository.logEvent("ADMIN", "Wi-Fi Updated", "Saved wireless settings for \"$ssid\".")
            }.onSuccess {
                onShowMessage("Wi-Fi settings saved.")
                onSaved()
            }.onFailure {
                onShowMessage(it.message ?: "Failed to save Wi-Fi settings.")
            }
            setSaving(false)
        }
    }

    if (confirmSave) {
        ConfirmActionDialog(
            title = "Apply Wi-Fi Changes?",
            message = "Changing Wi-Fi power, name, or password will temporarily disconnect wireless devices.",
            confirmText = "Apply",
            destructive = !wifiEn,
            onDismiss = { confirmSave = false },
            onConfirm = {
                confirmSave = false
                submitWifi()
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showQr = true }, modifier = Modifier.weight(1f)) {
                    Text("Share Wi-Fi QR")
                }
                if (!isRelayMode) {
                    OutlinedButton(onClick = { showOptimizer = true }, modifier = Modifier.weight(1f)) {
                        Text("Channel Optimizer")
                    }
                }
            }
        }

        item {
            SectionCard(title = "Primary Wi-Fi") {
                SettingSwitchRow("Wi-Fi Enabled", checked = wifiEn, onCheckedChange = { wifiEn = it })
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = ssid,
                    onValueChange = { if (it.length <= 32) ssid = it },
                    label = { Text("Wi-Fi Name (SSID)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                SettingSwitchRow("Hide Wi-Fi Network", checked = hideSsid, onCheckedChange = { hideSsid = it })
                Spacer(Modifier.height(6.dp))
                DropdownSelector(
                    label = "Security Mode",
                    options = listOf(
                        "none" to "None (Open)",
                        "wpa-psk" to "WPA-PSK",
                        "wpa2-psk" to "WPA2-PSK",
                        "wpa&wpa2" to "WPA/WPA2-PSK Mixed",
                    ),
                    selected = secMode,
                    onSelected = { secMode = it },
                )
                if (secMode != "none") {
                    Spacer(Modifier.height(8.dp))
                    PasswordTextField(
                        value = wifiPwd,
                        onValueChange = { if (it.length <= 63) wifiPwd = it },
                        label = "Wi-Fi Password (8–63 chars)",
                    )
                }
            }
        }

        item {
            SectionCard(title = "Guest / Multi-SSID Wi-Fi") {
                SettingSwitchRow("Enable Guest Wi-Fi", checked = multiEn, onCheckedChange = { multiEn = it })
                if (multiEn) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = multiSsid,
                        onValueChange = { if (it.length <= 32) multiSsid = it },
                        label = { Text("Guest Wi-Fi Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    PasswordTextField(
                        value = multiPwd,
                        onValueChange = { if (it.length <= 63) multiPwd = it },
                        label = "Guest Wi-Fi Password",
                    )
                }
            }
        }

        // Hidden backend feature explicitly requested & labeled by user
        item {
            SectionCard(
                title = "Wi-Fi Signal Strength",
                subtitle = "Supported directly by Tenda F6 backend firmware.",
                badge = { BackendFeatureBadge() },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("low" to "Low", "normal" to "Medium", "high" to "High").forEach { (value, label) ->
                        FilterChip(
                            selected = wifiPower == value,
                            onClick = { wifiPower = value },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }

        if (!isRelayMode) {
            item {
                SectionCard(
                    title = "Router Wi-Fi Off Schedule",
                    subtitle = "Runs inside the router automatically even when your phone is away.",
                ) {
                    SettingSwitchRow("Enable Wi-Fi Schedule", checked = timeEn, onCheckedChange = { timeEn = it })
                    if (timeEn) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = startTime,
                                onValueChange = { startTime = it.take(5) },
                                label = { Text("Off From (HH:MM)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = endTime,
                                onValueChange = { endTime = it.take(5) },
                                label = { Text("Until (HH:MM)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        val dayNames = listOf("All", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            dayNames.forEachIndexed { idx, day ->
                                val checked = timeDate.getOrNull(idx) == '1'
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            timeDate = if (idx == 0) {
                                                if (isChecked) "11111111" else "00000000"
                                            } else {
                                                val chars = timeDate.toCharArray()
                                                chars[idx] = if (isChecked) '1' else '0'
                                                chars[0] = if ((1..7).all { chars[it] == '1' }) '1' else '0'
                                                String(chars)
                                            }
                                        },
                                    )
                                    Text(day, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Wireless Parameters") {
                    DropdownSelector(
                        label = "Network Mode",
                        options = listOf("bgn" to "11b/g/n", "bg" to "11b/g", "g" to "11g", "b" to "11b"),
                        selected = wifiMode,
                        onSelected = { wifiMode = it },
                    )
                    Spacer(Modifier.height(8.dp))
                    val channels = listOf("auto" to "Auto") + (1..maxChannel).map { "$it" to "Channel $it" }
                    DropdownSelector(
                        label = "Channel (Current: ${initial.wifiAdvCfg.wifiChannelCurrent})",
                        options = channels,
                        selected = wifiChannel,
                        onSelected = { wifiChannel = it },
                    )
                    Spacer(Modifier.height(8.dp))
                    val bwOptions = if (wifiMode == "bgn") {
                        listOf("auto" to "Auto", "20" to "20 MHz", "40" to "40 MHz")
                    } else {
                        listOf("20" to "20 MHz")
                    }
                    DropdownSelector(
                        label = "Bandwidth (Current: ${initial.wifiAdvCfg.wifiBandwidthCurrent} MHz)",
                        options = bwOptions,
                        selected = if (wifiMode != "bgn") "20" else wifiBandwidth,
                        onSelected = { wifiBandwidth = it },
                    )
                }
            }

            item {
                SectionCard(title = "WPS") {
                    SettingSwitchRow("Enable WPS", checked = wpsEn, onCheckedChange = { wpsEn = it })
                    if (wpsEn) {
                        InfoPairRow("WPS PIN", initial.wifiWPS.wpsPIN)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    runCatching { app.apiClient.triggerWpsPbc() }
                                        .onSuccess { onShowMessage("WPS PBC triggered.") }
                                        .onFailure { onShowMessage(it.message ?: "WPS PBC failed.") }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Trigger PBC Button") }
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    val disconnects = !wifiEn ||
                        ssid != initial.wifiBasicCfg.wifiSSID ||
                        (secMode != "none" && wifiPwd != initial.wifiBasicCfg.wifiPwd)
                    if (disconnects) confirmSave = true else submitWifi()
                },
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (isSaving) "Saving..." else "Save Wi-Fi Settings")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun WanAndModeTab(
    app: TendaF6App,
    initial: WanResponse,
    isSaving: Boolean,
    setSaving: (Boolean) -> Unit,
    onSaved: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var mode by remember(initial) { mutableStateOf(initial.wifiRelay.wifiRelayType) }
    var wanType by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanType) }
    var pppoeUser by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanPPPoEUser) }
    var pppoePwd by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanPPPoEPwd) }
    var serverName by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanServerName) }
    var serviceName by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanServiceName) }

    var wanIp by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanIP) }
    var wanMask by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanMask) }
    var wanGw by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanGateway) }
    var wanDns1 by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanDns1) }
    var wanDns2 by remember(initial) { mutableStateOf(initial.wanBasicCfg.wanDns2) }

    var confirmModeSwitch by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var scanResults by remember { mutableStateOf<List<WifiScanItemDto>>(emptyList()) }
    var selectedScanItem by remember { mutableStateOf<WifiScanItemDto?>(null) }
    var upstreamPwd by remember { mutableStateOf("") }

    selectedScanItem?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedScanItem = null },
            title = { Text("Bridge to ${item.wifiScanSSID.ifBlank { "Hidden Network" }}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "The router will reboot after connecting. If IP changes, use tendawifi.com to log back in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!item.wifiScanSecurityMode.equals("none", ignoreCase = true)) {
                        PasswordTextField(
                            value = upstreamPwd,
                            onValueChange = { upstreamPwd = it },
                            label = "Upstream Wi-Fi Password",
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    selectedScanItem = null
                    scope.launch {
                        setSaving(true)
                        val params = linkedMapOf(
                            "module1" to "wifiRelay",
                            "wifiRelayType" to mode,
                            "wifiRelaySSID" to item.wifiScanSSID,
                            "wifiRelayMAC" to item.wifiScanMAC,
                            "wifiRelayChannel" to item.wifiScanChannel,
                            "wifiRelaySecurityMode" to item.wifiScanSecurityMode,
                            "wifiRelayPwd" to if (item.wifiScanSecurityMode.equals("none", true)) "" else upstreamPwd,
                        )
                        if (mode == "wisp") {
                            params["module2"] = "wanBasicCfg"
                            params["wanType"] = wanType
                            params["wanPPPoEUser"] = pppoeUser
                            params["wanPPPoEPwd"] = pppoePwd
                            params["wanIP"] = wanIp
                            params["wanMask"] = wanMask
                            params["wanGateway"] = wanGw
                            params["wanDns1"] = wanDns1
                            params["wanDns2"] = wanDns2
                            params["wanServerName"] = serverName
                            params["wanServiceName"] = serviceName
                        }
                        runCatching { app.apiClient.setWan(params) }
                            .onSuccess { onShowMessage("Bridging command sent. Router is rebooting.") }
                            .onFailure { onShowMessage(it.message ?: "Failed to bridge.") }
                        setSaving(false)
                    }
                }) { Text("Connect & Reboot") }
            },
            dismissButton = {
                OutlinedButton(onClick = { selectedScanItem = null }) { Text("Cancel") }
            },
        )
    }

    if (confirmModeSwitch) {
        ConfirmActionDialog(
            title = "Switch Operating Mode?",
            message = "Switching to ${TendaSerializers.modeDisplayName(mode)} will reboot the router. You may need to reconnect using tendawifi.com.",
            confirmText = "Switch & Reboot",
            destructive = true,
            onDismiss = { confirmModeSwitch = false },
            onConfirm = {
                confirmModeSwitch = false
                scope.launch {
                    setSaving(true)
                    val settings = app.preferences.getSettings()
                    if (settings.autoSnapshotBeforeRisky) {
                        app.snapshotManager.takeSnapshot("Before Mode Switch → ${TendaSerializers.modeDisplayName(mode)}")
                    }
                    val params = linkedMapOf(
                        "module1" to "wifiRelay",
                        "wifiRelayType" to mode,
                    )
                    if (mode == "disabled") {
                        params["module2"] = "wanBasicCfg"
                        params["wanType"] = wanType
                        params["wanPPPoEUser"] = pppoeUser
                        params["wanPPPoEPwd"] = pppoePwd
                        params["wanIP"] = wanIp
                        params["wanMask"] = wanMask
                        params["wanGateway"] = wanGw
                        params["wanDns1"] = wanDns1
                        params["wanDns2"] = wanDns2
                        params["wanServerName"] = serverName
                        params["wanServiceName"] = serviceName
                    }
                    runCatching { app.apiClient.setWifiRelay(params) }
                        .onSuccess { onShowMessage("Operating mode changed. Router is rebooting.") }
                        .onFailure { onShowMessage(it.message ?: "Mode switch failed.") }
                    setSaving(false)
                }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "Operating Mode",
                subtitle = "Current: ${TendaSerializers.modeDisplayName(initial.wifiRelay.wifiRelayType)}",
            ) {
                DropdownSelector(
                    label = "Mode",
                    options = listOf(
                        "disabled" to "Router (Wired ISP)",
                        "wisp" to "WISP (Wireless ISP)",
                        "client+ap" to "Universal Repeater",
                        "ap" to "AP Mode",
                    ),
                    selected = mode,
                    onSelected = { mode = it },
                )
            }
        }

        if (mode == "wisp" || mode == "client+ap") {
            item {
                SectionCard(
                    title = "Select Upstream Wi-Fi",
                    subtitle = "Scan nearby networks (briefly pauses Wi-Fi during scan).",
                    badge = {
                        OutlinedButton(
                            enabled = !isScanning,
                            onClick = {
                                scope.launch {
                                    isScanning = true
                                    runCatching { app.apiClient.scanUpstreamWifi() }
                                        .onSuccess {
                                            scanResults = it.wifiScan.sortedByDescending { s ->
                                                TendaSerializers.signalDbmToPercent(s.wifiScanSignalStrength)
                                            }
                                            if (scanResults.isEmpty()) onShowMessage("No networks found.")
                                        }
                                        .onFailure { onShowMessage(it.message ?: "Scan timed out.") }
                                    isScanning = false
                                }
                            },
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.WifiFind, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scan")
                            }
                        }
                    },
                ) {
                    if (scanResults.isEmpty()) {
                        Text(
                            "Tap Scan to find upstream Wi-Fi networks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(scanResults) { item ->
                val pct = TendaSerializers.signalDbmToPercent(item.wifiScanSignalStrength)
                SectionCard(
                    modifier = Modifier.clickable {
                        upstreamPwd = ""
                        selectedScanItem = item
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.wifiScanSSID.ifBlank { "(Hidden)" }, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Ch ${item.wifiScanChannel} • ${item.wifiScanSecurityMode.uppercase()} • ${item.wifiScanMAC}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill(
                            text = "$pct%",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        if (mode == "disabled" || mode == "wisp") {
            item {
                val wanInfo = TendaSerializers.decodeWanStatus(initial.internetStatus.wanConnectStatus)
                SectionCard(
                    title = "Internet Connection",
                    subtitle = wanInfo.message,
                ) {
                    DropdownSelector(
                        label = "Connection Type",
                        options = listOf(
                            "pppoe" to "PPPoE",
                            "dhcp" to "Dynamic IP (DHCP)",
                            "static" to "Static IP Address",
                        ),
                        selected = wanType,
                        onSelected = { wanType = it },
                    )
                    Spacer(Modifier.height(10.dp))
                    when (wanType) {
                        "pppoe" -> {
                            OutlinedTextField(
                                value = pppoeUser,
                                onValueChange = { pppoeUser = it },
                                label = { Text("ISP Username") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            PasswordTextField(
                                value = pppoePwd,
                                onValueChange = { pppoePwd = it },
                                label = "ISP Password",
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = serverName,
                                onValueChange = { serverName = it },
                                label = { Text("Server Name (Optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = serviceName,
                                onValueChange = { serviceName = it },
                                label = { Text("Service Name (Optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        "static" -> {
                            OutlinedTextField(value = wanIp, onValueChange = { wanIp = it }, label = { Text("WAN IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = wanMask, onValueChange = { wanMask = it }, label = { Text("Subnet Mask") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = wanGw, onValueChange = { wanGw = it }, label = { Text("Default Gateway") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = wanDns1, onValueChange = { wanDns1 = it }, label = { Text("Preferred DNS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = wanDns2, onValueChange = { wanDns2 = it }, label = { Text("Alternate DNS (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        else -> {
                            Text(
                                "IP address is obtained automatically from your ISP modem.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val hostMac = initial.wanAdvCfg.macHost
                                if (hostMac.isBlank()) {
                                    onShowMessage("Host MAC not available.")
                                } else {
                                    runCatching { app.apiClient.cloneMac(hostMac) }
                                        .onSuccess { onShowMessage("Cloned MAC $hostMac successfully.") }
                                        .onFailure { onShowMessage(it.message ?: "MAC clone failed.") }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Quick Clone This Device MAC")
                    }
                }
            }
        }

        if (mode == "disabled" || mode == "ap") {
            item {
                Button(
                    onClick = {
                        if (mode != initial.wifiRelay.wifiRelayType) {
                            confirmModeSwitch = true
                        } else {
                            scope.launch {
                                setSaving(true)
                                val params = linkedMapOf(
                                    "module1" to "wifiRelay",
                                    "wifiRelayType" to mode,
                                )
                                if (mode == "disabled") {
                                    params["module2"] = "wanBasicCfg"
                                    params["wanType"] = wanType
                                    params["wanPPPoEUser"] = pppoeUser
                                    params["wanPPPoEPwd"] = pppoePwd
                                    params["wanIP"] = wanIp
                                    params["wanMask"] = wanMask
                                    params["wanGateway"] = wanGw
                                    params["wanDns1"] = wanDns1
                                    params["wanDns2"] = wanDns2
                                    params["wanServerName"] = serverName
                                    params["wanServiceName"] = serviceName
                                }
                                runCatching {
                                    app.apiClient.setWan(params)
                                    app.repository.logEvent("ADMIN", "Internet Updated", "Saved WAN settings ($wanType).")
                                }.onSuccess {
                                    onShowMessage("Internet settings saved.")
                                    onSaved()
                                }.onFailure {
                                    onShowMessage(it.message ?: "Failed to save WAN settings.")
                                }
                                setSaving(false)
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isSaving) "Saving..." else "Save Internet / Mode Settings")
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
