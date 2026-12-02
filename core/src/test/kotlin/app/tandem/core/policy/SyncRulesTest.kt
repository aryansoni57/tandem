// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.policy

import app.tandem.protocol.PacketTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncRulesTest {
    private val on = SyncPolicyConfig(enabled = true)
    private val healthy = PowerState(batteryPercent = 80, charging = false, batterySaver = false, metered = false)

    @Test
    fun nothingPausesWhileThePolicyIsOff() {
        val low = healthy.copy(batteryPercent = 1, batterySaver = true, metered = true)
        assertNull(SyncRules.reason(SyncPolicyConfig(enabled = false, pauseOnMetered = true), low))
    }

    @Test
    fun lowBatteryPausesUntilTheChargerIsIn() {
        assertEquals(PauseReason.LOW_BATTERY, SyncRules.reason(on, healthy.copy(batteryPercent = 14)))
        assertNull(SyncRules.reason(on, healthy.copy(batteryPercent = 15)))
        assertNull(SyncRules.reason(on, healthy.copy(batteryPercent = 5, charging = true)))
    }

    @Test
    fun aThresholdOfZeroTurnsTheBatteryRuleOff() {
        assertNull(SyncRules.reason(on.copy(batteryThreshold = 0), healthy.copy(batteryPercent = 1)))
    }

    @Test
    fun batterySaverPausesUnlessTheRuleIsOff() {
        assertEquals(PauseReason.BATTERY_SAVER, SyncRules.reason(on, healthy.copy(batterySaver = true)))
        assertNull(SyncRules.reason(on.copy(pauseOnBatterySaver = false), healthy.copy(batterySaver = true)))
    }

    @Test
    fun meteredPausesOnlyWhenAsked() {
        assertNull(SyncRules.reason(on, healthy.copy(metered = true)))
        val metered = healthy.copy(metered = true)
        assertEquals(PauseReason.METERED, SyncRules.reason(on.copy(pauseOnMetered = true), metered))
    }

    @Test
    fun onlyBackgroundSyncIsGated() {
        assertTrue(PacketTypes.NOTIFICATION in SyncRules.GATED)
        assertTrue(PacketTypes.CLIPBOARD_CONNECT in SyncRules.GATED)
        assertFalse(PacketTypes.CLIPBOARD in SyncRules.GATED)
        assertFalse(PacketTypes.SHARE_REQUEST in SyncRules.GATED)
        assertFalse(PacketTypes.RUNCOMMAND_REQUEST in SyncRules.GATED)
    }

    @Test
    fun manualSaverGivesManualEvenWhenThePolicyIsOff() {
        val manual = SyncPolicyConfig(enabled = false, manualSaver = true)
        assertEquals(PauseReason.MANUAL, SyncRules.reason(manual, healthy))
    }

    @Test
    fun manualSaverGivesManualWhenChargingWithAFullBattery() {
        val manual = on.copy(manualSaver = true)
        assertEquals(PauseReason.MANUAL, SyncRules.reason(manual, healthy.copy(batteryPercent = 100, charging = true)))
    }

    @Test
    fun manualSaverBeatsLowBattery() {
        val manual = on.copy(manualSaver = true)
        assertEquals(PauseReason.MANUAL, SyncRules.reason(manual, healthy.copy(batteryPercent = 5)))
    }

    @Test
    fun batteryAndSmsAreGatedOnlyForManualSaver() {
        assertTrue(SyncRules.gates(PacketTypes.BATTERY, PauseReason.MANUAL))
        assertTrue(SyncRules.gates(PacketTypes.SMS_MESSAGES, PauseReason.MANUAL))
        assertFalse(SyncRules.gates(PacketTypes.BATTERY, PauseReason.LOW_BATTERY))
        assertFalse(SyncRules.gates(PacketTypes.SMS_MESSAGES, PauseReason.METERED))
    }

    @Test
    fun userStartedPacketsAreNeverGated() {
        for (reason in PauseReason.entries) {
            assertFalse(SyncRules.gates(PacketTypes.CLIPBOARD, reason))
            assertFalse(SyncRules.gates(PacketTypes.SHARE_REQUEST, reason))
        }
    }
}
