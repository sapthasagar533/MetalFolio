package com.sagar.metalfolio.util

import org.junit.Assert.assertEquals
import org.junit.Test

class InrFormatTest {

    @Test
    fun `lakh-crore grouping for whole rupees`() {
        assertEquals("₹12,34,567", InrFormat.format(1234567.0))
    }

    @Test
    fun `crore-scale grouping`() {
        assertEquals("₹1,23,45,679", InrFormat.format(12345678.9)) // rounded to whole ₹
    }

    @Test
    fun `two decimals for per-unit prices`() {
        assertEquals("₹6,200.00", InrFormat.format(6200.0, decimals = 2))
        assertEquals("₹6,477.21", InrFormat.format(6477.21, decimals = 2))
    }

    @Test
    fun `small amounts have no grouping`() {
        assertEquals("₹950", InrFormat.format(950.0))
    }

    @Test
    fun `negative amounts carry a leading minus`() {
        assertEquals("-₹5,000", InrFormat.format(-5000.0))
    }

    @Test
    fun `zero formats clean`() {
        assertEquals("₹0", InrFormat.format(0.0))
    }
}
