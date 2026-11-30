/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

import java.time.Clock
import java.time.LocalDate

data class BookingRequest(
    val guest: Guest,
    val room: Room,
    val period: StayPeriod,
    val guests: Int,
    val payment: PaymentMethod,
)

data class Booking(
    val reference: String,
    val request: BookingRequest,
    val quote: Quote,
    val dueAtArrival: Money,
)

/** Why the hotel turns a request down. */
enum class Rejection {
    CHECK_IN_IN_THE_PAST,
    STAY_TOO_LONG,
    OVER_CAPACITY,
    ROOM_TAKEN,
    VOUCHER_CURRENCY,
}

sealed interface BookingResult {
    data class Confirmed(
        val booking: Booking,
    ) : BookingResult

    data class Rejected(
        val reasons: Set<Rejection>,
    ) : BookingResult
}

/**
 * Takes booking requests in the order they arrive. A request is confirmed when its check-in is not before today,
 * the stay is at most [MAX_NIGHTS] nights, the room sleeps the guests, no confirmed booking holds the room on one of
 * its nights, and a voucher is in the room's currency; otherwise it is rejected with every reason that applies.
 */
class Hotel(
    private val clock: Clock,
) {
    private val confirmed = mutableListOf<Booking>()

    val bookings: List<Booking> get() = confirmed.toList()

    fun book(request: BookingRequest): BookingResult {
        val reasons = rejections(request)
        if (reasons.isNotEmpty()) {
            return BookingResult.Rejected(reasons)
        }
        val quote = Pricing.quote(request.room, request.period, request.guests, request.guest.tier)
        val booking =
            Booking(
                reference = "BK-%05d".format(confirmed.size + 1),
                request = request,
                quote = quote,
                dueAtArrival = dueAtArrival(quote.total, request.payment),
            )
        confirmed += booking
        return BookingResult.Confirmed(booking)
    }

    private fun rejections(request: BookingRequest): Set<Rejection> =
        buildSet {
            val period = request.period
            if (period.checkIn.isBefore(LocalDate.now(clock))) add(Rejection.CHECK_IN_IN_THE_PAST)
            if (period.nights > MAX_NIGHTS) add(Rejection.STAY_TOO_LONG)
            if (request.guests !in 1..request.room.type.capacity) add(Rejection.OVER_CAPACITY)
            val taken =
                confirmed.any { booking ->
                    booking.request.room.number == request.room.number && booking.request.period.overlaps(period)
                }
            if (taken) add(Rejection.ROOM_TAKEN)
            val payment = request.payment
            if (payment is PaymentMethod.Voucher && payment.amount.currency != request.room.nightlyRate.currency) {
                add(Rejection.VOUCHER_CURRENCY)
            }
        }

    private fun dueAtArrival(
        total: Money,
        payment: PaymentMethod,
    ): Money =
        when (payment) {
            is PaymentMethod.Card, is PaymentMethod.BankTransfer -> Money.zero(total.currency)
            is PaymentMethod.Voucher -> total - minOf(payment.amount, total)
            PaymentMethod.PayAtDesk -> total
        }

    companion object {
        const val MAX_NIGHTS = 21
    }
}
