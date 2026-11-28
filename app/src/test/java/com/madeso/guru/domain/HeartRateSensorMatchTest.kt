package com.madeso.guru.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartRateSensorMatchTest {
    @Test
    fun sameAddressMatches() {
        assertTrue(HeartRate.isSameSensor("AA:BB:CC:DD:EE:FF", "Polar H10", "aa:bb:cc:dd:ee:ff", null))
    }

    @Test
    fun newAddressMatchesByName() {
        assertTrue(HeartRate.isSameSensor("AA:BB:CC:DD:EE:FF", "Fitbit Air", "11:22:33:44:55:66", "Fitbit Air"))
        assertFalse(HeartRate.isSameSensor("AA:BB:CC:DD:EE:FF", "Fitbit Air", "11:22:33:44:55:66", "Polar H10"))
    }

    @Test
    fun sensorsSavedWithoutANameOnlyMatchByAddress() {
        // A sensor without a name was saved under its address.
        assertFalse(HeartRate.isSameSensor("AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF", "11:22:33:44:55:66", "AA:BB:CC:DD:EE:FF"))
        assertFalse(HeartRate.isSameSensor("AA:BB:CC:DD:EE:FF", "", "11:22:33:44:55:66", ""))
    }
}
