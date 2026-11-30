/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

/** What a stay costs: the room for every night, less the discount, plus the city tax. */
data class Quote(
    val subtotal: Money,
    val discount: Money,
    val cityTax: Money,
    val total: Money,
)

/**
 * The hotel's prices. A stay of [LONG_STAY_NIGHTS] nights or more gets [LONG_STAY_PERCENT] off the room price, a
 * loyalty tier adds its own percentage, and the two together never exceed [MAX_DISCOUNT_PERCENT]. The city tax is
 * charged per guest and night, in the room's currency, and is never discounted.
 */
object Pricing {
    const val LONG_STAY_NIGHTS = 7
    const val LONG_STAY_PERCENT = 10
    const val MAX_DISCOUNT_PERCENT = 15

    fun cityTaxPerGuestAndNight(currency: Currency): Money =
        when (currency) {
            Currency.EUR -> Money(300, currency)
            Currency.GBP -> Money(250, currency)
            Currency.CHF -> Money(350, currency)
        }

    fun discountPercent(
        nights: Int,
        tier: LoyaltyTier,
    ): Int {
        val longStay = if (nights >= LONG_STAY_NIGHTS) LONG_STAY_PERCENT else 0
        return minOf(longStay + tier.discountPercent, MAX_DISCOUNT_PERCENT)
    }

    fun quote(
        room: Room,
        period: StayPeriod,
        guests: Int,
        tier: LoyaltyTier,
    ): Quote {
        require(guests >= 1) { "a stay has at least one guest, got $guests" }
        val subtotal = room.nightlyRate * period.nights
        val discount = subtotal.percent(discountPercent(period.nights, tier))
        val cityTax = cityTaxPerGuestAndNight(room.nightlyRate.currency) * (guests * period.nights)
        return Quote(subtotal, discount, cityTax, subtotal - discount + cityTax)
    }
}
