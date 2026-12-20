package com.tendaf6.manager.core.router

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// --- Probe & Auth Results ---

enum class ProbeStatus {
    TENDA_UNCONFIGURED,
    TENDA_LOCKED,
    TENDA_UNLOCKED,
    NOT_TENDA_ROUTER,
    UNREACHABLE,
}

data class RouterProbeResult(
    val host: String,
    val status: ProbeStatus,
    val message: String,
    val firmwareHint: String? = null,
    val operatingMode: String? = null,
    val detectedFlags: Map<String, String> = emptyMap(),
)

sealed class LoginResult {
    data class Success(val cookie: String) : LoginResult()
    data class WrongPassword(val message: String, val attemptsLeft: Int? = null) : LoginResult()
    data class LockedOut(val message: String) : LoginResult()
    data class AdminLimitReached(val message: String) : LoginResult()
    data class NetworkError(val message: String) : LoginResult()
}

sealed class RouterError(override val message: String) : Exception(message) {
    class SessionExpired(msg: String = "Router session expired") : RouterError(msg)
    class WrongPassword(msg: String = "Incorrect router admin password") : RouterError(msg)
    class Lockout(msg: String = "5 failed login attempts. Wait 3 minutes before trying again.") : RouterError(msg)
    class AdminLimit(msg: String = "Up to 4 administrators are already logged in to the router.") : RouterError(msg)
    class BusyBackoff(val retryAfterSeconds: Long, msg: String) : RouterError(msg)
    class NotOnHomeWifi(msg: String = "Phone is not connected to your home Wi-Fi network.") : RouterError(msg)
    class InvalidResponse(msg: String) : RouterError(msg)
    class Network(msg: String, cause: Throwable? = null) : RouterError(msg) {
        init { if (cause != null) initCause(cause) }
    }
    class RouterRejected(val errCode: String, msg: String) : RouterError(msg)
}

// --- Verified JSON Response Models (matching exact firmware field spellings) ---

@Serializable
data class ErrCodeResponse(
    val errCode: String = "-1",
)

@Serializable
data class HomePageInfoResponse(
    val loginAuth: LoginAuthDto = LoginAuthDto(),
    val wifiRelay: WifiRelayDto = WifiRelayDto(),
)

@Serializable
data class LoginAuthDto(
    val hasLoginPwd: String = "false",
    val username: String = "admin",
)

@Serializable
data class StatusResponse(
    val internetStatus: InternetStatusDto = InternetStatusDto(),
    @SerialName("deviceStastics")
    val deviceStatistics: DeviceStatisticsDto = DeviceStatisticsDto(),
    val systemInfo: SystemInfoDto = SystemInfoDto(),
    val wanAdvCfg: WanAdvCfgDto = WanAdvCfgDto(),
    val wifiRelay: WifiRelayDto = WifiRelayDto(),
    val wifiBasicCfg: WifiBasicCfgDto = WifiBasicCfgDto(),
    val sysTime: SysTimeDto = SysTimeDto(),
)

@Serializable
data class InternetStatusDto(
    val wanConnectStatus: String = "",
    val newLanIP: String = "",
    val lanWanIPConflict: String = "false",
)

@Serializable
data class DeviceStatisticsDto(
    val statusOnlineNumber: String = "0",
    val statusBlackNum: String = "",
    val statusUpSpeed: String = "0",
    val statusDownSpeed: String = "0",
    val wifiRate: String = "0",
    val routerName: String = "",
    val extendName: String = "",
)

@Serializable
data class SystemInfoDto(
    val wanType: String = "",
    val statusWanMAC: String = "",
    val macHost: String = "",
    val lanIP: String = "",
    val lanMask: String = "",
    val statusWanIP: String = "",
    val statusWanMask: String = "",
    @SerialName("statusWanGaterway")
    val statusWanGateway: String = "",
    val statusWanDns1: String = "",
    val statusWanDns2: String = "",
    val softVersion: String = "",
    val wanConnectTime: String = "0",
)

