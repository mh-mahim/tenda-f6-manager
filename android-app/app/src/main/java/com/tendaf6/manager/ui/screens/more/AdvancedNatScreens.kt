package com.tendaf6.manager.ui.screens.more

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.core.router.MacFilterEntryDto
import com.tendaf6.manager.core.router.NatResponse
import com.tendaf6.manager.core.router.ParentControlResponse
import com.tendaf6.manager.core.router.ParentCtrlDeviceDto
import com.tendaf6.manager.core.router.PortForwardEntryDto
import com.tendaf6.manager.core.router.StaticIpEntryDto
import com.tendaf6.manager.core.router.TendaConstants
import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.ui.components.BackendFeatureBadge
import com.tendaf6.manager.ui.components.BannerAlert
import com.tendaf6.manager.ui.components.DropdownSelector
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.PasswordTextField
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.SettingSwitchRow
import com.tendaf6.manager.ui.components.TimeWindowSelector
import kotlinx.coroutines.launch

@Composable
private fun SubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    isRefreshing: Boolean = false,
    badge: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    PastelDetailScreen(
        title = title,
        isRefreshing = isRefreshing,
        onBack = onBack,
        trailing = badge,
        content = content,
    )
}

@Composable
fun MacFilterScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.natCache.value
    var nat by remember { mutableStateOf(cached) }
    var filterMode by remember { mutableStateOf(cached?.macFilter?.curFilterMode?.ifBlank { "deny" } ?: "deny") }
    val denyList = remember {
        mutableStateListOf<MacFilterEntryDto>().apply {
            cached?.macFilter?.macFilterList?.filter { it.filterMode != "pass" }?.let(::addAll)
        }
    }
    val passList = remember {
        mutableStateListOf<MacFilterEntryDto>().apply {
            cached?.macFilter?.macFilterList?.filter { it.filterMode == "pass" }?.let(::addAll)
            val localMac = TendaSerializers.normalizeMac(cached?.localhost?.localhostMAC.orEmpty())
            if (none { TendaSerializers.normalizeMac(it.mac) == localMac } && localMac.isNotBlank()) {
                add(0, MacFilterEntryDto(hostname = "This Device", remark = "Local", mac = localMac, filterMode = "pass"))
            }
        }
    }
    var newMac by remember { mutableStateOf("") }
    var newRemark by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getNat(userInitiated = true) }
            .onSuccess { res ->
                nat = res
                filterMode = res.macFilter.curFilterMode
                denyList.clear()
                passList.clear()
                val localMac = TendaSerializers.normalizeMac(res.localhost.localhostMAC)
                res.macFilter.macFilterList.forEach {
                    if (it.filterMode == "pass") passList.add(it) else denyList.add(it)
                }
                if (passList.none { TendaSerializers.normalizeMac(it.mac) == localMac } && localMac.isNotBlank()) {
                    passList.add(0, MacFilterEntryDto(hostname = "This Device", remark = "Local", mac = localMac, filterMode = "pass"))
                }
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load MAC filter.") }
        isLoading = false
    }

    val activeList = if (filterMode == "pass") passList else denyList
    val maxEntries = if (filterMode == "pass") TendaConstants.MAX_WHITELIST_DEVICES else TendaConstants.MAX_BLACKLIST_DEVICES

    SubScreenScaffold(title = "MAC Address Filter", isRefreshing = isLoading, onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(title = "Filter Mode") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = filterMode == "deny", onClick = { filterMode = "deny" }, label = { Text("Blacklist (Deny)") })
                        FilterChip(selected = filterMode == "pass", onClick = { filterMode = "pass" }, label = { Text("Whitelist (Allow)") })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (filterMode == "deny") "Block only listed MAC addresses (max 10)."
                        else "Allow only listed MAC addresses (max 20). Local device is protected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (filterMode == "pass") {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            nat?.onlineList?.forEach { dev ->
                                val mac = TendaSerializers.normalizeMac(dev.qosListMac)
                                if (passList.none { TendaSerializers.normalizeMac(it.mac) == mac } && passList.size < TendaConstants.MAX_WHITELIST_DEVICES) {
                                    passList.add(MacFilterEntryDto(dev.qosListHostname, dev.qosListRemark, mac, "pass"))
                                }
                            }
                            onShowMessage("Added online devices to whitelist.")
                        }) { Text("Whitelist All Online Devices") }
                    }
                }
            }

            item {
                SectionCard(title = "Add MAC (${activeList.size}/$maxEntries)") {
                    OutlinedTextField(
                        value = newMac,
                        onValueChange = { newMac = it.take(17) },
                        label = { Text("MAC Address (AA:BB:CC:DD:EE:FF)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newRemark,
                        onValueChange = { newRemark = it.take(60) },
                        label = { Text("Remark (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (!TendaSerializers.isValidMac(newMac)) {
                                onShowMessage("Enter a valid unicast MAC address.")
                            } else if (activeList.size >= maxEntries) {
                                onShowMessage("Maximum $maxEntries entries allowed.")
                            } else {
                                val norm = TendaSerializers.normalizeMac(newMac)
                                val localMac = TendaSerializers.normalizeMac(nat?.localhost?.localhostMAC.orEmpty())
                                if (filterMode == "deny" && norm == localMac) {
                                    onShowMessage("Cannot blacklist your local device.")
                                } else if (activeList.any { TendaSerializers.normalizeMac(it.mac) == norm }) {
                                    onShowMessage("MAC address already in list.")
                                } else {
                                    activeList.add(MacFilterEntryDto("", newRemark.trim(), norm, filterMode))
                                    newMac = ""
                                    newRemark = ""
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add to List")
                    }
                }
            }

            items(activeList, key = { "${filterMode}_${it.mac}" }) { entry ->
                val isLocal = TendaSerializers.normalizeMac(entry.mac) == TendaSerializers.normalizeMac(nat?.localhost?.localhostMAC.orEmpty())
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.mac.uppercase(), style = MaterialTheme.typography.titleSmall)
                            Text(entry.displayName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!isLocal || filterMode == "deny") {
                            IconButton(onClick = { activeList.remove(entry) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            Text("Local", style = MaterialTheme.typography.labelSmall)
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
                                "module6" to "macFilter",
                                "filterMode" to filterMode,
                                "macFilterList" to TendaSerializers.serializeMacFilterNat(activeList.toList()),
                            )
                            runCatching { app.apiClient.setNat(params) }
                                .onSuccess { onShowMessage("MAC Filter saved.") }
                                .onFailure { onShowMessage(it.message ?: "Failed to save.") }
                            isSaving = false
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (isSaving) "Saving..." else "Save MAC Filter") }
            }
        }
    }
}

@Composable
fun StaticIpScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.natCache.value
    var nat by remember { mutableStateOf(cached) }
    val entries = remember { mutableStateListOf<StaticIpEntryDto>().apply { cached?.staticIPList?.let(::addAll) } }
    val cachedBaseIp = cached?.lanCfg?.lanDhcpStartIP?.ifBlank { cached.lanCfg.lanIP }.orEmpty()
    val cachedParts = cachedBaseIp.split(".")
    var ipPrefix by remember { mutableStateOf(if (cachedParts.size == 4) "${cachedParts[0]}.${cachedParts[1]}.${cachedParts[2]}." else "192.168.0.") }
    var startOctet by remember { mutableStateOf(cached?.lanCfg?.lanDhcpStartIP?.split(".")?.lastOrNull()?.toIntOrNull() ?: 1) }
    var endOctet by remember { mutableStateOf(cached?.lanCfg?.lanDhcpEndIP?.split(".")?.lastOrNull()?.toIntOrNull() ?: 254) }
    var lanLastOctet by remember { mutableStateOf(cached?.lanCfg?.lanIP?.split(".")?.lastOrNull()?.toIntOrNull() ?: -1) }

    var selectedMacOption by remember { mutableStateOf("__MANUAL__") }
    var lastOctetInput by remember { mutableStateOf("") }
    var manualMac by remember { mutableStateOf("") }
    var remarkInput by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getNat(userInitiated = true) }
            .onSuccess { res ->
                nat = res
                entries.clear()
                entries.addAll(res.staticIPList)
                val baseIp = res.lanCfg.lanDhcpStartIP.ifBlank { res.lanCfg.lanIP }
                val parts = baseIp.split(".")
                if (parts.size == 4) {
                    ipPrefix = "${parts[0]}.${parts[1]}.${parts[2]}."
                }
                startOctet = res.lanCfg.lanDhcpStartIP.split(".").lastOrNull()?.toIntOrNull() ?: 1
                endOctet = res.lanCfg.lanDhcpEndIP.split(".").lastOrNull()?.toIntOrNull() ?: 254
                lanLastOctet = res.lanCfg.lanIP.split(".").lastOrNull()?.toIntOrNull() ?: -1
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load IP-MAC bindings.") }
        isLoading = false
    }

    val onlineDevices = nat?.onlineList.orEmpty()
    val deviceOptions = remember(onlineDevices) {
        onlineDevices.map { dev ->
            val macNorm = TendaSerializers.normalizeMac(dev.qosListMac)
            macNorm to "${dev.displayName} • ${dev.qosListIP} ($macNorm)"
        } + ("__MANUAL__" to "Manual MAC Entry")
    }

    SubScreenScaffold(title = "IP-MAC Binding", isRefreshing = isLoading, onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(
                    title = "Add Binding (${entries.size}/${TendaConstants.MAX_STATIC_IP_BINDINGS})",
                    subtitle = "DHCP Range: $ipPrefix$startOctet – $ipPrefix$endOctet",
                ) {
                    DropdownSelector(
                        label = "Select Connected Device (MAC)",
                        options = deviceOptions,
                        selected = selectedMacOption,
                        onSelected = { chosen ->
                            selectedMacOption = chosen
                            val dev = onlineDevices.firstOrNull { TendaSerializers.normalizeMac(it.qosListMac) == chosen }
                            if (dev != null) {
                                manualMac = TendaSerializers.normalizeMac(dev.qosListMac)
                                remarkInput = dev.displayName
                                val oct = dev.qosListIP.split(".").lastOrNull()
                                if (!oct.isNullOrBlank()) lastOctetInput = oct
                            } else {
                                manualMac = ""
                                remarkInput = ""
                            }
                        },
                    )
                    if (selectedMacOption == "__MANUAL__") {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = manualMac,
                            onValueChange = { manualMac = it.take(17) },
                            label = { Text("MAC Address (AA:BB:CC:DD:EE:FF)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = lastOctetInput,
                        onValueChange = { lastOctetInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Last IP Number ($startOctet–$endOctet)") },
                        prefix = { Text(ipPrefix, color = MaterialTheme.colorScheme.primary) },
                        placeholder = { Text(startOctet.toString()) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = remarkInput,
                        onValueChange = { remarkInput = it.take(40) },
                        label = { Text("Remark / Device Name (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        val oct = lastOctetInput.toIntOrNull()
                        val fullIp = if (oct != null) "$ipPrefix$oct" else ""
                        val targetMac = if (selectedMacOption == "__MANUAL__") manualMac else selectedMacOption
                        when {
                            oct == null || oct !in startOctet..endOctet ->
                                onShowMessage("Last IP number must be between $startOctet and $endOctet.")
                            oct == lanLastOctet ->
                                onShowMessage("IP cannot match router LAN IP ($ipPrefix$lanLastOctet).")
                            !TendaSerializers.isValidIp(fullIp) ->
                                onShowMessage("Invalid IP address: $fullIp")
                            !TendaSerializers.isValidMac(targetMac) ->
                                onShowMessage("Enter or select a valid MAC address.")
                            entries.any { it.staticIP == fullIp } ->
                                onShowMessage("IP $fullIp is already bound.")
                            entries.any { TendaSerializers.normalizeMac(it.staticMac) == TendaSerializers.normalizeMac(targetMac) } ->
                                onShowMessage("MAC address is already bound.")
                            entries.size >= TendaConstants.MAX_STATIC_IP_BINDINGS ->
                                onShowMessage("Maximum ${TendaConstants.MAX_STATIC_IP_BINDINGS} bindings allowed.")
                            else -> {
                                entries.add(
                                    StaticIpEntryDto(
                                        staticIP = fullIp,
                                        staticMac = TendaSerializers.normalizeMac(targetMac),
                                        staticRemark = remarkInput.trim(),
                                    )
                                )
                                lastOctetInput = ""
                                manualMac = ""
                                remarkInput = ""
                                selectedMacOption = "__MANUAL__"
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Add Binding") }
                }
            }
            items(entries) { entry ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (entry.staticRemark.isNotBlank() && entry.staticRemark != "Unknown") {
                                    "${entry.staticIP} • ${entry.staticRemark}"
                                } else entry.staticIP,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(entry.staticMac.uppercase(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { entries.remove(entry) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            item {
                Button(onClick = {
                    scope.launch {
                        isSaving = true
                        val params = linkedMapOf(
                            "module1" to "staticIPList",
                            "staticList" to TendaSerializers.serializeStaticIpList(entries.toList()),
                        )
                        runCatching { app.apiClient.setNat(params) }
                            .onSuccess { onShowMessage("IP-MAC bindings saved.") }
                            .onFailure { onShowMessage(it.message ?: "Failed to save.") }
                        isSaving = false
                    }
                }, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isSaving) "Saving..." else "Save Bindings")
                }
            }
        }
    }
}

@Composable
fun PortForwardScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.natCache.value
    val entries = remember { mutableStateListOf<PortForwardEntryDto>().apply { cached?.portList?.let(::addAll) } }
    var inIp by remember { mutableStateOf("") }
    var inPort by remember { mutableStateOf("80") }
    var outPort by remember { mutableStateOf("80") }
    var proto by remember { mutableStateOf("both") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getNat(userInitiated = true) }
            .onSuccess { entries.clear(); entries.addAll(it.portList) }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load port forwarding.") }
        isLoading = false
    }

    SubScreenScaffold(title = "Port Forwarding", isRefreshing = isLoading, onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(title = "Add Rule (${entries.size}/${TendaConstants.MAX_PORT_FORWARD_RULES})") {
                    OutlinedTextField(value = inIp, onValueChange = { inIp = it }, label = { Text("Internal IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = inPort, onValueChange = { inPort = it.filter(Char::isDigit).take(5) }, label = { Text("Internal Port") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = outPort, onValueChange = { outPort = it.filter(Char::isDigit).take(5) }, label = { Text("External Port") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector(
                        label = "Protocol",
                        options = listOf("both" to "TCP & UDP (Both)", "tcp" to "TCP", "udp" to "UDP"),
                        selected = proto,
                        onSelected = { proto = it },
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        if (!TendaSerializers.isValidIp(inIp) || !TendaSerializers.isValidPort(inPort) || !TendaSerializers.isValidPort(outPort)) {
                            onShowMessage("Enter a valid internal IP and ports (1–65535).")
                        } else if (entries.any { it.portListExtranetPort == outPort.trim() }) {
                            onShowMessage("External port $outPort already exists.")
                        } else if (entries.size >= TendaConstants.MAX_PORT_FORWARD_RULES) {
                            onShowMessage("Maximum ${TendaConstants.MAX_PORT_FORWARD_RULES} rules allowed.")
                        } else {
                            entries.add(PortForwardEntryDto(inIp.trim(), inPort.trim(), outPort.trim(), proto))
                            inIp = ""
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Add Rule") }
                }
            }
            items(entries) { entry ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${entry.portListIntranetIP}:${entry.portListIntranetPort} → :${entry.portListExtranetPort}", style = MaterialTheme.typography.titleSmall)
                            Text("Protocol: ${entry.portListProtocol.uppercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { entries.remove(entry) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            item {
                Button(onClick = {
                    scope.launch {
                        isSaving = true
                        val params = linkedMapOf(
                            "module2" to "portList",
                            "portList" to TendaSerializers.serializePortList(entries.toList()),
                        )
                        runCatching { app.apiClient.setNat(params) }
                            .onSuccess { onShowMessage("Port forwarding rules saved.") }
                            .onFailure { onShowMessage(it.message ?: "Failed to save.") }
                        isSaving = false
                    }
                }, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isSaving) "Saving..." else "Save Rules")
                }
            }
        }
    }
}

@Composable
fun DdnsDmzFlagsScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var nat by remember { mutableStateOf<NatResponse?>(null) }
    var ddnsEn by remember { mutableStateOf(false) }
    var ddnsService by remember { mutableStateOf("oray.com") }
    var ddnsUser by remember { mutableStateOf("") }
    var ddnsPwd by remember { mutableStateOf("") }
    var ddnsServer by remember { mutableStateOf("") }
    var dmzEn by remember { mutableStateOf(false) }
    var dmzIp by remember { mutableStateOf("") }
    var upnpEn by remember { mutableStateOf(true) }
    var pingEn by remember { mutableStateOf(true) }
    var apIsoEn by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { app.apiClient.getNat(userInitiated = true) }
            .onSuccess { res ->
                nat = res
                ddnsEn = res.ddns.ddnsEn == "true"
                ddnsService = res.ddns.ddnsServiceName.ifBlank { "oray.com" }
                ddnsUser = res.ddns.ddnsUser
                ddnsPwd = res.ddns.ddnsPwd
                ddnsServer = res.ddns.ddnsServer
                dmzEn = res.dmz.dmzEn == "true"
                dmzIp = res.dmz.dmzHostIP
                upnpEn = res.upnp.upnpEn == "true"
                pingEn = res.ping.pingEn == "true"
                apIsoEn = res.apIsolation.apIsolationEn == "true"
            }
            .onFailure { onShowMessage(it.message ?: "Failed to load NAT settings.") }
        isLoading = false
    }

    SubScreenScaffold(title = "DDNS, DMZ & Flags", onBack = onBack) { padding ->
        if (isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@SubScreenScaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(title = "DDNS") {
                    SettingSwitchRow("Enable DDNS", checked = ddnsEn, onCheckedChange = { ddnsEn = it })
                    if (ddnsEn) {
                        Spacer(Modifier.height(8.dp))
                        DropdownSelector(
                            label = "Service Provider",
                            options = listOf("oray.com" to "oray.com", "no-ip.com" to "no-ip.com", "dyn.com" to "dyn.com"),
                            selected = ddnsService,
                            onSelected = { ddnsService = it },
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = ddnsUser, onValueChange = { ddnsUser = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        PasswordTextField(value = ddnsPwd, onValueChange = { ddnsPwd = it }, label = "Password")
                        if (ddnsService != "oray.com") {
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = ddnsServer, onValueChange = { ddnsServer = it }, label = { Text("Host Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(6.dp))
                        InfoPairRow("Status", nat?.ddns?.ddnsStatus.orEmpty())
                    }
                }
            }
            item {
                SectionCard(title = "DMZ Host") {
                    SettingSwitchRow("Enable DMZ", checked = dmzEn, onCheckedChange = { dmzEn = it })
                    if (dmzEn) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = dmzIp, onValueChange = { dmzIp = it }, label = { Text("Host IP Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item {
                SectionCard(title = "Network Security Flags") {
                    SettingSwitchRow("UPnP", subtitle = "Allow apps to auto-open ports", checked = upnpEn, onCheckedChange = { upnpEn = it })
                    SettingSwitchRow("PING WAN", subtitle = "Respond to ICMP pings from Internet", checked = pingEn, onCheckedChange = { pingEn = it })
                    SettingSwitchRow("AP Isolation", subtitle = "Prevent wireless clients from talking to each other", checked = apIsoEn, onCheckedChange = { apIsoEn = it })
                }
            }
            item {
                Button(onClick = {
                    scope.launch {
                        isSaving = true
                        val params = linkedMapOf(
                            "module3" to "dmz",
                            "dmzEn" to if (dmzEn) "true" else "false",
                            "dmzHostIP" to dmzIp.trim(),
                            "module4" to "ddns",
                            "ddnsEn" to if (ddnsEn) "true" else "false",
                            "ddnsServiceName" to ddnsService,
                            "ddnsServer" to ddnsServer.trim(),
                            "ddnsUser" to ddnsUser.trim(),
                            "ddnsPwd" to ddnsPwd,
                            "module5" to "upnp",
                            "upnpEn" to if (upnpEn) "true" else "false",
                            "module7" to "ping",
                            "pingEn" to if (pingEn) "true" else "false",
                            "module8" to "apIsolation",
                            "apIsolationEn" to if (apIsoEn) "true" else "false",
                        )
                        runCatching { app.apiClient.setNat(params) }
                            .onSuccess { onShowMessage("Settings saved.") }
                            .onFailure { onShowMessage(it.message ?: "Failed to save.") }
                        isSaving = false
                    }
                }, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isSaving) "Saving..." else "Save Settings")
                }
            }
        }
    }
}

@Composable
fun ParentalControlsScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cached = app.repository.parentControlCache.value
    val devices = remember { mutableStateListOf<ParentCtrlDeviceDto>().apply { cached?.parentCtrlList?.let(::addAll) } }
    val urls = remember { mutableStateListOf<String>().apply { cached?.parentAccessCtrl?.parentCtrlURL?.let(::addAll) } }
    var onlineTime by remember { mutableStateOf(cached?.parentAccessCtrl?.parentCtrlOnlineTime?.ifBlank { "19:00-21:00" } ?: "19:00-21:00") }
    var onlineDate by remember { mutableStateOf(cached?.parentAccessCtrl?.parentCtrlOnlineDate?.padEnd(8, '0')?.take(8) ?: "11111111") }
    var urlMode by remember { mutableStateOf(cached?.parentAccessCtrl?.parentCtrlURLFilterMode?.ifBlank { "disable" } ?: "disable") }
    var newUrl by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) { isLoading = false; return@LaunchedEffect }
        runCatching { app.apiClient.getParentControl(userInitiated = true) }
            .onSuccess { res: ParentControlResponse ->
                devices.clear(); devices.addAll(res.parentCtrlList)
                urls.clear(); urls.addAll(res.parentAccessCtrl.parentCtrlURL)
                onlineTime = res.parentAccessCtrl.parentCtrlOnlineTime.ifBlank { "19:00-21:00" }
                onlineDate = res.parentAccessCtrl.parentCtrlOnlineDate.padEnd(8, '0').take(8)
                urlMode = res.parentAccessCtrl.parentCtrlURLFilterMode.ifBlank { "disable" }
            }
            .onFailure { if (cached == null) onShowMessage(it.message ?: "Failed to load Parental Controls.") }
        isLoading = false
    }

    SubScreenScaffold(title = "Parental Controls", isRefreshing = isLoading, onBack = onBack, badge = { BackendFeatureBadge() }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                BannerAlert(message = "This feature is hidden in the Tenda F6 web UI, but supported directly by your router backend firmware.")
            }
            item {
                SectionCard(title = "Managed Devices (${devices.count { it.parentCtrlEn == "true" }}/${TendaConstants.MAX_PARENT_CONTROL_DEVICES})") {
                    if (devices.isEmpty()) {
                        Text("No online devices.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        devices.forEachIndexed { index, dev ->
                            SettingSwitchRow(
                                title = dev.parentCtrlRemark.ifBlank { dev.parentCtrlHostname },
                                subtitle = "${dev.parentCtrlIP} • ${dev.parentCtrlMAC.uppercase()}",
                                checked = dev.parentCtrlEn == "true",
                                onCheckedChange = { enabled ->
                                    devices[index] = dev.copy(parentCtrlEn = if (enabled) "true" else "false")
                                },
                            )
                        }
                    }
                }
            }
            item {
                SectionCard(title = "Allowed Time Window", subtitle = "Tap a time to open the clock picker") {
                    val parts = onlineTime.split("-")
                    val startStr = parts.getOrElse(0) { "19:00" }.ifBlank { "19:00" }
                    val endStr = parts.getOrElse(1) { "21:00" }.ifBlank { "21:00" }
                    TimeWindowSelector(
                        startLabel = "Start Time",
                        endLabel = "End Time",
                        startTime = startStr,
                        endTime = endStr,
                        dayMask = onlineDate,
                        onStartTimeChange = { onlineTime = "$it-$endStr" },
                        onEndTimeChange = { onlineTime = "$startStr-$it" },
                        onDayMaskChange = { onlineDate = it },
                    )
                }
            }
            item {
                SectionCard(title = "Website Filter (${urls.size}/${TendaConstants.MAX_PARENT_URL_RULES})") {
                    DropdownSelector(
                        label = "URL Filter Mode",
                        options = listOf("disable" to "Disabled", "forbid" to "Blacklist (Block listed)", "permit" to "Whitelist (Allow only listed)"),
                        selected = urlMode,
                        onSelected = { urlMode = it },
                    )
                    if (urlMode != "disable") {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = newUrl, onValueChange = { newUrl = it }, label = { Text("Domain keyword") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = {
                                val u = newUrl.trim()
                                if (u.isNotEmpty() && !urls.contains(u) && urls.size < TendaConstants.MAX_PARENT_URL_RULES) {
                                    urls.add(u)
                                    newUrl = ""
                                }
                            }) { Text("Add") }
                        }
                        Spacer(Modifier.height(6.dp))
                        urls.forEach { u ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(u, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                IconButton(onClick = { urls.remove(u) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
            item {
                Button(onClick = {
                    scope.launch {
                        isSaving = true
                        runCatching {
                            app.apiClient.setParentControl(
                                devices = devices.toList(),
                                onlineTime = onlineTime.trim(),
                                onlineDate = onlineDate,
                                urlFilterMode = urlMode,
                                urls = urls.toList(),
                            )
                        }.onSuccess { onShowMessage("Parental Controls saved.") }
                            .onFailure { onShowMessage(it.message ?: "Failed to save.") }
                        isSaving = false
                    }
                }, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isSaving) "Saving..." else "Save Parental Controls")
                }
            }
        }
    }
}
