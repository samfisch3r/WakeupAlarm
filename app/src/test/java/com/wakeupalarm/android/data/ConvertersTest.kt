package com.wakeupalarm.android.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun emptySetRoundTrips() {
        val serialized = converters.fromIntSet(emptySet())
        assertEquals("", serialized)
        assertEquals(emptySet<Int>(), converters.toIntSet(serialized))
    }

    @Test
    fun daysSetRoundTrips() {
        val days = setOf(1, 3, 5, 7)
        val serialized = converters.fromIntSet(days)
        assertEquals(days, converters.toIntSet(serialized))
    }

    @Test
    fun malformedValuesAreIgnored() {
        assertEquals(setOf(1, 5), converters.toIntSet("1,abc,,5"))
    }
}
