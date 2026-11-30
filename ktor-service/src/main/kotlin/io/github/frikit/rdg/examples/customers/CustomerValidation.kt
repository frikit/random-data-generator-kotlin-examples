/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.customers

import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * The service's rules for a new customer:
 *
 * - first and last name: not blank, at most [MAX_NAME_LENGTH] characters;
 * - email: one `@`, a domain with a dot, no spaces, at most [MAX_EMAIL_LENGTH] characters;
 * - country: an ISO 3166-1 alpha-2 code, in capitals;
 * - birth date: an ISO date, and the customer is between [MIN_AGE] and [MAX_AGE] years old today;
 * - tags: at most [MAX_TAGS], distinct, each lower-case letters, digits and hyphens, 1 to 20 characters.
 */
object CustomerValidation {
    const val MAX_NAME_LENGTH = 50
    const val MAX_EMAIL_LENGTH = 254
    const val MIN_AGE = 18
    const val MAX_AGE = 120
    const val MAX_TAGS = 5

    private val email = Regex("""[^@\s]+@[^@\s]+\.[^@\s.]+""")
    private val tag = Regex("""[a-z0-9-]{1,20}""")
    private val countries = Locale.getISOCountries().toSet()

    fun validate(
        request: CustomerRequest,
        today: LocalDate,
    ): List<FieldError> =
        buildList {
            name("firstName", request.firstName)?.let(::add)
            name("lastName", request.lastName)?.let(::add)
            if (request.email.length > MAX_EMAIL_LENGTH || !email.matches(request.email)) {
                add(FieldError("email", "must be an email address"))
            }
            if (request.country !in countries) {
                add(FieldError("country", "must be an ISO 3166-1 alpha-2 country code"))
            }
            birthDate(request.birthDate, today)?.let(::add)
            tags(request.tags)?.let(::add)
        }

    private fun name(
        field: String,
        value: String,
    ): FieldError? =
        when {
            value.isBlank() -> FieldError(field, "must not be blank")
            value.length > MAX_NAME_LENGTH -> FieldError(field, "must be at most $MAX_NAME_LENGTH characters")
            else -> null
        }

    private fun birthDate(
        value: String,
        today: LocalDate,
    ): FieldError? {
        val date =
            try {
                LocalDate.parse(value)
            } catch (_: DateTimeParseException) {
                return FieldError("birthDate", "must be an ISO date (yyyy-MM-dd)")
            }
        val age = if (date.isAfter(today)) -1 else Period.between(date, today).years
        return if (age in MIN_AGE..MAX_AGE) null else FieldError("birthDate", "age must be $MIN_AGE to $MAX_AGE")
    }

    private fun tags(values: List<String>): FieldError? =
        when {
            values.size > MAX_TAGS -> FieldError("tags", "at most $MAX_TAGS tags")
            values.toSet().size != values.size -> FieldError("tags", "tags must be distinct")
            values.any { !tag.matches(it) } -> FieldError("tags", "a tag is 1 to 20 of a-z, 0-9 and -")
            else -> null
        }
}
