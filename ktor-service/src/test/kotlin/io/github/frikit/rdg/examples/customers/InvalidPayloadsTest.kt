/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.customers

import io.github.frikit.rdg.dsl.rdgConfig
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.random.Random

/**
 * Invalid requests, generated: each breakage of [CustomerFixtures.breakages] makes one property of 25 generated
 * requests invalid, with values a client could really send, and the service must refuse every one with a 400 that
 * names that property alone. Bodies that are not a customer at all come from valid generated requests, cut or
 * changed as JSON.
 */
class InvalidPayloadsTest :
    FunSpec({
        fun seed(): Long = System.getProperty("rdg.seed")?.toLong() ?: Random.nextLong()

        CustomerFixtures.breakages.forEach { breakage ->
            test("${breakage.description} is refused with 400, naming ${breakage.property}") {
                val seed = seed()
                reporting("seed $seed") {
                    val requests = CustomerFixtures.requests(rdgConfig { seed(seed) }, 25, breakage)
                    withService { client ->
                        requests.forEach { request ->
                            reporting("request $request") {
                                val response = client.create(request)
                                response.status shouldBe HttpStatusCode.BadRequest
                                response.body<ErrorResponse>().errors.map { it.field } shouldBe
                                    listOf(breakage.property)
                            }
                        }
                        client.get("/customers").body<List<Customer>>().shouldBeEmpty()
                    }
                }
            }
        }

        test("a body without a required property is refused with 400 naming it; tags may be left out") {
            val seed = seed()
            reporting("seed $seed") {
                val request = CustomerFixtures.requests(rdgConfig { seed(seed) }, 1).single()
                val json = Json.encodeToJsonElement(CustomerRequest.serializer(), request).jsonObject
                withService { client ->
                    (json.keys - "tags").forEach { property ->
                        val response = client.createRaw(JsonObject(json - property).toString())
                        response.status shouldBe HttpStatusCode.BadRequest
                        val errors = response.body<ErrorResponse>().errors
                        errors shouldHaveSize 1
                        errors.single().field shouldBe "body"
                        errors.single().message shouldContain "'$property'"
                    }
                    client.createRaw(JsonObject(json - "tags").toString()).status shouldBe HttpStatusCode.Created
                    client
                        .get("/customers")
                        .body<List<Customer>>()
                        .single()
                        .tags
                        .shouldBeEmpty()
                }
            }
        }

        test("a cut body, a property of the wrong type and an unknown property are refused with 400") {
            val seed = seed()
            reporting("seed $seed") {
                val request = CustomerFixtures.requests(rdgConfig { seed(seed) }, 1).single()
                val json = Json.encodeToJsonElement(CustomerRequest.serializer(), request).jsonObject
                val text = json.toString()
                val bodies =
                    listOf(
                        text.substring(0, text.length / 2),
                        JsonObject(json + ("marketingConsent" to JsonPrimitive("yes"))).toString(),
                        JsonObject(json + ("vip" to JsonPrimitive(true))).toString(),
                        "",
                    )
                withService { client ->
                    bodies.forEach { body ->
                        reporting("body $body") {
                            val response = client.createRaw(body)
                            response.status shouldBe HttpStatusCode.BadRequest
                            response.body<ErrorResponse>().errors.map { it.field } shouldBe listOf("body")
                        }
                    }
                    client.get("/customers").body<List<Customer>>().shouldBeEmpty()
                }
            }
        }

        test("each limit is accepted exactly at its edge and refused one step beyond it") {
            val seed = seed()
            reporting("seed $seed") {
                // Generated customers, each changed in one property to a value at an edge of a rule. The service's
                // today is fixed at 2026-11-30, so the birthdays are the same on every run.
                val today = CustomerFixtures.today
                val bases = CustomerFixtures.requests(rdgConfig { seed(seed) }, 12)

                fun padded(
                    name: String,
                    length: Int,
                ) = generateSequence(name) { "$it-$name" }.first { it.length >= length }.take(length)

                fun email(
                    base: String,
                    length: Int,
                ): String {
                    val domain = "@" + base.substringAfter('@')
                    val local = base.substringBefore('@')
                    return generateSequence(local) { "$it.$local" }
                        .first { it.length >= length - domain.length }
                        .take(length - domain.length)
                        .trimEnd('.')
                        .padEnd(length - domain.length, 'x') + domain
                }
                val edges =
                    listOf(
                        Triple("an 18th birthday today", HttpStatusCode.Created) { r: CustomerRequest ->
                            r.copy(birthDate = today.minusYears(18).toString())
                        },
                        Triple("an 18th birthday tomorrow", HttpStatusCode.BadRequest) { r: CustomerRequest ->
                            r.copy(birthDate = today.minusYears(18).plusDays(1).toString())
                        },
                        Triple("a 121st birthday tomorrow", HttpStatusCode.Created) { r: CustomerRequest ->
                            r.copy(birthDate = today.minusYears(121).plusDays(1).toString())
                        },
                        Triple("a 121st birthday today", HttpStatusCode.BadRequest) { r: CustomerRequest ->
                            r.copy(birthDate = today.minusYears(121).toString())
                        },
                        Triple("a last name of 50 characters", HttpStatusCode.Created) { r: CustomerRequest ->
                            r.copy(lastName = padded(r.lastName, 50))
                        },
                        Triple("a first name of 51 characters", HttpStatusCode.BadRequest) { r: CustomerRequest ->
                            r.copy(firstName = padded(r.firstName, 51))
                        },
                        Triple("an email address of 254 characters", HttpStatusCode.Created) { r: CustomerRequest ->
                            r.copy(email = email(r.email, 254))
                        },
                        Triple("an email address of 255 characters", HttpStatusCode.BadRequest) { r: CustomerRequest ->
                            r.copy(email = email(r.email, 255))
                        },
                        Triple("five tags", HttpStatusCode.Created) { r: CustomerRequest ->
                            r.copy(tags = listOf("vip", "family", "business", "newsletter", "accessible"))
                        },
                        Triple("six tags", HttpStatusCode.BadRequest) { r: CustomerRequest ->
                            r.copy(
                                tags = listOf("vip", "family", "business", "newsletter", "accessible", "pet-friendly"),
                            )
                        },
                    )
                withService { client ->
                    edges.zip(bases).forEach { (edge, base) ->
                        val (description, expected, change) = edge
                        val request = change(base)
                        reporting("$description: $request") {
                            client.create(request).status shouldBe expected
                        }
                    }
                }
            }
        }
    })
