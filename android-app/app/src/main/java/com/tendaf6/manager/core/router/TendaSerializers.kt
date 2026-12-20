package com.tendaf6.manager.core.router

import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale

data class QosDeviceRow(
    val hostname: String,
    val remark: String,
    val mac: String,
    val upLimitKbps: Int,
    val downLimitKbps: Int,
    val access: Boolean,
)

object TendaSerializers {

    private val IPV4_REGEX = Regex("""^([1-9]|[1-9]\d|1\d\d|2[0-1]\d|22[0-3])\.(([0-9]|[1-9]\d|1\d\d|2[0-4]\d|25[0-5])\.){2}([0-9]|[1-9]\d|1\d\d|2[0-4]\d|25[0-5])$""")
    private val MAC_REGEX = Regex("""^([0-9a-fA-F]{2}[:-]){5}[0-9a-fA-F]{2}$""")

    /** Matches Tenda F6 common.js Encode() — standard UTF-8 Base64 without line wraps. */
    fun encodePasswordBase64(password: String): String {
        return Base64.getEncoder().encodeToString(password.toByteArray(StandardCharsets.UTF_8))
    }

    /** Formats QoS limit integer for setQos POST body. */
    fun normalizeLimitForRouter(limitKbps: Int, accessAllowed: Boolean, isLocalDevice: Boolean): Int {
        if (!accessAllowed && !isLocalDevice) return 0
        if (limitKbps >= TendaConstants.NO_LIMIT_THRESHOLD || limitKbps < 0) {
            return TendaConstants.NO_LIMIT_VALUE
        }
        if (isLocalDevice && limitKbps < 1) {
            return TendaConstants.NO_LIMIT_VALUE
        }
        return limitKbps.coerceAtMost(TendaConstants.MAX_MANUAL_LIMIT_KBPS)
    }

    /**
     * Serializes device rows into Tenda F6 setQos tab/newline format:
     * hostname\tremark\tMAC\tupLimit\tdownLimit\taccess
     */
    fun serializeQosRows(rows: List<QosDeviceRow>): String {
        return rows.joinToString("\n") { row ->
            val safeHost = row.hostname.replace("\t", "").replace("\n", "")
            val safeRemark = row.remark.replace("\t", "").replace("\n", "").let {
                if (it == safeHost) "" else it
            }
            val safeMac = normalizeMac(row.mac)
            listOf(
                safeHost,
                safeRemark,
                safeMac,
                row.upLimitKbps.toString(),
                row.downLimitKbps.toString(),
                if (row.access) "true" else "false",
            ).joinToString("\t")
        }
    }

    /** Builds full setQos form map, omitting macFilter module when whitelist ("pass") mode is active. */
    fun buildSetQosPayload(
        allowedDevices: List<QosDeviceRow>,
        blockedDevices: List<QosDeviceRow>,
        curFilterMode: String,
    ): LinkedHashMap<String, String> {
        val map = linkedMapOf(
            "module1" to "onlineList",
            "onlineList" to serializeQosRows(allowedDevices),
        )
        if (curFilterMode != "pass") {
            map["module2"] = "macFilter"
            map["macFilterList"] = serializeQosRows(blockedDevices.map {
                it.copy(upLimitKbps = 0, downLimitKbps = 0, access = false)
            })
        }
        return map
    }

    fun serializeMacFilterNat(entries: List<MacFilterEntryDto>): String {
        return entries.joinToString("\n") { entry ->
            val safeHost = entry.hostname.replace("\t", "").replace("\n", "")
            val safeRemark = entry.remark.replace("\t", "").replace("\n", "")
            "$safeHost\t$safeRemark\t${normalizeMac(entry.mac)}"
        }
    }

    fun serializeStaticIpList(entries: List<StaticIpEntryDto>): String {
        return entries.joinToString("\n") { entry ->
            "${entry.staticIP.trim()}\t${normalizeMac(entry.staticMac)}\t${entry.staticRemark.replace("\t", "").replace("\n", "")}\t"
        }
    }

    fun serializePortList(entries: List<PortForwardEntryDto>): String {
        return entries.joinToString("~") { entry ->
            "${entry.portListIntranetIP.trim()};${entry.portListIntranetPort.trim()};${entry.portListExtranetPort.trim()};${entry.portListProtocol}"
        }
    }

