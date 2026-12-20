package com.tendaf6.manager.ui.screens.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.tendaf6.manager.core.router.WifiResponse
import com.tendaf6.manager.ui.components.BackendFeatureBadge
import com.tendaf6.manager.ui.components.CircleIconButton
import com.tendaf6.manager.ui.components.ConfirmActionDialog
import com.tendaf6.manager.ui.components.DropdownSelector
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.PasswordTextField
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.SettingSwitchRow
import com.tendaf6.manager.ui.components.TimeWindowSelector
import com.tendaf6.manager.ui.screens.network.ChannelOptimizerDialog
import com.tendaf6.manager.ui.screens.network.WifiQrDialog
import com.tendaf6.manager.ui.theme.AppPastels
import kotlinx.coroutines.launch

/** Shared Stitch-styled top header for every focused single-purpose settings screen. */
@Composable
fun PastelDetailScreen(
    title: String,
    subtitle: String? = null,
    isRefreshing: Boolean = false,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CircleIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onClick = onBack)
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = AppPastels.slateLabel)
                }
            }
            if (trailing != null) trailing() else Spacer(Modifier.width(40.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().height(2.dp)) {
            androidx.compose.animation.AnimatedVisibility(visible = isRefreshing, enter = fadeIn(), exit = fadeOut()) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = AppPastels.primaryRing,
                    trackColor = AppPastels.surfaceMuted,
                )
            }
        }
        content(PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp))
    }
}

/** 1. Primary Wi-Fi Setup ONLY */
@Composable
fun WifiSetupOnlyScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.wifiCache.value
    var wifi by remember { mutableStateOf(cached) }
    var wifiEn by remember { mutableStateOf(cached?.wifiEn?.wifiEn != "false") }
    var ssid by remember { mutableStateOf(cached?.wifiBasicCfg?.wifiSSID.orEmpty()) }
    var hideSsid by remember { mutableStateOf(cached?.wifiBasicCfg?.wifiHideSSID == "true") }
    var secMode by remember { mutableStateOf(cached?.wifiBasicCfg?.wifiSecurityMode?.ifBlank { "wpa&wpa2" } ?: "wpa&wpa2") }
    var pwd by remember { mutableStateOf(cached?.wifiBasicCfg?.wifiPwd.orEmpty()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var confirmSave by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) {
            isLoading = false
            return@LaunchedEffect
        }
        runCatching { app.apiClient.getWifi(userInitiated = true) }
            .onSuccess { res ->
                wifi = res
                wifiEn = res.wifiEn.wifiEn == "true"
                ssid = res.wifiBasicCfg.wifiSSID
                hideSsid = res.wifiBasicCfg.wifiHideSSID == "true"
                secMode = res.wifiBasicCfg.wifiSecurityMode
                pwd = res.wifiBasicCfg.wifiPwd
            }
            .onFailure { if (wifi == null) onShowMessage(it.message ?: "Failed to load Wi-Fi.") }
        isLoading = false
    }

    if (showQr && wifi != null) {
        WifiQrDialog(wifi = wifi!!, onDismiss = { showQr = false })
    }

    fun save() {
        scope.launch {
            isSaving = true
            val params = linkedMapOf(
                "module1" to "wifiEn",
                "wifiEn" to if (wifiEn) "true" else "false",
                "module2" to "wifiBasicCfg",
                "wifiSSID" to ssid.trim(),
                "wifiSecurityMode" to secMode,
                "wifiPwd" to pwd,
                "wifiHideSSID" to if (hideSsid) "true" else "false",
            )
            runCatching {
                app.apiClient.setWifi(params)
                app.repository.logEvent("ADMIN", "Wi-Fi Updated", "Saved primary Wi-Fi \"$ssid\".")
            }.onSuccess { onShowMessage("Primary Wi-Fi saved.") }
                .onFailure { onShowMessage(it.message ?: "Save failed.") }
            isSaving = false
        }
    }

    if (confirmSave) {
        ConfirmActionDialog(
            title = "Apply Wi-Fi Changes?",
            message = "Changing Wi-Fi power, name, or password will temporarily disconnect wireless devices.",
            confirmText = "Apply",
            destructive = !wifiEn,
            onDismiss = { confirmSave = false },
            onConfirm = { confirmSave = false; save() },
        )
    }

    PastelDetailScreen(
        title = "Wi-Fi Setup",
        isRefreshing = isLoading,
        onBack = onBack,
        trailing = {
            CircleIconButton(Icons.Outlined.QrCode2, "Share QR", onClick = { if (wifi != null) showQr = true })
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionCard(containerColor = AppPastels.lavender, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow("Wi-Fi Radio Enabled", checked = wifiEn, onCheckedChange = { wifiEn = it })
                }
            }
            item {
                SectionCard(title = "Primary Network") {
                    OutlinedTextField(
                        value = ssid,
                        onValueChange = { if (it.length <= 32) ssid = it },
                        label = { Text("Wi-Fi Name (SSID)") },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingSwitchRow("Hide Wi-Fi Network", checked = hideSsid, onCheckedChange = { hideSsid = it })
                    Spacer(Modifier.height(8.dp))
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
                        Spacer(Modifier.height(10.dp))
                        PasswordTextField(
                            value = pwd,
                            onValueChange = { if (it.length <= 63) pwd = it },
                            label = "Wi-Fi Password (8–63 chars)",
                        )
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        val orig = wifi?.wifiBasicCfg
                        val disconnects = !wifiEn || ssid != orig?.wifiSSID || (secMode != "none" && pwd != orig?.wifiPwd)
                        if (disconnects) confirmSave = true else save()
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save Primary Wi-Fi") }
            }
        }
    }
}

