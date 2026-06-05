package com.sagar.metalfolio.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** Doubles rendered back into editable text exactly as a user would type them. */
class DecimalTextTest {

    @Test
    fun `whole numbers lose the trailing point zero`() {
        // The trap case: stripTrailingZeros() alone yields "1E+1" for 10.0.
        assertEquals("10", DecimalText.editText(10.0))
        assertEquals("70000", DecimalText.editText(70_000.0))
    }

    @Test
    fun `fractions keep exactly their significant digits`() {
        assertEquals("10.5", DecimalText.editText(10.5))
        assertEquals("0.123", DecimalText.editText(0.123))
        assertEquals("12.3456", DecimalText.editText(12.3456))
    }

    @Test
    fun `zero is plain zero`() {
        assertEquals("0", DecimalText.editText(0.0))
    }
}