@Serializable
data class WanAdvCfgDto(
    val wanType: String = "",
    val wanMTU: String = "1492",
    val wanMTUCurrent: String = "1492",
    val wanSpeed: String = "Auto",
    val wanSpeedCurrent: String = "Auto",
    val macClone: String = "default",
    val macRouter: String = "",
    val macWifiDevice: String = "false",
    val macCurrentWan: String = "",
    val macHost: String = "",
    val wanServerName: String = "",
    val wanServiceName: String = "",
)

@Serializable
data class WifiRelayDto(
    val wifiRelaySSID: String = "",
    val wifiRelayChannel: String = "0",
    val wifiRelaySecurityMode: String = "none",
    val wifiRelayPwd: String = "",
    val wifiRelayMAC: String = "",
    val wifiRelayConnectStatus: String = "0",
    val wifiRelayType: String = "disabled",
    val connectDuration: String = "0",
)

@Serializable
data class WifiScanResponse(
    val wifiScan: List<WifiScanItemDto> = emptyList(),
)

@Serializable
data class WifiScanItemDto(
    val wifiScanSSID: String = "",
    val wifiScanMAC: String = "",
    val wifiScanChannel: String = "1",
    val wifiScanSecurityMode: String = "none",
    val wifiScanSignalStrength: String = "-90",
)

@Serializable
data class WifiResponse(
    val wifiEn: WifiEnDto = WifiEnDto(),
    val wifiBasicCfg: WifiBasicCfgDto = WifiBasicCfgDto(),
    val wifiAdvCfg: WifiAdvCfgDto = WifiAdvCfgDto(),
    val wifiPower: WifiPowerDto = WifiPowerDto(),
    val wifiTime: WifiTimeDto = WifiTimeDto(),
    val wifiWPS: WifiWpsDto = WifiWpsDto(),
    val multiSSID: MultiSsidDto = MultiSsidDto(),
)

@Serializable
data class WifiEnDto(
    val wifiEn: String = "true",
)

@Serializable
data class WifiBasicCfgDto(
    val wifiHideSSID: String = "false",
    val wifiSSID: String = "",
    val wifiSecurityMode: String = "wpa&wpa2",
    val wifiPwd: String = "",
    val wifiNoPwd: String = "false",
)

@Serializable
data class WifiAdvCfgDto(
    val wifiMode: String = "bgn",
    val wifiMaxChannel: String = "11",
    val wifiChannel: String = "auto",
    val wifiChannelCurrent: String = "0",
    val wifiBandwidth: String = "auto",
    val wifiBandwidthCurrent: String = "20",
    val hasWifiAntijam: String = "false",
    val wifiRelayType: String = "disabled",
)

@Serializable
data class WifiPowerDto(
    val wifiPower: String = "high",
    val wifiPowerGear: String = "not_hide",
)

@Serializable
data class WifiTimeDto(
    val wifiTimeEn: String = "false",
    val wifiTimeClose: String = "00:00-07:00",
    val wifiTimeDate: String = "11111111",
    val wifiRelayType: String = "disabled",
)

@Serializable
data class WifiWpsDto(
    val wpsEn: String = "false",
    val wpsPIN: String = "",
)

@Serializable
data class MultiSsidDto(
    val multiWifiEnable: String = "0",
    val multiWifiSSID: String = "",
    val multiWifiPwd: String = "",
)

@Serializable
data class QosResponse(
    val localhost: LocalhostDto = LocalhostDto(),
    val onlineList: List<OnlineDeviceDto> = emptyList(),
    val macFilter: MacFilterDto = MacFilterDto(),
)

@Serializable
data class LocalhostDto(
    val localhostMAC: String = "",
    val localhost: String = "",
    val lanMask: String = "255.255.255.0",
)