/** 2. Guest / Multi-SSID Wi-Fi ONLY */
@Composable
fun GuestWifiOnlyScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.wifiCache.value
    var wifi by remember { mutableStateOf(cached) }
    var multiEn by remember { mutableStateOf(cached?.multiSSID?.multiWifiEnable == "1") }
    var multiSsid by remember { mutableStateOf(cached?.multiSSID?.multiWifiSSID.orEmpty()) }
    var multiPwd by remember { mutableStateOf(cached?.multiSSID?.multiWifiPwd.orEmpty()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) {
            isLoading = false
            return@LaunchedEffect
        }
        runCatching { app.apiClient.getWifi(userInitiated = true) }
            .onSuccess { res ->
                wifi = res
                multiEn = res.multiSSID.multiWifiEnable == "1"
                multiSsid = res.multiSSID.multiWifiSSID
                multiPwd = res.multiSSID.multiWifiPwd
            }
            .onFailure { if (wifi == null) onShowMessage(it.message ?: "Failed to load Guest Wi-Fi.") }
        isLoading = false
    }

    if (showQr && wifi != null) {
        val fakeGuest = wifi!!.copy(
            multiSSID = wifi!!.multiSSID.copy(
                multiWifiEnable = if (multiEn) "1" else "0",
                multiWifiSSID = multiSsid,
                multiWifiPwd = multiPwd,
            )
        )
        WifiQrDialog(wifi = fakeGuest, onDismiss = { showQr = false })
    }

    PastelDetailScreen(
        title = "Guest Wi-Fi",
        isRefreshing = isLoading,
        onBack = onBack,
        trailing = {
            CircleIconButton(Icons.Outlined.QrCode2, "Share QR", onClick = { if (wifi != null) showQr = true })
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionCard(containerColor = AppPastels.coral, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow(
                        title = "Enable Guest Wi-Fi",
                        subtitle = "Isolated 2.4GHz network for visitors",
                        checked = multiEn,
                        onCheckedChange = { multiEn = it },
                    )
                }
            }
            if (multiEn) {
                item {
                    SectionCard(title = "Guest Network Details") {
                        OutlinedTextField(
                            value = multiSsid,
                            onValueChange = { if (it.length <= 32) multiSsid = it },
                            label = { Text("Guest Wi-Fi Name") },
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        PasswordTextField(
                            value = multiPwd,
                            onValueChange = { if (it.length <= 63) multiPwd = it },
                            label = "Guest Password (8–63 chars)",
                        )
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            runCatching {
                                app.apiClient.toggleGuestWifi(multiEn, multiSsid.trim(), multiPwd)
                            }.onSuccess { onShowMessage("Guest Wi-Fi updated.") }
                                .onFailure { onShowMessage(it.message ?: "Save failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save Guest Wi-Fi") }
            }
        }
    }
}

/** 3. Signal Strength, Channel Optimizer & WPS ONLY */
@Composable
fun WifiAdvancedOnlyScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.wifiCache.value
    var wifi by remember { mutableStateOf(cached) }
    var wifiPower by remember { mutableStateOf(cached?.wifiPower?.wifiPower?.ifBlank { "high" } ?: "high") }
    var wifiMode by remember { mutableStateOf(cached?.wifiAdvCfg?.wifiMode?.ifBlank { "bgn" } ?: "bgn") }
    var wifiChannel by remember { mutableStateOf(cached?.wifiAdvCfg?.wifiChannel?.ifBlank { "auto" } ?: "auto") }
    var wifiBandwidth by remember { mutableStateOf(cached?.wifiAdvCfg?.wifiBandwidth?.ifBlank { "auto" } ?: "auto") }
    var wpsEn by remember { mutableStateOf(cached?.wifiWPS?.wpsEn == "true") }
    var showOptimizer by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) {
            isLoading = false
            return@LaunchedEffect
        }
        runCatching { app.apiClient.getWifi(userInitiated = true) }
            .onSuccess { res ->
                wifi = res
                wifiPower = res.wifiPower.wifiPower.ifBlank { "high" }
                wifiMode = res.wifiAdvCfg.wifiMode
                wifiChannel = res.wifiAdvCfg.wifiChannel
                wifiBandwidth = res.wifiAdvCfg.wifiBandwidth
                wpsEn = res.wifiWPS.wpsEn == "true"
            }
            .onFailure { if (wifi == null) onShowMessage(it.message ?: "Failed to load radio settings.") }
        isLoading = false
    }

    val maxCh = wifi?.wifiAdvCfg?.wifiMaxChannel?.toIntOrNull() ?: 11
    if (showOptimizer) {
        ChannelOptimizerDialog(
            app = app,
            currentChannel = wifi?.wifiAdvCfg?.wifiChannelCurrent ?: "auto",
            maxChannel = maxCh,
            onDismiss = { showOptimizer = false },
            onApplyChannel = { ch ->
                wifiChannel = ch.toString()
                showOptimizer = false
                onShowMessage("Selected Channel $ch — tap Save Radio Settings.")
            },
        )
    }

    PastelDetailScreen(
        title = "Signal & Channel",
        isRefreshing = isLoading,
        onBack = onBack,
        trailing = {
            CircleIconButton(Icons.Outlined.Radar, "Channel Scan", onClick = { showOptimizer = true })
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionCard(
                    title = "Signal Strength",
                    subtitle = "Low (78%) • Medium (92%) • High (100%)",
                    badge = { BackendFeatureBadge() },
                    containerColor = AppPastels.mintAqua,
                    contentColor = AppPastels.onPastel,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("low" to "Low", "normal" to "Medium", "high" to "High").forEach { (v, l) ->
                            FilterChip(selected = wifiPower == v, onClick = { wifiPower = v }, label = { Text(l) })
                        }
                    }
                }
            }
            item {
                SectionCard(title = "Channel & Bandwidth") {
                    OutlinedButton(onClick = { showOptimizer = true }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Radar, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Best 2.4GHz Channel")
                    }
                    Spacer(Modifier.height(10.dp))
                    DropdownSelector("Network Mode", listOf("bgn" to "11b/g/n", "bg" to "11b/g", "g" to "11g", "b" to "11b"), wifiMode, { wifiMode = it })
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector(
                        "Channel (Current: ${wifi?.wifiAdvCfg?.wifiChannelCurrent.orEmpty()})",
                        listOf("auto" to "Auto") + (1..maxCh).map { "$it" to "Channel $it" },
                        wifiChannel,
                        { wifiChannel = it },
                    )
                    Spacer(Modifier.height(8.dp))
                    val bwOpts = if (wifiMode == "bgn") listOf("auto" to "Auto", "20" to "20 MHz", "40" to "40 MHz") else listOf("20" to "20 MHz")
                    DropdownSelector(
                        "Bandwidth (Current: ${wifi?.wifiAdvCfg?.wifiBandwidthCurrent.orEmpty()} MHz)",
                        bwOpts,
                        if (wifiMode != "bgn") "20" else wifiBandwidth,
                        { wifiBandwidth = it },
                    )
                }
            }
            item {
                SectionCard(title = "WPS") {
                    SettingSwitchRow("Enable WPS", checked = wpsEn, onCheckedChange = { wpsEn = it })
                    if (wpsEn) {
                        InfoPairRow("WPS PIN", wifi?.wifiWPS?.wpsPIN.orEmpty())
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    runCatching { app.apiClient.triggerWpsPbc() }
                                        .onSuccess { onShowMessage("WPS PBC triggered.") }
                                        .onFailure { onShowMessage(it.message ?: "WPS failed.") }
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Trigger PBC Button") }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val params = linkedMapOf(
                                "module4" to "wifiAdvCfg",
                                "wifiMode" to wifiMode,
                                "wifiChannel" to wifiChannel,
                                "wifiBandwidth" to wifiBandwidth,
                                "module5" to "wifiWPS",
                                "wpsEn" to if (wpsEn) "true" else "false",
                                "module6" to "wifiPower",
                                "wifiPower" to wifiPower,
                            )
                            runCatching { app.apiClient.setWifi(params) }
                                .onSuccess { onShowMessage("Radio settings saved.") }
                                .onFailure { onShowMessage(it.message ?: "Save failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save Radio Settings") }
            }
        }
    }
}

