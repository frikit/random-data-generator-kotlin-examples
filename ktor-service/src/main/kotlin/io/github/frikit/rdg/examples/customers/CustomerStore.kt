/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.customers

/**
 * The customers, kept in memory in the order they were created. An email address belongs to one customer, whatever
 * its case.
 */
class CustomerStore {
    private val customers = LinkedHashMap<Long, Customer>()
    private val emails = HashSet<String>()
    private var nextId = 1L

    /** Stores a new customer and returns it with its id, or returns null when the email address is taken. */
    @Synchronized
    fun add(request: CustomerRequest): Customer? {
        if (!emails.add(request.email.lowercase())) {
            return null
        }
        val customer =
            Customer(
                id = nextId++,
                firstName = request.firstName,
                lastName = request.lastName,
                email = request.email,
                country = request.country,
                birthDate = request.birthDate,
                marketingConsent = request.marketingConsent,
                tags = request.tags,
            )
        customers[customer.id] = customer
        return customer
    }

    @Synchronized
    fun find(id: Long): Customer? = customers[id]

    @Synchronized
    fun all(): List<Customer> = customers.values.toList()
}