@Serializable
data class OnlineDeviceDto(
    val qosListHostname: String = "",
    val qosListRemark: String = "",
    val qosListIP: String = "",
    val qosListConnectType: String = "wifi",
    val qosListMac: String = "",
    val qosListManufacturer: String = "other",
    val qosListDownSpeed: String = "0.00",
    val qosListUpSpeed: String = "0.00",
    val qosListDownLimit: String = "38528.00",
    val qosListUpLimit: String = "38528.00",
    val qosListAccess: String = "true",
    @SerialName("qoslistConnetTime")
    val qosListConnectTime: Long = 0L,
) {
    val displayName: String
        get() = qosListRemark.ifBlank { qosListHostname.ifBlank { qosListMac.uppercase() } }
    val macUpper: String
        get() = qosListMac.uppercase()
    val downLimitKbps: Int
        get() = qosListDownLimit.toDoubleOrNull()?.toInt() ?: TendaConstants.NO_LIMIT_VALUE
    val upLimitKbps: Int
        get() = qosListUpLimit.toDoubleOrNull()?.toInt() ?: TendaConstants.NO_LIMIT_VALUE
    val downSpeedKbps: Double
        get() = qosListDownSpeed.toDoubleOrNull() ?: 0.0
    val upSpeedKbps: Double
        get() = qosListUpSpeed.toDoubleOrNull() ?: 0.0
    val isLimited: Boolean
        get() = downLimitKbps < TendaConstants.NO_LIMIT_THRESHOLD || upLimitKbps < TendaConstants.NO_LIMIT_THRESHOLD
}

@Serializable
data class MacFilterDto(
    val curFilterMode: String = "deny",
    val macFilterList: List<MacFilterEntryDto> = emptyList(),
)

@Serializable
data class MacFilterEntryDto(
    val hostname: String = "",
    val remark: String = "",
    val mac: String = "",
    val filterMode: String = "deny",
) {
    val displayName: String
        get() = remark.ifBlank { hostname.ifBlank { mac.uppercase() } }
}

@Serializable
data class WanResponse(
    val wifiEn: WifiEnDto = WifiEnDto(),
    val wifiRelay: WifiRelayDto = WifiRelayDto(),
    val lanCfg: LanCfgDto = LanCfgDto(),
    val wanBasicCfg: WanBasicCfgDto = WanBasicCfgDto(),
    val wanAdvCfg: WanAdvCfgDto = WanAdvCfgDto(),
    val internetStatus: InternetStatusDto = InternetStatusDto(),
)

@Serializable
data class LanCfgDto(
    val lanIP: String = "192.168.0.1",
    val lanMask: String = "255.255.255.0",
    val dhcpEn: String = "true",
    val lanDhcpStartIP: String = "192.168.0.100",
    val lanDhcpEndIP: String = "192.168.0.200",
    val lanDns1: String = "1.1.1.1",
    val lanDns2: String = "",
)

@Serializable
data class WanBasicCfgDto(
    val wanType: String = "pppoe",
    val wanPPPoEUser: String = "",
    val wanPPPoEPwd: String = "",
    val wanIP: String = "",
    val wanMask: String = "255.255.255.0",
    val wanGateway: String = "",
    val wanDns1: String = "",
    val wanDns2: String = "",
    val wanServerName: String = "",
    val wanServiceName: String = "",
)

@Serializable
data class ParentControlResponse(
    val parentCtrlList: List<ParentCtrlDeviceDto> = emptyList(),
    val parentAccessCtrl: ParentAccessCtrlDto = ParentAccessCtrlDto(),
)

@Serializable
data class ParentCtrlDeviceDto(
    val parentCtrlHostname: String = "",
    val parentCtrlRemark: String = "",
    val parentCtrlMAC: String = "",
    val parentCtrlIP: String = "",
    val parentCtrlConnectTime: Long = 0L,
    val parentCtrlEn: String = "false",
)

@Serializable
data class ParentAccessCtrlDto(
    val parentCtrlOnlineTime: String = "19:00-21:00",
    val parentCtrlOnlineDate: String = "11111111",
    val parentCtrlURLFilterMode: String = "disable",
    val parentCtrlURL: List<String> = emptyList(),
)

