package com.tahmidx.vpn

import com.tahmidx.vpn.data.protocol.InMemoryProtocolPreferencesStore
import com.tahmidx.vpn.data.protocol.OpenVpnTransport
import com.tahmidx.vpn.data.protocol.PortValidationResult
import com.tahmidx.vpn.data.protocol.ProtocolPortValidator
import com.tahmidx.vpn.data.protocol.VpnProtocol
import com.tahmidx.vpn.ui.protocol.ProtocolViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProtocolViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun validatorRejectsOutOfRangeAndNonNumericPorts() {
        assertTrue(ProtocolPortValidator.validate("") is PortValidationResult.Empty)
        assertTrue(ProtocolPortValidator.validate("abc") is PortValidationResult.Invalid)
        assertTrue(ProtocolPortValidator.validate("0") is PortValidationResult.Invalid)
        assertTrue(ProtocolPortValidator.validate("-443") is PortValidationResult.Invalid)
        assertTrue(ProtocolPortValidator.validate("65536") is PortValidationResult.Invalid)

        assertEquals(PortValidationResult.Valid(1), ProtocolPortValidator.validate("1"))
        assertEquals(PortValidationResult.Valid(443), ProtocolPortValidator.validate(" 443 "))
        assertEquals(PortValidationResult.Valid(51820), ProtocolPortValidator.validate("51820"))
        assertEquals(PortValidationResult.Valid(65535), ProtocolPortValidator.validate("65535"))
    }

    @Test
    fun switchesBetweenOpenVpnAndWireGuardAndUpdatesSummary() = runTest {
        val vm = ProtocolViewModel(InMemoryProtocolPreferencesStore())
        advanceUntilIdle()

        assertEquals("OpenVPN · UDP · 1194", vm.state.value.preferences.summaryLabel)

        vm.selectOpenVpnTransport(OpenVpnTransport.TCP)
        advanceUntilIdle()
        assertEquals("OpenVPN · TCP · 443", vm.state.value.preferences.summaryLabel)

        vm.selectProtocol(VpnProtocol.WIREGUARD)
        advanceUntilIdle()
        assertEquals(VpnProtocol.WIREGUARD, vm.state.value.preferences.protocol)
        assertEquals("WireGuard · 51820", vm.state.value.preferences.summaryLabel)
        assertNotNull(vm.state.value.statusMessage)
    }

    @Test
    fun appliesValidCustomPortPresetAndResetsToDefault() = runTest {
        val vm = ProtocolViewModel(InMemoryProtocolPreferencesStore())
        advanceUntilIdle()

        vm.setUseCustomPort(true)
        vm.onPortInputChange("70000")
        assertNotNull(vm.state.value.portError)

        vm.applyCustomPort()
        advanceUntilIdle()
        assertNull(vm.state.value.preferences.customPort)

        vm.onPortInputChange("8443")
        assertNull(vm.state.value.portError)
        vm.applyCustomPort()
        advanceUntilIdle()
        assertEquals(8443, vm.state.value.preferences.effectivePort)
        assertEquals("OpenVPN · UDP · 8443", vm.state.value.preferences.summaryLabel)

        vm.selectPresetPort(443)
        advanceUntilIdle()
        assertEquals(443, vm.state.value.preferences.customPort)
        assertTrue(vm.state.value.preferences.useCustomPort)

        vm.resetDefaultPort()
        advanceUntilIdle()
        assertFalse(vm.state.value.preferences.useCustomPort)
        assertNull(vm.state.value.preferences.customPort)
        assertEquals(1194, vm.state.value.preferences.effectivePort)
    }
}
