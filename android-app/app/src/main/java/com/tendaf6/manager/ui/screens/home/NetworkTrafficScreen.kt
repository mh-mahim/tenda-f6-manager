package com.tendaf6.manager.ui.screens.home

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.core.router.StatusResponse
import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.ui.components.CircleIconButton
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.screens.network.ChannelOptimizerDialog
import com.tendaf6.manager.ui.theme.AppPastels
import com.tendaf6.manager.ui.theme.MonoTextStyle
import kotlinx.coroutines.launch

/** Matches Stitch `traffic_router_details/code.html` — live smooth Bezier throughput curve + system info + diagnostics. */
@Composable
fun NetworkTrafficScreen(
    app: TendaF6App,
    trafficSamplesKbps: List<Double>,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pastels = AppPastels
    var status by remember { mutableStateOf(app.repository.statusCache.value) }
    var showChannelDialog by remember { mutableStateOf(false) }

    suspend fun load() {
        if (!app.repository.connectivity.value.isOnline) return
        runCatching { status = app.apiClient.getStatus(userInitiated = true) }
    }

    LaunchedEffect(Unit) { load() }

    if (showChannelDialog) {
        ChannelOptimizerDialog(
            app = app,
            currentChannel = "auto",
            maxChannel = 11,
            onDismiss = { showChannelDialog = false },
            onApplyChannel = { ch ->
                showChannelDialog = false
                scope.launch {
                    runCatching {
                        val wifi = app.apiClient.getWifi(userInitiated = true)
                        app.apiClient.setWifi(
                            linkedMapOf(
                                "module4" to "wifiAdvCfg",
                                "wifiMode" to wifi.wifiAdvCfg.wifiMode,
                                "wifiChannel" to ch.toString(),
                                "wifiBandwidth" to wifi.wifiAdvCfg.wifiBandwidth,
                            )
                        )
                    }.onSuccess { onShowMessage("Switched Wi-Fi to Channel $ch.") }
                        .onFailure { onShowMessage(it.message ?: "Failed to apply channel.") }
                }
            },
        )
    }

    val samples = if (trafficSamplesKbps.size >= 2) trafficSamplesKbps else {
        val current = status?.deviceStatistics?.statusDownSpeed?.toDoubleOrNull() ?: 0.0
        listOf(current, current)
    }
    val peakKbps = samples.maxOrNull() ?: 0.0
    val currentKbps = status?.deviceStatistics?.statusDownSpeed?.toDoubleOrNull() ?: samples.lastOrNull() ?: 0.0
    val sys = status?.systemInfo

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Top contextual bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onClick = onBack)
                Text("Network Traffic", style = MaterialTheme.typography.titleMedium)
                CircleIconButton(Icons.Outlined.Refresh, "Refresh", onClick = { scope.launch { load() } })
            }
        }

        // Primary speed display
        item {
            Text(
                text = TendaSerializers.formatSpeedKbps(currentKbps),
                style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        // Smooth Gradient Bezier Curve Card
        item {
            SectionCard {
                val maxVal = (peakKbps * 1.15).coerceAtLeast(100.0)
                val gridColor = pastels.surfaceMuted
                val coralDot = pastels.coral
                val strokeBrush = Brush.horizontalGradient(
                    listOf(Color(0xFFC4EBE6), Color(0xFF9B99E8), Color(0xFFD1D0FA))
                )
                val areaBrush = Brush.verticalGradient(
                    listOf(Color(0xFFD1D0FA).copy(alpha = 0.35f), Color(0xFFC4EBE6).copy(alpha = 0.02f))
                )
                Canvas(modifier = Modifier.fillMaxWidth().height(176.dp)) {
                    val leftPad = 12.dp.toPx()
                    val w = size.width - leftPad - 4.dp.toPx()
                    val h = size.height - 16.dp.toPx()
                    val topPad = 8.dp.toPx()

                    for (i in 0..4) {
                        val y = topPad + (h / 4f) * i
                        drawLine(gridColor, Offset(leftPad, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }

                    val pts = samples.mapIndexed { idx, v ->
                        val x = leftPad + if (samples.size == 1) w / 2f else (w * idx / (samples.size - 1).toFloat())
                        val y = topPad + h - ((v / maxVal).toFloat().coerceIn(0f, 1f) * h)
                        Offset(x, y)
                    }

                    if (pts.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 0 until pts.size - 1) {
                                val p0 = pts[i]
                                val p1 = pts[i + 1]
                                val cx = (p0.x + p1.x) / 2f
                                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                            }
                        }
                        val areaPath = Path().apply {
                            addPath(linePath)
                            lineTo(pts.last().x, topPad + h)
                            lineTo(pts.first().x, topPad + h)
                            close()
                        }
                        drawPath(areaPath, areaBrush)

                        val peakIdx = samples.indices.maxByOrNull { samples[it] } ?: 0
                        val peakPt = pts[peakIdx]
                        drawLine(
                            color = coralDot,
                            start = Offset(peakPt.x, topPad),
                            end = Offset(peakPt.x, topPad + h),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                        )
                        drawPath(linePath, strokeBrush, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                        drawCircle(color = coralDot, radius = 6.dp.toPx(), center = peakPt)
                        drawCircle(color = Color.White, radius = 6.dp.toPx(), center = peakPt, style = Stroke(2.5.dp.toPx()))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Start", style = MaterialTheme.typography.labelSmall, color = pastels.slateLabel)
                    Text("${samples.size} live samples", style = MaterialTheme.typography.labelSmall, color = pastels.slateLabel)
                    Text("Now", style = MaterialTheme.typography.labelSmall, color = pastels.slateLabel)
                }
            }
        }

        // Horizontal Scrollable Stat Cards
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = RoundedCornerShape(24.dp), color = pastels.lavender) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Peak Speed", style = MaterialTheme.typography.labelMedium, color = pastels.onPastelMuted)
                        Text(
                            TendaSerializers.formatSpeedKbps(peakKbps),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            color = pastels.onPastel,
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("WAN IP", style = MaterialTheme.typography.labelMedium, color = pastels.slateLabel)
                        Text(sys?.statusWanIP?.ifBlank { "-" } ?: "-", style = MonoTextStyle)
                    }
                }
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Wi-Fi Rate", style = MaterialTheme.typography.labelMedium, color = pastels.slateLabel)
                        Text(
                            "${status?.deviceStatistics?.wifiRate?.ifBlank { "-" } ?: "-"} Mbps",
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }

        // Bottom 2-Column Pastel Diagnostics Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = pastels.blushPink,
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable { showChannelDialog = true },
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Channel Scan", style = MaterialTheme.typography.titleSmall, color = pastels.onPastel)
                                Icon(Icons.Outlined.Radar, contentDescription = null, tint = pastels.onPastel, modifier = Modifier.size(18.dp))
                            }
                            Text("Optimize 2.4GHz interference", style = MaterialTheme.typography.bodySmall, color = pastels.onPastelMuted)
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Check", style = MaterialTheme.typography.labelMedium, color = pastels.onPastel)
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = pastels.onPastel, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = pastels.coral,
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.speedtest.net/")))
                        }
                    },
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Speed Test", style = MaterialTheme.typography.titleSmall, color = pastels.onPastel)
                                Icon(Icons.Outlined.Speed, contentDescription = null, tint = pastels.onPastel, modifier = Modifier.size(18.dp))
                            }
                            Text("Test ISP latency & bandwidth", style = MaterialTheme.typography.bodySmall, color = pastels.onPastelMuted)
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Open speedtest.net", style = MaterialTheme.typography.labelMedium, color = pastels.onPastel)
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = pastels.onPastel, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // System Details Card
        sys?.let { s ->
            item {
                SectionCard(title = "System & WAN Details") {
                    InfoPairRow("Connection", s.wanType.uppercase())
                    InfoPairRow("WAN IP", s.statusWanIP)
                    InfoPairRow("Subnet Mask", s.statusWanMask)
                    InfoPairRow("Gateway", s.statusWanGateway)
                    InfoPairRow("DNS", listOfNotNull(s.statusWanDns1.takeIf { it.isNotBlank() }, s.statusWanDns2.takeIf { it.isNotBlank() }).joinToString(", "))
                    InfoPairRow("WAN MAC", s.statusWanMAC)
                    InfoPairRow("LAN IP", s.lanIP)
                    InfoPairRow("Firmware", s.softVersion)
                    InfoPairRow("Router Time", status?.sysTime?.sysTimecurrentTime.orEmpty())
                }
            }
        }
    }
}
