/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

import io.github.frikit.rdg.dsl.rdg
import io.github.frikit.rdg.dsl.rdgConfig
import io.github.frikit.rdg.generator.GenerationRecipe
import io.github.frikit.rdg.generator.`object`.exception.ObjectGenerationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.longs.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import java.time.LocalDate

/**
 * The Kotlin DSL's rules, as the fixtures use them: rules for the values the domain constrains (a room number, a
 * stay period whose check-out follows its check-in, a rate), a type rule for an amount nested in a sealed type,
 * distinct values with `objectUniqueFields`, and `rdgConfig` with its replay recipe.
 */
class DslRulesTest :
    FunSpec({
        val config = BookingFixtures.config(7L)
        val rooms = BookingFixtures.rooms(config, Currency.GBP)

        test("without a rule, a value class that refuses most integers stops generation, and says why") {
            val failure = shouldThrow<ObjectGenerationException> { rdg<Room> { config { seed(5L) } } }
            generateSequence<Throwable>(failure) { it.cause }.joinToString(" / ") { it.message.orEmpty() } shouldContain
                "rooms are numbered 101-120 to 401-420"

            val room =
                rdg<Room> {
                    config { seed(5L) }
                    rule(Room::number) { RoomNumber(214) }
                    rule(Room::nightlyRate) { Money(12_500, Currency.GBP) }
                }
            room.number.floor shouldBe 2
            room.nightlyRate shouldBe Money(12_500, Currency.GBP)
        }

        test("rooms come with distinct numbers on four floors and whole-unit rates in the hotel's currency") {
            val many = BookingFixtures.rooms(config, Currency.CHF, count = 40)
            many.map { it.number }.toSet() shouldHaveSize 40
            many.forEach { room ->
                room.number.value / 100 shouldBeInRange 1..4
                room.number.value % 100 shouldBeInRange 1..20
                room.nightlyRate.currency shouldBe Currency.CHF
                room.nightlyRate.cents shouldBeInRange 6_000L..40_000L
                room.nightlyRate.cents % 100 shouldBe 0L
            }
        }

        test("every request's stay checks out after it checks in, inside the booking window") {
            val today = LocalDate.now(config.clock)
            val generator = BookingFixtures.requests(config, rooms)
            List(500) { generator.generate() }.forEach { request ->
                val period = request.period
                period.checkIn.datesUntil(period.checkOut).count() shouldBeInRange 1L..24L
                period.checkIn shouldBeIn today.minusDays(3).datesUntil(today.plusDays(121)).toList()
                request.room shouldBeIn rooms
                request.guests shouldBeInRange 1..4
                val payment = request.payment
                if (payment is PaymentMethod.Voucher) {
                    payment.amount.cents shouldBeInRange 1_000L..30_000L
                }
            }
        }

        test("the same seed gives the same requests, and another seed gives others") {
            fun requests(seed: Long) =
                BookingFixtures.requests(BookingFixtures.config(seed), rooms).let { generator ->
                    List(20) { generator.generate() }
                }
            requests(11L) shouldBe requests(11L)
            requests(11L) shouldNotBe requests(12L)
        }

        test("an rdgConfig recipe rebuilds the configuration, and with it the same requests") {
            val original = rdgConfig { seed(20261130L) }.snapshotClock()
            val recipe = original.generationRecipe.orElseThrow().serialize()
            recipe shouldContain "seed=20261130"

            val rebuilt = GenerationRecipe.parse(recipe).toGeneratorConfig()
            rebuilt.locale shouldBe original.locale
            LocalDate.now(rebuilt.clock) shouldBe LocalDate.now(original.clock)
            val fromOriginal = BookingFixtures.requests(original, rooms).let { g -> List(20) { g.generate() } }
            val fromRecipe = BookingFixtures.requests(rebuilt, rooms).let { g -> List(20) { g.generate() } }
            fromRecipe shouldBe fromOriginal
        }
    })
