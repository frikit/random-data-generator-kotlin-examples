/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.customers

import io.github.frikit.rdg.dsl.rdgConfig
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.util.Locale
import kotlin.random.Random

/**
 * The customer service with generated customers. Every test runs with a new seed, which a failure names; the
 * README says how to run a test again with it.
 */
class CustomerApiTest :
    FunSpec({
        fun seed(): Long = System.getProperty("rdg.seed")?.toLong() ?: Random.nextLong()

        test("generated customers are created, and read back as they were sent") {
            val seed = seed()
            reporting("seed $seed") {
                val requests = CustomerFixtures.requests(rdgConfig { seed(seed) }, 40)
                withService { client ->
                    requests.forEachIndexed { index, request ->
                        val created = client.create(request)
                        created.status shouldBe HttpStatusCode.Created
                        val id = index + 1L
                        created.headers[HttpHeaders.Location] shouldBe "/customers/$id"
                        // The JSON on the wire, read without the service's classes.
                        val json = Json.parseToJsonElement(created.bodyAsText()).jsonObject
                        json["id"]!!.jsonPrimitive.long shouldBe id
                        json.shouldDescribe(request)

                        val read = client.get("/customers/$id")
                        read.status shouldBe HttpStatusCode.OK
                        Json.parseToJsonElement(read.bodyAsText()) shouldBe json
                    }
                    val all = client.get("/customers").body<List<Customer>>()
                    all.map { it.id } shouldBe (1L..requests.size).toList()
                    all.map { it.email } shouldBe requests.map { it.email }
                }
            }
        }

        test("a list filtered by country holds exactly that country's customers, in order") {
            val seed = seed()
            reporting("seed $seed") {
                val requests = CustomerFixtures.requests(rdgConfig { seed(seed) }, 60)
                withService { client ->
                    requests.forEach { client.create(it).status shouldBe HttpStatusCode.Created }
                    requests.groupBy { it.country }.forEach { (country, expected) ->
                        val listed = client.get("/customers?country=$country").body<List<Customer>>()
                        listed.map { it.email } shouldBe expected.map { it.email }
                    }
                    client.get("/customers?country=AQ").body<List<Customer>>() shouldBe emptyList()
                }
            }
        }

        test("an email address already registered, in any case, is refused with 409") {
            val seed = seed()
            reporting("seed $seed") {
                // Object generation keeps an email field unique within one generator, so the 30 addresses differ.
                val requests = CustomerFixtures.requests(rdgConfig { seed(seed) }, 30)
                withService { client ->
                    requests.forEach { client.create(it).status shouldBe HttpStatusCode.Created }
                    requests.forEach { request ->
                        val again = client.create(request.copy(email = request.email.uppercase(Locale.ROOT)))
                        again.status shouldBe HttpStatusCode.Conflict
                        again.body<ErrorResponse>().errors.map { it.field } shouldBe listOf("email")
                    }
                    client.get("/customers").body<List<Customer>>().size shouldBe requests.size
                }
            }
        }

        test("an unknown id is 404, and an id that is not a number is 400") {
            withService { client ->
                CustomerFixtures.requests(rdgConfig { seed(1L) }, 3).forEach { client.create(it) }
                client.get("/customers/4").status shouldBe HttpStatusCode.NotFound
                client.get("/customers/0").status shouldBe HttpStatusCode.NotFound
                val notANumber = client.get("/customers/first")
                notANumber.status shouldBe HttpStatusCode.BadRequest
                notANumber.body<ErrorResponse>().errors.map { it.field } shouldBe listOf("body")
            }
        }

        test("the same seed gives the same request bodies, and another seed gives others") {
            fun bodies(seed: Long) =
                CustomerFixtures.requests(rdgConfig { seed(seed) }, 10).map { Json.encodeToString(it) }
            bodies(2026L) shouldBe bodies(2026L)
            bodies(2026L) shouldNotBe bodies(2027L)
        }
    })

/** The response describes [request]: every property as it was sent. */
private fun JsonObject.shouldDescribe(request: CustomerRequest) {
    keys shouldBe
        setOf("id", "firstName", "lastName", "email", "country", "birthDate", "marketingConsent", "tags")
    getValue("firstName").jsonPrimitive.content shouldBe request.firstName
    getValue("lastName").jsonPrimitive.content shouldBe request.lastName
    getValue("email").jsonPrimitive.content shouldBe request.email
    getValue("country").jsonPrimitive.content shouldBe request.country
    getValue("birthDate").jsonPrimitive.content shouldBe request.birthDate
    getValue("marketingConsent").jsonPrimitive.boolean shouldBe request.marketingConsent
    getValue("tags").jsonArray.map { it.jsonPrimitive.content } shouldBe request.tags
}