@Serializable
data class NatResponse(
    val staticIPList: List<StaticIpEntryDto> = emptyList(),
    val portList: List<PortForwardEntryDto> = emptyList(),
    val ddns: DdnsDto = DdnsDto(),
    val dmz: DmzDto = DmzDto(),
    val ping: PingDto = PingDto(),
    val upnp: UpnpDto = UpnpDto(),
    val lanCfg: LanCfgDto = LanCfgDto(),
    val macFilter: MacFilterDto = MacFilterDto(),
    val localhost: LocalhostDto = LocalhostDto(),
    val wifiRelay: WifiRelayDto = WifiRelayDto(),
    val onlineList: List<OnlineDeviceDto> = emptyList(),
    val apIsolation: ApIsolationDto = ApIsolationDto(),
)

@Serializable
data class StaticIpEntryDto(
    val staticIP: String = "",
    val staticMac: String = "",
    val staticRemark: String = "",
)

@Serializable
data class PortForwardEntryDto(
    val portListIntranetIP: String = "",
    val portListIntranetPort: String = "",
    val portListExtranetPort: String = "",
    val portListProtocol: String = "both",
)

@Serializable
data class DdnsDto(
    val ddnsEn: String = "false",
    val ddnsServiceName: String = "oray.com",
    val ddnsUser: String = "",
    val ddnsPwd: String = "",
    val ddnsServer: String = "",
    val ddnsStatus: String = "Disconnected",
)

@Serializable
data class DmzDto(
    val dmzEn: String = "false",
    val dmzHostIP: String = "",
)

@Serializable
data class PingDto(
    val pingEn: String = "true",
)

@Serializable
data class UpnpDto(
    val upnpEn: String = "true",
)

@Serializable
data class ApIsolationDto(
    val apIsolationEn: String = "false",
)

@Serializable
data class SysToolsResponse(
    val loginAuth: LoginAuthDto = LoginAuthDto(),
    val wanAdvCfg: WanAdvCfgDto = WanAdvCfgDto(),
    val lanCfg: LanCfgDto = LanCfgDto(),
    val softWare: SoftwareDto = SoftwareDto(),
    val wifiRelay: WifiRelayDto = WifiRelayDto(),
    val sysTime: SysTimeDto = SysTimeDto(),
    val remoteWeb: RemoteWebDto = RemoteWebDto(),
    val isWifiClients: IsWifiClientsDto = IsWifiClientsDto(),
    val systemInfo: SystemInfoDto = SystemInfoDto(),
)

@Serializable
data class SoftwareDto(
    val softVersion: String = "",
    val autoMaintenanceEn: String = "false",
)

@Serializable
data class SysTimeDto(
    val sysTimeZone: String = "51",
    val sysTimecurrentTime: String = "",
    val sysTimeSntpType: String = "manual",
    val internetState: String = "false",
)

@Serializable
data class RemoteWebDto(
    val remoteWebEn: String = "false",
    val remoteWebType: String = "any",
    val remoteWebIP: String = "",
    val remoteWebPort: String = "8888",
)

@Serializable
data class IsWifiClientsDto(
    val isWifiClients: String = "false",
)

data class WanStatusInfo(
    val code: String,
    val message: String,
    val isConnected: Boolean,
    val isConnecting: Boolean,
    val hasIp: Boolean,
)

data class TimeZoneOption(
    val value: String,
    val label: String,
)

@Serializable
data class WizardResponse(
    val lanCfg: LanCfgDto = LanCfgDto(),
    val wanDetection: WanDetectionDto = WanDetectionDto(),
    val wanBasicCfg: WanBasicCfgDto = WanBasicCfgDto(),
    val isWifiClients: IsWifiClientsDto = IsWifiClientsDto(),
    val wifiBasicCfg: WifiBasicCfgDto = WifiBasicCfgDto(),
)

@Serializable
data class WanDetectionDto(
    val wanDetection: String = "detecting",
)
