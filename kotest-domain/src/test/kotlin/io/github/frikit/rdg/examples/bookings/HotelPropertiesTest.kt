/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

import io.github.frikit.rdg.generator.Generator
import io.github.frikit.rdg.kotest.rdgArb
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.property.checkAll
import java.time.LocalDate
import java.util.Locale

/**
 * The hotel over whole sequences of generated booking requests. `rdgArb` gives each sample a configuration seeded
 * from Kotest's random source, and the fixtures build their DSL generator from it, so a failing sequence replays
 * from the Kotest seed. Every decision of the hotel is judged by a second model of the rules written in the test.
 */
class HotelPropertiesTest :
    FunSpec({
        // One fixed clock for generation and the hotel: "today" is the same for the requests and the hotel, and
        // the pinned run below reaches the same rules on any day.
        val config = BookingFixtures.config(2026L)
        val rooms = BookingFixtures.rooms(config, Currency.EUR, count = 20)
        val sequences =
            rdgArb(config) { sample ->
                val requests = BookingFixtures.requests(sample, rooms)
                Generator { List(150) { requests.generate() } }
            }

        test("the hotel confirms a request exactly when the rules allow it, and prices it by the price list") {
            checkAll(25, sequences) { requests ->
                val hotel = Hotel(config.clock)
                val today = LocalDate.now(config.clock)
                val confirmed = mutableListOf<BookingRequest>()
                requests.forEach { request ->
                    val expected = expectedRejections(request, confirmed, today)
                    val result = hotel.book(request)
                    if (expected.isEmpty()) {
                        val booking = result.shouldBeInstanceOf<BookingResult.Confirmed>().booking
                        confirmed += request
                        booking.reference shouldBe "BK-%05d".format(confirmed.size)
                        booking.quote.inCents() shouldBe PriceList.expected(request)
                        booking.dueAtArrival.cents shouldBe expectedDueAtArrival(request, booking.quote.total.cents)
                    } else {
                        result shouldBe BookingResult.Rejected(expected)
                    }
                }
                hotel.bookings.map { it.request } shouldBe confirmed
            }
        }

        test("no two confirmed bookings hold the same room on the same night") {
            checkAll(25, sequences) { requests ->
                val hotel = Hotel(config.clock)
                requests.forEach(hotel::book)
                val occupied = mutableSetOf<Pair<Int, LocalDate>>()
                hotel.bookings.forEach { booking ->
                    val room = booking.request.room.number.value
                    booking.request.period.checkIn
                        .datesUntil(booking.request.period.checkOut)
                        .forEach { night -> (occupied.add(room to night)) shouldBe true }
                }
            }
        }

        test("the fixture reaches every rule of the hotel, so the properties above test each of them") {
            val requests =
                BookingFixtures.requests(config, rooms).let { generator ->
                    List(200) { generator.generate() }
                }
            val hotel = Hotel(config.clock)
            val results = requests.map(hotel::book)

            val reasons = results.filterIsInstance<BookingResult.Rejected>().flatMap { it.reasons }.toSet()
            reasons shouldBe Rejection.entries.toSet()
            (hotel.bookings.size / 200.0) shouldBeGreaterThan 0.3
            // The sealed PaymentMethod comes as each of its subclasses, the data object included.
            requests.map { it.payment::class }.toSet() shouldContainAll PaymentMethod::class.sealedSubclasses
        }
    })

/** The hotel's rules, written again: what the hotel should answer, given the requests it confirmed before. */
private fun expectedRejections(
    request: BookingRequest,
    confirmedBefore: List<BookingRequest>,
    today: LocalDate,
): Set<Rejection> {
    val capacity = mapOf("SINGLE" to 1, "DOUBLE" to 2, "TWIN" to 2, "SUITE" to 3, "FAMILY" to 4)
    val nights =
        request.period.checkIn
            .datesUntil(request.period.checkOut)
            .toList()
    val taken =
        confirmedBefore.any { other ->
            other.room.number == request.room.number &&
                other.period.checkIn
                    .datesUntil(other.period.checkOut)
                    .anyMatch { night -> night in nights }
        }
    val payment = request.payment
    return buildSet {
        if (request.period.checkIn < today) add(Rejection.CHECK_IN_IN_THE_PAST)
        if (nights.size > 21) add(Rejection.STAY_TOO_LONG)
        if (request.guests > capacity.getValue(request.room.type.name)) add(Rejection.OVER_CAPACITY)
        if (taken) add(Rejection.ROOM_TAKEN)
        if (payment is PaymentMethod.Voucher && payment.amount.currency != request.room.nightlyRate.currency) {
            add(Rejection.VOUCHER_CURRENCY)
        }
    }
}

/** Card and transfer pay in advance, a voucher pays up to its value, and the desk takes the whole stay. */
private fun expectedDueAtArrival(
    request: BookingRequest,
    total: Long,
): Long =
    when (val payment = request.payment) {
        is PaymentMethod.Card, is PaymentMethod.BankTransfer -> 0
        is PaymentMethod.Voucher -> maxOf(0, total - payment.amount.cents)
        PaymentMethod.PayAtDesk -> total
    }
