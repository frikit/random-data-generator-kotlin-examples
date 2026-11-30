/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.bookings

enum class CardBrand {
    VISA,
    MASTERCARD,
    AMEX,
}

/** How a guest pays: in advance by card or transfer, partly with a voucher, or in full on arrival. */
sealed interface PaymentMethod {
    data class Card(
        val brand: CardBrand,
        val holder: String,
    ) : PaymentMethod

    data class BankTransfer(
        val iban: String,
    ) : PaymentMethod

    /** A gift voucher; the rest is paid on arrival. */
    data class Voucher(
        val code: String,
        val amount: Money,
    ) : PaymentMethod

    data object PayAtDesk : PaymentMethod
}
