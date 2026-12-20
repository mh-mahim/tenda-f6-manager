package com.tendaf6.manager.core.router

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InterruptedIOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Verified HTTP client for Tenda F6 (V12.02.01.73_multi and compatible eCos/Reasy firmware).
 *
 * Key safety guarantees:
 *  - Single-lane serialized execution (RouterRequestQueue) with >=400ms cooldown
 *  - Connection: close on every request to avoid GoAhead socket stalls
 *  - Exponential backoff circuit breaker (RouterSafetyBreaker)
 *  - Single-shot auto-relogin on session timeout (<!DOCTYPE or {})
 *  - Immediate halt on wrong password / 5-attempt lockout / 4-admin slot limit
 */
class TendaApiClient(
    val sessionManager: SessionManager = SessionManager(),
    val safetyBreaker: RouterSafetyBreaker = RouterSafetyBreaker(),
    private val requestQueue: RouterRequestQueue = RouterRequestQueue(),
    private val customBaseUrl: String? = null,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    // Optional hooks wired by RouterRepository for instant SWR caching & live online/offline status
    var onStatusUpdated: ((StatusResponse) -> Unit)? = null
    var onQosUpdated: ((QosResponse) -> Unit)? = null
    var onWifiUpdated: ((WifiResponse) -> Unit)? = null
    var onWanUpdated: ((WanResponse) -> Unit)? = null
    var onNatUpdated: ((NatResponse) -> Unit)? = null
    var onSysToolsUpdated: ((SysToolsResponse) -> Unit)? = null
    var onParentControlUpdated: ((ParentControlResponse) -> Unit)? = null
    var onReachabilityChanged: ((Boolean, String?) -> Unit)? = null

    /** Ultra-fast TCP reachability probe used on Wi-Fi network changes to detect offline/online in ~1s. */
    suspend fun fastReachabilityCheck(timeoutMs: Int = 1200): Boolean = withContext(Dispatchers.IO) {
        val host = sessionManager.credentials?.host ?: return@withContext false
        val normalized = TendaSerializers.normalizeHost(host)
        val cleanHost = normalized.substringBefore(':')
        val port = normalized.substringAfter(':', "80").toIntOrNull() ?: 80
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanHost, port), timeoutMs)
            }
            true
        } catch (_: IOException) {
            false
        }
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(sessionManager.cookieJar)
        .connectTimeout(TendaConstants.CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
        .readTimeout(TendaConstants.READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .writeTimeout(TendaConstants.READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(true)
        .build()

    private fun baseUrlFor(host: String): String {
        if (customBaseUrl != null) return customBaseUrl.trimEnd('/')
        return "http://${TendaSerializers.normalizeHost(host)}"
    }

    private fun currentBaseUrl(): String {
        if (customBaseUrl != null) return customBaseUrl.trimEnd('/')
        val host = sessionManager.credentials?.host
            ?: throw RouterError.Network("Router address is not configured.")
        return "http://${TendaSerializers.normalizeHost(host)}"
    }

    private fun buildRequest(url: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Android; TendaF6Manager)")
            .header("Connection", "close")
    }

    /**
     * Step 1 & 2 of Setup Flow:
     * Checks reachability, verifies Tenda F6 firmware fingerprint, and detects whether
     * the admin panel is password-locked or unlocked.
     */
    suspend fun probeRouter(rawHost: String): RouterProbeResult = withContext(Dispatchers.IO) {
        val host = TendaSerializers.normalizeHost(rawHost)
        if (!TendaSerializers.isValidHostOrIp(host)) {
            return@withContext RouterProbeResult(
                host = host,
                status = ProbeStatus.UNREACHABLE,
                message = "Please enter a valid IP address or hostname.",
            )
        }
        val base = baseUrlFor(host)
        requestQueue.execute {
            try {
                // Probe root page (follows redirect to /login.html if locked, /index.html if unlocked)
                val rootReq = buildRequest("$base/").get().build()
                val rootResult = httpClient.newCall(rootReq).execute().use { resp ->
                    Triple(resp.code, resp.request.url.toString(), resp.body?.string().orEmpty())
                }
                val (_, finalUrl, html) = rootResult

                // Also probe macro_config.js for exact Tenda firmware flags
                val macroFlags = try {
                    val mReq = buildRequest("$base/js/libs/macro_config.js").get().build()
                    httpClient.newCall(mReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            TendaSerializers.parseMacroConfig(resp.body?.string().orEmpty())
                        } else emptyMap()
                    }
                } catch (_: IOException) {
                    emptyMap()
                }

                val hasQuickSet = TendaSerializers.isQuickSetResponse(finalUrl, html)
                val hasLoginForm = html.contains("/login/Auth", ignoreCase = true) ||
                    finalUrl.contains("login.html", ignoreCase = true)
                val hasTendaHtml = hasQuickSet ||
                    html.contains("Tenda", ignoreCase = true) ||
                    html.contains("tendawifi", ignoreCase = true) ||
                    html.contains("id=\"sub-menu\"", ignoreCase = true)
                val hasTendaMacros = macroFlags.containsKey("CONFIG_TENDA_APP") ||
                    macroFlags.containsKey("CONFIG_MBSSID") ||
                    macroFlags.containsKey("CONFIG_APISOLATION")

                if (!hasTendaHtml && !hasTendaMacros) {
                    return@execute RouterProbeResult(
                        host = host,
                        status = ProbeStatus.NOT_TENDA_ROUTER,
                        message = "A device responded at $host, but it does not look like a Tenda F6 router.",
                    )
                }

                // Post-factory-reset router redirects to /quickset.html (unconfigured!)
                if (hasQuickSet) {
                    return@execute RouterProbeResult(
                        host = host,
                        status = ProbeStatus.TENDA_UNCONFIGURED,
                        message = "Tenda F6 detected (factory reset / not configured yet).",
                        detectedFlags = macroFlags,
                    )
                }

                if (hasLoginForm) {
                    return@execute RouterProbeResult(
                        host = host,
                        status = ProbeStatus.TENDA_LOCKED,
                        message = "Tenda F6 detected. Admin panel is password protected.",
                        detectedFlags = macroFlags,
                    )
                }

                // Not redirected to login or quickset — check getHomePageInfo directly to confirm unlocked state.
                // (Do NOT rely on getWizard here: configured unlocked routers may still reply to getWizard.)
                val homeBody = try {
                    val hReq = buildRequest("$base/goform/getHomePageInfo?random=${Random.nextDouble()}&modules=${TendaConstants.MODULES_HOME}").get().build()
                    httpClient.newCall(hReq).execute().use { it.body?.string().orEmpty() }
                } catch (_: IOException) {
                    ""
                }

                if (homeBody.isNotEmpty() && !TendaSerializers.isSessionTimeoutBody(homeBody)) {
                    val homeInfo = runCatching { json.decodeFromString<HomePageInfoResponse>(homeBody) }.getOrNull()
                    if (homeInfo != null) {
                        val locked = homeInfo.loginAuth.hasLoginPwd == "true"
                        return@execute RouterProbeResult(
                            host = host,
                            status = if (locked) ProbeStatus.TENDA_LOCKED else ProbeStatus.TENDA_UNLOCKED,
                            message = if (locked) {
                                "Tenda F6 detected. Admin password required."
                            } else {
                                "Tenda F6 detected and unlocked (no admin password set)."
                            },
                            operatingMode = homeInfo.wifiRelay.wifiRelayType,
                            detectedFlags = macroFlags,
                        )
                    }
                }

                RouterProbeResult(
                    host = host,
                    status = ProbeStatus.TENDA_LOCKED,
                    message = "Tenda F6 detected. Please enter the admin password.",
                    detectedFlags = macroFlags,
                )
            } catch (e: IOException) {
                RouterProbeResult(
                    host = host,
                    status = ProbeStatus.UNREACHABLE,
                    message = "Could not reach router at $host. Make sure your phone is connected to the router Wi-Fi.",
                )
            }
        }
    }

    /** Authenticates with POST /login/Auth using Base64-encoded password. */
    suspend fun login(host: String, password: String): LoginResult = withContext(Dispatchers.IO) {
        requestQueue.execute {
            performLoginLocked(host, password)
        }
    }

    private fun performLoginLocked(host: String, password: String): LoginResult {
        val base = baseUrlFor(host)
        val encoded = TendaSerializers.encodePasswordBase64(password)
        val formBody = FormBody.Builder()
            .add("password", encoded)
            .build()
        val req = buildRequest("$base/login/Auth").post(formBody).build()
        return try {
            httpClient.newCall(req).execute().use { resp ->
                val finalUrl = resp.request.url.toString()
                val body = resp.body?.string().orEmpty()
                val errCode = TendaSerializers.parseLoginErrorCode(finalUrl)
                when {
                    errCode == "1" -> {
                        sessionManager.markAuthBlocked("Incorrect admin password.")
                        LoginResult.WrongPassword("Incorrect admin password.")
                    }
                    errCode == "2" || errCode == "3" -> {
                        sessionManager.markAuthBlocked("4 administrators are already logged in.")
                        LoginResult.AdminLimitReached("Up to 4 administrators are already logged in. Close other browser sessions and retry.")
                    }
                    errCode != null && errCode.toIntOrNull() in 10..14 -> {
                        val left = errCode.toInt() - 10
                        if (left <= 0) {
                            sessionManager.markAuthBlocked("5 failed login attempts. Try again in 3 minutes.")
                            LoginResult.LockedOut("5 failed attempts. Router locked logins for 3 minutes.")
                        } else {
                            val msg = "Incorrect password ($left attempt${if (left == 1) "" else "s"} left)."
                            sessionManager.markAuthBlocked(msg)
                            LoginResult.WrongPassword(msg, left)
                        }
                    }
                    finalUrl.contains("login.html", ignoreCase = true) ||
                        body.contains("action=\"/login/Auth\"", ignoreCase = true) -> {
                        sessionManager.markAuthBlocked("Login rejected by router.")
                        LoginResult.WrongPassword("Incorrect password or login rejected.")
                    }
                    else -> {
                        sessionManager.markAuthenticated()
                        safetyBreaker.recordSuccess()
                        LoginResult.Success(sessionManager.cookieJar.getCookieSummary(TendaSerializers.normalizeHost(host)))
                    }
                }
            }
        } catch (e: IOException) {
            safetyBreaker.recordTimeoutFailure(e.message ?: "Login timeout")
            LoginResult.NetworkError("Failed to reach router: ${e.message ?: "timeout"}")
        }
    }

    /** Cleanly logs out to free one of the router's 4 admin session slots. */
    suspend fun logout(): Boolean = withContext(Dispatchers.IO) {
        val creds = sessionManager.credentials ?: return@withContext false
        requestQueue.execute {
            try {
                val base = baseUrlFor(creds.host)
                val body = FormBody.Builder().add("action", "loginout").build()
                val req = buildRequest("$base/goform/loginOut").post(body).build()
                httpClient.newCall(req).execute().use { resp ->
                    resp.body?.close()
                    sessionManager.clearSession()
                    resp.isSuccessful
                }
            } catch (_: IOException) {
                sessionManager.clearSession()
                false
            }
        }
    }

    // --- Internal Serialized Request Helpers with Auto-Relogin ---

    private suspend fun executeGetRaw(
        pathWithQuery: String,
        userInitiated: Boolean = false,
        allowRelogin: Boolean = true,
    ): String = withContext(Dispatchers.IO) {
        safetyBreaker.checkAllowed(userInitiated)
        requestQueue.execute {
            executeWithReloginLocked(allowRelogin) {
                buildRequest("${currentBaseUrl()}$pathWithQuery").get().build()
            }
        }
    }

    private suspend fun executePostRaw(
        path: String,
        params: Map<String, String>,
        userInitiated: Boolean = true,
        allowRelogin: Boolean = true,
    ): String = withContext(Dispatchers.IO) {
        safetyBreaker.checkAllowed(userInitiated)
        requestQueue.execute {
            val form = FormBody.Builder()
            for ((k, v) in params) {
                form.add(k, v)
            }
            val builtBody = form.build()
            executeWithReloginLocked(allowRelogin) {
                buildRequest("${currentBaseUrl()}$path").post(builtBody).build()
            }
        }
    }

    private fun executeWithReloginLocked(
        allowRelogin: Boolean,
        requestFactory: () -> Request,
    ): String {
        val firstBody = performSingleCallLocked(requestFactory())
        if (!TendaSerializers.isSessionTimeoutBody(firstBody)) {
            safetyBreaker.recordSuccess()
            return firstBody
        }
        val creds = sessionManager.credentials
            ?: throw RouterError.SessionExpired()
        if (!allowRelogin || !creds.requiresPassword) {
            throw RouterError.SessionExpired()
        }
        if (sessionManager.authBlockedReason != null) {
            throw RouterError.WrongPassword(sessionManager.authBlockedReason!!)
        }
        when (val loginRes = performLoginLocked(creds.host, creds.password)) {
            is LoginResult.Success -> {
                val retryBody = performSingleCallLocked(requestFactory())
                if (TendaSerializers.isSessionTimeoutBody(retryBody)) {
                    throw RouterError.SessionExpired("Session expired immediately after re-login.")
                }
                safetyBreaker.recordSuccess()
                return retryBody
            }
            is LoginResult.WrongPassword -> throw RouterError.WrongPassword(loginRes.message)
            is LoginResult.LockedOut -> throw RouterError.Lockout(loginRes.message)
            is LoginResult.AdminLimitReached -> throw RouterError.AdminLimit(loginRes.message)
            is LoginResult.NetworkError -> throw RouterError.Network(loginRes.message)
        }
    }

    private fun performSingleCallLocked(req: Request): String {
        return try {
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                onReachabilityChanged?.invoke(true, null)
                text
            }
        } catch (e: SocketTimeoutException) {
            safetyBreaker.recordTimeoutFailure("Connection timed out")
            onReachabilityChanged?.invoke(false, "Router took too long to respond.")
            throw RouterError.Network("Router took too long to respond.", e)
        } catch (e: InterruptedIOException) {
            safetyBreaker.recordTimeoutFailure("Request interrupted")
            onReachabilityChanged?.invoke(false, "Router request timed out.")
            throw RouterError.Network("Router request timed out.", e)
        } catch (e: IOException) {
            val msg = "Could not reach router: ${e.message ?: "network error"}"
            safetyBreaker.recordTimeoutFailure(e.message ?: "IO error")
            onReachabilityChanged?.invoke(false, msg)
            throw RouterError.Network(msg, e)
        }
    }

    private fun parseErrCodeResponse(raw: String): ErrCodeResponse {
        if (TendaSerializers.isSessionTimeoutBody(raw)) {
            throw RouterError.SessionExpired()
        }
        return try {
            json.decodeFromString<ErrCodeResponse>(raw)
        } catch (e: Exception) {
            throw RouterError.InvalidResponse("Unexpected response: ${raw.take(120)}")
        }
    }

    private fun assertSuccess(res: ErrCodeResponse, allowRebootCode: Boolean = false) {
        when (res.errCode) {
            "0" -> return
            "100" -> if (allowRebootCode) return else return
            "101" -> throw RouterError.SessionExpired()
            "2" -> throw RouterError.RouterRejected("2", "Old password is incorrect.")
            else -> throw RouterError.RouterRejected(res.errCode, "Router rejected request (errCode=${res.errCode}).")
        }
    }

    private fun encodeQuery(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun getModulesPath(endpoint: String, modules: String): String {
        return "/$endpoint?random=${Random.nextDouble()}&modules=${encodeQuery(modules)}"
    }

    // --- Verified Post-Reset Quick Setup Wizard Endpoints ---

    suspend fun getWizard(host: String): WizardResponse = withContext(Dispatchers.IO) {
        val base = baseUrlFor(host)
        requestQueue.execute {
            val req = buildRequest("$base/goform/getWizard?random=${Random.nextDouble()}&modules=${encodeQuery(TendaConstants.MODULES_WIZARD)}").get().build()
            val raw = performSingleCallLocked(req)
            if (TendaSerializers.isSessionTimeoutBody(raw)) {
                throw RouterError.InvalidResponse("Quick Setup wizard is not active on this router.")
            }
            json.decodeFromString(raw)
        }
    }

    suspend fun setWizard(host: String, params: Map<String, String>) = withContext(Dispatchers.IO) {
        val base = baseUrlFor(host)
        requestQueue.execute {
            val form = FormBody.Builder()
            for ((k, v) in params) {
                form.add(k, v)
            }
            val req = buildRequest("$base/goform/setWizard").post(form.build()).build()
            val raw = performSingleCallLocked(req)
            assertSuccess(parseErrCodeResponse(raw), allowRebootCode = true)
        }
    }

    // --- Verified GET Endpoints ---

    suspend fun getHomePageInfo(userInitiated: Boolean = true): HomePageInfoResponse {
        val raw = executeGetRaw(getModulesPath("goform/getHomePageInfo", TendaConstants.MODULES_HOME), userInitiated)
        return json.decodeFromString(raw)
    }

    suspend fun getStatus(userInitiated: Boolean = false): StatusResponse {
        val raw = executeGetRaw(getModulesPath("goform/getStatus", TendaConstants.MODULES_STATUS), userInitiated)
        return json.decodeFromString<StatusResponse>(raw).also { onStatusUpdated?.invoke(it) }
    }

    suspend fun getQos(userInitiated: Boolean = false): QosResponse {
        val raw = executeGetRaw(getModulesPath("goform/getQos", TendaConstants.MODULES_QOS), userInitiated)
        return json.decodeFromString<QosResponse>(raw).also { onQosUpdated?.invoke(it) }
    }

    suspend fun getWifi(userInitiated: Boolean = true): WifiResponse {
        val raw = executeGetRaw(getModulesPath("goform/getWifi", TendaConstants.MODULES_WIFI), userInitiated)
        return json.decodeFromString<WifiResponse>(raw).also { onWifiUpdated?.invoke(it) }
    }

    suspend fun getWan(userInitiated: Boolean = true): WanResponse {
        val raw = executeGetRaw(getModulesPath("goform/getWAN", TendaConstants.MODULES_WAN), userInitiated)
        return json.decodeFromString<WanResponse>(raw).also { onWanUpdated?.invoke(it) }
    }

    suspend fun scanUpstreamWifi(): WifiScanResponse {
        val raw = executeGetRaw(getModulesPath("goform/getWifiRelay", "wifiScan"), userInitiated = true)
        return json.decodeFromString(raw)
    }

    suspend fun getParentControl(userInitiated: Boolean = true): ParentControlResponse {
        val raw = executeGetRaw(getModulesPath("goform/getParentControl", TendaConstants.MODULES_PARENT_CTRL), userInitiated)
        return json.decodeFromString<ParentControlResponse>(raw).also { onParentControlUpdated?.invoke(it) }
    }

    suspend fun getNat(userInitiated: Boolean = true): NatResponse {
        val raw = executeGetRaw(getModulesPath("goform/getNAT", TendaConstants.MODULES_NAT), userInitiated)
        return json.decodeFromString<NatResponse>(raw).also { onNatUpdated?.invoke(it) }
    }

    suspend fun getSysTools(userInitiated: Boolean = true): SysToolsResponse {
        val raw = executeGetRaw(getModulesPath("goform/getSysTools", TendaConstants.MODULES_SYSTOOLS), userInitiated)
        return json.decodeFromString<SysToolsResponse>(raw).also { onSysToolsUpdated?.invoke(it) }
    }

    // --- Verified POST Endpoints ---

    suspend fun setQos(
        allowedDevices: List<QosDeviceRow>,
        blockedDevices: List<QosDeviceRow>,
        curFilterMode: String,
    ) {
        if (curFilterMode != "pass" && blockedDevices.size > TendaConstants.MAX_BLACKLIST_DEVICES) {
            throw RouterError.RouterRejected("limit", "A maximum of ${TendaConstants.MAX_BLACKLIST_DEVICES} devices can be blacklisted.")
        }
        val limitedCount = allowedDevices.count {
            it.access && (it.downLimitKbps < TendaConstants.NO_LIMIT_THRESHOLD || it.upLimitKbps < TendaConstants.NO_LIMIT_THRESHOLD)
        }
        if (limitedCount > TendaConstants.MAX_QOS_LIMITED_DEVICES) {
            throw RouterError.RouterRejected("limit", "A maximum of ${TendaConstants.MAX_QOS_LIMITED_DEVICES} devices can have speed limits.")
        }
        val payload = TendaSerializers.buildSetQosPayload(allowedDevices, blockedDevices, curFilterMode)
        val raw = executePostRaw("/goform/setQos", payload)
        assertSuccess(parseErrCodeResponse(raw))
    }

    suspend fun setWifi(params: Map<String, String>) {
        val raw = executePostRaw("/goform/setWifi", params)
        assertSuccess(parseErrCodeResponse(raw), allowRebootCode = true)
    }

    suspend fun toggleMasterWifi(enabled: Boolean) {
        setWifi(
            linkedMapOf(
                "module1" to "wifiEn",
                "wifiEn" to if (enabled) "true" else "false",
            )
        )
    }

    suspend fun toggleGuestWifi(enabled: Boolean, ssid: String, password: String) {
        setWifi(
            linkedMapOf(
                "module7" to "multiSSID",
                "multiWifiEnable" to if (enabled) "1" else "0",
                "multiWifiSSID" to ssid,
                "multiWifiPwd" to password,
            )
        )
    }

    suspend fun triggerWpsPbc() {
        val raw = executePostRaw("/goform/setWifiWps", mapOf("action" to "pbc"))
        if (TendaSerializers.isSessionTimeoutBody(raw)) {
            throw RouterError.SessionExpired()
        }
    }

    suspend fun setWan(params: Map<String, String>) {
        val raw = executePostRaw("/goform/setWAN", params)
        assertSuccess(parseErrCodeResponse(raw), allowRebootCode = true)
    }

    suspend fun setWifiRelay(params: Map<String, String>): String {
        val raw = executePostRaw("/goform/setWifiRelay", params)
        if (TendaSerializers.isSessionTimeoutBody(raw)) {
            throw RouterError.SessionExpired()
        }
        return raw
    }

    suspend fun cloneMac(hostMac: String) {
        val params = linkedMapOf(
            "module1" to "wanAdvCfg",
            "macClone" to "clone",
            "wanMAC" to TendaSerializers.normalizeMac(hostMac),
        )
        val raw = executePostRaw("/goform/setMacClone?${Random.nextDouble()}", params)
        assertSuccess(parseErrCodeResponse(raw))
    }

    suspend fun setParentControl(
        devices: List<ParentCtrlDeviceDto>,
        onlineTime: String,
        onlineDate: String,
        urlFilterMode: String,
        urls: List<String>,
    ) {
        if (devices.count { it.parentCtrlEn == "true" } > TendaConstants.MAX_PARENT_CONTROL_DEVICES) {
            throw RouterError.RouterRejected("limit", "Max ${TendaConstants.MAX_PARENT_CONTROL_DEVICES} devices allowed in Parental Controls.")
        }
        if (urls.size > TendaConstants.MAX_PARENT_URL_RULES) {
            throw RouterError.RouterRejected("limit", "Max ${TendaConstants.MAX_PARENT_URL_RULES} website rules allowed.")
        }
        val params = linkedMapOf(
            "module1" to "parentCtrlList",
            "onlineList" to TendaSerializers.serializeParentCtrlList(devices),
            "module2" to "parentAccessCtrl",
            "parentCtrlOnlineTime" to onlineTime,
            "parentCtrlOnlineDate" to onlineDate,
            "parentCtrlURLFilterMode" to urlFilterMode,
            "urlList" to urls.joinToString("\n"),
        )
        val raw = executePostRaw("/goform/setParentControl", params)
        assertSuccess(parseErrCodeResponse(raw))
    }

    suspend fun setNat(params: Map<String, String>) {
        val raw = executePostRaw("/goform/setNAT", params)
        assertSuccess(parseErrCodeResponse(raw), allowRebootCode = true)
    }

    /** Returns true if router indicated reboot is required (errCode == "100"). */
    suspend fun setSysTools(params: Map<String, String>): Boolean {
        val raw = executePostRaw("/goform/setSysTools", params)
        val res = parseErrCodeResponse(raw)
        assertSuccess(res, allowRebootCode = true)
        return res.errCode == "100"
    }

    suspend fun reboot(): Boolean {
        val raw = executePostRaw("/goform/sysReboot", mapOf("module1" to "sysOperate", "action" to "reboot"))
        val res = parseErrCodeResponse(raw)
        assertSuccess(res, allowRebootCode = true)
        return res.errCode == "100"
    }

    suspend fun factoryReset(): Boolean {
        val raw = executePostRaw("/goform/sysRestore", mapOf("module1" to "sysOperate", "action" to "restore"))
        val res = parseErrCodeResponse(raw)
        assertSuccess(res, allowRebootCode = true)
        return res.errCode == "100"
    }

    // --- File Download / Upload Endpoints ---

    suspend fun downloadSyslog(): String {
        val raw = executeGetRaw("/cgi-bin/DownloadSyslog/RouterSystem.log?${Random.nextDouble()}", userInitiated = true)
        if (TendaSerializers.isSessionTimeoutBody(raw)) {
            throw RouterError.SessionExpired()
        }
        return raw
    }

    suspend fun downloadConfigBackup(): ByteArray = withContext(Dispatchers.IO) {
        safetyBreaker.checkAllowed(isUserInitiated = true)
        requestQueue.execute {
            val req = buildRequest("${currentBaseUrl()}/cgi-bin/DownloadCfg/RouterCfm.cfg?${Random.nextDouble()}").get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw RouterError.Network("Failed to download config backup (HTTP ${resp.code}).")
                val bytes = resp.body?.bytes() ?: throw RouterError.InvalidResponse("Empty backup file.")
                val head = String(bytes.take(32).toByteArray(), StandardCharsets.UTF_8)
                if (head.contains("<!DOCTYPE", ignoreCase = true)) {
                    throw RouterError.SessionExpired()
                }
                safetyBreaker.recordSuccess()
                bytes
            }
        }
    }

    suspend fun uploadConfigBackup(fileName: String, bytes: ByteArray): ErrCodeResponse = withContext(Dispatchers.IO) {
        requestQueue.execute {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "inportFile",
                    fileName,
                    bytes.toRequestBody("application/octet-stream".toMediaType()),
                )
                .build()
            val req = buildRequest("${currentBaseUrl()}/cgi-bin/UploadCfg").post(body).build()
            httpClient.newCall(req).execute().use { resp ->
                parseErrCodeResponse(resp.body?.string().orEmpty())
            }
        }
    }

    suspend fun uploadFirmware(fileName: String, bytes: ByteArray): ErrCodeResponse = withContext(Dispatchers.IO) {
        requestQueue.execute {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "upgradeFile",
                    fileName,
                    bytes.toRequestBody("application/octet-stream".toMediaType()),
                )
                .build()
            val req = buildRequest("${currentBaseUrl()}/cgi-bin/upgrade").post(body).build()
            httpClient.newCall(req).execute().use { resp ->
                parseErrCodeResponse(resp.body?.string().orEmpty())
            }
        }
    }
}
