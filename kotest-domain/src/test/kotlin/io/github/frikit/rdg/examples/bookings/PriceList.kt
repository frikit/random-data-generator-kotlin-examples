/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The hotel's price list as the tests read it, written out again in decimal arithmetic rather than taken from
 * [Pricing], so a test compares the domain's quote with a second, independent calculation.
 */
object PriceList {
    private val cityTax = mapOf(Currency.EUR to "3.00", Currency.GBP to "2.50", Currency.CHF to "3.50")
    private val loyalty = mapOf(LoyaltyTier.NONE to 0, LoyaltyTier.SILVER to 5, LoyaltyTier.GOLD to 10)

    /** What a stay should cost, in cents: room price for every night, less the discount, plus city tax. */
    data class Expected(
        val subtotal: Long,
        val discount: Long,
        val cityTax: Long,
        val total: Long,
    )

    fun discountPercent(
        nights: Int,
        tier: LoyaltyTier,
    ): Int = minOf((if (nights >= 7) 10 else 0) + loyalty.getValue(tier), 15)

    fun expected(
        nightlyRateCents: Long,
        currency: Currency,
        nights: Int,
        guests: Int,
        tier: LoyaltyTier,
    ): Expected {
        val subtotal = BigDecimal.valueOf(nightlyRateCents).movePointLeft(2).multiply(BigDecimal(nights))
        val discount =
            subtotal
                .multiply(BigDecimal(discountPercent(nights, tier)))
                .divide(BigDecimal(100))
                .setScale(2, RoundingMode.HALF_UP)
        val tax = BigDecimal(cityTax.getValue(currency)).multiply(BigDecimal(guests * nights))
        val total = subtotal - discount + tax
        return Expected(subtotal.cents(), discount.cents(), tax.cents(), total.cents())
    }

    fun expected(request: BookingRequest): Expected =
        expected(
            nightlyRateCents = request.room.nightlyRate.cents,
            currency = request.room.nightlyRate.currency,
            nights = request.period.nightsCounted(),
            guests = request.guests,
            tier = request.guest.tier,
        )

    private fun BigDecimal.cents(): Long = movePointRight(2).longValueExact()
}

/** The nights of a stay, counted date by date rather than taken from [StayPeriod.nights]. */
fun StayPeriod.nightsCounted(): Int = checkIn.datesUntil(checkOut).count().toInt()

/** The quote in cents, to compare with [PriceList.Expected]. */
fun Quote.inCents(): PriceList.Expected = PriceList.Expected(subtotal.cents, discount.cents, cityTax.cents, total.cents)
