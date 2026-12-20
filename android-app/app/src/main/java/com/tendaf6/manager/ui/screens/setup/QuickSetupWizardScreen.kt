package com.tendaf6.manager.ui.screens.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.core.router.WizardResponse
import com.tendaf6.manager.ui.components.BannerAlert
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.PasswordTextField
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.SettingSwitchRow
import com.tendaf6.manager.ui.components.StatusPill
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.TimeZone

/**
 * Post-Factory-Reset Quick Setup Wizard for Tenda F6 (reverse-engineered from js/quickset.js).
 * Polls goform/getWizard to auto-detect WAN type, validates WAN & Wi-Fi inputs, and submits goform/setWizard.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSetupWizardScreen(
    app: TendaF6App,
    host: String,
    onBack: () -> Unit,
    onWizardDone: (reconnectRequired: Boolean, newSsid: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var wizard by remember { mutableStateOf<WizardResponse?>(null) }
    var initializedFields by remember { mutableStateOf(false) }
    var detectionApplied by remember { mutableStateOf(false) }
    var wanType by remember { mutableStateOf("pppoe") }
    var detectionMsg by remember { mutableStateOf("Detecting Internet connection type...") }

    var pppoeUser by remember { mutableStateOf("") }
    var pppoePwd by remember { mutableStateOf("") }
    var wanServerName by remember { mutableStateOf("") }
    var wanServiceName by remember { mutableStateOf("") }

    var wanIp by remember { mutableStateOf("") }
    var wanMask by remember { mutableStateOf("255.255.255.0") }
    var wanGateway by remember { mutableStateOf("") }
    var wanDns1 by remember { mutableStateOf("") }
    var wanDns2 by remember { mutableStateOf("") }

    var wifiSsid by remember { mutableStateOf("") }
    var wifiPwd by remember { mutableStateOf("") }
    var noWifiPwd by remember { mutableStateOf(false) }

    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var doneWifiChanged by remember { mutableStateOf<Boolean?>(null) }

    suspend fun pollWizard() {
        runCatching { app.apiClient.getWizard(host) }
            .onSuccess { res ->
                wizard = res
                if (!initializedFields) {
                    wifiSsid = res.wifiBasicCfg.wifiSSID
                    wifiPwd = res.wifiBasicCfg.wifiPwd
                    noWifiPwd = res.wifiBasicCfg.wifiPwd.isEmpty()
                    pppoeUser = res.wanBasicCfg.wanPPPoEUser
                    pppoePwd = res.wanBasicCfg.wanPPPoEPwd
                    wanServerName = res.wanBasicCfg.wanServerName
                    wanServiceName = res.wanBasicCfg.wanServiceName
                    initializedFields = true
                }
                if (res.wanBasicCfg.wanPPPoEUser.isNotBlank() && !detectionApplied) {
                    wanType = "pppoe"
                    detectionMsg = "PPPoE account detected automatically."
                    detectionApplied = true
                } else if (!detectionApplied) {
                    when (res.wanDetection.wanDetection) {
                        "detecting" -> detectionMsg = "Detecting WAN connection type..."
                        "disabled" -> detectionMsg = "WAN port disconnected. Plug in the ISP cable to the WAN port."
                        "pppoe" -> {
                            wanType = "pppoe"
                            detectionMsg = "Detected connection type: PPPoE"
                            detectionApplied = true
                        }
                        "dhcp" -> {
                            wanType = "dhcp"
                            detectionMsg = "Detected connection type: Dynamic IP (DHCP)"
                            detectionApplied = true
                        }
                        "static" -> {
                            wanType = "static"
                            detectionMsg = "Detected connection type: Static IP"
                            detectionApplied = true
                        }
                        else -> detectionMsg = "Select your ISP connection type below."
                    }
                }
            }
            .onFailure {
                errorMsg = it.message ?: "Failed to read router setup state."
            }
    }

    LaunchedEffect(host) {
        pollWizard()
        while (isActive && doneWifiChanged == null && wizard?.wanDetection?.wanDetection == "detecting") {
            delay(2000L)
            pollWizard()
        }
    }

    fun validateAndSubmit() {
        val current = wizard
        val lanIp = current?.lanCfg?.lanIP ?: "192.168.0.1"
        val lanMask = current?.lanCfg?.lanMask ?: "255.255.255.0"

        if (wifiSsid.trim().isEmpty()) {
            errorMsg = "Please enter a Wi-Fi name (SSID)."
            return
        }
        if (!noWifiPwd && wifiPwd.length < 8) {
            errorMsg = "Wi-Fi password must be at least 8 characters (or enable Open Wi-Fi)."
            return
        }
        if (wanType == "pppoe" && (pppoeUser.isBlank() || pppoePwd.isBlank())) {
            errorMsg = "Please enter your ISP PPPoE username and password."
            return
        }
        if (wanType == "static") {
            when {
                !TendaSerializers.isValidIp(wanIp) -> {
                    errorMsg = "Enter a valid WAN IP address."
                    return
                }
                TendaSerializers.isIpInSameSegment(wanIp, wanMask, lanIp, lanMask) -> {
                    errorMsg = "WAN IP and LAN IP ($lanIp) cannot be in the same subnet."
                    return
                }
                !TendaSerializers.isValidIp(wanGateway) || !TendaSerializers.isIpInSameSegment(wanIp, wanMask, wanGateway, wanMask) -> {
                    errorMsg = "WAN IP and Gateway must be in the same subnet."
                    return
                }
                wanIp.trim() == wanGateway.trim() -> {
                    errorMsg = "WAN IP and Gateway cannot be the same."
                    return
                }
                !TendaSerializers.isValidIp(wanDns1) -> {
                    errorMsg = "Enter a valid Preferred DNS server."
                    return
                }
                wanDns2.isNotBlank() && wanDns1.trim() == wanDns2.trim() -> {
                    errorMsg = "Preferred and Alternate DNS cannot be the same."
                    return
                }
            }
        }

        val utcOffsetHours = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3_600_000
        val finalPwd = if (noWifiPwd) "" else wifiPwd
        val params = TendaSerializers.buildSetWizardPayload(
            wifiSsid = wifiSsid,
            wifiPwd = finalPwd,
            wanType = wanType,
            utcOffsetHours = utcOffsetHours,
            pppoeUser = pppoeUser,
            pppoePwd = pppoePwd,
            wanServerName = wanServerName,
            wanServiceName = wanServiceName,
            wanIp = wanIp,
            wanMask = wanMask,
            wanGateway = wanGateway,
            wanDns1 = wanDns1,
            wanDns2 = wanDns2,
        )

        scope.launch {
            isSubmitting = true
            errorMsg = null
            runCatching { app.apiClient.setWizard(host, params) }
                .onSuccess {
                    val srcSsid = current?.wifiBasicCfg?.wifiSSID.orEmpty()
                    val srcPwd = current?.wifiBasicCfg?.wifiPwd.orEmpty()
                    val wifiChanged = (srcSsid != wifiSsid.trim()) || (srcPwd != finalPwd)
                    val onWifi = current?.isWifiClients?.isWifiClients != "false"
                    doneWifiChanged = onWifi && wifiChanged
                }
                .onFailure {
                    errorMsg = it.message ?: "Failed to save router setup."
                }
            isSubmitting = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("First-Time Router Setup") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { scope.launch { detectionApplied = false; pollWizard() } }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Re-detect WAN")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (doneWifiChanged != null) {
                SectionCard(
                    title = "Router Setup Complete!",
                    badge = { Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                ) {
                    if (doneWifiChanged == true) {
                        Text(
                            text = "Your router saved the new settings and restarted Wi-Fi. Please reconnect your phone to \"$wifiSsid\", then continue.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text(
                            text = "Your Tenda F6 is now configured! Tip: Set an admin login password under More → System & Maintenance to secure your router.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onWizardDone(doneWifiChanged == true, wifiSsid.trim()) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (doneWifiChanged == true) "I Reconnected — Continue" else "Continue to Router")
                    }
                }
                return@Column
            }

            // Status Banner
            val wanDisconnected = wizard?.wanDetection?.wanDetection == "disabled"
            BannerAlert(
                message = "Factory-reset Tenda F6 at $host — $detectionMsg",
                isError = wanDisconnected,
            )

            errorMsg?.let { BannerAlert(it, isError = true) }

            // Step 1: Internet Connection
            SectionCard(
                title = "1. Internet Connection",
                badge = {
                    StatusPill(
                        text = wanType.uppercase(),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("pppoe" to "PPPoE", "dhcp" to "Dynamic IP", "static" to "Static IP").forEach { (v, label) ->
                        FilterChip(
                            selected = wanType == v,
                            onClick = { wanType = v },
                            label = { Text(label) },
                        )
                    }
                }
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
                            value = wanServerName,
                            onValueChange = { wanServerName = it },
                            label = { Text("Server Name (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = wanServiceName,
                            onValueChange = { wanServiceName = it },
                            label = { Text("Service Name (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    "static" -> {
                        OutlinedTextField(value = wanIp, onValueChange = { wanIp = it }, label = { Text("WAN IP Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = wanMask, onValueChange = { wanMask = it }, label = { Text("Subnet Mask") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = wanGateway, onValueChange = { wanGateway = it }, label = { Text("Default Gateway") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = wanDns1, onValueChange = { wanDns1 = it }, label = { Text("Preferred DNS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = wanDns2, onValueChange = { wanDns2 = it }, label = { Text("Alternate DNS (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    else -> {
                        Text(
                            "IP address will be assigned automatically via DHCP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Step 2: Wi-Fi Setup
            SectionCard(title = "2. Wi-Fi Name & Password") {
                OutlinedTextField(
                    value = wifiSsid,
                    onValueChange = { if (it.length <= 32) wifiSsid = it },
                    label = { Text("New Wi-Fi Name (SSID)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                SettingSwitchRow(
                    title = "Open Wi-Fi (No Password)",
                    checked = noWifiPwd,
                    onCheckedChange = { noWifiPwd = it },
                )
                if (!noWifiPwd) {
                    Spacer(Modifier.height(6.dp))
                    PasswordTextField(
                        value = wifiPwd,
                        onValueChange = { if (it.length <= 63) wifiPwd = it },
                        label = "Wi-Fi Password (min 8 chars)",
                    )
                }
                Spacer(Modifier.height(6.dp))
                InfoPairRow("LAN IP", wizard?.lanCfg?.lanIP ?: "192.168.0.1")
                InfoPairRow("Time Zone Sync", "GMT${if (TimeZone.getDefault().getOffset(System.currentTimeMillis()) >= 0) "+" else ""}${TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3_600_000}")
            }

            Button(
                onClick = { validateAndSubmit() },
                enabled = !isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Applying Setup...")
                } else {
                    Text("Save & Start Router")
                }
            }

            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("Back to Gateway Check")
            }
        }
    }
}
