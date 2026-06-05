package com.sagar.metalfolio.util

import java.math.BigDecimal

/** Doubles rendered back into editable text exactly as a user would type them. */
object DecimalText {

    fun editText(value: Double): String =
        // stripTrailingZeros alone yields scientific notation ("1E+1" for 10.0);
        // toPlainString keeps it typeable.
        BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}
