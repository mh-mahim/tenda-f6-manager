package com.tendaf6.manager.engine

import com.tendaf6.manager.core.router.WifiScanItemDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V2EnginesTest {

    @Test
    fun logDiffEngine_parsesRealTendaSyslogSample() {
        val sample = """
            #This file shows the router's system log.
            001  1970-01-01 00:00:00             main System start
            005  1970-01-01 00:00:02             main DHCPD start!
            019  1970-01-01 00:00:34           pppoe0 Enter PPPOE_CONNECTED, session_id = 33474
            027  2026-12-20 11:13:56             SNTP update time success
        """.trimIndent()
        val parsed = LogDiffEngine.parseSyslog(sample, capturedAtMs = 1000L)
        assertEquals(4, parsed.size)
        assertEquals("SYSTEM", parsed[0].category)
        assertTrue(LogDiffEngine.isRebootMarker(parsed[0]))
        assertEquals("DHCP", parsed[1].category)
        assertEquals("PPPoE", parsed[2].category)
        assertEquals("SNTP", parsed[3].category)
        assertEquals(19, parsed[2].lineNumber)
        assertEquals("1970-01-01 00:00:34", parsed[2].routerTimestamp)
    }

    @Test
    fun channelOptimizer_recommendsCleanestNonOverlappingChannel() {
        val networks = listOf(
            WifiScanItemDto(wifiScanSSID = "N1", wifiScanChannel = "1", wifiScanSignalStrength = "-45"),
            WifiScanItemDto(wifiScanSSID = "N2", wifiScanChannel = "2", wifiScanSignalStrength = "-55"),
            WifiScanItemDto(wifiScanSSID = "N3", wifiScanChannel = "6", wifiScanSignalStrength = "-50"),
        )
        val rec = ChannelOptimizer.analyze(networks, maxChannel = 11)
        assertEquals(11, rec.bestChannel)
        assertEquals(3, rec.scannedCount)
    }

    @Test
    fun qrCodeGenerator_buildsValidWifiPayload() {
        val wpa = QrCodeGenerator.buildWifiPayload("MyHomeWiFi", "pass;123", "wpa&wpa2", hidden = false)
        assertEquals("WIFI:T:WPA;S:MyHomeWiFi;P:pass\\;123;;", wpa)

        val open = QrCodeGenerator.buildWifiPayload("GuestWiFi", "", "none", hidden = true)
        assertEquals("WIFI:T:nopass;S:GuestWiFi;H:true;;", open)
    }

    @Test
    fun appUpdateChecker_comparesSemverProperly() {
        assertEquals(true, AppUpdateChecker.isNewerVersion("v1.0.2", "1.0.1"))
        assertEquals(true, AppUpdateChecker.isNewerVersion("v1.0.10", "1.0.2"))
        assertEquals(true, AppUpdateChecker.isNewerVersion("v1.1.0", "1.0.9"))
        assertEquals(false, AppUpdateChecker.isNewerVersion("v1.0.2", "1.0.2"))
        assertEquals(false, AppUpdateChecker.isNewerVersion("v1.0.1", "1.0.2"))
        assertEquals(false, AppUpdateChecker.isNewerVersion("invalid", "1.0.2"))
    }
}
