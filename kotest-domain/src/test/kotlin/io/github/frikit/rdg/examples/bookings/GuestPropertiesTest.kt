/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

import io.github.frikit.rdg.dsl.rdgConfig
import io.github.frikit.rdg.kotest.rdgPickArb
import io.github.frikit.rdg.kotest.rdgReplayObjectArb
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import io.kotest.property.Arb
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.take
import io.kotest.property.checkAll
import java.util.Locale

/**
 * Guests as an object Arb: `rdgReplayObjectArb` builds a whole [Guest] for every sample, the value class
 * [EmailAddress] included, from a configuration of its own seeded by Kotest's random source, so a Kotest seed
 * replays the same guests.
 */
class GuestPropertiesTest :
    FunSpec({
        val config = rdgConfig { locale(Locale.UK) }
        val guests = rdgReplayObjectArb<Guest>(config)

        test("every guest has a name and an email address with one @ and a domain with a dot") {
            checkAll(200, guests) { guest ->
                guest.firstName shouldMatch NAME
                guest.lastName shouldMatch NAME
                // Parsed again here rather than trusted to the value class's own check.
                val parts = guest.email.value.split('@')
                parts shouldHaveSize 2
                parts[0] shouldMatch Regex("""[\w.+-]+""")
                parts[1] shouldMatch Regex("""[a-z0-9-]+(\.[a-z0-9-]+)+""")
            }
        }

        test("the directory keeps one guest per email address, whatever its case, at the highest tier") {
            val tiers = rdgPickArb(LoyaltyTier.entries)
            checkAll(100, Arb.list(guests, 1..20), tiers) { arrivals, laterTier ->
                val directory = GuestDirectory()
                arrivals.forEach(directory::register)
                // The same people again, with their address in capitals and another tier.
                val returning =
                    arrivals.map {
                        it.copy(
                            email = EmailAddress(it.email.value.uppercase()),
                            tier = laterTier,
                        )
                    }
                returning.forEach(directory::register)

                val byAddress = (arrivals + returning).groupBy { it.email.value.lowercase() }
                directory.size shouldBe byAddress.size
                byAddress.forEach { (address, visits) ->
                    val kept = directory.find(EmailAddress(address.uppercase())).shouldNotBeNull()
                    kept.firstName shouldBe visits.first().firstName
                    kept.email shouldBe visits.first().email
                    kept.tier shouldBe visits.maxOf { it.tier }
                }
            }
        }

        test("a Kotest seed and the configuration's seed replay the same guests") {
            fun sample(
                kotestSeed: Long,
                configSeed: Long,
            ): List<Guest> =
                rdgReplayObjectArb<Guest>(rdgConfig { seed(configSeed) })
                    .samples(RandomSource.seeded(kotestSeed))
                    .take(20)
                    .map { it.value }
                    .toList()

            sample(kotestSeed = 7, configSeed = 42) shouldBe sample(kotestSeed = 7, configSeed = 42)
            sample(kotestSeed = 7, configSeed = 42) shouldNotBe sample(kotestSeed = 8, configSeed = 42)
            sample(kotestSeed = 7, configSeed = 42) shouldNotBe sample(kotestSeed = 7, configSeed = 43)
            guests.take(5, RandomSource.seeded(1)).toList() shouldBe guests.take(5, RandomSource.seeded(1)).toList()
        }
    }) {
    private companion object {
        val NAME = Regex("""\p{Lu}[\p{L}'’ -]*""")
    }
}
