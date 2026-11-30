/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

/** The currencies the hotel quotes in. */
enum class Currency {
    EUR,
    GBP,
    CHF,
}

/**
 * An amount in minor units (cents) of one currency. An amount is never negative, and two amounts of different
 * currencies never meet in one calculation.
 */
data class Money(
    val cents: Long,
    val currency: Currency,
) : Comparable<Money> {
    init {
        require(cents >= 0) { "an amount is never negative, got $cents cents" }
    }

    operator fun plus(other: Money): Money = Money(Math.addExact(cents, same(other).cents), currency)

    /** The difference, which must not be negative. */
    operator fun minus(other: Money): Money = Money(cents - same(other).cents, currency)

    operator fun times(factor: Int): Money = Money(Math.multiplyExact(cents, factor.toLong()), currency)

    /** The given percentage of this amount, rounded half up to a whole cent. */
    fun percent(percent: Int): Money {
        require(percent in 0..100) { "a percentage is between 0 and 100, got $percent" }
        return Money((Math.multiplyExact(cents, percent.toLong()) + 50) / 100, currency)
    }

    override fun compareTo(other: Money): Int = cents.compareTo(same(other).cents)

    override fun toString(): String = "%d.%02d %s".format(cents / 100, cents % 100, currency)

    private fun same(other: Money): Money {
        require(other.currency == currency) { "cannot combine $currency with ${other.currency}" }
        return other
    }

    companion object {
        fun zero(currency: Currency): Money = Money(0, currency)
    }
}
