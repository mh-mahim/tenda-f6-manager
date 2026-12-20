package com.tendaf6.manager.ui.screens.more

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.ui.components.StatusPill
import com.tendaf6.manager.ui.theme.AppPastels

/** Every option opens ONLY its own dedicated screen — decoupled from router backend grouping. */
enum class MoreRoute {
    HUB,
    WIFI_SETUP,
    GUEST_WIFI,
    WIFI_ADVANCED,
    WIFI_SCHEDULE,
    INTERNET_MODE,
    MAC_FILTER,
    PARENTAL_CONTROLS,
    STATIC_IP,
    PORT_FORWARD,
    DDNS,
    DMZ,
    NETWORK_FLAGS,
    ADMIN_PASSWORD,
    LAN_DHCP,
    WAN_PARAMS,
    REMOTE_WEB,
    TIME_ZONE,
    BACKUP_RESTORE,
    REBOOT_RESET,
    APP_SETTINGS,
    APP_UPDATE,
    ABOUT,
}

@Composable
fun MoreHubScreen(
    onNavigate: (MoreRoute) -> Unit,
    onOpenRouterLogs: () -> Unit,
    onReconfigureRouter: () -> Unit,
    hasUpdateAvailable: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
) {
    val pastels = AppPastels

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 136.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineMedium)
                Text("Router settings & preferences", style = MaterialTheme.typography.bodySmall, color = pastels.slateLabel)
            }
        }

        // Top 2-Column Highlight Bento Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingsBentoTile(
                    title = "Wi-Fi Setup",
                    subtitle = "Primary SSID & password",
                    footer = "Edit",
                    icon = Icons.Outlined.Wifi,
                    containerColor = pastels.lavender,
                    contentColor = pastels.onPastel,
                    mutedColor = pastels.onPastelMuted,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { onNavigate(MoreRoute.WIFI_SETUP) },
                )
                SettingsBentoTile(
                    title = "Internet & Mode",
                    subtitle = "Router, WISP, Repeater, AP",
                    footer = "Configure",
                    icon = Icons.Outlined.Language,
                    containerColor = pastels.mintAqua,
                    contentColor = pastels.onPastel,
                    mutedColor = pastels.onPastelMuted,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { onNavigate(MoreRoute.INTERNET_MODE) },
                )
            }
        }

        // Wireless Controls (each opens its OWN focused page)
        item {
            SettingsGroup("Wireless") {
                SettingsListRow(Icons.Outlined.WifiTethering, pastels.coral, "Guest Wi-Fi", "Isolated visitor network") {
                    onNavigate(MoreRoute.GUEST_WIFI)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Tune, pastels.mintAqua, "Signal, Channel & WPS", "Hidden power levels & optimizer") {
                    onNavigate(MoreRoute.WIFI_ADVANCED)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Nightlight, pastels.lavender, "Wi-Fi Sleep Schedule", "Router night off window") {
                    onNavigate(MoreRoute.WIFI_SCHEDULE)
                }
            }
        }

        // Security & Control
        item {
            SettingsGroup("Security & Control") {
                SettingsListRow(Icons.Outlined.Shield, pastels.peachCream, "MAC Address Filter", "Blacklist / Whitelist") {
                    onNavigate(MoreRoute.MAC_FILTER)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.FamilyRestroom, pastels.blushPink, "Parental Controls", "Hidden feature • Time & URL rules") {
                    onNavigate(MoreRoute.PARENTAL_CONTROLS)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Security, pastels.mintAqua, "Network Security", "UPnP, PING WAN & AP Isolation") {
                    onNavigate(MoreRoute.NETWORK_FLAGS)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Key, pastels.peachCream, "Admin Password", "Router login password") {
                    onNavigate(MoreRoute.ADMIN_PASSWORD)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Public, pastels.lavender, "Remote Web Admin", "Access router over Internet") {
                    onNavigate(MoreRoute.REMOTE_WEB)
                }
            }
        }

        // Routing & Network
        item {
            SettingsGroup("Routing & Network") {
                SettingsListRow(Icons.Outlined.Hub, pastels.lavender, "IP-MAC Binding", "Static DHCP reservations") {
                    onNavigate(MoreRoute.STATIC_IP)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.SwapHoriz, pastels.lavender, "Port Forwarding", "TCP / UDP / Both mappings") {
                    onNavigate(MoreRoute.PORT_FORWARD)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Lan, pastels.peachCream, "LAN & DHCP Server", "Router IP, pool & DNS") {
                    onNavigate(MoreRoute.LAN_DHCP)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Speed, pastels.mintAqua, "WAN Parameters", "MTU, MAC clone & port speed") {
                    onNavigate(MoreRoute.WAN_PARAMS)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Dns, pastels.mintAqua, "DDNS", "Dynamic DNS hostname") {
                    onNavigate(MoreRoute.DDNS)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Router, pastels.peachCream, "DMZ Host", "Expose one local device") {
                    onNavigate(MoreRoute.DMZ)
                }
            }
        }

        // System & Preferences
        item {
            SettingsGroup("System & App") {
                SettingsListRow(Icons.Outlined.Schedule, pastels.mintAqua, "Date & Time", "Time zone & router clock") {
                    onNavigate(MoreRoute.TIME_ZONE)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Backup, pastels.lavender, "Backup, Snapshots & Firmware", "Config .cfg & .bin upgrade") {
                    onNavigate(MoreRoute.BACKUP_RESTORE)
                }
                SettingsDivider()
                SettingsListRow(Icons.AutoMirrored.Outlined.ReceiptLong, pastels.mintAqua, "Live Router Logs", "3s safe tail & ISP downtime") {
                    onOpenRouterLogs()
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Palette, pastels.blushPink, "Theme & App Preferences", "Light / Dark • Interval • Auto-logout") {
                    onNavigate(MoreRoute.APP_SETTINGS)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Router, pastels.peachCream, "Re-Run Router Setup", "Auto-detect gateway & wizard") {
                    onReconfigureRouter()
                }
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.Outlined.SystemUpdate,
                    iconBg = pastels.mintAqua,
                    title = "Check for Updates",
                    subtitle = if (hasUpdateAvailable) "New version available on GitHub" else "Auto-checks every 7 days",
                    badgeText = if (hasUpdateAvailable) "New" else null,
                ) {
                    onNavigate(MoreRoute.APP_UPDATE)
                }
                SettingsDivider()
                SettingsListRow(Icons.Outlined.Info, pastels.lavender, "About This App", "Version, GitHub, email & license") {
                    onNavigate(MoreRoute.ABOUT)
                }
            }
        }

        // Dedicated Danger Zone Card (Soft Coral) -> opens RebootResetOnlyScreen ONLY
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = pastels.coral,
                contentColor = pastels.onPastel,
                modifier = Modifier.fillMaxWidth().clickable { onNavigate(MoreRoute.REBOOT_RESET) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.RestartAlt, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text("Reboot & Factory Reset", style = MaterialTheme.typography.titleSmall, color = pastels.onPastel)
                            Text("Auto-maintenance, restart or reset", style = MaterialTheme.typography.bodySmall, color = pastels.onPastelMuted)
                        }
                    }
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = pastels.onPastel, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = AppPastels.surfaceMuted)
}

@Composable
private fun SettingsBentoTile(
    title: String,
    subtitle: String,
    footer: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = contentColor, modifier = Modifier.weight(1f))
                    Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = mutedColor)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(footer, style = MaterialTheme.typography.labelMedium, color = contentColor)
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun SettingsListRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String?,
    badgeText: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = AppPastels.onPastel, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppPastels.slateLabel)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (badgeText != null) {
                StatusPill(badgeText, AppPastels.coral, AppPastels.onPastel)
            }
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = AppPastels.slateLabel, modifier = Modifier.size(18.dp))
        }
    }
}
