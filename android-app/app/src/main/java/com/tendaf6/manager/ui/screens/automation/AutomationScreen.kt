package com.tendaf6.manager.ui.screens.automation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.automation.ActiveGuardService
import com.tendaf6.manager.automation.ScheduleManager
import com.tendaf6.manager.automation.UnknownDeviceWorker
import com.tendaf6.manager.data.AppSettings
import com.tendaf6.manager.data.CustomScheduleEntity
import com.tendaf6.manager.data.GuardMode
import com.tendaf6.manager.data.ScheduleActionType
import com.tendaf6.manager.ui.components.CircleIconButton
import com.tendaf6.manager.ui.components.DropdownSelector
import com.tendaf6.manager.ui.components.PillSwitch
import com.tendaf6.manager.ui.components.StatusPill
import com.tendaf6.manager.ui.theme.AppPastels
import kotlinx.coroutines.launch
import java.util.Locale

/** Matches Stitch `automation_rules/code.html` — pastel rule cards + dark pill toggles + segmented tabs. */
@Composable
fun AutomationScreen(
    app: TendaF6App,
    onShowMessage: (String) -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val scope = rememberCoroutineScope()
    val pastels = AppPastels
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
    val schedules by app.database.customScheduleDao().observeAll().collectAsState(initial = emptyList())

    val cachedQos = app.repository.qosCache.value
    val cachedWifi = app.repository.wifiCache.value
    val cachedSys = app.repository.sysToolsCache.value

    var subTab by remember { mutableStateOf(0) } // 0=Rules, 1=Timeline, 2=Router Log
    var showAddSchedule by remember { mutableStateOf(false) }
    var showFairDialog by remember { mutableStateOf(false) }
    var fairModeOn by remember { mutableStateOf(cachedQos?.onlineList?.any { it.isLimited } == true) }
    var wifiSleepOn by remember { mutableStateOf(cachedWifi?.wifiTime?.wifiTimeEn == "true") }
    var wifiSleepText by remember { mutableStateOf(cachedWifi?.wifiTime?.wifiTimeClose?.replace("-", " – ")?.ifBlank { "00:00 – 07:00" } ?: "00:00 – 07:00") }
    var autoRebootOn by remember { mutableStateOf(cachedSys?.softWare?.autoMaintenanceEn != "false") }
    var isBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!app.repository.connectivity.value.isOnline) return@LaunchedEffect
        runCatching {
            val q = app.apiClient.getQos(userInitiated = true)
            fairModeOn = q.onlineList.any { it.isLimited }
        }
        runCatching {
            val w = app.apiClient.getWifi(userInitiated = true)
            wifiSleepOn = w.wifiTime.wifiTimeEn == "true"
            wifiSleepText = w.wifiTime.wifiTimeClose.replace("-", " – ")
        }
        runCatching {
            val s = app.apiClient.getSysTools(userInitiated = true)
            autoRebootOn = s.softWare.autoMaintenanceEn == "true"
        }
    }

    if (showAddSchedule) {
        AddScheduleDialog(
            onDismiss = { showAddSchedule = false },
            onSave = { label, action, hour, minute ->
                showAddSchedule = false
                scope.launch {
                    val entity = CustomScheduleEntity(
                        label = label.ifBlank { action.name.replace('_', ' ') },
                        actionType = action.name,
                        hour = hour,
                        minute = minute,
                        daysMask = 127,
                        enabled = true,
                    )
                    val id = app.database.customScheduleDao().upsert(entity)
                    ScheduleManager.scheduleAlarm(app, entity.copy(id = id))
                    onShowMessage("Schedule added.")
                }
            },
        )
    }

    if (showFairDialog) {
        var downText by remember { mutableStateOf(settings.fairDownLimitKbps.toString()) }
        var upText by remember { mutableStateOf(settings.fairUpLimitKbps.toString()) }
        AlertDialog(
            onDismissRequest = { showFairDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Fair Mode Speed Caps") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = downText,
                        onValueChange = { downText = it.filter(Char::isDigit).take(5) },
                        label = { Text("Download Cap (KB/s)") },
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = upText,
                        onValueChange = { upText = it.filter(Char::isDigit).take(5) },
                        label = { Text("Upload Cap (KB/s)") },
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(shape = CircleShape, onClick = {
                    showFairDialog = false
                    scope.launch {
                        val d = downText.toIntOrNull()?.coerceIn(1, 38400) ?: 256
                        val u = upText.toIntOrNull()?.coerceIn(1, 38400) ?: 128
                        app.preferences.setFairModeLimits(d, u)
                        onShowMessage("Saved Fair Mode caps ($d↓ / $u↑ KB/s).")
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(shape = CircleShape, onClick = { showFairDialog = false }) { Text("Cancel") }
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header matching Stitch
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Automation", style = MaterialTheme.typography.headlineMedium)
                Text("Gentle smart rules for Tenda F6", style = MaterialTheme.typography.bodySmall, color = pastels.slateLabel)
            }
            CircleIconButton(Icons.Outlined.Add, "Add automation rule", onClick = { showAddSchedule = true })
        }

        // Minimal Pill Segmented Tabs inside white track
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        ) {
            Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Rules", "Timeline", "Router Log").forEachIndexed { idx, label ->
                    val selected = subTab == idx
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.weight(1f).clickable { subTab = idx },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 9.dp).fillMaxWidth(),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        when (subTab) {
            1 -> TimelineAndOutageTab(app)
            2 -> RawRouterLogTab(app, onShowMessage)
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 136.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Card 1: Unknown Device Alerts (Soft Lavender)
                item {
                    val guardBadge = when (settings.guardMode) {
                        GuardMode.OFF -> "Off"
                        GuardMode.SAFE_15M -> "Safe Mode • 15m"
                        GuardMode.ACTIVE_60S -> "Active Guard • 60s"
                    }
                    PastelRuleCard(
                        title = "Unknown Device Alerts",
                        subtitle = "Notify with Trust/Block when new MAC joins (tap to cycle mode)",
                        badgeText = guardBadge,
                        containerColor = pastels.lavender,
                        contentColor = pastels.onPastel,
                        mutedColor = pastels.onPastelMuted,
                        badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                        checked = settings.unknownDeviceAlerts,
                        onClick = {
                            scope.launch {
                                val next = when (settings.guardMode) {
                                    GuardMode.SAFE_15M -> GuardMode.ACTIVE_60S
                                    GuardMode.ACTIVE_60S -> GuardMode.SAFE_15M
                                    GuardMode.OFF -> GuardMode.SAFE_15M
                                }
                                app.preferences.setGuardMode(next)
                                app.preferences.setUnknownDeviceAlerts(true)
                                if (next == GuardMode.SAFE_15M) {
                                    ActiveGuardService.stop(app)
                                    UnknownDeviceWorker.schedule(app)
                                } else {
                                    UnknownDeviceWorker.cancel(app)
                                    ActiveGuardService.start(app)
                                }
                                onShowMessage("Monitoring mode: ${next.label}")
                            }
                        },
                        onCheckedChange = { enabled ->
                            scope.launch {
                                app.preferences.setUnknownDeviceAlerts(enabled)
                                if (!enabled) {
                                    UnknownDeviceWorker.cancel(app)
                                    ActiveGuardService.stop(app)
                                } else if (settings.guardMode == GuardMode.ACTIVE_60S) {
                                    ActiveGuardService.start(app)
                                } else {
                                    UnknownDeviceWorker.schedule(app)
                                }
                            }
                        },
                    )
                }

                // Card 2: Fair Mode Profile (Soft Peach Cream)
                item {
                    PastelRuleCard(
                        title = "Fair Mode Profile",
                        subtitle = "Cap all devices except VIP & this phone (tap to edit caps)",
                        badgeText = "${settings.fairDownLimitKbps} KB/s ↓ • ${settings.fairUpLimitKbps} KB/s ↑",
                        containerColor = pastels.peachCream,
                        contentColor = pastels.onPastel,
                        mutedColor = pastels.onPastelMuted,
                        badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                        checked = fairModeOn,
                        enabled = !isBusy,
                        onClick = { showFairDialog = true },
                        onCheckedChange = { enable ->
                            scope.launch {
                                isBusy = true
                                if (enable) {
                                    runCatching { app.repository.applyFairMode() }
                                        .onSuccess {
                                            fairModeOn = true
                                            onShowMessage("Fair Mode applied to $it device(s).")
                                        }
                                        .onFailure { onShowMessage(it.message ?: "Failed.") }
                                } else {
                                    runCatching { app.repository.applyUnlimitedMode() }
                                        .onSuccess {
                                            fairModeOn = false
                                            onShowMessage("Restored unlimited speed.")
                                        }
                                        .onFailure { onShowMessage(it.message ?: "Failed.") }
                                }
                                isBusy = false
                            }
                        },
                    )
                }

                // Card 3: Wi-Fi Sleep Schedule (Soft Mint Aqua)
                item {
                    PastelRuleCard(
                        title = "Wi-Fi Sleep Schedule",
                        subtitle = "Router auto-turns off Wi-Fi during this window",
                        badgeText = wifiSleepText,
                        containerColor = pastels.mintAqua,
                        contentColor = pastels.onPastel,
                        mutedColor = pastels.onPastelMuted,
                        badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                        checked = wifiSleepOn,
                        enabled = !isBusy,
                        onCheckedChange = { enable ->
                            scope.launch {
                                isBusy = true
                                runCatching {
                                    val w = app.apiClient.getWifi(userInitiated = true)
                                    app.apiClient.setWifi(
                                        linkedMapOf(
                                            "module3" to "wifiTime",
                                            "wifiTimeEn" to if (enable) "true" else "false",
                                            "wifiTimeClose" to w.wifiTime.wifiTimeClose,
                                            "wifiTimeDate" to w.wifiTime.wifiTimeDate,
                                        )
                                    )
                                    wifiSleepOn = enable
                                }.onSuccess {
                                    onShowMessage(if (enable) "Wi-Fi Sleep Schedule enabled." else "Wi-Fi Sleep Schedule disabled.")
                                }.onFailure { onShowMessage(it.message ?: "Failed.") }
                                isBusy = false
                            }
                        },
                    )
                }

                // Card 4: Scheduled Auto Reboot (Pure White)
                item {
                    PastelRuleCard(
                        title = "Scheduled Auto Reboot",
                        subtitle = "Keep router fresh automatically when idle (< 3 KB/s)",
                        badgeText = "Auto-Maintenance • 02:00–05:30 AM",
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        mutedColor = pastels.slateLabel,
                        badgeBg = MaterialTheme.colorScheme.background,
                        checked = autoRebootOn,
                        enabled = !isBusy,
                        onCheckedChange = { enable ->
                            scope.launch {
                                isBusy = true
                                runCatching {
                                    app.apiClient.setSysTools(
                                        linkedMapOf(
                                            "module6" to "softWare",
                                            "autoMaintenanceEn" to if (enable) "true" else "false",
                                        )
                                    )
                                    autoRebootOn = enable
                                }.onSuccess {
                                    onShowMessage(if (enable) "Auto-Maintenance enabled." else "Auto-Maintenance disabled.")
                                }.onFailure { onShowMessage(it.message ?: "Failed.") }
                                isBusy = false
                            }
                        },
                    )
                }

                // Custom App-Side Schedules
                if (schedules.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text("Custom App Schedules", style = MaterialTheme.typography.titleMedium)
                    }
                    items(schedules, key = { it.id }) { sched ->
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(sched.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        String.format(Locale.US, "%02d:%02d • Every day • %s", sched.hour, sched.minute, sched.actionType.replace('_', ' ')),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = pastels.slateLabel,
                                    )
                                }
                                PillSwitch(
                                    checked = sched.enabled,
                                    onCheckedChange = { en ->
                                        scope.launch {
                                            app.database.customScheduleDao().setEnabled(sched.id, en)
                                            ScheduleManager.scheduleAlarm(app, sched.copy(enabled = en))
                                        }
                                    },
                                )
                                IconButton(onClick = {
                                    scope.launch {
                                        ScheduleManager.cancelAlarm(app, sched.id)
                                        app.database.customScheduleDao().deleteById(sched.id)
                                    }
                                }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = pastels.statusAlert)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PastelRuleCard(
    title: String,
    subtitle: String,
    badgeText: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    mutedColor: androidx.compose.ui.graphics.Color,
    badgeBg: androidx.compose.ui.graphics.Color,
    checked: Boolean,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = contentColor)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = mutedColor)
                }
                PillSwitch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
            }
            StatusPill(
                text = badgeText,
                containerColor = badgeBg,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AddScheduleDialog(
    onDismiss: () -> Unit,
    onSave: (label: String, action: ScheduleActionType, hour: Int, minute: Int) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(ScheduleActionType.FAIR_MODE) }
    var hourText by remember { mutableStateOf("23") }
    var minText by remember { mutableStateOf("00") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Add Custom Schedule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("e.g. Night Fair Mode") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownSelector(
                    label = "Action",
                    options = listOf(
                        ScheduleActionType.FAIR_MODE to "Apply Fair Mode",
                        ScheduleActionType.UNLIMITED_MODE to "Restore Unlimited Speed",
                        ScheduleActionType.REBOOT to "Reboot Router",
                        ScheduleActionType.WIFI_OFF to "Turn Wi-Fi Off",
                        ScheduleActionType.WIFI_ON to "Turn Wi-Fi On",
                    ),
                    selected = action,
                    onSelected = { action = it },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hour (0-23)") },
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = minText,
                        onValueChange = { minText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min (0-59)") },
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            Button(shape = CircleShape, onClick = {
                val h = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 23
                val m = minText.toIntOrNull()?.coerceIn(0, 59) ?: 0
                onSave(label, action, h, m)
            }) { Text("Save") }
        },
        dismissButton = {
            OutlinedButton(shape = CircleShape, onClick = onDismiss) { Text("Cancel") }
        },
    )
}
