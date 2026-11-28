package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GearIconTest {
    @Test
    fun missingOrUnknownNamesUseTheKindIcon() {
        assertEquals(GearIcon.KIND, GearIcon.fromName(null))
        assertEquals(GearIcon.KIND, GearIcon.fromName("NO_SUCH_ICON"))
        assertEquals(GearIcon.WATCH, GearIcon.fromName("WATCH"))
    }
}