    fun serializeParentCtrlList(entries: List<ParentCtrlDeviceDto>): String {
        return entries.joinToString("\n") { entry ->
            val host = entry.parentCtrlHostname.replace("\t", "").replace("\n", "")
            val remark = entry.parentCtrlRemark.replace("\t", "").replace("\n", "").let {
                if (it == host) "" else it
            }
            "$host\t$remark\t${normalizeMac(entry.parentCtrlMAC)}\t${entry.parentCtrlIP.trim()}\t${entry.parentCtrlEn}"
        }
    }

    /** Parses Tenda wanConnectStatus string (e.g. "13103061") into structured status info. */
    fun decodeWanStatus(rawCode: String): WanStatusInfo {
        if (rawCode.length < 7) {
            return WanStatusInfo(
                code = rawCode,
                message = "Unknown status",
                isConnected = false,
                isConnecting = false,
                hasIp = false,
            )
        }
        val stateDigit = rawCode.substring(1, 2)
        val hasIp = rawCode.substring(2, 3) == "1"
        val msgCode = rawCode.substring(3, 7)
        val msg = TendaConstants.STATUS_MESSAGES[msgCode] ?: "Status ($msgCode)"
        return WanStatusInfo(
            code = msgCode,
            message = msg,
            isConnected = stateDigit == "3",
            isConnecting = stateDigit == "2",
            hasIp = hasIp,
        )
    }

    fun modeDisplayName(wifiRelayType: String): String = when (wifiRelayType) {
        "disabled" -> "Router"
        "wisp" -> "WISP"
        "client+ap" -> "Universal Repeater"
        "ap" -> "AP Mode"
        else -> wifiRelayType.uppercase(Locale.US)
    }

    fun formatSpeedKbps(kbps: Double): String {
        return if (kbps >= 1024.0) {
            String.format(Locale.US, "%.2f MB/s", kbps / 1024.0)
        } else {
            String.format(Locale.US, "%.0f KB/s", kbps.coerceAtLeast(0.0))
        }
    }

    fun formatLimitLabel(limitKbps: Int): String {
        return when {
            limitKbps >= TendaConstants.NO_LIMIT_THRESHOLD || limitKbps < 0 -> "Unlimited"
            limitKbps == 0 -> "0 KB/s"
            limitKbps >= 1024 && limitKbps % 1024 == 0 -> "${limitKbps / 1024} MB/s"
            else -> "$limitKbps KB/s"
        }
    }

    fun formatDuration(totalSeconds: Long): String {
        val sec = totalSeconds.coerceAtLeast(0L)
        val days = sec / 86400
        val hours = (sec % 86400) / 3600
        val mins = (sec % 3600) / 60
        val remSec = sec % 60
        return buildString {
            if (days > 0) append("${days}d ")
            if (hours > 0 || days > 0) append("${hours}h ")
            if (mins > 0 || hours > 0 || days > 0) append("${mins}m ")
            if (days == 0L) append("${remSec}s")
        }.trim()
    }

    fun normalizeMac(mac: String): String = mac.trim().replace("-", ":").uppercase(Locale.US)

    fun normalizeHost(rawInput: String): String {
        return rawInput.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .trimEnd('/')
            .substringBefore('/')
    }

    fun isValidIp(ip: String): Boolean = IPV4_REGEX.matches(ip.trim())

    fun isValidHostOrIp(input: String): Boolean {
        val host = normalizeHost(input)
        if (host.isBlank()) return false
        if (isValidIp(host)) return true
        return Regex("""^[a-zA-Z0-9.-]+(:[0-9]{1,5})?$""").matches(host)
    }

    fun isValidMac(mac: String): Boolean {
        val trimmed = mac.trim()
        if (!MAC_REGEX.matches(trimmed)) return false
        val norm = normalizeMac(trimmed)
        if (norm == "00:00:00:00:00:00") return false
        val firstOctetSecondChar = norm[1]
        val digit = firstOctetSecondChar.digitToIntOrNull(16) ?: return false
        return digit % 2 == 0
    }

    fun isValidPort(portStr: String): Boolean {
        val p = portStr.trim().toIntOrNull() ?: return false
        return p in 1..65535
    }

    fun isIpInSameSegment(ip1: String, mask1: String, ip2: String, mask2: String): Boolean {
        if (!isValidIp(ip1) || !isValidIp(ip2)) return false
        val a = ip1.split(".").mapNotNull { it.toIntOrNull() }
        val b = ip2.split(".").mapNotNull { it.toIntOrNull() }
        val m1 = mask1.split(".").mapNotNull { it.toIntOrNull() }
        val m2 = mask2.split(".").mapNotNull { it.toIntOrNull() }
        if (a.size != 4 || b.size != 4 || m1.size != 4 || m2.size != 4) return false
        val effMask = if (m1 == m2) m1 else {
            var chosen = m1
            for (i in 0..3) {
                if (m1[i] != m2[i]) {
                    chosen = if ((m1[i] and m2[i]) == m1[i]) m1 else m2
                    break
                }
            }
            chosen
        }
        return (0..3).all { i -> (a[i] and effMask[i]) == (b[i] and effMask[i]) }
    }

