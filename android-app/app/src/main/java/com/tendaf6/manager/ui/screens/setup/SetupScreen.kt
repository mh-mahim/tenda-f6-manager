package com.tendaf6.manager.ui.screens.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.automation.UnknownDeviceWorker
import com.tendaf6.manager.core.router.LoginResult
import com.tendaf6.manager.core.router.ProbeStatus
import com.tendaf6.manager.core.router.RouterCredentials
import com.tendaf6.manager.core.router.RouterProbeResult
import com.tendaf6.manager.core.router.TendaConstants
import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.ui.components.BannerAlert
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.PasswordTextField
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.StatusPill
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Guided Setup Flow:
 * 1. Auto-detects current Wi-Fi gateway IP (with manual override option)
 * 2. Probes router to verify it is a Tenda F6 (checks HTML + macro_config.js fingerprint)
 * 3. Detects whether admin login is locked or unlocked; prompts for password ONLY if locked
 * 4. Verifies connection, firmware version & operating mode, seeds known devices, and enters app
 */
@Composable
fun SetupScreen(
    app: TendaF6App,
    onSetupComplete: () -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var hostInput by remember { mutableStateOf("") }
    var detectedGateway by remember { mutableStateOf<String?>(null) }
    var isManualMode by remember { mutableStateOf(false) }
    var isProbing by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<RouterProbeResult?>(null) }
    var password by remember { mutableStateOf("") }
    var isLoggingIn by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var verifiedSummary by remember { mutableStateOf<Triple<String, String, Int>?>(null) } // version, mode, clients
    var showWizard by remember { mutableStateOf(false) }
    var skipAutoWizard by remember { mutableStateOf(false) }

    fun runProbe(targetHost: String, autoOpenWizard: Boolean = true) {
        val cleanHost = TendaSerializers.normalizeHost(targetHost)
        if (cleanHost.isBlank()) {
            errorMsg = "Enter a valid router IP address."
            return
        }
        scope.launch {
            isProbing = true
            errorMsg = null
            verifiedSummary = null
            val res = app.apiClient.probeRouter(cleanHost)
            probeResult = res
            isProbing = false
            if (res.status == ProbeStatus.TENDA_UNCONFIGURED && autoOpenWizard && !skipAutoWizard) {
                showWizard = true
            } else if (res.status == ProbeStatus.UNREACHABLE || res.status == ProbeStatus.NOT_TENDA_ROUTER) {
                errorMsg = res.message
            }
        }
    }

    fun autoDetectAndProbe() {
        val existing = app.credentialStore.load()?.host
        val gw = app.wifiGuard.detectGatewayIp()
        detectedGateway = gw
        val target = gw ?: existing ?: TendaConstants.DEFAULT_ROUTER_IP
        hostInput = target
        isManualMode = gw == null
        runProbe(target)
    }

    LaunchedEffect(Unit) {
        autoDetectAndProbe()
    }

    if (showWizard && probeResult != null) {
        BackHandler {
            skipAutoWizard = true
            showWizard = false
        }
        QuickSetupWizardScreen(
            app = app,
            host = probeResult!!.host,
            onBack = {
                skipAutoWizard = true
                showWizard = false
            },
            onWizardDone = { _, _ ->
                // Never loop back into the wizard automatically after completing setup
                skipAutoWizard = true
                showWizard = false
                runProbe(probeResult!!.host, autoOpenWizard = false)
            },
        )
        return
    }

    fun verifyAndComplete(requiresPassword: Boolean, pwdToSave: String) {
        val res = probeResult ?: return
        scope.launch {
            isLoggingIn = true
            errorMsg = null
            val creds = RouterCredentials(
                host = res.host,
                password = pwdToSave,
                requiresPassword = requiresPassword,
            )
            app.apiClient.sessionManager.updateCredentials(creds)
            if (requiresPassword) {
                when (val loginRes = app.apiClient.login(res.host, pwdToSave)) {
                    is LoginResult.Success -> Unit
                    is LoginResult.WrongPassword -> {
                        errorMsg = loginRes.message
                        isLoggingIn = false
                        return@launch
                    }
                    is LoginResult.LockedOut -> {
                        errorMsg = loginRes.message
                        isLoggingIn = false
                        return@launch
                    }
                    is LoginResult.AdminLimitReached -> {
                        errorMsg = loginRes.message
                        isLoggingIn = false
                        return@launch
                    }
                    is LoginResult.NetworkError -> {
                        errorMsg = loginRes.message
                        isLoggingIn = false
                        return@launch
                    }
                }
            }

            try {
                val status = app.apiClient.getStatus(userInitiated = true)
                val qos = app.apiClient.getQos(userInitiated = true)
                app.credentialStore.save(creds)
                app.preferences.setLastFirmwareVersion(status.systemInfo.softVersion)
                app.repository.syncKnownDevices(qos, trustNewDevices = true)
                app.repository.logEvent(
                    category = "SYSTEM",
                    title = "Router Connected",
                    detail = "Connected to Tenda F6 (${status.systemInfo.softVersion}) at ${res.host}",
                )
                val settings = app.preferences.getSettings()
                if (settings.unknownDeviceAlerts) {
                    UnknownDeviceWorker.schedule(app)
                }
                verifiedSummary = Triple(
                    status.systemInfo.softVersion.ifBlank { "Unknown" },
                    TendaSerializers.modeDisplayName(status.wifiRelay.wifiRelayType),
                    qos.onlineList.size,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = "Connected, but failed to read router data: ${e.message}"
            } finally {
                isLoggingIn = false
            }
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Router,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Tenda F6 Manager",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Auto-detect your router gateway, verify it is a Tenda F6, and check admin lock status.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))

            // Step 1: Gateway Detection
            SectionCard(
                title = "1. Router Gateway",
                subtitle = if (detectedGateway != null) {
                    "Auto-detected from Wi-Fi: $detectedGateway"
                } else {
                    "No Wi-Fi gateway detected — enter IP manually"
                },
                badge = {
                    StatusPill(
                        text = if (!isManualMode && detectedGateway != null) "Auto" else "Manual",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                },
            ) {
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = {
                        hostInput = it
                        isManualMode = (it.trim() != detectedGateway)
                    },
                    label = { Text("Router IP / Hostname") },
                    placeholder = { Text("e.g. 192.168.0.1 or 192.168.0.11") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { autoDetectAndProbe() },
                        enabled = !isProbing && !isLoggingIn,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-Detect")
                    }
                    Button(
                        onClick = {
                            skipAutoWizard = false
                            runProbe(hostInput, autoOpenWizard = true)
                        },
                        enabled = !isProbing && !isLoggingIn && hostInput.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isProbing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Verify Router")
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Step 2: Verification & Lock Result
            probeResult?.let { res ->
                if (res.status == ProbeStatus.TENDA_UNCONFIGURED) {
                    SectionCard(
                        title = "2. Router Not Configured",
                        subtitle = res.message,
                        badge = {
                            StatusPill(
                                text = "Post-Reset",
                                containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                                contentColor = MaterialTheme.colorScheme.tertiary,
                            )
                        },
                    ) {
                        Text(
                            "This Tenda F6 looks freshly reset. Run the guided setup wizard to configure Internet (PPPoE/DHCP/Static) and Wi-Fi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { showWizard = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Start Router Setup Wizard")
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { verifyAndComplete(requiresPassword = false, pwdToSave = "") },
                            enabled = !isLoggingIn,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Skip & Open Dashboard")
                        }
                    }
                }
                val isTenda = res.status == ProbeStatus.TENDA_LOCKED || res.status == ProbeStatus.TENDA_UNLOCKED
                if (isTenda) {
                    SectionCard(
                        title = "2. Router Verified",
                        subtitle = res.message,
                        badge = {
                            StatusPill(
                                text = if (res.status == ProbeStatus.TENDA_LOCKED) "Locked" else "Unlocked",
                                containerColor = if (res.status == ProbeStatus.TENDA_LOCKED) {
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                contentColor = if (res.status == ProbeStatus.TENDA_LOCKED) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                            )
                        },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (res.status == ProbeStatus.TENDA_LOCKED) {
                                    Icons.Outlined.Lock
                                } else {
                                    Icons.Outlined.LockOpen
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Tenda F6 detected at ${res.host}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (res.detectedFlags.containsKey("CONFIG_TENDA_APP")) {
                            InfoPairRow("Official Tenda App", if (res.detectedFlags["CONFIG_TENDA_APP"] == "n") "Not Supported (Expected)" else "Supported")
                        }
                        if (res.detectedFlags.containsKey("CONFIG_MBSSID")) {
                            InfoPairRow("Guest / Multi-SSID", if (res.detectedFlags["CONFIG_MBSSID"] == "y") "Available" else "No")
                        }
                        Spacer(Modifier.height(10.dp))

                        if (res.status == ProbeStatus.TENDA_LOCKED && verifiedSummary == null) {
                            PasswordTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = "Admin Login Password",
                                supportingText = "Stored encrypted on this device with Android Keystore.",
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { verifyAndComplete(requiresPassword = true, pwdToSave = password) },
                                enabled = !isLoggingIn && password.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (isLoggingIn) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Unlock & Connect")
                                }
                            }
                        } else if (res.status == ProbeStatus.TENDA_UNLOCKED && verifiedSummary == null) {
                            Text(
                                text = "No admin password is set on this router. You can continue directly.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { verifyAndComplete(requiresPassword = false, pwdToSave = "") },
                                enabled = !isLoggingIn,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (isLoggingIn) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Connect Without Password")
                                }
                            }
                        }
                    }
                }
            }

            verifiedSummary?.let { (fw, mode, onlineCount) ->
                Spacer(Modifier.height(14.dp))
                SectionCard(
                    title = "Ready!",
                    badge = {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                ) {
                    InfoPairRow("Firmware", fw)
                    InfoPairRow("Operating Mode", mode)
                    InfoPairRow("Online Devices", "$onlineCount connected")
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onSetupComplete,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open Dashboard")
                    }
                }
            }

            errorMsg?.let { msg ->
                Spacer(Modifier.height(12.dp))
                BannerAlert(message = msg, isError = true)
            }

            if (onCancel != null) {
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
            }
        }
    }
}
