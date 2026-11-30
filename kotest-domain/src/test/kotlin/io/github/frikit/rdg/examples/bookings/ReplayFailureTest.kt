/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

import io.github.frikit.rdg.dsl.rdgConfig
import io.github.frikit.rdg.generator.GenerationRecipe
import io.github.frikit.rdg.generator.GeneratorConfig
import io.github.frikit.rdg.kotest.checkAllWithRecipe
import io.github.frikit.rdg.kotest.rdgArb
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.common.ExperimentalKotest
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.property.PropTestConfig
import java.time.Instant
import java.util.Locale

/**
 * How a failing property is replayed. `checkAllWithRecipe` adds the random-data-generator recipe of the
 * configuration to Kotest's failure report, which already carries the Kotest seed. The test below runs a property
 * that is wrong on purpose, reads both halves from the failure message, as a developer reads them from a CI log, and
 * runs the property again with them: it fails on the same booking request.
 */
@OptIn(ExperimentalKotest::class) // PropTestConfig(seed = ...) is experimental in Kotest 6.
class ReplayFailureTest :
    FunSpec({
        /** The first request the wrong property fails on, and the clock the run used. */
        data class Run(
            val failure: AssertionError,
            val firstCounterexample: BookingRequest,
            val clock: Instant,
        )

        // A belief a developer might hold about the price list: that the loyalty and the long-stay discounts add
        // up. They do, up to a cap of 15 percent, so a gold guest staying a week or more breaks the belief.
        suspend fun runWrongProperty(
            config: GeneratorConfig,
            kotestSeed: Long,
        ): Run {
            var counterexample: BookingRequest? = null
            var clock: Instant? = null
            val failure =
                shouldThrow<AssertionError> {
                    checkAllWithRecipe(
                        config,
                        { session ->
                            // One clock snapshot for the whole run: the rooms, the requests and the recipe share it.
                            clock = session.clock.instant()
                            val rooms = BookingFixtures.rooms(session, Currency.EUR)
                            rdgArb(session) { sample -> BookingFixtures.requests(sample, rooms) }
                        },
                        PropTestConfig(seed = kotestSeed),
                    ) { request ->
                        val quote = Pricing.quote(request.room, request.period, request.guests, request.guest.tier)
                        val longStay = if (request.period.nights >= 7) 10 else 0
                        val believed = quote.subtotal.percent(longStay + request.guest.tier.discountPercent)
                        if (quote.discount != believed && counterexample == null) {
                            counterexample = request
                        }
                        quote.discount shouldBe believed
                    }
                }
            return Run(failure, counterexample.shouldNotBeNull(), clock.shouldNotBeNull())
        }

        test("a failure carries the Kotest seed and the recipe, and the two replay the same counterexample") {
            // The configuration a test suite would use: a seed and a locale, and the live clock of the machine.
            val config =
                rdgConfig {
                    seed(20261130L)
                    locale(Locale.UK)
                }
            val original = runWrongProperty(config, kotestSeed = 4242L)
            val message = original.failure.message.shouldNotBeNull()
            message shouldContain "Repeat this test by using seed 4242"
            message shouldContain "random-data-generator recipe"
            message shouldContain "GOLD"

            // What a developer copies from the log: the Kotest seed, and the recipe below it.
            val kotestSeed = Regex("""Repeat this test by using seed (-?\d+)""").find(message)!!.groupValues[1].toLong()
            val recipe = GenerationRecipe.parse(message.substring(message.indexOf("format=rdg-recipe")))
            recipe.seed shouldBe 20261130L
            recipe.locale shouldBe Locale.UK
            recipe.clockInstant shouldBe original.clock

            // The recipe fixes the clock at the instant of the failing run, so the replay sees the same "today"
            // however much later it runs, and generates the same requests.
            val replay = runWrongProperty(recipe.toGeneratorConfig(), kotestSeed)
            replay.firstCounterexample shouldBe original.firstCounterexample
            replay.clock shouldBe original.clock

            // Both halves are needed: the Kotest seed alone, with another configuration seed, finds another request.
            val otherConfiguration = rdgConfig { seed(20261131L) }
            runWrongProperty(otherConfiguration, kotestSeed).firstCounterexample shouldNotBe
                original.firstCounterexample
        }
    })
