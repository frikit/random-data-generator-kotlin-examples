/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.customers

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication

/** Runs [block] against a fresh service, with its own store and the tests' fixed clock, and a JSON client. */
fun withService(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) =
    testApplication {
        application { customersModule(CustomerStore(), CustomerFixtures.clock) }
        val client = createClient { install(ContentNegotiation) { json() } }
        block(client)
    }

suspend fun HttpClient.create(request: CustomerRequest): HttpResponse =
    post("/customers") {
        contentType(ContentType.Application.Json)
        setBody(request)
    }

/** Posts [body] as it is, without serializing it, for bodies that a serializer would not write. */
suspend fun HttpClient.createRaw(body: String): HttpResponse =
    post("/customers") {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

/**
 * Runs [block] and puts [context] in front of the message of an assertion it fails, such as the seed a test generated
 * with. Kotest's `withClue` does the same, but its clue did not reach the assertions made after a call of Ktor's test
 * client.
 */
inline fun <T> reporting(
    context: String,
    block: () -> T,
): T =
    try {
        block()
    } catch (failure: AssertionError) {
        throw AssertionError("$context: ${failure.message}", failure)
    }
