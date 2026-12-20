package com.tendaf6.manager.ui.screens.more

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tendaf6.manager.BuildConfig
import com.tendaf6.manager.R
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.data.AppSettings
import com.tendaf6.manager.engine.AppUpdateChecker
import com.tendaf6.manager.engine.DEVELOPER_EMAIL
import com.tendaf6.manager.engine.GITHUB_ISSUES_URL
import com.tendaf6.manager.engine.GITHUB_RELEASES_URL
import com.tendaf6.manager.engine.GITHUB_REPO_URL
import com.tendaf6.manager.ui.components.BannerAlert
import com.tendaf6.manager.ui.components.InfoPairRow
import com.tendaf6.manager.ui.components.SectionCard
import com.tendaf6.manager.ui.components.StatusPill
import com.tendaf6.manager.ui.theme.AppPastels
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun openUrlSafe(context: android.content.Context, url: String, onError: (String) -> Unit) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        onError("No app found to open this link.")
    }
}

/** Dedicated About This App screen (Soft Pastel Bento). */
@Composable
fun AboutAppScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onOpenUpdates: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val pastels = AppPastels
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
    val hasUpdate = settings.latestReleaseTag.isNotBlank() &&
        AppUpdateChecker.isNewerVersion(settings.latestReleaseTag, BuildConfig.VERSION_NAME)

    PastelDetailScreen(title = "About This App", onBack = onBack) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hero Logo Card
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = pastels.lavender,
                    contentColor = pastels.onPastel,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color.White,
                            modifier = Modifier.size(84.dp),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.tenda_f6_logo),
                                contentDescription = "Tenda F6 Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                            )
                        }
                        Text(
                            text = "Tenda F6 Manager",
                            style = MaterialTheme.typography.headlineMedium,
                            color = pastels.onPastel,
                        )
                        StatusPill(
                            text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Unofficial open-source controller for Tenda F6 Wi-Fi routers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = pastels.onPastelMuted,
                        )
                    }
                }
            }

            // Compatibility & Security Card
            item {
                SectionCard(title = "Compatibility & Privacy") {
                    InfoPairRow("Tested Router", "Tenda F6 (V12.02.01.73)")
                    InfoPairRow("Other Tenda Models", "Partial (Read-only first)")
                    InfoPairRow("Credential Security", "AES-256-GCM Keystore")
                    InfoPairRow("Ads / Tracking", "None (100% Local)")
                }
            }

            // Quick Links Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        AboutLinkRow(
                            icon = Icons.Outlined.SystemUpdate,
                            iconBg = pastels.mintAqua,
                            title = "Check for Updates",
                            subtitle = if (hasUpdate) "New version ${settings.latestReleaseTag} available" else "Check GitHub Releases",
                            trailingBadge = if (hasUpdate) "New" else null,
                            onClick = onOpenUpdates,
                        )
                        HorizontalDivider(color = pastels.surfaceMuted)
                        AboutLinkRow(
                            icon = Icons.Outlined.Code,
                            iconBg = pastels.lavender,
                            title = "Source Code on GitHub",
                            subtitle = "mh-mahim/tenda-f6-manager",
                            onClick = { openUrlSafe(context, GITHUB_REPO_URL, onShowMessage) },
                        )
                        HorizontalDivider(color = pastels.surfaceMuted)
                        AboutLinkRow(
                            icon = Icons.Outlined.BugReport,
                            iconBg = pastels.blushPink,
                            title = "Report a Bug / Request Feature",
                            subtitle = "Open an issue on GitHub",
                            onClick = { openUrlSafe(context, GITHUB_ISSUES_URL, onShowMessage) },
                        )
                        HorizontalDivider(color = pastels.surfaceMuted)
                        AboutLinkRow(
                            icon = Icons.Outlined.History,
                            iconBg = pastels.peachCream,
                            title = "All Releases & Changelog",
                            subtitle = "View version history",
                            onClick = { openUrlSafe(context, GITHUB_RELEASES_URL, onShowMessage) },
                        )
                        HorizontalDivider(color = pastels.surfaceMuted)
                        AboutLinkRow(
                            icon = Icons.Outlined.Email,
                            iconBg = pastels.mintAqua,
                            title = "Contact Developer",
                            subtitle = DEVELOPER_EMAIL,
                            onClick = {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("mailto:$DEVELOPER_EMAIL")
                                        putExtra(Intent.EXTRA_SUBJECT, "Tenda F6 Manager v${BuildConfig.VERSION_NAME} Feedback")
                                    }
                                    context.startActivity(intent)
                                }.onFailure {
                                    onShowMessage("Email: $DEVELOPER_EMAIL")
                                }
                            },
                        )
                    }
                }
            }

            // Credits Card
            item {
                SectionCard(
                    title = "Credits & License",
                    containerColor = pastels.peachCream,
                    contentColor = pastels.onPastel,
                ) {
                    InfoPairRow("Developer", "MD. Mahbub Hasan Mahim")
                    InfoPairRow("GitHub", "@mh-mahim")
                    InfoPairRow("Built With", "Made with Antigravity")
                    InfoPairRow("License", "MIT License (Open Source)")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Independent community project. Not affiliated with or endorsed by Shenzhen Tenda Technology Co., Ltd.",
                        style = MaterialTheme.typography.labelSmall,
                        color = pastels.onPastelMuted,
                    )
                }
            }
        }
    }
}

