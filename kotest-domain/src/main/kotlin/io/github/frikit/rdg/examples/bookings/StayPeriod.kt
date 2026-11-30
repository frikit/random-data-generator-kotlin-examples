/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The nights of a stay: from the check-in date to the check-out date, which is always later. */
data class StayPeriod(
    val checkIn: LocalDate,
    val checkOut: LocalDate,
) {
    init {
        require(checkOut.isAfter(checkIn)) { "check-out $checkOut must be after check-in $checkIn" }
    }

    val nights: Int get() = ChronoUnit.DAYS.between(checkIn, checkOut).toInt()

    /** Whether the two stays share a night; a check-out and a check-in on the same day do not. */
    fun overlaps(other: StayPeriod): Boolean = checkIn < other.checkOut && other.checkIn < checkOut
}
