package com.tendaf6.manager.ui.screens.network

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.core.router.WifiResponse
import com.tendaf6.manager.engine.ChannelOptimizer
import com.tendaf6.manager.engine.ChannelRecommendation
import com.tendaf6.manager.engine.QrCodeGenerator
import com.tendaf6.manager.ui.components.BannerAlert
import com.tendaf6.manager.ui.components.StatusPill
import kotlinx.coroutines.launch

@Composable
fun WifiQrDialog(
    wifi: WifiResponse,
    onDismiss: () -> Unit,
) {
    val hasGuest = wifi.multiSSID.multiWifiEnable == "1" && wifi.multiSSID.multiWifiSSID.isNotBlank()
    var showGuest by remember { mutableStateOf(false) }

    val targetSsid = if (showGuest && hasGuest) wifi.multiSSID.multiWifiSSID else wifi.wifiBasicCfg.wifiSSID
    val targetPwd = if (showGuest && hasGuest) wifi.multiSSID.multiWifiPwd else wifi.wifiBasicCfg.wifiPwd
    val targetSec = if (showGuest && hasGuest) "wpa2-psk" else wifi.wifiBasicCfg.wifiSecurityMode
    val targetHidden = if (showGuest && hasGuest) false else (wifi.wifiBasicCfg.wifiHideSSID == "true")

    val bitmap = remember(targetSsid, targetPwd, targetSec, targetHidden) {
        val payload = QrCodeGenerator.buildWifiPayload(targetSsid, targetPwd, targetSec, targetHidden)
        QrCodeGenerator.generateBitmap(payload, 512)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Wi-Fi QR Code") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                if (hasGuest) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !showGuest, onClick = { showGuest = false }, label = { Text("Primary") })
                        FilterChip(selected = showGuest, onClick = { showGuest = true }, label = { Text("Guest") })
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(bitmap = bitmap.asImageBitmap(), contentDescription = "Wi-Fi QR Code", modifier = Modifier.size(200.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text(targetSsid, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = if (targetSec.equals("none", true)) "Open Network" else "Scan with any phone camera to connect",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun ChannelOptimizerDialog(
    app: TendaF6App,
    currentChannel: String,
    maxChannel: Int,
    onApplyChannel: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var isScanning by remember { mutableStateOf(false) }
    var rec by remember { mutableStateOf<ChannelRecommendation?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("2.4GHz Channel Optimizer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Scanning nearby networks briefly pauses Wi-Fi for ~3–10 seconds on this single-radio router. Current channel: $currentChannel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                errorMsg?.let { BannerAlert(it, isError = true) }

                rec?.let { r ->
                    val maxScore = (r.scores.maxOfOrNull { it.score } ?: 1.0).coerceAtLeast(0.5)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Scanned ${r.scannedCount} network(s)", style = MaterialTheme.typography.labelMedium)
                        StatusPill(
                            text = "Best: Ch ${r.bestChannel}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        r.scores.forEach { cs ->
                            val frac = (cs.score / maxScore).toFloat().coerceIn(0.03f, 1f)
                            val isBest = cs.channel == r.bestChannel
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Ch ${cs.channel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.width(38.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(5.dp)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .height(10.dp)
                                            .background(
                                                if (isBest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                                RoundedCornerShape(5.dp),
                                            ),
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "${cs.directCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.width(18.dp),
                                )
                            }
                        }
                    }
                }

                if (rec == null) {
                    Button(
                        enabled = !isScanning,
                        onClick = {
                            scope.launch {
                                isScanning = true
                                errorMsg = null
                                runCatching { app.apiClient.scanUpstreamWifi() }
                                    .onSuccess { scan ->
                                        rec = ChannelOptimizer.analyze(scan.wifiScan, maxChannel)
                                    }
                                    .onFailure {
                                        errorMsg = it.message ?: "Scan failed."
                                    }
                                isScanning = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Scanning...")
                        } else {
                            Text("Start Scan")
                        }
                    }
                }
            }
        },
        confirmButton = {
            rec?.let { r ->
                Button(onClick = { onApplyChannel(r.bestChannel) }) {
                    Text("Apply Ch ${r.bestChannel}")
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
