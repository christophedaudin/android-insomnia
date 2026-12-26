package com.christophe.insomnia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConfigRulesTest {
    @Test
    fun parseInterval_acceptsBoundsAndRejectsOutsideRange() {
        assertEquals(1, ConfigRules.parseInterval("1"))
        assertEquals(1440, ConfigRules.parseInterval("1440"))
        assertEquals(10, ConfigRules.parseInterval("  10  "))
        assertNull(ConfigRules.parseInterval("0"))
        assertNull(ConfigRules.parseInterval("1441"))
        assertNull(ConfigRules.parseInterval("-5"))
        assertNull(ConfigRules.parseInterval(""))
        assertNull(ConfigRules.parseInterval("abc"))
    }

    @Test
    fun parsePulseSeconds_acceptsBoundsAndRejectsOutsideRange() {
        assertEquals(1, ConfigRules.parsePulseSeconds("1"))
        assertEquals(5, ConfigRules.parsePulseSeconds("5"))
        assertNull(ConfigRules.parsePulseSeconds("0"))
        assertNull(ConfigRules.parsePulseSeconds("6"))
        assertNull(ConfigRules.parsePulseSeconds(""))
        assertNull(ConfigRules.parsePulseSeconds("2.5"))
    }

    @Test
    fun nextTriggerAt_addsIntervalToCurrentTime() {
        val now = 1_000_000L

        assertEquals(now + 600_000L, ConfigRules.nextTriggerAt(now, 10))
        assertEquals(now + 60_000L, ConfigRules.nextTriggerAt(now, 1))
        assertEquals(now + 86_400_000L, ConfigRules.nextTriggerAt(now, 1440))
    }
}
