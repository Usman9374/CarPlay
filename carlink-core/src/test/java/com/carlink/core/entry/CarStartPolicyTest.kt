package com.carlink.core.entry

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarStartPolicyTest {
    private val policy = CarStartPolicy()

    @Test fun oneIgnitionStartsOnceHoweverManySignalsItSends() {
        assertTrue(policy.starts(1_000))
        assertFalse("screen on right after the quick boot", policy.starts(1_500))
        assertFalse(policy.starts(1_000 + CarStartPolicy.BURST_MILLIS - 1))
        assertTrue("the next drive", policy.starts(1_000 + CarStartPolicy.BURST_MILLIS))
    }

    /** The clock counts from the boot, so the first signal can come at any value, zero included. */
    @Test fun theFirstSignalAlwaysCounts() = assertTrue(policy.starts(0))

    @Test fun aLongDarkScreenIsAStoppedCarAShortOneIsNot() {
        assertFalse("never went off", policy.screenOnIsStart(500_000))
        policy.screenOff(0)
        assertFalse("blanked for a moment", policy.screenOnIsStart(CarStartPolicy.SCREEN_OFF_MILLIS - 1))
        assertFalse("each dark period counts once", policy.screenOnIsStart(CarStartPolicy.SCREEN_OFF_MILLIS * 2))
        policy.screenOff(1_000)
        assertTrue(policy.screenOnIsStart(1_000 + CarStartPolicy.SCREEN_OFF_MILLIS))
    }
}
