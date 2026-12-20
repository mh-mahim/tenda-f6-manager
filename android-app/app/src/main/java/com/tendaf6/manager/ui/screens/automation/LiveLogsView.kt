package com.tendaf6.manager.ui.screens.automation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.engine.LogDiffEngine
import com.tendaf6.manager.ui.components.BannerAlert
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.StatusPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TimelineAndOutageTab(app: TendaF6App) {
    val scope = rememberCoroutineScope()
    val logs by app.database.automationLogDao().observeRecent().collectAsState(initial = emptyList())
    val outages by app.database.ispOutageDao().observeAll().collectAsState(initial = emptyList())
    val fmt = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US) }

    val dropsCount = outages.count { it.eventType == "ISP_DROP" }
    val rebootsCount = outages.count { it.eventType == "ROUTER_REBOOT" }
    val ipChanges = outages.count { it.eventType == "IP_CHANGE" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 136.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionCard(
                title = "ISP Downtime & Power-Cut Tracker",
                subtitle = "Tracked automatically whenever Dashboard checks router status.",
            ) {
                InfoPairRow("ISP Reconnects / Drops", "$dropsCount")
                InfoPairRow("Router Restarts / Power Cuts", "$rebootsCount")
                InfoPairRow("WAN IP Changes", "$ipChanges")
                if (outages.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { scope.launch { app.database.ispOutageDao().clearAll() } }) {
                        Text("Clear Outage History")
                    }
                }
            }
        }

        if (outages.isNotEmpty()) {
            item { Text("Outage & IP Events", style = MaterialTheme.typography.titleMedium) }
            items(outages.take(15), key = { it.id }) { ev ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatusPill(ev.eventType.replace('_', ' '), MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f), MaterialTheme.colorScheme.tertiary)
                        Text(fmt.format(Date(ev.detectedAtMs)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(ev.detail, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Smart Event Timeline (${logs.size})", style = MaterialTheme.typography.titleMedium)
                if (logs.isNotEmpty()) {
                    OutlinedButton(onClick = { scope.launch { app.database.automationLogDao().clearAll() } }) { Text("Clear") }
                }
            }
        }

        if (logs.isEmpty()) {
            item { SectionCard { Text("No activity events yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        } else {
            items(logs, key = { it.id }) { item ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatusPill(item.category, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(fmt.format(Date(item.timestampMs)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun RawRouterLogTab(
    app: TendaF6App,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember { mutableStateOf(true) }
    var isLive by remember { mutableStateOf(true) }
    var category by remember { mutableStateOf("ALL") }
    var search by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val lines by app.database.syslogDao().observeRecent().collectAsState(initial = emptyList())

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val txt = lines.sortedBy { it.lineNumber }.joinToString("\n") { it.rawLine }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray()) }
                }
            }.onSuccess { onShowMessage("Router log exported.") }
                .onFailure { onShowMessage(it.message ?: "Export failed.") }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            isForeground = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    suspend fun fetchOnce() {
        runCatching {
            val raw = app.apiClient.downloadSyslog()
            val parsed = LogDiffEngine.parseSyslog(raw)
            app.database.syslogDao().insertIgnore(parsed)
            errorMsg = null
        }.onFailure {
            errorMsg = it.message ?: "Failed to read RouterSystem.log"
        }
    }

    LaunchedEffect(Unit) { fetchOnce() }

    // Safe 3s live tail ONLY while this tab is actively open and resumed
    LaunchedEffect(isLive, isForeground) {
        while (isActive && isLive && isForeground) {
            delay(3000L)
            if (isLive && isForeground) {
                fetchOnce()
            }
        }
    }

    val filtered = remember(lines, category, search) {
        val q = search.trim().lowercase()
        lines.filter { line ->
            (category == "ALL" || line.category == category) &&
                (q.isEmpty() || line.rawLine.lowercase().contains(q))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isLive) "Live tail (3s safe)" else "Paused",
                style = MaterialTheme.typography.labelLarge,
                color = if (isLive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
                IconButton(onClick = { isLive = !isLive }) {
                    Icon(if (isLive) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, contentDescription = "Toggle Live")
                }
                IconButton(onClick = { scope.launch { fetchOnce() } }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh Log")
                }
                IconButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val txt = filtered.joinToString("\n") { it.rawLine }
                    cm.setPrimaryClip(ClipData.newPlainText("Tenda F6 Log", txt))
                    onShowMessage("Copied ${filtered.size} log lines.")
                }) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy")
                }
                IconButton(onClick = { exportLauncher.launch("TendaF6_SystemLog.txt") }) {
                    Icon(Icons.Outlined.Download, contentDescription = "Export")
                }
            }
        }

        errorMsg?.let {
            BannerAlert(it, isError = true, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Filter log text...") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )

        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("ALL", "PPPoE", "DHCP", "SNTP", "SYSTEM").forEach { cat ->
                FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 136.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (filtered.isEmpty()) {
                item {
                    SectionCard {
                        Text("No log lines captured yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(filtered, key = { it.hashKey }) { line ->
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatusPill(line.category, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                            if (line.routerTimestamp.isNotBlank()) {
                                Text(line.routerTimestamp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = line.rawLine,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }
            }
        }
    }
}
