package com.tendaf6.manager.core.router

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WizardTest {

    @Test
    fun isQuickSetResponse_detectsPostResetHtml() {
        assertTrue(TendaSerializers.isQuickSetResponse("http://192.168.0.1/quickset.html", ""))
        assertTrue(TendaSerializers.isQuickSetResponse("http://192.168.0.1/", """<script src="js/quickset.js"></script>"""))
        assertTrue(TendaSerializers.isQuickSetResponse("http://192.168.0.1/", """<div id="quickSetWrap"></div>"""))
        assertFalse(TendaSerializers.isQuickSetResponse("http://192.168.0.1/login.html", """<form action="/login/Auth"></form>"""))
    }

    @Test
    fun buildSetWizardPayload_formatsPppoeDhcpAndOpenWifi() {
        val pppoe = TendaSerializers.buildSetWizardPayload(
            wifiSsid = "MyHome",
            wifiPwd = "secret1234",
            wanType = "pppoe",
            utcOffsetHours = 6,
            pppoeUser = "ispuser",
            pppoePwd = "isppass",
        )
        assertEquals("wifiBasicCfg", pppoe["module1"])
        assertEquals("wanBasicCfg", pppoe["module2"])
        assertEquals("synSysTime", pppoe["module3"])
        assertEquals("pppoe", pppoe["wanType"])
        assertEquals("ispuser", pppoe["wanPPPoEUser"])
        assertEquals("6", pppoe["sysTimeZone"])
        assertFalse(pppoe.containsKey("wifiNoPwd"))

        val openDhcp = TendaSerializers.buildSetWizardPayload(
            wifiSsid = "OpenNet",
            wifiPwd = "",
            wanType = "dhcp",
            utcOffsetHours = 6,
        )
        assertEquals("true", openDhcp["wifiNoPwd"])
        assertEquals("dhcp", openDhcp["wanType"])
        assertFalse(openDhcp.containsKey("wanPPPoEUser"))

        val wifiOnly = TendaSerializers.buildSetWizardPayload(
            wifiSsid = "Home",
            wifiPwd = "12345678",
            wanType = "pppoe",
            utcOffsetHours = 6,
            wirelessOnly = true,
        )
        assertEquals("synSysTime", wifiOnly["module2"])
        assertFalse(wifiOnly.containsKey("wanType"))
    }

    @Test
    fun probeRouter_detectsUnconfiguredQuicksetRedirect() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/" -> MockResponse()
                        .setResponseCode(302)
                        .addHeader("Location", "/quickset.html")
                    "/quickset.html" -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""<!DOCTYPE html><html><title>Tenda | Quick Setup</title><div id="quickSetWrap"></div><script src="js/quickset.js"></script></html>""")
                    "/js/libs/macro_config.js" -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""var CONFIG_TENDA_APP="n";var CONFIG_PPPOE_SERVER="y";""")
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
            assertEquals(ProbeStatus.TENDA_UNCONFIGURED, res.status)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun getAndSetWizard_roundTripWorks() = runTest {
        val server = MockWebServer()
        var lastSetBody = ""
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when {
                    request.path?.startsWith("/goform/getWizard") == true -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"lanCfg":{"lanIP":"192.168.0.1","lanMask":"255.255.255.0"},"wanDetection":{"wanDetection":"pppoe"},"wanBasicCfg":{"wanPPPoEUser":"","wanPPPoEPwd":""},"isWifiClients":{"isWifiClients":"true"},"wifiBasicCfg":{"wifiSSID":"Tenda_06C3A0","wifiPwd":""}}""")
                    request.path == "/goform/setWizard" -> {
                        lastSetBody = request.body.readUtf8()
                        MockResponse().setResponseCode(200).setBody("""{"errCode":"0"}""")
                    }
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
            val wiz = client.getWizard("127.0.0.1:${server.port}")
            assertEquals("pppoe", wiz.wanDetection.wanDetection)
            assertEquals("Tenda_06C3A0", wiz.wifiBasicCfg.wifiSSID)

            val payload = TendaSerializers.buildSetWizardPayload(
                wifiSsid = "MyWiFi",
                wifiPwd = "pass12345",
                wanType = "pppoe",
                utcOffsetHours = 6,
                pppoeUser = "u1",
                pppoePwd = "p1",
            )
            client.setWizard("127.0.0.1:${server.port}", payload)
            assertTrue(lastSetBody.contains("wanType=pppoe"))
            assertTrue(lastSetBody.contains("wifiSSID=MyWiFi"))
            assertTrue(lastSetBody.contains("sysTimeZone=6"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun probeRouter_doesNotLoopIntoWizardWhenIndexHtmlIsServed() = runTest {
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
                    request.path?.startsWith("/goform/getWizard") == true -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"wanDetection":{"wanDetection":"pppoe"}}""")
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
