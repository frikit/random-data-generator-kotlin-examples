/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

/** A room number: four floors of up to twenty rooms, 101 to 420. */
@JvmInline
value class RoomNumber(
    val value: Int,
) {
    init {
        require(value / 100 in 1..4 && value % 100 in 1..20) { "rooms are numbered 101-120 to 401-420, not $value" }
    }

    val floor: Int get() = value / 100
}

/** The kinds of room, each with the number of guests it sleeps. */
enum class RoomType(
    val capacity: Int,
) {
    SINGLE(1),
    DOUBLE(2),
    TWIN(2),
    SUITE(3),
    FAMILY(4),
}

/** A room of the hotel and its rate per night. */
data class Room(
    val number: RoomNumber,
    val type: RoomType,
    val nightlyRate: Money,
)
