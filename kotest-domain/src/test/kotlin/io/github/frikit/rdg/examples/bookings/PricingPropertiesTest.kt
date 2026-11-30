/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

import io.github.frikit.rdg.generator.GeneratorConfig
import io.github.frikit.rdg.kotest.checkAllWithRecipe
import io.github.frikit.rdg.kotest.rdgIntArb
import io.github.frikit.rdg.kotest.rdgLongArb
import io.github.frikit.rdg.kotest.rdgPickArb
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeGreaterThanOrEqual
import io.kotest.matchers.longs.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.property.checkAll
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Pricing, checked over the range Arbs of the Kotest extensions: every quote equals an independent decimal
 * calculation, and the price list's promises hold for every rate, length of stay, party size, tier and currency.
 */
class PricingPropertiesTest :
    FunSpec({
        // Rates of 10.00 to 1,000.00 a night, stays of 1 to 21 nights, parties of 1 to 4; the upper bounds are
        // exclusive, as everywhere in random-data-generator.
        val rates = rdgLongArb(1_000, 100_001)
        val nights = rdgIntArb(1, Hotel.MAX_NIGHTS + 1)
        val parties = rdgIntArb(1, 5)
        val tiers = rdgPickArb(LoyaltyTier.entries)
        val currencies = rdgPickArb(Currency.entries)

        fun quote(
            rate: Long,
            currency: Currency,
            nights: Int,
            guests: Int,
            tier: LoyaltyTier,
        ): Quote {
            val checkIn = LocalDate.of(2027, 3, 1)
            val room = Room(RoomNumber(101), RoomType.FAMILY, Money(rate, currency))
            return Pricing.quote(room, StayPeriod(checkIn, checkIn.plusDays(nights.toLong())), guests, tier)
        }

        test("every quote equals the price list, recalculated in decimal arithmetic") {
            checkAll(rates, currencies, nights, parties, tiers) { rate, currency, stay, guests, tier ->
                quote(rate, currency, stay, guests, tier).inCents() shouldBe
                    PriceList.expected(rate, currency, stay, guests, tier)
            }
        }

        test("the discount never exceeds 15 percent of the room price, and the city tax is never discounted") {
            checkAll(rates, currencies, nights, parties, tiers) { rate, currency, stay, guests, tier ->
                val quote = quote(rate, currency, stay, guests, tier)
                // Half-up rounding may add half a cent.
                quote.discount.cents * 100 shouldBeLessThanOrEqual quote.subtotal.cents * 15 + 50
                quote.total.cents shouldBeGreaterThanOrEqual quote.cityTax.cents
                quote.total.cents shouldBe quote.subtotal.cents - quote.discount.cents + quote.cityTax.cents
            }
        }

        test("one night more never costs less, the long-stay discount included") {
            val shorterStays = rdgIntArb(1, Hotel.MAX_NIGHTS)
            checkAll(rates, currencies, shorterStays, parties, tiers) { rate, currency, stay, guests, tier ->
                quote(rate, currency, stay + 1, guests, tier).total.cents shouldBeGreaterThanOrEqual
                    quote(rate, currency, stay, guests, tier).total.cents
            }
        }

        test("a percentage of an amount is rounded half up to a whole cent") {
            checkAll(rdgLongArb(0, 1_000_000_000_000), rdgIntArb(0, 101)) { cents, percent ->
                val expected =
                    BigDecimal(cents)
                        .multiply(BigDecimal(percent))
                        .divide(BigDecimal(100))
                        .setScale(0, RoundingMode.HALF_UP)
                        .longValueExact()
                Money(cents, Currency.EUR).percent(percent).cents shouldBe expected
            }
        }

        test("a range Arb shrinks a failing property to the smallest counterexample in its range") {
            // A wrong belief about the price list: that guests without a loyalty tier never get a discount. Kotest
            // finds a counterexample and shrinks it, within the range, to the first stay that gets one.
            val failure =
                shouldThrow<AssertionError> {
                    checkAllWithRecipe(GeneratorConfig.defaults(), nights) { stay ->
                        Pricing.discountPercent(stay, LoyaltyTier.NONE) shouldBe 0
                    }
                }
            // The first failing sample may already be the threshold; then there is nothing to shrink.
            failure.message shouldContain Regex("""Arg 0: ${Pricing.LONG_STAY_NIGHTS}( \(shrunk from \d+\))?\n""")
            failure.message shouldContain "random-data-generator recipe"
        }
    })