/** 4. Router Wi-Fi Sleep Schedule ONLY */
@Composable
fun WifiScheduleOnlyScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.wifiCache.value
    var timeEn by remember { mutableStateOf(cached?.wifiTime?.wifiTimeEn == "true") }
    val cachedParts = cached?.wifiTime?.wifiTimeClose?.split("-").orEmpty()
    var startTime by remember { mutableStateOf(cachedParts.getOrElse(0) { "00:00" }) }
    var endTime by remember { mutableStateOf(cachedParts.getOrElse(1) { "07:00" }) }
    var timeDate by remember { mutableStateOf(cached?.wifiTime?.wifiTimeDate?.padEnd(8, '0')?.take(8) ?: "11111111") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) {
            isLoading = false
            return@LaunchedEffect
        }
        runCatching { app.apiClient.getWifi(userInitiated = true) }
            .onSuccess { res ->
                timeEn = res.wifiTime.wifiTimeEn == "true"
                val parts = res.wifiTime.wifiTimeClose.split("-")
                startTime = parts.getOrElse(0) { "00:00" }
                endTime = parts.getOrElse(1) { "07:00" }
                timeDate = res.wifiTime.wifiTimeDate.padEnd(8, '0').take(8)
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load Wi-Fi schedule.") }
        isLoading = false
    }

    PastelDetailScreen(title = "Wi-Fi Sleep Schedule", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionCard(containerColor = AppPastels.mintAqua, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow(
                        title = "Enable Wi-Fi Schedule",
                        subtitle = "Runs inside the router automatically at night",
                        checked = timeEn,
                        onCheckedChange = { timeEn = it },
                    )
                }
            }
            if (timeEn) {
                item {
                    SectionCard(title = "Off Window & Days", subtitle = "Tap a time to open the clock picker") {
                        TimeWindowSelector(
                            startLabel = "Off From",
                            endLabel = "Until",
                            startTime = startTime,
                            endTime = endTime,
                            dayMask = timeDate,
                            onStartTimeChange = { startTime = it },
                            onEndTimeChange = { endTime = it },
                            onDayMaskChange = { timeDate = it },
                        )
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val params = linkedMapOf(
                                "module3" to "wifiTime",
                                "wifiTimeEn" to if (timeEn) "true" else "false",
                                "wifiTimeClose" to "$startTime-$endTime",
                                "wifiTimeDate" to timeDate,
                            )
                            runCatching { app.apiClient.setWifi(params) }
                                .onSuccess { onShowMessage("Wi-Fi schedule saved.") }
                                .onFailure { onShowMessage(it.message ?: "Save failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save Schedule") }
            }
        }
    }
}
