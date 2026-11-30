/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.customers

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import java.time.Clock
import java.time.LocalDate

fun main() {
    embeddedServer(Netty, port = 8080) { customersModule() }.start(wait = true)
}

/**
 * The customer service:
 *
 * - `POST /customers` creates a customer: 201 with the customer and its `Location`, 400 with the reasons when the
 *   body cannot be read or breaks a rule of [CustomerValidation], 409 when the email address is taken;
 * - `GET /customers` lists them in the order they were created, `?country=GB` only those of one country;
 * - `GET /customers/{id}` returns one: 404 for an unknown id, 400 for an id that is not a number.
 */
fun Application.customersModule(
    store: CustomerStore = CustomerStore(),
    clock: Clock = Clock.systemUTC(),
) {
    install(ContentNegotiation) { json() }
    install(StatusPages) {
        exception<BadRequestException> { call, cause ->
            val reason = generateSequence<Throwable>(cause) { it.cause }.last().message ?: "cannot be read"
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(listOf(FieldError("body", reason))))
        }
    }
    routing {
        route("/customers") {
            post {
                val request = call.receive<CustomerRequest>()
                val errors = CustomerValidation.validate(request, LocalDate.now(clock))
                if (errors.isNotEmpty()) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse(errors))
                    return@post
                }
                val customer = store.add(request)
                if (customer == null) {
                    val taken = FieldError("email", "is already registered")
                    call.respond(HttpStatusCode.Conflict, ErrorResponse(listOf(taken)))
                    return@post
                }
                call.response.header(HttpHeaders.Location, "/customers/${customer.id}")
                call.respond(HttpStatusCode.Created, customer)
            }
            get {
                val country = call.request.queryParameters["country"]
                call.respond(store.all().filter { country == null || it.country == country })
            }
            get("/{id}") {
                val id =
                    call.parameters["id"]?.toLongOrNull()
                        ?: throw BadRequestException("the id must be a number")
                val customer = store.find(id)
                if (customer == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse(listOf(FieldError("id", "no customer $id"))))
                } else {
                    call.respond(customer)
                }
            }
        }
    }
}
