package com.tahmidx.vpn

import com.tahmidx.vpn.data.local.OvpnMetadataParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OvpnMetadataParserTest {

    @Test
    fun parse_extractsHostPortAndProto() {
        val config = """
            # Sample client profile
            client
            dev tun
            proto udp
            remote gw-sg.example.org 1195
            remote-cert-tls server
            <ca>
            remote ignored-inside-block.example.org 9999
            proto tcp
            </ca>
        """.trimIndent()

        val meta = OvpnMetadataParser.parse(config)

        assertEquals("gw-sg.example.org", meta.host)
        assertEquals(1195, meta.port)
        assertEquals("udp", meta.protocol)
        assertEquals("gw-sg.example.org:1195", meta.endpointLabel)
    }

    @Test
    fun parse_defaultsPortTo1194AndNormalizesRemoteProtoOverride() {
        val config = """
            client
            proto udp4
            remote edge.example.net 443 tcp-client # inline comment
        """.trimIndent()

        val meta = OvpnMetadataParser.parse(config)

        assertEquals("edge.example.net", meta.host)
        assertEquals(443, meta.port)
        assertEquals("tcp", meta.protocol)
    }

    @Test
    fun parse_usesDefaultPortWhenOmitted() {
        val config = """
            client
            remote node.example.com
        """.trimIndent()

        val meta = OvpnMetadataParser.parse(config)

        assertEquals("node.example.com", meta.host)
        assertEquals(1194, meta.port)
        assertEquals("openvpn", meta.protocol)
        assertEquals("node.example.com:1194", meta.endpointLabel)
    }

    @Test
    fun parse_handlesMissingRemoteCleanly() {
        val meta = OvpnMetadataParser.parse("client\ndev tun\n")

        assertEquals("", meta.host)
        assertEquals(0, meta.port)
        assertEquals("openvpn", meta.protocol)
        assertNull(meta.endpointLabel)
    }
}
