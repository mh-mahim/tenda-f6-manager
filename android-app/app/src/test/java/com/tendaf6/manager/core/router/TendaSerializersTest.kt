package com.tendaf6.manager.core.router

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TendaSerializersTest {

    @Test
    fun encodePasswordBase64_matchesFirmware() {
        assertEquals("bXlTZWNyZXRQYXNz", TendaSerializers.encodePasswordBase64("mySecretPass"))
        assertEquals("MTIzNDU2Nzg=", TendaSerializers.encodePasswordBase64("12345678"))
    }

    @Test
    fun normalizeLimitForRouter_handlesMagicValues() {
        assertEquals(38528, TendaSerializers.normalizeLimitForRouter(38528, true, false))
        assertEquals(38528, TendaSerializers.normalizeLimitForRouter(40000, true, false))
        assertEquals(38528, TendaSerializers.normalizeLimitForRouter(0, true, true))
        assertEquals(256, TendaSerializers.normalizeLimitForRouter(256, true, false))
        assertEquals(0, TendaSerializers.normalizeLimitForRouter(512, false, false))
    }

    @Test
    fun buildSetQosPayload_omitsMacFilterInPassMode() {
        val allowed = listOf(
            QosDeviceRow("Phone", "My Phone", "aa:bb:cc:dd:ee:02", 38528, 256, true)
        )
        val blocked = listOf(
            QosDeviceRow("Guest", "", "aa:bb:cc:dd:ee:04", 0, 0, false)
        )
        val denyPayload = TendaSerializers.buildSetQosPayload(allowed, blocked, "deny")
        assertTrue(denyPayload.containsKey("module2"))
        assertEquals("Phone\tMy Phone\tAA:BB:CC:DD:EE:02\t38528\t256\ttrue", denyPayload["onlineList"])
        assertEquals("Guest\t\tAA:BB:CC:DD:EE:04\t0\t0\tfalse", denyPayload["macFilterList"])

        val passPayload = TendaSerializers.buildSetQosPayload(allowed, blocked, "pass")
        assertFalse(passPayload.containsKey("module2"))
    }

    @Test
    fun serializePortList_matchesTendaFormat() {
        val entries = listOf(
            PortForwardEntryDto("192.168.0.10", "80", "8080", "tcp"),
            PortForwardEntryDto("192.168.0.11", "443", "8443", "both"),
        )
        assertEquals(
            "192.168.0.10;80;8080;tcp~192.168.0.11;443;8443;both",
            TendaSerializers.serializePortList(entries),
        )
    }

    @Test
    fun decodeWanStatus_parsesConnectedAndErrorCodes() {
        val connected = TendaSerializers.decodeWanStatus("13103061")
        assertTrue(connected.isConnected)
        assertTrue(connected.hasIp)
        assertEquals("Connected", connected.message)

        val authFail = TendaSerializers.decodeWanStatus("11003071")
        assertFalse(authFail.isConnected)
        assertFalse(authFail.hasIp)
        assertTrue(authFail.message.contains("authentication failed", ignoreCase = true))
    }

    @Test
    fun validationHelpers_checkIpMacPort() {
        assertTrue(TendaSerializers.isValidIp("192.168.0.11"))
        assertFalse(TendaSerializers.isValidIp("999.168.0.1"))
        assertTrue(TendaSerializers.isValidMac("44:91:60:52:f5:9d"))
        assertFalse(TendaSerializers.isValidMac("01:00:5e:00:00:01")) // multicast odd second char
        assertFalse(TendaSerializers.isValidMac("00:00:00:00:00:00"))
        assertTrue(TendaSerializers.isValidPort("8080"))
        assertFalse(TendaSerializers.isValidPort("70000"))
        assertTrue(TendaSerializers.isIpInSameSegment("192.168.0.110", "255.255.255.0", "192.168.0.11", "255.255.255.0"))
        assertFalse(TendaSerializers.isIpInSameSegment("192.168.1.10", "255.255.255.0", "192.168.0.11", "255.255.255.0"))
    }

    @Test
    fun parseMacroConfigAndLoginErrors() {
        val flags = TendaSerializers.parseMacroConfig("""var CONFIG_TENDA_APP="n";var CONFIG_MBSSID="y";""")
        assertEquals("n", flags["CONFIG_TENDA_APP"])
        assertEquals("y", flags["CONFIG_MBSSID"])

        assertEquals("10", TendaSerializers.parseLoginErrorCode("http://192.168.0.1/login.html?10"))
        assertNull(TendaSerializers.parseLoginErrorCode("http://192.168.0.1/index.html"))
        assertTrue(TendaSerializers.isSessionTimeoutBody("<!DOCTYPE html><html></html>"))
        assertTrue(TendaSerializers.isSessionTimeoutBody("{}"))
        assertFalse(TendaSerializers.isSessionTimeoutBody("""{"errCode":"0"}"""))
    }
}
