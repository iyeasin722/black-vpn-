package com.tahmidx.vpn

import com.tahmidx.vpn.data.protocol.OpenVpnTransport
import com.tahmidx.vpn.data.protocol.ProtocolPreferences
import com.tahmidx.vpn.data.protocol.VpnProtocol
import com.tahmidx.vpn.vpn.OpenVpnProtocolOverride
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenVpnProtocolOverrideTest {

    @Test
    fun leavesWireGuardSelectionUnchanged() {
        val original = """
            client
            proto udp
            remote vpn.example.com 1194
        """.trimIndent()
        val prefs = ProtocolPreferences(
            protocol = VpnProtocol.WIREGUARD,
            openVpnTransport = OpenVpnTransport.TCP,
            useCustomPort = true,
            customPort = 51820,
        )

        assertEquals(original, OpenVpnProtocolOverride.apply(original, prefs))
    }

    @Test
    fun rewritesExistingProtoToTcpClientAndDeduplicatesProtoLines() {
        val original = """
            client
            dev tun
            proto udp
            proto udp6
            remote node1.example.com 1194
        """.trimIndent()
        val prefs = ProtocolPreferences(
            protocol = VpnProtocol.OPENVPN,
            openVpnTransport = OpenVpnTransport.TCP,
            useCustomPort = false,
            customPort = null,
        )

        val result = OpenVpnProtocolOverride.apply(original, prefs)
        val lines = result.lines()
        assertEquals(1, lines.count { it.startsWith("proto ") })
        assertTrue(lines.contains("proto tcp-client"))
        assertTrue(lines.contains("remote node1.example.com 1194"))
    }

    @Test
    fun insertsMissingProtoDirectiveBeforeFirstRemote() {
        val original = """
            client
            dev tun
            remote node1.example.com 1194
            <ca>
            FAKE-CA
            </ca>
        """.trimIndent()
        val prefs = ProtocolPreferences(
            protocol = VpnProtocol.OPENVPN,
            openVpnTransport = OpenVpnTransport.UDP,
        )

        val lines = OpenVpnProtocolOverride.apply(original, prefs).lines()
        val protoIdx = lines.indexOf("proto udp")
        val remoteIdx = lines.indexOfFirst { it.startsWith("remote ") }
        assertTrue(protoIdx in 0 until remoteIdx)
    }

    @Test
    fun insertsMissingProtoBeforeInlineBlockWhenNoRemotePresent() {
        val original = """
            client
            <ca>
            FAKE-CA
            </ca>
        """.trimIndent()
        val prefs = ProtocolPreferences(
            protocol = VpnProtocol.OPENVPN,
            openVpnTransport = OpenVpnTransport.TCP,
        )

        val lines = OpenVpnProtocolOverride.apply(original, prefs).lines()
        val protoIdx = lines.indexOf("proto tcp-client")
        val caIdx = lines.indexOf("<ca>")
        assertTrue(protoIdx in 0 until caIdx)
    }

    @Test
    fun overridesPortOnAllRemoteLinesAndStripsPerRemoteProto() {
        val original = """
            client
            proto udp
            remote gw1.example.com 1194 udp # primary
            remote gw2.example.com 8080 tcp-client
            remote gw3.example.com
        """.trimIndent()
        val prefs = ProtocolPreferences(
            protocol = VpnProtocol.OPENVPN,
            openVpnTransport = OpenVpnTransport.TCP,
            useCustomPort = true,
            customPort = 443,
        )

        val lines = OpenVpnProtocolOverride.apply(original, prefs).lines()
        assertTrue(lines.contains("proto tcp-client"))
        assertTrue(lines.contains("remote gw1.example.com 443"))
        assertTrue(lines.contains("remote gw2.example.com 443"))
        assertTrue(lines.contains("remote gw3.example.com 443"))
        assertFalse(lines.any { it.contains("1194") || it.contains("8080") })
    }

    @Test
    fun usesDefaultPortForRemoteWithoutPortWhenCustomPortDisabled() {
        val original = """
            client
            remote gw.example.com
        """.trimIndent()
        val prefs = ProtocolPreferences(
            protocol = VpnProtocol.OPENVPN,
            openVpnTransport = OpenVpnTransport.TCP,
            useCustomPort = false,
            customPort = 9999,
        )

        val lines = OpenVpnProtocolOverride.apply(original, prefs).lines()
        assertTrue(lines.contains("proto tcp-client"))
        assertTrue(lines.contains("remote gw.example.com 443"))
    }

    @Test
    fun preservesCommentsAndInlineBlocksVerbatim() {
        val original = """
            # proto udp comment
            ; remote commented.example.com 1194
            client
            proto udp
            remote real.example.com 1194
            <ca>
            proto fake
            remote inside-ca.example.com 1234
            </ca>
            <key>
            remote inside-key.example.com 5678
            </key>
        """.trimIndent()
        val prefs = ProtocolPreferences(
            protocol = VpnProtocol.OPENVPN,
            openVpnTransport = OpenVpnTransport.TCP,
            useCustomPort = true,
            customPort = 8443,
        )

        val lines = OpenVpnProtocolOverride.apply(original, prefs).lines()
        assertTrue(lines.contains("# proto udp comment"))
        assertTrue(lines.contains("; remote commented.example.com 1194"))
        assertTrue(lines.contains("proto tcp-client"))
        assertTrue(lines.contains("remote real.example.com 8443"))
        assertTrue(lines.contains("proto fake"))
        assertTrue(lines.contains("remote inside-ca.example.com 1234"))
        assertTrue(lines.contains("remote inside-key.example.com 5678"))
    }

    @Test
    fun applyCharsReturnsOverriddenCopyAndZeroesSource() {
        val source = "client\nproto udp\nremote vpn.example.com 1194".toCharArray()
        val prefs = ProtocolPreferences(
            protocol = VpnProtocol.OPENVPN,
            openVpnTransport = OpenVpnTransport.TCP,
            useCustomPort = true,
            customPort = 443,
        )

        val result = OpenVpnProtocolOverride.applyChars(source, prefs)
        val resultText = String(result)
        assertTrue(resultText.contains("proto tcp-client"))
        assertTrue(resultText.contains("remote vpn.example.com 443"))
        assertTrue(source.all { it == '\u0000' })
    }
}
