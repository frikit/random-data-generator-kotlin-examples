/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.customers

import io.github.frikit.rdg.dsl.RdgBuilder
import io.github.frikit.rdg.dsl.rdgList
import io.github.frikit.rdg.generator.GeneratorConfig
import io.github.frikit.rdg.generator.Generators
import io.github.frikit.rdg.generator.RandomDataGenerator
import io.github.frikit.rdg.generator.base.IntGenerator
import io.github.frikit.rdg.generator.datetime.DateGenerator
import io.github.frikit.rdg.generator.selection.PickGenerator
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Generated `POST /customers` bodies, built with the Kotlin DSL.
 *
 * Names and email addresses come from the field names, which object generation recognises. The country, the birth
 * date and the tags follow the service's rules through rules of the DSL; each rule draws from a core generator seeded
 * from a named stream of the configuration, not from the random source of the rule's `RuleScope`. A [Breakage]
 * replaces the rule of one property with one that breaks it, so the rest of each request stays valid.
 */
object CustomerFixtures {
    /** The service's "today" in the tests, so that ages do not change with the day the tests run. */
    val today: LocalDate = LocalDate.of(2026, 11, 30)
    val clock: Clock = Clock.fixed(today.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC)

    private val countries = listOf("GB", "IE", "DE", "FR", "IT", "ES", "NL", "SE", "PL", "US")
    private val tagWords =
        listOf("newsletter", "vip", "family", "business", "late-arrival", "pet-friendly", "accessible", "repeat-guest")

    /** A way to make one property of every request invalid: the property, and the rule that does it. */
    class Breakage(
        val description: String,
        val property: String,
        val rule: RdgBuilder<CustomerRequest>.(RandomDataGenerator) -> Unit,
    )

    fun requests(
        config: GeneratorConfig,
        count: Int,
        breakage: Breakage? = null,
    ): List<CustomerRequest> {
        val streams = RandomDataGenerator.of(config)
        val countryCodes = PickGenerator(countries, streams.streamConfig("customers.country"))
        val birthDates = DateGenerator(streams.streamConfig("customers.birth-date"))
        // Zero to five tags. The bounds here and in the breakages are written out rather than read from
        // CustomerValidation, so that a changed rule in the service fails a test instead of moving the fixtures.
        val tagCounts = IntGenerator(0, 6, streams.streamConfig("customers.tag-count"))
        val tags = PickGenerator(tagWords, streams.streamConfig("customers.tag"))
        return rdgList<CustomerRequest>(count) {
            config {
                seed(config.seed.asLong)
                locale(config.locale)
            }
            if (breakage?.property != "country") {
                rule(CustomerRequest::country) { countryCodes.generate() }
            }
            if (breakage?.property != "birthDate") {
                // Adults of 18 to 90 on the tests' today.
                rule(CustomerRequest::birthDate) {
                    birthDates.between(today.minusYears(90), today.minusYears(18)).toString()
                }
            }
            if (breakage?.property != "tags") {
                rule(CustomerRequest::tags) { List(tagCounts.generate()) { tags.generate() }.distinct() }
            }
            breakage?.rule?.invoke(this, streams)
        }
    }

    /**
     * One breakage per rule of [CustomerValidation], each with values a client could really send. The exact limits
     * (an 18th birthday today, five tags, 254 characters) are checked by a test of their own.
     */
    val breakages: List<Breakage> =
        listOf(
            Breakage("a blank first name", "firstName") { streams ->
                val spaces = IntGenerator(0, 4, streams.streamConfig("broken.first-name"))
                rule(CustomerRequest::firstName) { " ".repeat(spaces.generate()) }
            },
            Breakage("a double-barrelled last name longer than 50 characters", "lastName") { streams ->
                val names = Generators.ofLastName(streams.streamConfig("broken.last-name"))
                rule(CustomerRequest::lastName) {
                    generateSequence { names.generate() }
                        .runningReduce { joined, name -> "$joined-$name" }
                        .first { it.length > 50 }
                }
            },
            Breakage("an email address with ' at ' for '@'", "email") { streams ->
                val emails = Generators.ofEmail(streams.streamConfig("broken.email"))
                rule(CustomerRequest::email) { emails.generate().replace("@", " at ") }
            },
            Breakage("an email address longer than 254 characters", "email") { streams ->
                val emails = Generators.ofEmail(streams.streamConfig("broken.email-length"))
                rule(CustomerRequest::email) {
                    val email = emails.generate()
                    val local = email.substringBefore('@')
                    // A well-formed address, made too long by a local part repeated with dots between.
                    generateSequence(local) { "$it.$local" }
                        .map { "$it@${email.substringAfter('@')}" }
                        .first { it.length > 254 }
                }
            },
            Breakage("a country that is not an ISO 3166-1 alpha-2 code", "country") { streams ->
                val codes =
                    PickGenerator(
                        listOf("UK", "EU", "GBR", "gb", "Germany", ""),
                        streams.streamConfig("broken.country"),
                    )
                rule(CustomerRequest::country) { codes.generate() }
            },
            Breakage("a birth date written day first", "birthDate") { streams ->
                val dates = DateGenerator(streams.streamConfig("broken.birth-date-format"))
                rule(CustomerRequest::birthDate) { dates.generateEuropean() }
            },
            Breakage("a customer under 18", "birthDate") { streams ->
                val dates = DateGenerator(streams.streamConfig("broken.birth-date-age"))
                rule(CustomerRequest::birthDate) {
                    dates.between(today.minusYears(18).plusDays(1), today).toString()
                }
            },
            Breakage("a customer over 120", "birthDate") { streams ->
                val dates = DateGenerator(streams.streamConfig("broken.birth-date-old"))
                rule(CustomerRequest::birthDate) {
                    dates.between(today.minusYears(150), today.minusYears(121)).toString()
                }
            },
            Breakage("more than five tags", "tags") { streams ->
                val counts = IntGenerator(6, 10, streams.streamConfig("broken.tag-count"))
                rule(
                    CustomerRequest::tags,
                ) { List(counts.generate()) { index -> "${tagWords[index % tagWords.size]}-$index" } }
            },
            Breakage("the same tag twice", "tags") { streams ->
                val counts = IntGenerator(1, 5, streams.streamConfig("broken.duplicate-tag-count"))
                val words = PickGenerator(tagWords, streams.streamConfig("broken.duplicate-tag"))
                rule(CustomerRequest::tags) {
                    // One to four distinct tags, then the first of them again: five at most, so only the repeat breaks.
                    val distinct = generateSequence { words.generate() }.distinct().take(counts.generate()).toList()
                    distinct + distinct.first()
                }
            },
            Breakage("a tag in capitals", "tags") { streams ->
                val words = PickGenerator(tagWords, streams.streamConfig("broken.tag"))
                rule(CustomerRequest::tags) { listOf(words.generate().uppercase()) }
            },
        )
}
