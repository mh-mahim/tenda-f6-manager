package com.tendaf6.manager.ui.screens.more

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.core.router.RouterCredentials
import com.tendaf6.manager.core.router.SysToolsResponse
import com.tendaf6.manager.core.router.TendaConstants
import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.data.AppSettings
import com.tendaf6.manager.ui.components.ConfirmActionDialog
import com.tendaf6.manager.ui.components.DropdownSelector
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.PasswordTextField
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.SettingSwitchRow
import com.tendaf6.manager.ui.components.TypedConfirmDialog
import com.tendaf6.manager.ui.theme.AppPastels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** DDNS ONLY */
@Composable
fun DdnsOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.natCache.value
    var enabled by remember { mutableStateOf(cached?.ddns?.ddnsEn == "true") }
    var service by remember { mutableStateOf(cached?.ddns?.ddnsServiceName?.ifBlank { "oray.com" } ?: "oray.com") }
    var user by remember { mutableStateOf(cached?.ddns?.ddnsUser.orEmpty()) }
    var pwd by remember { mutableStateOf(cached?.ddns?.ddnsPwd.orEmpty()) }
    var server by remember { mutableStateOf(cached?.ddns?.ddnsServer.orEmpty()) }
    var status by remember { mutableStateOf(cached?.ddns?.ddnsStatus?.ifBlank { "Disconnected" } ?: "Disconnected") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getNat(userInitiated = true) }
            .onSuccess { res ->
                enabled = res.ddns.ddnsEn == "true"
                service = res.ddns.ddnsServiceName.ifBlank { "oray.com" }
                user = res.ddns.ddnsUser
                pwd = res.ddns.ddnsPwd
                server = res.ddns.ddnsServer
                status = res.ddns.ddnsStatus
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load DDNS.") }
        isLoading = false
    }

    PastelDetailScreen(title = "DDNS", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(containerColor = AppPastels.mintAqua, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow("Enable DDNS", checked = enabled, onCheckedChange = { enabled = it })
                    InfoPairRow("Connection Status", status)
                }
            }
            if (enabled) {
                item {
                    SectionCard(title = "Provider Credentials") {
                        DropdownSelector("Service Provider", listOf("oray.com" to "oray.com", "no-ip.com" to "no-ip.com", "dyn.com" to "dyn.com"), service, { service = it })
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(user, { user = it }, label = { Text("Username") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        PasswordTextField(pwd, { pwd = it }, "Password")
                        if (service != "oray.com") {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(server, { server = it }, label = { Text("Host Name") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val params = linkedMapOf(
                                "module4" to "ddns",
                                "ddnsEn" to if (enabled) "true" else "false",
                                "ddnsServiceName" to service,
                                "ddnsServer" to server.trim(),
                                "ddnsUser" to user.trim(),
                                "ddnsPwd" to pwd,
                            )
                            runCatching { app.apiClient.setNat(params) }
                                .onSuccess { onShowMessage("DDNS saved.") }
                                .onFailure { onShowMessage(it.message ?: "Save failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save DDNS") }
            }
        }
    }
}

/** DMZ Host ONLY */
@Composable
fun DmzOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.natCache.value
    var enabled by remember { mutableStateOf(cached?.dmz?.dmzEn == "true") }
    var hostIp by remember { mutableStateOf(cached?.dmz?.dmzHostIP.orEmpty()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getNat(userInitiated = true) }
            .onSuccess { enabled = it.dmz.dmzEn == "true"; hostIp = it.dmz.dmzHostIP }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load DMZ.") }
        isLoading = false
    }

    PastelDetailScreen(title = "DMZ Host", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(containerColor = AppPastels.peachCream, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow("Enable DMZ Host", "Exposes one local device to the Internet", checked = enabled, onCheckedChange = { enabled = it })
                }
            }
            if (enabled) {
                item {
                    SectionCard(title = "Target Device") {
                        OutlinedTextField(hostIp, { hostIp = it }, label = { Text("Host IP Address") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val params = linkedMapOf(
                                "module3" to "dmz",
                                "dmzEn" to if (enabled) "true" else "false",
                                "dmzHostIP" to hostIp.trim(),
                            )
                            runCatching { app.apiClient.setNat(params) }
                                .onSuccess { onShowMessage("DMZ saved.") }
                                .onFailure { onShowMessage(it.message ?: "Save failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save DMZ") }
            }
        }
    }
}

/** UPnP, PING WAN & AP Isolation ONLY */
@Composable
fun SecurityFlagsOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.natCache.value
    var upnpEn by remember { mutableStateOf(cached?.upnp?.upnpEn != "false") }
    var pingEn by remember { mutableStateOf(cached?.ping?.pingEn != "false") }
    var apIsoEn by remember { mutableStateOf(cached?.apIsolation?.apIsolationEn == "true") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getNat(userInitiated = true) }
            .onSuccess {
                upnpEn = it.upnp.upnpEn == "true"
                pingEn = it.ping.pingEn == "true"
                apIsoEn = it.apIsolation.apIsolationEn == "true"
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load flags.") }
        isLoading = false
    }

    PastelDetailScreen(title = "Network Security", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(containerColor = AppPastels.lavender, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow("UPnP", "Allow apps to auto-open ports", checked = upnpEn, onCheckedChange = { upnpEn = it })
                }
            }
            item {
                SectionCard(containerColor = AppPastels.blushPink, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow("PING WAN", "Respond to pings from the Internet", checked = pingEn, onCheckedChange = { pingEn = it })
                }
            }
            item {
                SectionCard(containerColor = AppPastels.mintAqua, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow("AP Isolation", "Block wireless devices from reaching each other", checked = apIsoEn, onCheckedChange = { apIsoEn = it })
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val params = linkedMapOf(
                                "module5" to "upnp", "upnpEn" to if (upnpEn) "true" else "false",
                                "module7" to "ping", "pingEn" to if (pingEn) "true" else "false",
                                "module8" to "apIsolation", "apIsolationEn" to if (apIsoEn) "true" else "false",
                            )
                            runCatching { app.apiClient.setNat(params) }
                                .onSuccess { onShowMessage("Security flags saved.") }
                                .onFailure { onShowMessage(it.message ?: "Save failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save Security Settings") }
            }
        }
    }
}

/** Admin Login Password ONLY */
@Composable
fun AdminPasswordOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.sysToolsCache.value
    var hasPwd by remember { mutableStateOf(cached?.loginAuth?.hasLoginPwd != "false") }
    var oldPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var cfmPwd by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getSysTools(userInitiated = true) }
            .onSuccess { hasPwd = it.loginAuth.hasLoginPwd == "true" }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load auth info.") }
        isLoading = false
    }

    PastelDetailScreen(title = "Admin Password", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(title = "Update Login Password") {
                    if (hasPwd) {
                        PasswordTextField(oldPwd, { oldPwd = it }, "Current Password")
                        Spacer(Modifier.height(10.dp))
                    }
                    PasswordTextField(newPwd, { newPwd = it }, "New Password")
                    Spacer(Modifier.height(10.dp))
                    PasswordTextField(cfmPwd, { cfmPwd = it }, "Confirm New Password")
                }
            }
            item {
                Button(
                    onClick = {
                        if (newPwd != cfmPwd) {
                            onShowMessage("Passwords do not match.")
                            return@Button
                        }
                        scope.launch {
                            isSaving = true
                            val params = linkedMapOf(
                                "module1" to "loginAuth",
                                "newPwd" to TendaSerializers.encodePasswordBase64(newPwd),
                            )
                            if (hasPwd) params["oldPwd"] = TendaSerializers.encodePasswordBase64(oldPwd)
                            runCatching {
                                app.apiClient.setSysTools(params)
                                val host = app.credentialStore.load()?.host ?: "192.168.0.1"
                                val creds = RouterCredentials(host, newPwd, newPwd.isNotEmpty())
                                app.credentialStore.save(creds)
                                app.apiClient.sessionManager.updateCredentials(creds)
                                oldPwd = ""; newPwd = ""; cfmPwd = ""
                                hasPwd = creds.requiresPassword
                            }.onSuccess { onShowMessage("Admin password updated.") }
                                .onFailure { onShowMessage(it.message ?: "Update failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save Password") }
            }
        }
    }
}

/** LAN & DHCP Server ONLY */
@Composable
fun LanDhcpOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
    val cached = app.repository.sysToolsCache.value
    var origIp by remember { mutableStateOf(cached?.lanCfg?.lanIP.orEmpty()) }
    var lanIp by remember { mutableStateOf(cached?.lanCfg?.lanIP?.ifBlank { "192.168.0.1" } ?: "192.168.0.1") }
    var lanMask by remember { mutableStateOf(cached?.lanCfg?.lanMask?.ifBlank { "255.255.255.0" } ?: "255.255.255.0") }
    var dhcpEn by remember { mutableStateOf(cached?.lanCfg?.dhcpEn != "false") }
    var startIp by remember { mutableStateOf(cached?.lanCfg?.lanDhcpStartIP?.ifBlank { "192.168.0.110" } ?: "192.168.0.110") }
    var endIp by remember { mutableStateOf(cached?.lanCfg?.lanDhcpEndIP?.ifBlank { "192.168.0.210" } ?: "192.168.0.210") }
    var dns1 by remember { mutableStateOf(cached?.lanCfg?.lanDns1?.ifBlank { "1.1.1.1" } ?: "1.1.1.1") }
    var dns2 by remember { mutableStateOf(cached?.lanCfg?.lanDns2.orEmpty()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var confirmIpChange by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getSysTools(userInitiated = true) }
            .onSuccess { res ->
                origIp = res.lanCfg.lanIP
                lanIp = res.lanCfg.lanIP
                lanMask = res.lanCfg.lanMask
                dhcpEn = res.lanCfg.dhcpEn == "true"
                startIp = res.lanCfg.lanDhcpStartIP
                endIp = res.lanCfg.lanDhcpEndIP
                dns1 = res.lanCfg.lanDns1
                dns2 = res.lanCfg.lanDns2
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load LAN settings.") }
        isLoading = false
    }

    fun save() {
        scope.launch {
            isSaving = true
            if (lanIp.trim() != origIp && settings.autoSnapshotBeforeRisky) {
                app.snapshotManager.takeSnapshot("Before LAN IP change ($lanIp)")
            }
            val params = linkedMapOf(
                "module3" to "lanCfg",
                "lanIP" to lanIp.trim(),
                "lanMask" to lanMask.trim(),
                "dhcpEn" to if (dhcpEn) "true" else "false",
                "lanDhcpStartIP" to startIp.trim(),
                "lanDhcpEndIP" to endIp.trim(),
                "lanDns1" to dns1.trim(),
                "lanDns2" to dns2.trim(),
            )
            runCatching {
                val reboot = app.apiClient.setSysTools(params)
                if (lanIp.trim() != origIp) {
                    app.credentialStore.load()?.let {
                        val updated = it.copy(host = lanIp.trim())
                        app.credentialStore.save(updated)
                        app.apiClient.sessionManager.updateCredentials(updated)
                    }
                }
                reboot
            }.onSuccess { reboot ->
                onShowMessage(if (reboot) "Saved. Router rebooting..." else "LAN & DHCP settings saved.")
            }.onFailure { onShowMessage(it.message ?: "Save failed.") }
            isSaving = false
        }
    }

    if (confirmIpChange) {
        ConfirmActionDialog(
            title = "Change LAN IP?",
            message = "Changing LAN IP to $lanIp will reboot the router and update your saved app address.",
            confirmText = "Save & Reboot",
            destructive = true,
            onDismiss = { confirmIpChange = false },
            onConfirm = { confirmIpChange = false; save() },
        )
    }

    PastelDetailScreen(title = "LAN & DHCP", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(title = "Router IP") {
                    OutlinedTextField(lanIp, { lanIp = it }, label = { Text("LAN IP Address") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(lanMask, { lanMask = it }, label = { Text("Subnet Mask") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
            item {
                SectionCard(title = "DHCP Server & DNS") {
                    SettingSwitchRow("DHCP Server Enabled", checked = dhcpEn, onCheckedChange = { dhcpEn = it })
                    if (dhcpEn) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(startIp, { startIp = it }, label = { Text("Start IP") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(endIp, { endIp = it }, label = { Text("End IP") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(dns1, { dns1 = it }, label = { Text("DNS 1") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(dns2, { dns2 = it }, label = { Text("DNS 2") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = { if (lanIp.trim() != origIp) confirmIpChange = true else save() },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save LAN & DHCP") }
            }
        }
    }
}

/** WAN Parameters (MTU, MAC Clone, Port Speed) ONLY */
@Composable
fun WanParamsOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.sysToolsCache.value
    var data by remember { mutableStateOf(cached) }
    var mtu by remember { mutableStateOf(cached?.wanAdvCfg?.wanMTU?.ifBlank { "1492" } ?: "1492") }
    var macClone by remember { mutableStateOf(cached?.wanAdvCfg?.macClone?.ifBlank { "default" } ?: "default") }
    var customMac by remember { mutableStateOf(cached?.wanAdvCfg?.macCurrentWan.orEmpty()) }
    var wanSpeed by remember { mutableStateOf(cached?.wanAdvCfg?.wanSpeed?.ifBlank { "Auto" } ?: "Auto") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getSysTools(userInitiated = true) }
            .onSuccess {
                data = it
                mtu = it.wanAdvCfg.wanMTU
                macClone = it.wanAdvCfg.macClone
                customMac = it.wanAdvCfg.macCurrentWan
                wanSpeed = it.wanAdvCfg.wanSpeed
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load WAN params.") }
        isLoading = false
    }

    PastelDetailScreen(title = "WAN Parameters", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(title = "MTU & Port Speed") {
                    OutlinedTextField(mtu, { mtu = it.filter(Char::isDigit).take(4) }, label = { Text("MTU (576–1492 / 1500)") }, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    DropdownSelector(
                        "WAN Port Speed",
                        listOf("Auto" to "Auto-negotiation", "100" to "100 Mbps Full Duplex", "-100" to "100 Mbps Half Duplex", "10" to "10 Mbps Full Duplex", "-10" to "10 Mbps Half Duplex"),
                        wanSpeed,
                        { wanSpeed = it },
                    )
                }
            }
            item {
                SectionCard(title = "MAC Address Clone") {
                    DropdownSelector("Clone Mode", listOf("default" to "Restore Default MAC", "clone" to "Clone This Host MAC", "manual" to "Manual MAC"), macClone, { macClone = it })
                    if (macClone == "manual") {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(customMac, { customMac = it }, label = { Text("Custom WAN MAC") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        val d = data ?: return@Button
                        val mac = when (macClone) {
                            "clone" -> d.wanAdvCfg.macHost
                            "default" -> d.wanAdvCfg.macRouter
                            else -> customMac
                        }
                        scope.launch {
                            isSaving = true
                            val params = linkedMapOf(
                                "module2" to "wanAdvCfg",
                                "wanServerName" to d.wanAdvCfg.wanServerName,
                                "wanServiceName" to d.wanAdvCfg.wanServiceName,
                                "wanMTU" to mtu.trim(),
                                "macClone" to macClone,
                                "wanMAC" to TendaSerializers.normalizeMac(mac),
                                "wanSpeed" to wanSpeed,
                            )
                            runCatching { app.apiClient.setSysTools(params) }
                                .onSuccess { onShowMessage("WAN parameters saved.") }
                                .onFailure { onShowMessage(it.message ?: "Save failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save WAN Parameters") }
            }
        }
    }
}

/** Remote Web Management ONLY */
@Composable
fun RemoteWebOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.sysToolsCache.value
    var enabled by remember { mutableStateOf(cached?.remoteWeb?.remoteWebEn == "true") }
    var ipType by remember { mutableStateOf(cached?.remoteWeb?.remoteWebType?.ifBlank { "any" } ?: "any") }
    var ip by remember { mutableStateOf(cached?.remoteWeb?.remoteWebIP.orEmpty()) }
    var port by remember { mutableStateOf(cached?.remoteWeb?.remoteWebPort?.ifBlank { "8888" } ?: "8888") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getSysTools(userInitiated = true) }
            .onSuccess {
                enabled = it.remoteWeb.remoteWebEn == "true"
                ipType = it.remoteWeb.remoteWebType
                ip = it.remoteWeb.remoteWebIP
                port = it.remoteWeb.remoteWebPort
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load remote web.") }
        isLoading = false
    }

    PastelDetailScreen(title = "Remote Web Admin", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(containerColor = AppPastels.lavender, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow("Enable Remote Management", "Allow admin panel access over the Internet", checked = enabled, onCheckedChange = { enabled = it })
                }
            }
            if (enabled) {
                item {
                    SectionCard(title = "Access Rules") {
                        DropdownSelector("Allowed IP", listOf("any" to "All IPs", "specified" to "Specific IP"), ipType, { ipType = it })
                        if (ipType == "specified") {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(ip, { ip = it }, label = { Text("Remote IP") }, shape = RoundedCornerShape(16.dp), singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Port (1–65534)") }, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val params = linkedMapOf(
                                "module4" to "remoteWeb",
                                "remoteWebEn" to if (enabled) "true" else "false",
                                "remoteWebType" to ipType,
                                "remoteWebIP" to ip.trim(),
                                "remoteWebPort" to port.trim(),
                            )
                            runCatching { app.apiClient.setSysTools(params) }
                                .onSuccess { onShowMessage("Remote Web settings saved.") }
                                .onFailure { onShowMessage(it.message ?: "Save failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save Remote Access") }
            }
        }
    }
}

/** Time Zone & Router Clock ONLY */
@Composable
fun TimeZoneOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.sysToolsCache.value
    var timeZone by remember { mutableStateOf(cached?.sysTime?.sysTimeZone?.ifBlank { "51" } ?: "51") }
    var currentTime by remember { mutableStateOf(cached?.sysTime?.sysTimecurrentTime?.ifBlank { "-" } ?: "-") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getSysTools(userInitiated = true) }
            .onSuccess {
                timeZone = it.sysTime.sysTimeZone
                currentTime = it.sysTime.sysTimecurrentTime
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load time zone.") }
        isLoading = false
    }

    PastelDetailScreen(title = "Date & Time", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(containerColor = AppPastels.mintAqua, contentColor = AppPastels.onPastel) {
                    InfoPairRow("Current Router Time", currentTime)
                }
            }
            item {
                SectionCard(title = "Time Zone") {
                    DropdownSelector("Select Time Zone", TendaConstants.TIME_ZONES.map { it.value to it.label }, timeZone, { timeZone = it })
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val params = linkedMapOf("module5" to "sysTime", "sysTimeZone" to timeZone)
                            runCatching { app.apiClient.setSysTools(params) }
                                .onSuccess { onShowMessage("Time zone saved.") }
                                .onFailure { onShowMessage(it.message ?: "Save failed.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (isSaving) "Saving..." else "Save Time Zone") }
            }
        }
    }
}

/** Backup, Snapshots & Firmware ONLY */
@Composable
fun BackupFirmwareOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
    val snapshots by app.database.configSnapshotDao().observeAll().collectAsState(initial = emptyList())
    val snapFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = app.apiClient.downloadConfigBackup()
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
            }.onSuccess { onShowMessage("Config backup saved.") }
                .onFailure { onShowMessage(it.message ?: "Backup failed.") }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.readBytes() } ?: error("Empty file")
                app.apiClient.uploadConfigBackup("RouterCfm.cfg", bytes)
            }.onSuccess { onShowMessage(if (it.errCode == "100") "Config restored. Rebooting..." else "Code=${it.errCode}") }
                .onFailure { onShowMessage(it.message ?: "Restore failed.") }
        }
    }
    val fwLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.readBytes() } ?: error("Empty file")
                app.apiClient.uploadFirmware("firmware.bin", bytes)
            }.onSuccess {
                onShowMessage(if (it.errCode == "100") "Firmware uploaded. Do NOT power off!" else "Code=${it.errCode}")
            }.onFailure { onShowMessage(it.message ?: "Upgrade failed.") }
        }
    }

    PastelDetailScreen(title = "Backup & Firmware", onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(title = "Configuration File") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { backupLauncher.launch("RouterCfm.cfg") }, shape = CircleShape, modifier = Modifier.weight(1f)) { Text("Backup .cfg") }
                        OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("*/*")) }, shape = CircleShape, modifier = Modifier.weight(1f)) { Text("Restore .cfg") }
                    }
                }
            }
            item {
                SectionCard(title = "Auto Snapshots (${snapshots.size})") {
                    SettingSwitchRow("Save before risky edits", checked = settings.autoSnapshotBeforeRisky, onCheckedChange = { scope.launch { app.preferences.setAutoSnapshotBeforeRisky(it) } })
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            app.snapshotManager.takeSnapshot("Manual Snapshot")
                                .onSuccess { onShowMessage("Snapshot saved.") }
                                .onFailure { onShowMessage(it.message ?: "Snapshot failed.") }
                        }
                    }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) { Text("Save Snapshot Now") }
                    snapshots.take(6).forEach { snap ->
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(snap.reason, style = MaterialTheme.typography.bodyMedium)
                                Text("${snapFmt.format(Date(snap.timestampMs))} • ${snap.sizeBytes / 1024} KB", style = MaterialTheme.typography.labelSmall, color = AppPastels.slateLabel)
                            }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    app.snapshotManager.restoreSnapshot(snap)
                                        .onSuccess { onShowMessage(if (it == "100") "Snapshot restored. Rebooting..." else "Code=$it") }
                                        .onFailure { onShowMessage(it.message ?: "Restore failed.") }
                                }
                            }, shape = CircleShape) { Text("Restore") }
                        }
                    }
                }
            }
            item {
                SectionCard(title = "Firmware Upgrade", subtitle = "Current: ${settings.lastFirmwareVersion.ifBlank { "-" }}") {
                    OutlinedButton(onClick = { fwLauncher.launch(arrayOf("*/*")) }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                        Text("Select Local .bin Firmware")
                    }
                }
            }
        }
    }
}

