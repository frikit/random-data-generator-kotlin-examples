/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.customers

import kotlinx.serialization.Serializable

/** The body of `POST /customers`: a new customer as a client sends it. */
@Serializable
data class CustomerRequest(
    val firstName: String,
    val lastName: String,
    val email: String,
    /** ISO 3166-1 alpha-2 code, such as `GB`. */
    val country: String,
    /** ISO 8601 date, such as `1990-04-01`. */
    val birthDate: String,
    val marketingConsent: Boolean,
    val tags: List<String> = emptyList(),
)

/** A stored customer, as `GET /customers/{id}` returns it. */
@Serializable
data class Customer(
    val id: Long,
    val firstName: String,
    val lastName: String,
    val email: String,
    val country: String,
    val birthDate: String,
    val marketingConsent: Boolean,
    val tags: List<String>,
)

/** One reason a request was refused, and the property it concerns (`body` for a body that cannot be read). */
@Serializable
data class FieldError(
    val field: String,
    val message: String,
)

/** The body of a 400 or 409 response. */
@Serializable
data class ErrorResponse(
    val errors: List<FieldError>,
)
