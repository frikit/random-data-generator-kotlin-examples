/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

import io.github.frikit.rdg.dsl.rdgConfig
import io.github.frikit.rdg.dsl.rdgGenerator
import io.github.frikit.rdg.dsl.rdgList
import io.github.frikit.rdg.generator.Generator
import io.github.frikit.rdg.generator.GeneratorConfig
import io.github.frikit.rdg.generator.RandomDataGenerator
import io.github.frikit.rdg.generator.base.IntGenerator
import io.github.frikit.rdg.generator.datetime.DateGenerator
import io.github.frikit.rdg.generator.selection.PickGenerator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The fixtures of the booking tests, in one place.
 *
 * Each takes a seeded [GeneratorConfig]. The Kotlin DSL builds its own configuration and cannot take this one, so
 * each fixture passes on its seed and locale with `config { }`. A DSL rule is a function of nothing: it sees neither
 * the other fields of the object nor the generator's random source. So every rule draws from a core generator seeded
 * from a named stream of the same configuration, and an invariant that spans fields (check-out after check-in) is
 * produced as one value of its own type.
 */
object BookingFixtures {
    /** The tests' "now", so that a pinned seed gives the same rooms and requests on any day. */
    val clock: Clock = Clock.fixed(Instant.parse("2026-11-30T09:00:00Z"), ZoneOffset.UTC)

    /**
     * A configuration with [seed] on the tests' [clock]. `rdgConfig { }` has no clock setting, so the clock is set on
     * the core builder.
     */
    fun config(seed: Long): GeneratorConfig = rdgConfig { seed(seed) }.toBuilder().clock(clock).build()

    /** [count] rooms of the hotel, with distinct numbers and whole-unit rates of 60.00 to 400.00 in [currency]. */
    fun rooms(
        config: GeneratorConfig,
        currency: Currency,
        count: Int = 12,
    ): List<Room> {
        val streams = RandomDataGenerator.of(config)
        val floors = IntGenerator(1, 5, streams.streamConfig("rooms.floor"))
        val doors = IntGenerator(1, 21, streams.streamConfig("rooms.door"))
        val rates = IntGenerator(60, 401, streams.streamConfig("rooms.rate"))
        return rdgList<Room>(count) {
            config {
                seed(config.seed.asLong)
                locale(config.locale)
                // Every room of the hotel has its own number; the generator draws again on a repeat.
                objectUniqueFields("number")
            }
            // RoomNumber refuses most integers, so its value comes from a rule; see DslRulesTest.
            rule(Room::number) { RoomNumber(floors.generate() * 100 + doors.generate()) }
            rule(Room::nightlyRate) { Money(rates.generate() * 100L, currency) }
        }
    }

    /**
     * Booking requests for [rooms], as guests send them: many can be confirmed, and the others cannot, because their
     * check-in has passed, their stay is too long, the room is too small, the room is taken, or their voucher is in
     * another currency. Check-in dates lie between three days before and 120 days after the configuration's clock's
     * today; most parties are couples.
     */
    fun requests(
        config: GeneratorConfig,
        rooms: List<Room>,
    ): Generator<BookingRequest> {
        val streams = RandomDataGenerator.of(config)
        val today = LocalDate.now(config.clock)
        val checkIns = DateGenerator(streams.streamConfig("requests.check-in"))
        val nights = IntGenerator(1, 25, streams.streamConfig("requests.nights"))
        val guests = PickGenerator(listOf(1, 2, 2, 2, 3, 4), streams.streamConfig("requests.guests"))
        val pickedRooms = PickGenerator(rooms, streams.streamConfig("requests.room"))
        val voucherUnits = IntGenerator(10, 301, streams.streamConfig("requests.voucher"))
        val voucherCurrencies = PickGenerator(Currency.entries, streams.streamConfig("requests.voucher-currency"))
        return rdgGenerator<BookingRequest> {
            config {
                seed(config.seed.asLong)
                locale(config.locale)
            }
            rule(BookingRequest::room) { pickedRooms.generate() }
            rule(BookingRequest::period) {
                val checkIn = checkIns.between(today.minusDays(3), today.plusDays(120))
                StayPeriod(checkIn, checkIn.plusDays(nights.generate().toLong()))
            }
            rule(BookingRequest::guests) { guests.generate() }
            // A field rule applies to the generated type's own fields only, so the voucher's amount, two levels
            // down in the sealed PaymentMethod, takes its value from a rule for its type.
            ruleForType<Money> { Money(voucherUnits.generate() * 100L, voucherCurrencies.generate()) }
        }
    }
}
