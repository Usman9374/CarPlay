package com.carlink.core.detect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutochipsTest {
    private fun autochips(vararg fields: String?) = HeadUnitDetector.isAutochips(fields.toList())

    /** Build values from CarLink's reports #156 (AC8257), #164 and #166 (AC8227L). */
    @Test fun autochipsStereosAreFound() {
        assertTrue(autochips("ac8257", "ac8257_demo_1g_32", null, null))
        assertTrue(autochips("ac8227l", "unknown", null, null))
        assertTrue(autochips("mt8167", null, "ac8257", null))
    }

    @Test fun otherDevicesAreNot() {
        assertFalse(autochips("mt8163", "sp9853i_1h10_vmm", "ums512", null))
        assertFalse(autochips("ranchu", "goldfish_arm64", "", null))
        assertFalse("a code that only contains the letters", autochips("mac8257x", null, null, null))
        assertFalse(autochips(null, null, null, null))
    }
}
