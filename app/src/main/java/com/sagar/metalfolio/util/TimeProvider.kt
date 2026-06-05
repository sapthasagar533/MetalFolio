package com.sagar.metalfolio.util

/** Clock abstraction so staleness/throttle policies are unit-testable. */
fun interface TimeProvider {
    fun nowMillis(): Long
}

object SystemTimeProvider : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
