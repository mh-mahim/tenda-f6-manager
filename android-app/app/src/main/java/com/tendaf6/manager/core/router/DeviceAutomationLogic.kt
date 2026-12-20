package com.tendaf6.manager.core.router

import com.tendaf6.manager.data.KnownDeviceEntity

/**
 * Pure domain helpers for unknown-device detection and bulk speed profile generation.
 * Easily unit-tested without Android runtime.
 */
object DeviceAutomationLogic {

    /**
     * Returns newly observed online devices whose MACs are not yet marked trusted (and not previously seen).
     */
    fun findNewUnknownDevices(
        onlineList: List<OnlineDeviceDto>,
        knownByMac: Map<String, KnownDeviceEntity>,
        localMac: String,
    ): List<OnlineDeviceDto> {
        val localNorm = TendaSerializers.normalizeMac(localMac)
        return onlineList.filter { dev ->
            val mac = TendaSerializers.normalizeMac(dev.qosListMac)
            if (mac == localNorm) return@filter false
            val existing = knownByMac[mac]
            existing == null
        }
    }

    /**
     * Builds updated setQos rows for "Fair Mode" (caps all non-VIP, non-local devices).
     * Respects router hard cap of MAX_QOS_LIMITED_DEVICES (20).
     */
    fun buildFairModeRows(
        qos: QosResponse,
        vipMacs: Set<String>,
        downLimitKbps: Int,
        upLimitKbps: Int,
    ): Pair<List<QosDeviceRow>, Int> {
        val localIp = qos.localhost.localhost
        val localMac = TendaSerializers.normalizeMac(qos.localhost.localhostMAC)
        val vipNorm = vipMacs.map { TendaSerializers.normalizeMac(it) }.toSet()
        var limitedCount = 0

        val rows = qos.onlineList.map { dev ->
            val mac = TendaSerializers.normalizeMac(dev.qosListMac)
            val isLocal = dev.qosListIP == localIp || mac == localMac
            val isVip = vipNorm.contains(mac)
            if (isLocal || isVip || limitedCount >= TendaConstants.MAX_QOS_LIMITED_DEVICES) {
                QosDeviceRow(
                    hostname = dev.qosListHostname,
                    remark = dev.qosListRemark,
                    mac = mac,
                    upLimitKbps = dev.upLimitKbps,
                    downLimitKbps = dev.downLimitKbps,
                    access = true,
                )
            } else {
                limitedCount++
                QosDeviceRow(
                    hostname = dev.qosListHostname,
                    remark = dev.qosListRemark,
                    mac = mac,
                    upLimitKbps = TendaSerializers.normalizeLimitForRouter(upLimitKbps, true, false),
                    downLimitKbps = TendaSerializers.normalizeLimitForRouter(downLimitKbps, true, false),
                    access = true,
                )
            }
        }
        return rows to limitedCount
    }

    fun buildUnlimitedRows(qos: QosResponse): List<QosDeviceRow> {
        return qos.onlineList.map { dev ->
            QosDeviceRow(
                hostname = dev.qosListHostname,
                remark = dev.qosListRemark,
                mac = TendaSerializers.normalizeMac(dev.qosListMac),
                upLimitKbps = TendaConstants.NO_LIMIT_VALUE,
                downLimitKbps = TendaConstants.NO_LIMIT_VALUE,
                access = true,
            )
        }
    }

    fun blockedRowsFromMacFilter(macFilter: MacFilterDto): List<QosDeviceRow> {
        return macFilter.macFilterList
            .filter { it.filterMode != "pass" }
            .map { entry ->
                QosDeviceRow(
                    hostname = entry.hostname,
                    remark = entry.remark,
                    mac = TendaSerializers.normalizeMac(entry.mac),
                    upLimitKbps = 0,
                    downLimitKbps = 0,
                    access = false,
                )
            }
    }
}
