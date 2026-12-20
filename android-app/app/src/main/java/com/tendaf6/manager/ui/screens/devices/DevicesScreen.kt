package com.tendaf6.manager.ui.screens.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.core.router.MacFilterEntryDto
import com.tendaf6.manager.core.router.OnlineDeviceDto
import com.tendaf6.manager.core.router.QosResponse
import com.tendaf6.manager.core.router.TendaConstants
import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.data.AppSettings
import com.tendaf6.manager.data.KnownDeviceEntity
import com.tendaf6.manager.ui.components.BannerAlert
import com.tendaf6.manager.ui.components.CircleIconButton
import com.tendaf6.manager.ui.components.ConfirmActionDialog
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.SettingSwitchRow
import com.tendaf6.manager.ui.components.StatusPill
import com.tendaf6.manager.ui.theme.AppPastels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private enum class DeviceFilter(val label: String) {
    ALL("All"),
    LIMITED("Limited"),
    VIP("VIP"),
    UNKNOWN("Unknown"),
    BLOCKED("Blocked"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    app: TendaF6App,
    onShowMessage: (String) -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val pastels = AppPastels
    var isForeground by remember { mutableStateOf(true) }

    var qos by remember { mutableStateOf(app.repository.qosCache.value) }
    var isLoading by remember { mutableStateOf(qos == null) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(DeviceFilter.ALL) }
    var selectedDevice by remember { mutableStateOf<OnlineDeviceDto?>(null) }
    var pendingBlockDevice by remember { mutableStateOf<OnlineDeviceDto?>(null) }

    val connectivity by app.repository.connectivity.collectAsState()
    val knownList by app.database.knownDeviceDao().observeAll().collectAsState(initial = emptyList())
    val knownByMac = remember(knownList) { knownList.associateBy { TendaSerializers.normalizeMac(it.mac) } }
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isForeground = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    suspend fun refresh(userInitiated: Boolean = false) {
        if (!connectivity.isOnline && !userInitiated) return
        try {
            val res = app.apiClient.getQos(userInitiated = userInitiated)
            qos = res
            errorMsg = null
            app.repository.syncKnownDevices(res, trustNewDevices = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = e.message ?: "Failed to load devices."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { refresh(userInitiated = true) }

    LaunchedEffect(connectivity.isOnline, connectivity.lastOnlineMs) {
        if (connectivity.isOnline && isForeground && selectedDevice == null) {
            errorMsg = null
            refresh(userInitiated = true)
        }
    }

    LaunchedEffect(isForeground, selectedDevice, settings.refreshInterval, connectivity.isOnline) {
        while (isActive && isForeground && selectedDevice == null && connectivity.isOnline) {
            delay(settings.refreshInterval.millis)
            if (isForeground && selectedDevice == null && !isSaving && connectivity.isOnline) {
                refresh(userInitiated = false)
            }
        }
    }

    pendingBlockDevice?.let { dev ->
        ConfirmActionDialog(
            title = "Block ${dev.displayName}?",
            message = "This device (${dev.macUpper}) will lose Internet access immediately. You can unblock it anytime from the Blocked tab.",
            confirmText = "Block",
            destructive = true,
            onDismiss = { pendingBlockDevice = null },
            onConfirm = {
                pendingBlockDevice = null
                scope.launch {
                    isSaving = true
                    runCatching {
                        qos = app.repository.applyDeviceUpdate(targetMac = dev.macUpper, blocked = true)
                    }.onSuccess {
                        selectedDevice = null
                        onShowMessage("Blocked ${dev.displayName}.")
                    }.onFailure {
                        onShowMessage(it.message ?: "Failed to block device.")
                    }
                    isSaving = false
                }
            },
        )
    }

    selectedDevice?.let { dev ->
        val localIp = qos?.localhost?.localhost.orEmpty()
        val isLocal = dev.qosListIP == localIp || dev.macUpper == TendaSerializers.normalizeMac(qos?.localhost?.localhostMAC.orEmpty())
        val known = knownByMac[dev.macUpper]
        DeviceControlSheet(
            device = dev,
            known = known,
            isLocal = isLocal,
            isWhitelistMode = qos?.macFilter?.curFilterMode == "pass",
            isSaving = isSaving,
            onDismiss = { selectedDevice = null },
            onSave = { remark, downLimit, upLimit, trusted, vip ->
                scope.launch {
                    isSaving = true
                    runCatching {
                        app.repository.trustDevice(dev.macUpper, trusted)
                        app.repository.setDeviceVip(dev.macUpper, vip)
                        qos = app.repository.applyDeviceUpdate(
                            targetMac = dev.macUpper,
                            newRemark = remark.trim(),
                            newDownLimitKbps = downLimit,
                            newUpLimitKbps = upLimit,
                        )
                    }.onSuccess {
                        selectedDevice = null
                        onShowMessage("Saved changes for ${remark.ifBlank { dev.qosListHostname }}.")
                    }.onFailure {
                        onShowMessage(it.message ?: "Failed to save device settings.")
                    }
                    isSaving = false
                }
            },
            onBlock = { pendingBlockDevice = dev },
        )
    }

    val onlineList = qos?.onlineList.orEmpty()
    val blockedList = qos?.macFilter?.macFilterList?.filter { it.filterMode != "pass" }.orEmpty()
    val limitedCount = onlineList.count { it.isLimited }
    val isWhitelistMode = qos?.macFilter?.curFilterMode == "pass"

    val totalTraffic = onlineList.sumOf { it.downSpeedKbps + it.upSpeedKbps }
    val topDevice = onlineList.maxByOrNull { it.downSpeedKbps + it.upSpeedKbps }
    val topSpeed = topDevice?.let { it.downSpeedKbps + it.upSpeedKbps } ?: 0.0
    val topShare = if (totalTraffic > 0.5) (topSpeed / totalTraffic).toFloat().coerceIn(0.08f, 1f) else 0f

    val filteredOnline = remember(onlineList, knownByMac, search, filter) {
        val q = search.trim().lowercase()
        onlineList.filter { dev ->
            val known = knownByMac[dev.macUpper]
            val matchesSearch = q.isEmpty() ||
                dev.displayName.lowercase().contains(q) ||
                dev.qosListIP.contains(q) ||
                dev.macUpper.lowercase().contains(q)
            val matchesFilter = when (filter) {
                DeviceFilter.ALL -> true
                DeviceFilter.LIMITED -> dev.isLimited
                DeviceFilter.VIP -> known?.isVip == true
                DeviceFilter.UNKNOWN -> known?.isTrusted != true
                DeviceFilter.BLOCKED -> false
            }
            matchesSearch && matchesFilter
        }
    }

    val avatarColors = listOf(pastels.peachCream, pastels.lavender, pastels.mintAqua, pastels.blushPink)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Stitch Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Devices", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "${onlineList.size} online • ${blockedList.size} blocked • $limitedCount limited",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = pastels.slateLabel,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircleIconButton(Icons.Outlined.Search, "Search devices", onClick = {
                        showSearch = !showSearch
                        if (!showSearch) search = ""
                    })
                    CircleIconButton(Icons.Outlined.Refresh, "Refresh device list", onClick = {
                        scope.launch { refresh(userInitiated = true) }
                    })
                }
            }
        }

        if (showSearch) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search device name, IP or MAC...") },
                    shape = CircleShape,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (isWhitelistMode) {
            item { BannerAlert("Whitelist mode is active in MAC Filter. Individual device blocking is hidden.") }
        }
        errorMsg?.let { item { BannerAlert(it, isError = true) } }

        // Stitch Top Bandwidth User Highlight Card (Soft Blush Pink)
        if (topDevice != null && topSpeed > 0.5) {
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = pastels.blushPink,
                    contentColor = pastels.onPastel,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Top Bandwidth User", style = MaterialTheme.typography.labelMedium, color = pastels.onPastelMuted)
                            Icon(Icons.Outlined.Bolt, contentDescription = null, tint = pastels.onPastel, modifier = Modifier.size(18.dp))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                            Text(topDevice.displayName, style = MaterialTheme.typography.headlineMedium, color = pastels.onPastel)
                            Text(
                                TendaSerializers.formatSpeedKbps(topSpeed),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = pastels.onPastel,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(topShare)
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface),
                            )
                        }
                    }
                }
            }
        }

        // Stitch Horizontal Filter Pills
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DeviceFilter.entries.forEach { f ->
                    val selected = filter == f
                    val label = if (f == DeviceFilter.BLOCKED && blockedList.isNotEmpty()) "${f.label} (${blockedList.size})" else f.label
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.clickable { filter = f },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }

        if (isLoading && qos == null) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (filter == DeviceFilter.BLOCKED) {
            if (blockedList.isEmpty()) {
                item { EmptyDevicesCard("No blocked devices") }
            } else {
                items(blockedList, key = { it.mac }) { entry ->
                    BlockedDeviceCard(entry, !isSaving) {
                        scope.launch {
                            isSaving = true
                            runCatching { qos = app.repository.unblockMac(entry.mac) }
                                .onSuccess { onShowMessage("Unblocked ${entry.displayName}.") }
                                .onFailure { onShowMessage(it.message ?: "Failed to unblock.") }
                            isSaving = false
                        }
                    }
                }
            }
        } else {
            if (filteredOnline.isEmpty()) {
                item { EmptyDevicesCard("No devices in this category") }
            } else {
                itemsIndexed(filteredOnline, key = { _, d -> d.macUpper }) { idx, dev ->
                    val isLocal = dev.qosListIP == qos?.localhost?.localhost
                    val known = knownByMac[dev.macUpper]
                    val avatarColor = avatarColors[idx % avatarColors.size]
                    StitchDeviceRowCard(dev, known, isLocal, avatarColor) { selectedDevice = dev }
                }
            }
        }
    }
}