/** Dedicated Check for Updates screen using GitHub Releases API + Browser Download (Option B). */
@Composable
fun AppUpdateScreen(
    app: TendaF6App,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pastels = AppPastels
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())
    var isChecking by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val hasUpdate = settings.latestReleaseTag.isNotBlank() &&
        AppUpdateChecker.isNewerVersion(settings.latestReleaseTag, BuildConfig.VERSION_NAME)

    val fmt = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US) }
    val lastCheckedText = if (settings.lastUpdateCheckMs > 0L) {
        fmt.format(Date(settings.lastUpdateCheckMs))
    } else {
        "Never checked"
    }

    fun checkNow() {
        if (isChecking) return
        scope.launch {
            isChecking = true
            errorMsg = null
            val res = AppUpdateChecker.fetchLatestRelease(BuildConfig.VERSION_NAME)
            val now = System.currentTimeMillis()
            res.onSuccess { info ->
                app.preferences.saveUpdateCheckResult(
                    checkedAtMs = now,
                    tag = info.tagName,
                    apkUrl = info.apkDownloadUrl,
                    pageUrl = info.releasePageUrl,
                    notes = info.releaseNotes,
                    sizeBytes = info.apkSizeBytes,
                )
                if (AppUpdateChecker.isNewerVersion(info.tagName, BuildConfig.VERSION_NAME)) {
                    onShowMessage("Update ${info.tagName} is available!")
                } else {
                    onShowMessage("You're on the latest version.")
                }
            }.onFailure { err ->
                app.preferences.markUpdateCheckAttempted(now)
                errorMsg = err.message ?: "Could not check GitHub Releases. Check your Internet connection."
            }
            isChecking = false
        }
    }

    PastelDetailScreen(title = "Check for Updates", isRefreshing = isChecking, onBack = onBack) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            errorMsg?.let { msg ->
                item {
                    BannerAlert(
                        message = msg,
                        isError = true,
                        actionLabel = "Retry",
                        onAction = { checkNow() },
                    )
                }
            }

            // Status Hero Card
            item {
                if (hasUpdate) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = pastels.lavender,
                        contentColor = pastels.onPastel,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.NewReleases, contentDescription = null, modifier = Modifier.size(28.dp))
                                Column {
                                    Text("Update Available", style = MaterialTheme.typography.titleLarge, color = pastels.onPastel)
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME} → ${settings.latestReleaseTag}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = pastels.onPastelMuted,
                                    )
                                }
                            }
                            if (settings.latestReleaseSizeBytes > 0L) {
                                StatusPill(
                                    text = "APK • ${AppUpdateChecker.formatSizeMb(settings.latestReleaseSizeBytes)}",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (settings.latestReleaseNotes.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("What's New", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = settings.latestReleaseNotes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AppPastels.slateLabel,
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    val url = settings.latestReleaseApkUrl.ifBlank { GITHUB_RELEASES_URL }
                                    openUrlSafe(context, url, onShowMessage)
                                },
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Download APK in Browser")
                            }
                            OutlinedButton(
                                onClick = {
                                    val url = settings.latestReleasePageUrl.ifBlank { GITHUB_RELEASES_URL }
                                    openUrlSafe(context, url, onShowMessage)
                                },
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("View Release Page")
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = pastels.mintAqua,
                        contentColor = pastels.onPastel,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(34.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("You're up to date", style = MaterialTheme.typography.titleLarge, color = pastels.onPastel)
                                Text(
                                    text = "Running v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = pastels.onPastelMuted,
                                )
                            }
                        }
                    }
                }
            }

            // Details & Manual Check
            item {
                SectionCard(title = "Update Info") {
                    InfoPairRow("Installed Version", "v${BuildConfig.VERSION_NAME}")
                    InfoPairRow("Last Checked", lastCheckedText)
                    InfoPairRow("Auto-Check", "Every 7 days (silent)")
                    InfoPairRow("Source", "GitHub Releases")
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { checkNow() },
                        enabled = !isChecking,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isChecking) "Checking GitHub..." else "Check Now")
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { openUrlSafe(context, GITHUB_RELEASES_URL, onShowMessage) },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open All Releases on GitHub")
                    }
                }
            }

            item {
                Text(
                    text = "Tip: All official releases are signed with the same key, so installing a new APK updates the app directly without losing your router setup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = pastels.slateLabel,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AboutLinkRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    trailingBadge: String? = null,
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
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppPastels.slateLabel)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (trailingBadge != null) {
                StatusPill(trailingBadge, AppPastels.coral, AppPastels.onPastel)
            }
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = AppPastels.slateLabel, modifier = Modifier.size(18.dp))
        }
    }
}
