package com.tendaf6.manager.ui.screens.more

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.core.router.RouterCredentials
import com.tendaf6.manager.core.router.SysToolsResponse
import com.tendaf6.manager.core.router.TendaConstants
import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.data.AppSettings
import com.tendaf6.manager.data.RefreshInterval
import com.tendaf6.manager.data.ThemeMode
import com.tendaf6.manager.ui.components.ConfirmActionDialog
import com.tendaf6.manager.ui.components.DropdownSelector
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.PasswordTextField
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.SettingSwitchRow
import com.tendaf6.manager.ui.components.TypedConfirmDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemAdminScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<SysToolsResponse?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    // Editable fields
    var oldPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var cfmPwd by remember { mutableStateOf("") }

    var wanMtu by remember { mutableStateOf("1492") }
    var macClone by remember { mutableStateOf("default") }
    var manualWanMac by remember { mutableStateOf("") }
    var wanSpeed by remember { mutableStateOf("Auto") }

    var lanIp by remember { mutableStateOf("192.168.0.1") }
    var lanMask by remember { mutableStateOf("255.255.255.0") }
    var dhcpEn by remember { mutableStateOf(true) }
    var dhcpStart by remember { mutableStateOf("192.168.0.110") }
    var dhcpEnd by remember { mutableStateOf("192.168.0.210") }
    var lanDns1 by remember { mutableStateOf("1.1.1.1") }
    var lanDns2 by remember { mutableStateOf("") }

    var remoteEn by remember { mutableStateOf(false) }
    var remoteType by remember { mutableStateOf("any") }
    var remoteIp by remember { mutableStateOf("") }
    var remotePort by remember { mutableStateOf("8888") }

    var timeZone by remember { mutableStateOf("51") }
    var autoMaintenance by remember { mutableStateOf(true) }

    var confirmReboot by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmLanSave by remember { mutableStateOf(false) }
    var syslogDialogText by remember { mutableStateOf<String?>(null) }

    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
    val snapshots by app.database.configSnapshotDao().observeAll().collectAsState(initial = emptyList())
    val snapFmt = remember { java.text.SimpleDateFormat("MMM dd, HH:mm", java.util.Locale.US) }

    // SAF launchers for Backup, Restore & Firmware Upgrade
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = app.apiClient.downloadConfigBackup()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }
            }.onSuccess { onShowMessage("Config backup saved.") }
                .onFailure { onShowMessage(it.message ?: "Backup failed.") }
        }
    }

    val syslogExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val txt = syslogDialogText ?: app.apiClient.downloadSyslog()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray()) }
                }
            }.onSuccess { onShowMessage("System log exported.") }
                .onFailure { onShowMessage(it.message ?: "Export failed.") }
        }
    }

    val restoreCfgLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.readBytes()
                } ?: error("Could not read file.")
                app.apiClient.uploadConfigBackup("RouterCfm.cfg", bytes)
            }.onSuccess { res ->
                if (res.errCode == "100") onShowMessage("Config restored. Router is rebooting.")
                else onShowMessage("Restore response: errCode=${res.errCode}")
            }.onFailure { onShowMessage(it.message ?: "Restore failed.") }
        }
    }

    val firmwareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.readBytes()
                } ?: error("Could not read firmware file.")
                app.apiClient.uploadFirmware("firmware.bin", bytes)
            }.onSuccess { res ->
                when (res.errCode) {
                    "100" -> onShowMessage("Firmware uploaded. Do NOT power off while rebooting!")
                    "201" -> onShowMessage("Firmware file error. Router will reboot.")
                    "203" -> onShowMessage("Firmware file is too large.")
                    else -> onShowMessage("Upgrade response: errCode=${res.errCode}")
                }
            }.onFailure { onShowMessage(it.message ?: "Upgrade failed.") }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { app.apiClient.getSysTools(userInitiated = true) }
            .onSuccess { res ->
                data = res
                wanMtu = res.wanAdvCfg.wanMTU
                macClone = res.wanAdvCfg.macClone
                manualWanMac = res.wanAdvCfg.macCurrentWan
                wanSpeed = res.wanAdvCfg.wanSpeed
                lanIp = res.lanCfg.lanIP
                lanMask = res.lanCfg.lanMask
                dhcpEn = res.lanCfg.dhcpEn == "true"
                dhcpStart = res.lanCfg.lanDhcpStartIP
                dhcpEnd = res.lanCfg.lanDhcpEndIP
                lanDns1 = res.lanCfg.lanDns1
                lanDns2 = res.lanCfg.lanDns2
                remoteEn = res.remoteWeb.remoteWebEn == "true"
                remoteType = res.remoteWeb.remoteWebType
                remoteIp = res.remoteWeb.remoteWebIP
                remotePort = res.remoteWeb.remoteWebPort
                timeZone = res.sysTime.sysTimeZone
                autoMaintenance = res.softWare.autoMaintenanceEn == "true"
            }
            .onFailure { onShowMessage(it.message ?: "Failed to load system settings.") }
        isLoading = false
    }

    fun submitSysTools() {
        val current = data ?: return
        if (newPwd.isNotEmpty() && newPwd != cfmPwd) {
            onShowMessage("New password and confirm password do not match.")
            return
        }
        scope.launch {
            isSaving = true
            val isAp = current.wifiRelay.wifiRelayType == "ap" || current.wifiRelay.wifiRelayType == "client+ap"
            val params = linkedMapOf<String, String>()

            if (newPwd.isNotEmpty() || current.loginAuth.hasLoginPwd == "false") {
                params["module1"] = "loginAuth"
                params["newPwd"] = TendaSerializers.encodePasswordBase64(newPwd)
                if (current.loginAuth.hasLoginPwd == "true") {
                    params["oldPwd"] = TendaSerializers.encodePasswordBase64(oldPwd)
                }
            }
            if (!isAp) {
                val chosenMac = when (macClone) {
                    "clone" -> current.wanAdvCfg.macHost
                    "default" -> current.wanAdvCfg.macRouter
                    else -> manualWanMac
                }
                params["module2"] = "wanAdvCfg"
                params["wanServerName"] = current.wanAdvCfg.wanServerName
                params["wanServiceName"] = current.wanAdvCfg.wanServiceName
                params["wanMTU"] = wanMtu.trim()
                params["macClone"] = macClone
                params["wanMAC"] = TendaSerializers.normalizeMac(chosenMac)
                params["wanSpeed"] = wanSpeed

                params["module3"] = "lanCfg"
                params["lanIP"] = lanIp.trim()
                params["lanMask"] = lanMask.trim()
                params["dhcpEn"] = if (dhcpEn) "true" else "false"
                params["lanDhcpStartIP"] = dhcpStart.trim()
                params["lanDhcpEndIP"] = dhcpEnd.trim()
                params["lanDns1"] = lanDns1.trim()
                params["lanDns2"] = lanDns2.trim()

                params["module4"] = "remoteWeb"
                params["remoteWebEn"] = if (remoteEn) "true" else "false"
                params["remoteWebType"] = remoteType
                params["remoteWebIP"] = remoteIp.trim()
                params["remoteWebPort"] = remotePort.trim()
            }
            params["module5"] = "sysTime"
            params["sysTimeZone"] = timeZone
            params["module6"] = "softWare"
            params["autoMaintenanceEn"] = if (autoMaintenance) "true" else "false"

            runCatching {
                val rebootNeeded = app.apiClient.setSysTools(params)
                if (newPwd.isNotEmpty()) {
                    val newCreds = RouterCredentials(
                        host = lanIp.trim(),
                        password = newPwd,
                        requiresPassword = true,
                    )
                    app.credentialStore.save(newCreds)
                    app.apiClient.sessionManager.updateCredentials(newCreds)
                    oldPwd = ""; newPwd = ""; cfmPwd = ""
                } else if (lanIp.trim() != current.lanCfg.lanIP) {
                    app.credentialStore.load()?.let {
                        val updated = it.copy(host = lanIp.trim())
                        app.credentialStore.save(updated)
                        app.apiClient.sessionManager.updateCredentials(updated)
                    }
                }
                rebootNeeded
            }.onSuccess { rebootNeeded ->
                onShowMessage(if (rebootNeeded) "Saved. Router is rebooting to apply changes." else "System settings saved.")
            }.onFailure {
                onShowMessage(it.message ?: "Failed to save system settings.")
            }
            isSaving = false
        }
    }

    if (confirmLanSave) {
        ConfirmActionDialog(
            title = "Change LAN IP?",
            message = "Changing LAN IP to $lanIp will reboot the router and update the app connection address.",
            confirmText = "Save & Reboot",
            destructive = true,
            onDismiss = { confirmLanSave = false },
            onConfirm = {
                confirmLanSave = false
                scope.launch {
                    if (settings.autoSnapshotBeforeRisky) {
                        app.snapshotManager.takeSnapshot("Before LAN IP change ($lanIp)")
                    }
                    submitSysTools()
                }
            },
        )
    }

    if (confirmReboot) {
        ConfirmActionDialog(
            title = "Reboot Router?",
            message = "Internet and Wi-Fi will drop for ~45–60 seconds while the router restarts.",
            confirmText = "Reboot",
            destructive = true,
            onDismiss = { confirmReboot = false },
            onConfirm = {
                confirmReboot = false
                scope.launch {
                    runCatching { app.apiClient.reboot() }
                        .onSuccess { onShowMessage("Reboot command sent.") }
                        .onFailure { onShowMessage(it.message ?: "Reboot failed.") }
                }
            },
        )
    }

    if (confirmReset) {
        TypedConfirmDialog(
            title = "Factory Reset Router?",
            message = "This ERASES all PPPoE, Wi-Fi, device names, and rules, resetting the Tenda F6 to factory defaults (192.168.0.1).",
            requiredWord = "RESET",
            confirmText = "Factory Reset",
            onDismiss = { confirmReset = false },
            onConfirm = {
                confirmReset = false
                scope.launch {
                    if (settings.autoSnapshotBeforeRisky) {
                        app.snapshotManager.takeSnapshot("Before Factory Reset")
                    }
                    runCatching { app.apiClient.factoryReset() }
                        .onSuccess { onShowMessage("Factory reset initiated. Reconnect to default Wi-Fi after ~60s.") }
                        .onFailure { onShowMessage(it.message ?: "Factory reset failed.") }
                }
            },
        )
    }

    syslogDialogText?.let { logTxt ->
        AlertDialog(
            onDismissRequest = { syslogDialogText = null },
            title = { Text("Router System Log") },
            text = {
                Text(
                    text = logTxt,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Button(onClick = { syslogExportLauncher.launch("RouterSystem.log") }) {
                    Text("Export .log")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { syslogDialogText = null }) { Text("Close") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("System & Maintenance") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(title = "Admin Login Password") {
                    if (data?.loginAuth?.hasLoginPwd == "true") {
                        PasswordTextField(oldPwd, { oldPwd = it }, "Current Password")
                        Spacer(Modifier.height(6.dp))
                    }
                    PasswordTextField(newPwd, { newPwd = it }, "New Password (leave blank to keep)")
                    Spacer(Modifier.height(6.dp))
                    PasswordTextField(cfmPwd, { cfmPwd = it }, "Confirm New Password")
                }
            }

            item {
                SectionCard(title = "WAN Parameters") {
                    OutlinedTextField(
                        value = wanMtu,
                        onValueChange = { wanMtu = it.filter(Char::isDigit).take(4) },
                        label = { Text("MTU (576–1492 PPPoE / 1500)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector(
                        label = "MAC Address Clone",
                        options = listOf("default" to "Restore Default MAC", "clone" to "Clone This Host MAC", "manual" to "Manual MAC"),
                        selected = macClone,
                        onSelected = { macClone = it },
                    )
                    if (macClone == "manual") {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = manualWanMac, onValueChange = { manualWanMac = it }, label = { Text("Custom WAN MAC") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector(
                        label = "WAN Port Speed (Current: ${data?.wanAdvCfg?.wanSpeedCurrent.orEmpty()})",
                        options = listOf(
                            "Auto" to "Auto-negotiation",
                            "100" to "100 Mbps Full Duplex",
                            "-100" to "100 Mbps Half Duplex",
                            "10" to "10 Mbps Full Duplex",
                            "-10" to "10 Mbps Half Duplex",
                        ),
                        selected = wanSpeed,
                        onSelected = { wanSpeed = it },
                    )
                }
            }

            item {
                SectionCard(title = "LAN & DHCP Server") {
                    OutlinedTextField(value = lanIp, onValueChange = { lanIp = it }, label = { Text("LAN IP Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = lanMask, onValueChange = { lanMask = it }, label = { Text("Subnet Mask") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    SettingSwitchRow("DHCP Server Enabled", checked = dhcpEn, onCheckedChange = { dhcpEn = it })
                    if (dhcpEn) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = dhcpStart, onValueChange = { dhcpStart = it }, label = { Text("Start IP") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = dhcpEnd, onValueChange = { dhcpEnd = it }, label = { Text("End IP") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = lanDns1, onValueChange = { lanDns1 = it }, label = { Text("DNS 1") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = lanDns2, onValueChange = { lanDns2 = it }, label = { Text("DNS 2") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Remote Web Management") {
                    SettingSwitchRow("Enable Remote Web Admin", checked = remoteEn, onCheckedChange = { remoteEn = it })
                    if (remoteEn) {
                        Spacer(Modifier.height(6.dp))
                        DropdownSelector(
                            label = "Allowed Management IP",
                            options = listOf("any" to "All IPs", "specified" to "Specific IP"),
                            selected = remoteType,
                            onSelected = { remoteType = it },
                        )
                        if (remoteType == "specified") {
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = remoteIp, onValueChange = { remoteIp = it }, label = { Text("Remote IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = remotePort, onValueChange = { remotePort = it.filter(Char::isDigit).take(5) }, label = { Text("Port (1–65534)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            item {
                SectionCard(title = "Date, Time & Auto-Maintenance") {
                    DropdownSelector(
                        label = "Time Zone",
                        options = TendaConstants.TIME_ZONES.map { it.value to it.label },
                        selected = timeZone,
                        onSelected = { timeZone = it },
                    )
                    Spacer(Modifier.height(6.dp))
                    InfoPairRow("Router Time", data?.sysTime?.sysTimecurrentTime.orEmpty())
                    SettingSwitchRow(
                        title = "Router Auto-Maintenance",
                        subtitle = "Auto-reboot daily between 02:00–05:30 AM when idle (< 3 KB/s).",
                        checked = autoMaintenance,
                        onCheckedChange = { autoMaintenance = it },
                    )
                }
            }

            item {
                Button(
                    onClick = {
                        if (lanIp.trim() != data?.lanCfg?.lanIP) confirmLanSave = true else submitSysTools()
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (isSaving) "Saving..." else "Save System Settings") }
            }

            item {
                SectionCard(title = "Backup, Logs & Firmware", subtitle = "Firmware: ${data?.softWare?.softVersion.orEmpty()}") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { backupLauncher.launch("RouterCfm.cfg") }, modifier = Modifier.weight(1f)) { Text("Backup .cfg") }
                        OutlinedButton(onClick = { restoreCfgLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) { Text("Restore .cfg") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            scope.launch {
                                runCatching { app.apiClient.downloadSyslog() }
                                    .onSuccess { syslogDialogText = it }
                                    .onFailure { onShowMessage(it.message ?: "Failed to load log.") }
                            }
                        }, modifier = Modifier.weight(1f)) { Text("View Syslog") }
                        OutlinedButton(onClick = { firmwareLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) { Text("Upgrade .bin") }
                    }
                }
            }

            item {
                SectionCard(
                    title = "Config Snapshots (${snapshots.size})",
                    subtitle = "Automatically saved locally before risky changes (LAN IP, Mode Switch, Reset).",
                ) {
                    SettingSwitchRow(
                        title = "Auto-Snapshot Before Risky Changes",
                        checked = settings.autoSnapshotBeforeRisky,
                        onCheckedChange = { scope.launch { app.preferences.setAutoSnapshotBeforeRisky(it) } },
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                app.snapshotManager.takeSnapshot("Manual Snapshot")
                                    .onSuccess { onShowMessage("Snapshot saved (${it.sizeBytes} bytes).") }
                                    .onFailure { onShowMessage(it.message ?: "Snapshot failed.") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Save Snapshot Now") }
                    snapshots.take(5).forEach { snap ->
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(snap.reason, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${snapFmt.format(java.util.Date(snap.timestampMs))} • ${snap.sizeBytes / 1024} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    app.snapshotManager.restoreSnapshot(snap)
                                        .onSuccess { code ->
                                            onShowMessage(if (code == "100") "Snapshot restored. Router rebooting." else "Restore code=$code")
                                        }
                                        .onFailure { onShowMessage(it.message ?: "Restore failed.") }
                                }
                            }) { Text("Restore") }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Danger Zone") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { confirmReboot = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f),
                        ) { Text("Reboot Router") }
                        OutlinedButton(
                            onClick = { confirmReset = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f),
                        ) { Text("Factory Reset") }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onLoggedOut: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
    var confirmLogout by remember { mutableStateOf(false) }

    if (confirmLogout) {
        ConfirmActionDialog(
            title = "Disconnect & Forget Router?",
            message = "This will log out of the router and clear your saved encrypted password from this phone.",
            confirmText = "Disconnect",
            destructive = true,
            onDismiss = { confirmLogout = false },
            onConfirm = {
                confirmLogout = false
                scope.launch {
                    app.repository.saveAndClearAll()
                    onLoggedOut()
                }
            },
        )
    }

    PastelDetailScreen(title = "Theme & App Settings", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(title = "Appearance", subtitle = "Default follows your phone's system theme.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = {
                                    scope.launch { app.preferences.setThemeMode(mode) }
                                },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(
                    title = "Live Update Interval",
                    subtitle = "How often Dashboard & Devices refresh while the app is open. 2s is fast; 3s matches the web UI; 5s is gentlest on the router.",
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RefreshInterval.entries.forEach { interval ->
                            FilterChip(
                                selected = settings.refreshInterval == interval,
                                onClick = {
                                    scope.launch { app.preferences.setRefreshInterval(interval) }
                                },
                                label = { Text(interval.label) },
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Session Safety") {
                    SettingSwitchRow(
                        title = "Auto-Logout When App Closes",
                        subtitle = "Frees one of the router's 4 admin slots whenever you leave the app.",
                        checked = settings.autoLogoutOnBackground,
                        onCheckedChange = { scope.launch { app.preferences.setAutoLogoutOnBackground(it) } },
                    )
                    InfoPairRow("Saved Router IP", app.credentialStore.load()?.host.orEmpty())
                    InfoPairRow("Last Firmware", settings.lastFirmwareVersion)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val ok = app.apiClient.logout()
                                onShowMessage(if (ok) "Logged out session cleanly." else "Session cleared.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Release Admin Session Now") }
                }
            }

            item {
                SectionCard(title = "Account") {
                    Button(
                        onClick = { confirmLogout = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Disconnect & Forget Router") }
                }
            }
        }
    }
}