@Composable
private fun EmptyDevicesCard(message: String) {
    SectionCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.DevicesOther, contentDescription = null, tint = AppPastels.slateLabel, modifier = Modifier.size(26.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = AppPastels.slateLabel)
        }
    }
}

@Composable
private fun StitchDeviceRowCard(
    device: OnlineDeviceDto,
    known: KnownDeviceEntity?,
    isLocal: Boolean,
    avatarBg: Color,
    onClick: () -> Unit,
) {
    val pastels = AppPastels
    val isPc = device.displayName.contains("PC", true) || device.qosListHostname.contains("PC", true) || device.displayName.contains("laptop", true)
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(avatarBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPc) Icons.Outlined.LaptopMac else Icons.Outlined.Smartphone,
                        contentDescription = null,
                        tint = pastels.onPastel,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = device.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        when {
                            isLocal -> StatusPill("This Device", pastels.lavender, pastels.onPastel)
                            known?.isVip == true -> StatusPill("VIP", pastels.peachCream, pastels.onPastel)
                            known?.isTrusted != true -> StatusPill("New", pastels.blushPink, pastels.onPastel)
                        }
                    }
                    Text(
                        text = if (device.downSpeedKbps < 0.5 && !device.isLimited) {
                            "Idle • ${device.qosListIP}"
                        } else {
                            "${device.qosListIP} • ${TendaSerializers.formatDuration(device.qosListConnectTime)}"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = pastels.slateLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (device.isLimited) {
                        Text(
                            text = "Cap ${TendaSerializers.formatLimitLabel(device.downLimitKbps)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "↓ ${TendaSerializers.formatSpeedKbps(device.downSpeedKbps)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (device.downSpeedKbps > 0.5) MaterialTheme.colorScheme.onSurface else pastels.slateLabel,
                )
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = pastels.slateLabel, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun BlockedDeviceCard(entry: MacFilterEntryDto, enabled: Boolean, onUnblock: () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(42.dp).clip(CircleShape).background(AppPastels.coral),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Block, contentDescription = null, tint = AppPastels.onPastel, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.displayName, style = MaterialTheme.typography.titleSmall)
                Text(entry.mac.uppercase(), style = MaterialTheme.typography.bodySmall, color = AppPastels.slateLabel)
            }
            OutlinedButton(onClick = onUnblock, enabled = enabled, shape = CircleShape) {
                Text("Unblock")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceControlSheet(
    device: OnlineDeviceDto,
    known: KnownDeviceEntity?,
    isLocal: Boolean,
    isWhitelistMode: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (remark: String, downLimitKbps: Int, upLimitKbps: Int, trusted: Boolean, vip: Boolean) -> Unit,
    onBlock: () -> Unit,
) {
    var remark by remember(device) { mutableStateOf(device.qosListRemark.ifBlank { device.qosListHostname }) }
    var downLimitText by remember(device) {
        mutableStateOf(if (device.downLimitKbps >= TendaConstants.NO_LIMIT_THRESHOLD) "" else device.downLimitKbps.toString())
    }
    var upLimitText by remember(device) {
        mutableStateOf(if (device.upLimitKbps >= TendaConstants.NO_LIMIT_THRESHOLD) "" else device.upLimitKbps.toString())
    }
    var trusted by remember(device) { mutableStateOf(known?.isTrusted ?: true) }
    var vip by remember(device) { mutableStateOf(known?.isVip ?: isLocal) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(device.displayName, style = MaterialTheme.typography.titleLarge)
            Text(
                "${device.qosListHostname} • ${device.qosListIP} • ${device.macUpper}",
                style = MaterialTheme.typography.bodySmall,
                color = AppPastels.slateLabel,
            )

            OutlinedTextField(
                value = remark,
                onValueChange = { if (it.length <= 60) remark = it },
                label = { Text("Custom Device Name") },
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Speed Limit Presets (Download)", style = MaterialTheme.typography.labelLarge)
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("" to "Unlimited", "128" to "128 KB/s", "256" to "256 KB/s", "512" to "512 KB/s", "1024" to "1 MB/s").forEach { (valStr, label) ->
                    FilterChip(
                        selected = downLimitText == valStr,
                        onClick = { downLimitText = valStr },
                        label = { Text(label) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = downLimitText,
                    onValueChange = { downLimitText = it.filter(Char::isDigit).take(5) },
                    label = { Text("Down (KB/s)") },
                    placeholder = { Text("Unlimited") },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = upLimitText,
                    onValueChange = { upLimitText = it.filter(Char::isDigit).take(5) },
                    label = { Text("Up (KB/s)") },
                    placeholder = { Text("Unlimited") },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            SettingSwitchRow("Trusted Device", "Don't trigger unknown-device alerts", checked = trusted, onCheckedChange = { trusted = it })
            SettingSwitchRow("VIP / Never Limit", "Skipped when 1-tap Fair Mode runs", checked = vip, onCheckedChange = { vip = it })

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isLocal && !isWhitelistMode) {
                    OutlinedButton(
                        onClick = onBlock,
                        enabled = !isSaving,
                        shape = CircleShape,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AppPastels.statusAlert),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Block")
                    }
                }
                Button(
                    onClick = {
                        val downVal = downLimitText.toIntOrNull() ?: TendaConstants.NO_LIMIT_VALUE
                        val upVal = upLimitText.toIntOrNull() ?: TendaConstants.NO_LIMIT_VALUE
                        onSave(remark, downVal, upVal, trusted, vip)
                    },
                    enabled = !isSaving,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (isSaving) "Saving..." else "Save")
                }
            }
        }
    }
}
