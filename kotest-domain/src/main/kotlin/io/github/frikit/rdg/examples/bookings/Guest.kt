/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

private val EMAIL = Regex("""[^@\s]+@[^@\s]+\.[^@\s.]+""")

/** An email address: one `@`, and a domain with at least one dot. */
@JvmInline
value class EmailAddress(
    val value: String,
) {
    init {
        require(EMAIL.matches(value)) { "not an email address: '$value'" }
    }

    /** The address as the hotel compares it: addresses that differ only in case are the same. */
    val normalized: String get() = value.lowercase()
}

/** The loyalty programme: each tier takes a percentage off the room price. */
enum class LoyaltyTier(
    val discountPercent: Int,
) {
    NONE(0),
    SILVER(5),
    GOLD(10),
}

data class Guest(
    val firstName: String,
    val lastName: String,
    val email: EmailAddress,
    val tier: LoyaltyTier,
)

/**
 * The hotel's guest list. A guest is known by email address, whatever its case; registering a known address again
 * keeps the first record and raises its tier when the new one is higher.
 */
class GuestDirectory {
    private val guests = LinkedHashMap<String, Guest>()

    val size: Int get() = guests.size

    fun register(guest: Guest): Guest {
        val key = guest.email.normalized
        val known = guests[key]
        val kept =
            when {
                known == null -> guest
                guest.tier > known.tier -> known.copy(tier = guest.tier)
                else -> known
            }
        guests[key] = kept
        return kept
    }

    fun find(email: EmailAddress): Guest? = guests[email.normalized]
}