/** Reboot, Auto-Maintenance & Factory Reset ONLY */
@Composable
fun RebootResetOnlyScreen(app: TendaF6App, onBack: () -> Unit, onShowMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
    val cached = app.repository.sysToolsCache.value
    var autoMaint by remember { mutableStateOf(cached?.softWare?.autoMaintenanceEn != "false") }
    var confirmReboot by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getSysTools(userInitiated = true) }
            .onSuccess { autoMaint = it.softWare.autoMaintenanceEn == "true" }
        isLoading = false
    }

    if (confirmReboot) {
        ConfirmActionDialog(
            title = "Reboot Router?",
            message = "Internet and Wi-Fi will disconnect for ~45–60 seconds while the router restarts.",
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
            message = "This ERASES all PPPoE, Wi-Fi, device names, and rules, returning to default IP 192.168.0.1.",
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
                        .onFailure { onShowMessage(it.message ?: "Reset failed.") }
                }
            },
        )
    }

    PastelDetailScreen(title = "Reboot & Reset", isRefreshing = isLoading, onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SectionCard(containerColor = AppPastels.mintAqua, contentColor = AppPastels.onPastel) {
                    SettingSwitchRow(
                        title = "Auto-Maintenance Reboot",
                        subtitle = "Auto-reboot daily between 02:00–05:30 AM when idle",
                        checked = autoMaint,
                        onCheckedChange = { enable ->
                            scope.launch {
                                runCatching {
                                    app.apiClient.setSysTools(linkedMapOf("module6" to "softWare", "autoMaintenanceEn" to if (enable) "true" else "false"))
                                    autoMaint = enable
                                }.onSuccess { onShowMessage(if (enable) "Auto-Maintenance enabled." else "Disabled.") }
                                    .onFailure { onShowMessage(it.message ?: "Failed.") }
                            }
                        },
                    )
                }
            }
            item {
                SectionCard(title = "Restart Router", subtitle = "Keeps all your settings intact.", containerColor = AppPastels.peachCream, contentColor = AppPastels.onPastel) {
                    Button(onClick = { confirmReboot = true }, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("Reboot Now")
                    }
                }
            }
            item {
                SectionCard(title = "Factory Reset", subtitle = "Erases every setting. Auto-snapshot is saved if enabled.", containerColor = AppPastels.coral, contentColor = AppPastels.onPastel) {
                    Button(
                        onClick = { confirmReset = true },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = AppPastels.statusAlert, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Factory Reset") }
                }
            }
        }
    }
}
