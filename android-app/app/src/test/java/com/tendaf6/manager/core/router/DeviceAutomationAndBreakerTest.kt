package com.tendaf6.manager.core.router

import com.tendaf6.manager.data.KnownDeviceEntity
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceAutomationAndBreakerTest {

    @Test
    fun fairMode_skipsLocalAndVipDevices() {
        val qos = QosResponse(
            localhost = LocalhostDto(localhostMAC = "00:11:22:33:44:00", localhost = "192.168.0.110"),
            onlineList = listOf(
                OnlineDeviceDto(qosListHostname = "LocalPC", qosListIP = "192.168.0.110", qosListMac = "00:11:22:33:44:00"),
                OnlineDeviceDto(qosListHostname = "VipPhone", qosListIP = "192.168.0.111", qosListMac = "00:11:22:33:44:02"),
                OnlineDeviceDto(qosListHostname = "GuestPhone", qosListIP = "192.168.0.112", qosListMac = "00:11:22:33:44:04"),
            ),
        )
        val (rows, count) = DeviceAutomationLogic.buildFairModeRows(
            qos = qos,
            vipMacs = setOf("00:11:22:33:44:02"),
            downLimitKbps = 256,
            upLimitKbps = 128,
        )
        assertEquals(1, count)
        assertEquals(38528, rows[0].downLimitKbps)
        assertEquals(38528, rows[1].downLimitKbps)
        assertEquals(256, rows[2].downLimitKbps)
        assertEquals(128, rows[2].upLimitKbps)
    }

    @Test
    fun findNewUnknownDevices_detectsOnlyNewNonLocalMacs() {
        val online = listOf(
            OnlineDeviceDto(qosListMac = "aa:bb:cc:dd:ee:00"),
            OnlineDeviceDto(qosListMac = "aa:bb:cc:dd:ee:02"),
            OnlineDeviceDto(qosListMac = "aa:bb:cc:dd:ee:04"),
        )
        val known = mapOf(
            "AA:BB:CC:DD:EE:02" to KnownDeviceEntity("AA:BB:CC:DD:EE:02", "Known", "", true, false, 0, 0),
        )
        val found = DeviceAutomationLogic.findNewUnknownDevices(online, known, "AA:BB:CC:DD:EE:00")
        assertEquals(1, found.size)
        assertEquals("AA:BB:CC:DD:EE:04", found[0].macUpper)
    }

    @Test
    fun safetyBreaker_backsOffAfterTwoFailures() {
        var now = 1_000L
        val breaker = RouterSafetyBreaker(clock = { now })
        breaker.recordTimeoutFailure("t1")
        assertFalse(breaker.state.value.isOpen(now))
        breaker.recordTimeoutFailure("t2")
        assertTrue(breaker.state.value.isOpen(now))
        assertEquals(15L, breaker.state.value.remainingSeconds(now))
        now += 16_000L
        assertFalse(breaker.state.value.isOpen(now))
        breaker.recordTimeoutFailure("t3")
        assertEquals(60L, breaker.state.value.remainingSeconds(now))
        breaker.recordSuccess()
        assertEquals(0, breaker.state.value.consecutiveFailures)
    }

    @Test
    fun probeRouter_detectsLockedTendaF6() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when {
                    request.path == "/" -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""<!DOCTYPE html><html><title>Tenda | LOGIN</title><form action="/login/Auth"></form></html>""")
                    request.path == "/js/libs/macro_config.js" -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""var CONFIG_TENDA_APP="n";var CONFIG_MBSSID="y";""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val client = TendaApiClient(
                requestQueue = RouterRequestQueue(minGapMs = 0L),
                customBaseUrl = server.url("").toString().trimEnd('/'),
            )
            val res = client.probeRouter("127.0.0.1:${server.port}")
            assertEquals(ProbeStatus.TENDA_LOCKED, res.status)
            assertEquals("n", res.detectedFlags["CONFIG_TENDA_APP"])
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun probeRouter_detectsUnlockedTendaF6() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when {
                    request.path == "/" -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""<!DOCTYPE html><html><title>Tenda Wireless Router</title><ul id="sub-menu"></ul></html>""")
                    request.path == "/js/libs/macro_config.js" -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""var CONFIG_TENDA_APP="n";var CONFIG_MBSSID="y";""")
                    request.path?.startsWith("/goform/getHomePageInfo") == true -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"loginAuth":{"hasLoginPwd":"false","username":"admin"},"wifiRelay":{"wifiRelayType":"disabled"}}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val client = TendaApiClient(
                requestQueue = RouterRequestQueue(minGapMs = 0L),
                customBaseUrl = server.url("").toString().trimEnd('/'),
            )
            val res = client.probeRouter("127.0.0.1:${server.port}")
            assertEquals(ProbeStatus.TENDA_UNLOCKED, res.status)
        } finally {
            server.shutdown()
        }
    }
}