    /** Translates signal dBm from wifiScan into 0..100 percent matching router JS logic. */
    fun signalDbmToPercent(rawDbm: String): Int {
        val raw = rawDbm.toIntOrNull() ?: return 0
        val dbm = if (raw > 0) -raw else raw
        return when {
            dbm >= -30 -> 100
            dbm >= -45 -> (100 - (-30 - dbm) / 1.5).toInt()
            dbm >= -55 -> 90 - 2 * (-45 - dbm)
            dbm >= -70 -> 70 - 2 * (-55 - dbm)
            dbm >= -85 -> 40 - 2 * (-70 - dbm)
            dbm >= -95 -> 10 - (-85 - dbm)
            else -> 0
        }.coerceIn(0, 100)
    }

    /** Parses macro_config.js var declarations like `var CONFIG_TENDA_APP="n";` */
    fun parseMacroConfig(js: String): Map<String, String> {
        val regex = Regex("""(CONFIG_[A-Z0-9_]+)\s*=\s*"([^"]*)"""")
        return regex.findAll(js).associate { it.groupValues[1] to it.groupValues[2] }
    }

    /** Parses /login.html?<code> redirect query parameter */
    fun parseLoginErrorCode(url: String): String? {
        val qIdx = url.indexOf('?')
        if (qIdx == -1 || qIdx == url.lastIndex) return null
        val code = url.substring(qIdx + 1).substringBefore('&')
        return code.takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
    }

    fun isSessionTimeoutBody(body: String): Boolean {
        val trimmed = body.trim()
        return trimmed.isEmpty() ||
            trimmed == "{}" ||
            trimmed.contains("<!DOCTYPE", ignoreCase = true) ||
            trimmed.contains("action=\"/login/Auth\"", ignoreCase = true)
    }

    /** Detects Tenda F6 post-factory-reset Quick Setup wizard HTML/redirect. */
    fun isQuickSetResponse(finalUrl: String, html: String): Boolean {
        return finalUrl.contains("quickset.html", ignoreCase = true) ||
            html.contains("js/quickset.js", ignoreCase = true) ||
            html.contains("quickSetWrap", ignoreCase = true) ||
            html.contains("quicksetDoneWrap", ignoreCase = true)
    }

    /**
     * Builds POST /goform/setWizard form map matching js/quickset.js exactly.
     * Note: setWizard expects sysTimeZone as numeric UTC hour offset (e.g. Dhaka GMT+6 -> "6").
     */
    fun buildSetWizardPayload(
        wifiSsid: String,
        wifiPwd: String,
        wanType: String,
        utcOffsetHours: Int,
        pppoeUser: String = "",
        pppoePwd: String = "",
        wanServerName: String = "",
        wanServiceName: String = "",
        wanIp: String = "",
        wanMask: String = "255.255.255.0",
        wanGateway: String = "",
        wanDns1: String = "",
        wanDns2: String = "",
        wirelessOnly: Boolean = false,
    ): LinkedHashMap<String, String> {
        val map = linkedMapOf<String, String>()
        map["wifiSSID"] = wifiSsid.trim()
        map["wifiPwd"] = wifiPwd
        if (wifiPwd.isEmpty()) {
            map["wifiNoPwd"] = "true"
        }
        map["module1"] = "wifiBasicCfg"
        if (wirelessOnly) {
            map["module2"] = "synSysTime"
        } else {
            map["module2"] = "wanBasicCfg"
            map["wanType"] = wanType
            when (wanType) {
                "pppoe" -> {
                    map["wanPPPoEUser"] = pppoeUser.trim()
                    map["wanPPPoEPwd"] = pppoePwd
                    map["wanServerName"] = wanServerName.trim()
                    map["wanServiceName"] = wanServiceName.trim()
                }
                "static" -> {
                    map["wanIP"] = wanIp.trim()
                    map["wanMask"] = wanMask.trim()
                    map["wanGateway"] = wanGateway.trim()
                    map["wanDns1"] = wanDns1.trim()
                    map["wanDns2"] = wanDns2.trim()
                }
            }
            map["module3"] = "synSysTime"
        }
        map["sysTimeZone"] = utcOffsetHours.toString()
        return map
    }
}
