package com.sagar.metalfolio.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * INR formatting with Indian digit grouping (lakh/crore): ₹12,34,567.
 *
 * Grouping is hand-rolled (last group of 3, then groups of 2) because
 * java.text.DecimalFormat honours secondary grouping only on ICU-backed
 * platforms (Android) and silently falls back to western grouping on the
 * desktop JVM - which would make tests and devices disagree.
 */
object InrFormat {

    /**
     * @param decimals fixed fraction digits (0 for whole-rupee display,
     *   2 for per-unit prices)
     */
    fun format(amount: Double, decimals: Int = 0): String {
        val rounded = BigDecimal.valueOf(amount).setScale(decimals, RoundingMode.HALF_UP)
        val negative = rounded.signum() < 0 // signum of the ROUNDED value: -0.4 at 0dp is plain ₹0
        val plain = rounded.abs().toPlainString()

        val dotIndex = plain.indexOf('.')
        val intPart = if (dotIndex >= 0) plain.substring(0, dotIndex) else plain
        val fracPart = if (dotIndex >= 0) plain.substring(dotIndex) else ""

        val grouped = groupIndian(intPart)
        return (if (negative) "-₹" else "₹") + grouped + fracPart
    }

    private fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val tail = digits.takeLast(3)
        val head = digits.dropLast(3)
        val headGroups = ArrayDeque<String>()
        var end = head.length
        while (end > 0) {
            val start = maxOf(0, end - 2)
            headGroups.addFirst(head.substring(start, end))
            end = start
        }
        return headGroups.joinToString(",") + "," + tail
    }
}
