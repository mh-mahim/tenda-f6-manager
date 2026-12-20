package com.tendaf6.manager.core.router

import com.tendaf6.manager.data.AppDatabase
import com.tendaf6.manager.data.AppPreferences
import com.tendaf6.manager.data.AutomationLogEntity
import com.tendaf6.manager.data.IspOutageEntity
import com.tendaf6.manager.data.KnownDeviceEntity
import com.tendaf6.manager.data.SecureCredentialStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RouterConnectivity(
    val isOnline: Boolean = true,
    val isChecking: Boolean = false,
    val offlineReason: String? = null,
    val lastOnlineMs: Long = 0L,
    val lastCheckedMs: Long = 0L,
)

class RouterRepository(
    val api: TendaApiClient,
    val credentialStore: SecureCredentialStore,
    val db: AppDatabase,
    val prefs: AppPreferences,
    val wifiGuard: WifiNetworkGuard,
) {
    private val _connectivity = MutableStateFlow(RouterConnectivity())
    val connectivity: StateFlow<RouterConnectivity> = _connectivity.asStateFlow()

    private val _statusCache = MutableStateFlow<StatusResponse?>(null)
    val statusCache: StateFlow<StatusResponse?> = _statusCache.asStateFlow()

    private val _qosCache = MutableStateFlow<QosResponse?>(null)
    val qosCache: StateFlow<QosResponse?> = _qosCache.asStateFlow()

    private val _wifiCache = MutableStateFlow<WifiResponse?>(null)
    val wifiCache: StateFlow<WifiResponse?> = _wifiCache.asStateFlow()

    private val _wanCache = MutableStateFlow<WanResponse?>(null)
    val wanCache: StateFlow<WanResponse?> = _wanCache.asStateFlow()

    private val _natCache = MutableStateFlow<NatResponse?>(null)
    val natCache: StateFlow<NatResponse?> = _natCache.asStateFlow()

    private val _sysToolsCache = MutableStateFlow<SysToolsResponse?>(null)
    val sysToolsCache: StateFlow<SysToolsResponse?> = _sysToolsCache.asStateFlow()

    private val _parentControlCache = MutableStateFlow<ParentControlResponse?>(null)
    val parentControlCache: StateFlow<ParentControlResponse?> = _parentControlCache.asStateFlow()

    @Volatile
    private var prewarmAttempted = false

    init {
        credentialStore.load()?.let { api.sessionManager.updateCredentials(it) }
        api.onStatusUpdated = { _statusCache.value = it }
        api.onQosUpdated = { _qosCache.value = it }
        api.onWifiUpdated = { _wifiCache.value = it }
        api.onWanUpdated = { _wanCache.value = it }
        api.onNatUpdated = { _natCache.value = it }
        api.onSysToolsUpdated = { _sysToolsCache.value = it }
        api.onParentControlUpdated = { _parentControlCache.value = it }
        api.onReachabilityChanged = { online, reason ->
            if (online) {
                markOnline()
            } else if (!reason.isNullOrBlank()) {
                markOffline(reason)
            }
        }
    }

    fun markOnline() {
        val now = System.currentTimeMillis()
        _connectivity.value = RouterConnectivity(
            isOnline = true,
            isChecking = false,
            offlineReason = null,
            lastOnlineMs = now,
            lastCheckedMs = now,
        )
    }

    fun markOffline(reason: String) {
        val prev = _connectivity.value
        _connectivity.value = prev.copy(
            isOnline = false,
            isChecking = false,
            offlineReason = reason,
            lastCheckedMs = System.currentTimeMillis(),
        )
    }

    fun clearCaches() {
        _statusCache.value = null
        _qosCache.value = null
        _wifiCache.value = null
        _wanCache.value = null
        _natCache.value = null
        _sysToolsCache.value = null
        _parentControlCache.value = null
        prewarmAttempted = false
    }

    /**
     * Called immediately when ConnectivityManager detects a Wi-Fi switch/loss/reconnect.
     * Returns true if the router came back online and callers should trigger an immediate refresh.
     */
    suspend fun handleWifiLinkChange(snapshot: WifiLinkSnapshot): Boolean {
        val host = credentialStore.load()?.host ?: api.sessionManager.credentials?.host ?: return false
        val link = wifiGuard.evaluateLink(snapshot, host)
        return when (link) {
            RouterLinkStatus.NO_WIFI -> {
                markOffline("Wi-Fi is turned off. Connect to your router's Wi-Fi.")
                false
            }
            RouterLinkStatus.DIFFERENT_SUBNET -> {
                val gw = snapshot.gatewayIp?.let { " ($it)" }.orEmpty()
                markOffline("Connected to another Wi-Fi network$gw. Switch back to your router Wi-Fi.")
                false
            }
            RouterLinkStatus.SAME_SUBNET, RouterLinkStatus.HOSTNAME_WIFI_ON -> {
                _connectivity.value = _connectivity.value.copy(isChecking = true)
                api.safetyBreaker.reset()
                val reachable = api.fastReachabilityCheck(timeoutMs = 1200)
                if (reachable) {
                    markOnline()
                    true
                } else {
                    markOffline("Router at $host is not reachable on this Wi-Fi network.")
                    false
                }
            }
        }
    }

    /**
     * Polite one-time background warm-up so even the first tap on any Settings screen opens
     * instantaneously with real cached data — serialized via RouterRequestQueue (>=400ms gap).
     */
    suspend fun prewarmSettingsCacheIfNeeded() {
        if (prewarmAttempted) return
        if (!_connectivity.value.isOnline) return
        if (api.safetyBreaker.state.value.consecutiveFailures > 0) return
        prewarmAttempted = true
        if (_wanCache.value == null) runCatching { api.getWan(userInitiated = false) }
        if (!_connectivity.value.isOnline) return
        if (_natCache.value == null) runCatching { api.getNat(userInitiated = false) }
        if (!_connectivity.value.isOnline) return
        if (_sysToolsCache.value == null) runCatching { api.getSysTools(userInitiated = false) }
        if (!_connectivity.value.isOnline) return
        if (_parentControlCache.value == null) runCatching { api.getParentControl(userInitiated = false) }
    }

    fun isConfigured(): Boolean = credentialStore.load() != null

    suspend fun logEvent(category: String, title: String, detail: String, mac: String = "") {
        db.automationLogDao().insert(
            AutomationLogEntity(
                timestampMs = System.currentTimeMillis(),
                category = category,
                title = title,
                detail = detail,
                mac = mac,
            )
        )
        db.automationLogDao().trimOld()
    }

    /** Tracks WAN IP changes & uptime drops (PPPoE reconnect or router reboot) in Room DB. */
    suspend fun trackWanState(status: StatusResponse) {
        val currentIp = status.systemInfo.statusWanIP.trim()
        val currentUptime = status.systemInfo.wanConnectTime.toLongOrNull() ?: 0L
        val settings = prefs.getSettings()
        val prevIp = settings.lastWanIp
        val prevUptime = settings.lastWanConnectTimeSec

        if (prevUptime > 0L && currentUptime > 0L && currentUptime + 30L < prevUptime) {
            db.ispOutageDao().insert(
                IspOutageEntity(
                    detectedAtMs = System.currentTimeMillis(),
                    eventType = if (currentUptime < 180L) "ROUTER_REBOOT" else "ISP_DROP",
                    detail = if (currentUptime < 180L) {
                        "WAN uptime reset (${prevUptime}s → ${currentUptime}s) — possible router restart or power cut."
                    } else {
                        "ISP session reconnected (${prevUptime}s → ${currentUptime}s)."
                    },
                    oldIp = prevIp,
                    newIp = currentIp,
                )
            )
            logEvent("SYSTEM", "Connection Reset Detected", "Uptime dropped from ${prevUptime}s to ${currentUptime}s")
        } else if (prevIp.isNotBlank() && currentIp.isNotBlank() && prevIp != currentIp) {
            db.ispOutageDao().insert(
                IspOutageEntity(
                    detectedAtMs = System.currentTimeMillis(),
                    eventType = "IP_CHANGE",
                    detail = "WAN IP changed from $prevIp to $currentIp.",
                    oldIp = prevIp,
                    newIp = currentIp,
                )
            )
            logEvent("SYSTEM", "WAN IP Changed", "$prevIp → $currentIp")
        }
        if (currentIp.isNotBlank() || currentUptime > 0L) {
            prefs.setLastWanState(currentIp, currentUptime)
        }
    }

    /** Seeds known devices on first successful login so existing family devices don't trigger alerts. */
    suspend fun syncKnownDevices(qos: QosResponse, trustNewDevices: Boolean = false): List<OnlineDeviceDto> {
        val now = System.currentTimeMillis()
        val existingMap = db.knownDeviceDao().getAll().associateBy { TendaSerializers.normalizeMac(it.mac) }
        val isFirstSeed = existingMap.isEmpty()
        val localMac = TendaSerializers.normalizeMac(qos.localhost.localhostMAC)
        val unknown = if (isFirstSeed) emptyList() else {
            DeviceAutomationLogic.findNewUnknownDevices(qos.onlineList, existingMap, localMac)
        }

        val toUpsert = qos.onlineList.map { dev ->
            val mac = TendaSerializers.normalizeMac(dev.qosListMac)
            val prev = existingMap[mac]
            val isLocal = mac == localMac
            KnownDeviceEntity(
                mac = mac,
                hostname = dev.qosListHostname,
                alias = dev.qosListRemark.ifBlank { prev?.alias.orEmpty() },
                isTrusted = prev?.isTrusted ?: (isFirstSeed || isLocal || trustNewDevices),
                isVip = prev?.isVip ?: isLocal,
                firstSeenAtMs = prev?.firstSeenAtMs ?: now,
                lastSeenAtMs = now,
                lastIp = dev.qosListIP,
            )
        }
        if (toUpsert.isNotEmpty()) {
            db.knownDeviceDao().upsertAll(toUpsert)
        }
        return unknown
    }

    suspend fun applyDeviceUpdate(
        targetMac: String,
        newRemark: String? = null,
        newDownLimitKbps: Int? = null,
        newUpLimitKbps: Int? = null,
        blocked: Boolean? = null,
    ): QosResponse {
        val qos = api.getQos(userInitiated = true)
        val targetNorm = TendaSerializers.normalizeMac(targetMac)
        val localIp = qos.localhost.localhost
        val localMac = TendaSerializers.normalizeMac(qos.localhost.localhostMAC)

        val blockedRows = DeviceAutomationLogic.blockedRowsFromMacFilter(qos.macFilter).toMutableList()
        val allowedRows = mutableListOf<QosDeviceRow>()

        for (dev in qos.onlineList) {
            val mac = TendaSerializers.normalizeMac(dev.qosListMac)
            val isLocal = dev.qosListIP == localIp || mac == localMac
            if (mac == targetNorm) {
                val updatedRemark = newRemark ?: dev.qosListRemark
                val isBlocked = if (isLocal) false else (blocked ?: false)
                if (isBlocked) {
                    if (blockedRows.none { it.mac == mac }) {
                        blockedRows.add(
                            QosDeviceRow(
                                hostname = dev.qosListHostname,
                                remark = updatedRemark,
                                mac = mac,
                                upLimitKbps = 0,
                                downLimitKbps = 0,
                                access = false,
                            )
                        )
                    }
                } else {
                    blockedRows.removeAll { it.mac == mac }
                    val up = TendaSerializers.normalizeLimitForRouter(
                        newUpLimitKbps ?: dev.upLimitKbps, true, isLocal
                    )
                    val down = TendaSerializers.normalizeLimitForRouter(
                        newDownLimitKbps ?: dev.downLimitKbps, true, isLocal
                    )
                    allowedRows.add(
                        QosDeviceRow(
                            hostname = dev.qosListHostname,
                            remark = updatedRemark,
                            mac = mac,
                            upLimitKbps = up,
                            downLimitKbps = down,
                            access = true,
                        )
                    )
                }
            } else {
                allowedRows.add(
                    QosDeviceRow(
                        hostname = dev.qosListHostname,
                        remark = dev.qosListRemark,
                        mac = mac,
                        upLimitKbps = dev.upLimitKbps,
                        downLimitKbps = dev.downLimitKbps,
                        access = true,
                    )
                )
            }
        }

        // Handle unblocking a device that is currently offline (only in blockedRows)
        if (blocked == false) {
            blockedRows.removeAll { it.mac == targetNorm }
        }

        api.setQos(allowedRows, blockedRows, qos.macFilter.curFilterMode)

        // Update local known device alias too
        if (newRemark != null) {
            val prev = db.knownDeviceDao().getByMac(targetNorm)
            if (prev != null) {
                db.knownDeviceDao().upsert(prev.copy(alias = newRemark))
            }
        }

        val actionDesc = when {
            blocked == true -> "Blocked device $targetNorm"
            blocked == false -> "Unblocked device $targetNorm"
            newDownLimitKbps != null || newUpLimitKbps != null -> "Updated speed limit for $targetNorm"
            newRemark != null -> "Renamed $targetNorm to \"$newRemark\""
            else -> "Updated device $targetNorm"
        }
        logEvent("ADMIN", "Device Updated", actionDesc, targetNorm)
        return api.getQos(userInitiated = true)
    }

    suspend fun unblockMac(mac: String): QosResponse {
        return applyDeviceUpdate(targetMac = mac, blocked = false)
    }

    suspend fun applyFairMode(): Int {
        val settings = prefs.getSettings()
        val qos = api.getQos(userInitiated = true)
        val vipMacs = db.knownDeviceDao().getAll().filter { it.isVip }.map { it.mac }.toSet()
        val (rows, count) = DeviceAutomationLogic.buildFairModeRows(
            qos = qos,
            vipMacs = vipMacs,
            downLimitKbps = settings.fairDownLimitKbps,
            upLimitKbps = settings.fairUpLimitKbps,
        )
        val blockedRows = DeviceAutomationLogic.blockedRowsFromMacFilter(qos.macFilter)
        api.setQos(rows, blockedRows, qos.macFilter.curFilterMode)
        logEvent(
            "PROFILE",
            "Fair Mode Applied",
            "Limited $count non-VIP device(s) to ${settings.fairDownLimitKbps}↓ / ${settings.fairUpLimitKbps}↑ KB/s",
        )
        return count
    }

    suspend fun applyUnlimitedMode() {
        val qos = api.getQos(userInitiated = true)
        val rows = DeviceAutomationLogic.buildUnlimitedRows(qos)
        val blockedRows = DeviceAutomationLogic.blockedRowsFromMacFilter(qos.macFilter)
        api.setQos(rows, blockedRows, qos.macFilter.curFilterMode)
        logEvent("PROFILE", "Unlimited Mode Applied", "Removed speed limits for ${rows.size} online device(s).")
    }

    suspend fun trustDevice(mac: String, trusted: Boolean) {
        val norm = TendaSerializers.normalizeMac(mac)
        db.knownDeviceDao().setTrusted(norm, trusted)
    }

    suspend fun setDeviceVip(mac: String, vip: Boolean) {
        val norm = TendaSerializers.normalizeMac(mac)
        db.knownDeviceDao().setVip(norm, vip)
    }

    suspend fun saveAndClearAll() {
        runCatching { api.logout() }
        api.sessionManager.clearAll()
        credentialStore.clear()
        api.safetyBreaker.reset()
        clearCaches()
    }
}
