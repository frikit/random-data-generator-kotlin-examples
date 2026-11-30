# ktor-service

A small customer service on Ktor 3 with kotlinx.serialization JSON: create, list and read customers, with the
validation a public endpoint needs. Its tests start the service in Ktor's test host and send it customers generated
with the Kotlin DSL: valid ones, which must come back exactly as they were sent, and invalid ones, one kind per
validation rule, which must be refused with 400.

Gradle (Kotlin DSL), Kotlin 2.4.21 compiling for JVM 17, built with JDK 21. It builds on its own:

```bash
../scripts/install_core.sh && ../scripts/install_kotlin.sh   # the pinned development builds, once
../gradlew check                                             # or, from the repository root: ./gradlew -p ktor-service check
../gradlew run                                               # the service on http://localhost:8080/customers
```

## The service

| Route | Answers |
| --- | --- |
| `POST /customers` | 201 with the customer and its `Location`; 400 with every broken rule, or with `body` when the body is not a customer; 409 when the email address is registered, in any case |
| `GET /customers` | The customers in the order they were created; `?country=GB` only those of one country |
| `GET /customers/{id}` | The customer; 404 for an unknown id; 400 for an id that is not a number |

`CustomerValidation` holds the rules: names not blank and at most 50 characters; an email address with one `@` and a
domain with a dot; an ISO 3166-1 alpha-2 country code; an ISO birth date of someone 18 to 120 years old; at most five
distinct tags of lower-case letters, digits and hyphens. The JSON is strict: an unknown property, a property of the
wrong type or a missing required one is a 400.

Ktor 3.6.2 (server core, Netty, content negotiation, status pages, test host), kotlinx.serialization 1.13.0 through its
BOM, and logback for the server's log.

## What the tests show

| Test | Shows | API |
| --- | --- | --- |
| `CustomerApiTest` | 40 generated customers created and read back: the status, the `Location`, and the JSON on the wire read property by property without the service's classes; a list filtered by country equal to a grouping of what was sent; every address again in capitals refused with 409; 404 and 400 for ids; the same seed gives the same request bodies | `rdgList`, `rule`, `rdgConfig`, Ktor `testApplication` |
| `InvalidPayloadsTest` | One test per breakage of `CustomerFixtures.breakages`, one breakage per validation rule: 25 requests that are valid but for one property (a blank first name, an over-long double-barrelled last name, an address with " at " for "@", an address longer than 254 characters, a country such as `UK`, a birth date written day first, a customer under 18, a customer over 120, six or more tags, the same tag twice, a tag in capitals), each refused with a 400 that names that property alone; every limit at its edge on the fixed date (an 18th birthday today accepted and tomorrow refused, 120 against 121 years, 50 against 51 characters, 254 against 255, five against six tags); bodies without a required property, cut in half, with a wrong type or an unknown property | `rdgList` with a rule that replaces one property's rule, `RdgBuilder` |

`CustomerFixtures` builds the requests. Names and email addresses come from the field names, which object generation
recognises (an email field is also unique within one `rdgList`, so the 409 test sends distinct addresses). An
address does not follow the name of its customer (Steven Lopez may get `leo.howard@example.org`), so no test relies on
that. The
country, birth date and tags come from rules that follow the service's rules, each drawing from a core generator
seeded from a named stream of the configuration. A breakage leaves out the rule of its property and adds its own.
The fixtures and tests write the service's limits out as numbers (five tags, 18 years, 254 characters) rather than
reading them from `CustomerValidation`, so a changed limit fails a test instead of moving the fixtures with it.

The service takes its clock as a parameter, and the tests fix it at 2026-11-30, so the ages of generated birth dates
do not change with the day the tests run.

## What the DSL does not do here

- The DSL generates the `@Serializable` request classes like any data class, through their primary constructor; the
  serialization plugin's synthetic constructor and companion object are not in the way.
- It cannot break a valid object for you: an invalid payload is a generated request whose one property comes from a
  rule that produces invalid values. A rule cannot be replaced once registered (a second `rule` for a property is
  refused), so the fixture leaves out the valid rule of the property a breakage replaces.
- Bodies that are not a customer at all (cut, mistyped, with unknown properties) are made from a generated request's
  JSON, since the DSL generates objects, not JSON text.

## Running one test with a seed

Every test generates with a new seed and names it in a failure (`seed -4321...: request CustomerRequest(...)`). The
tests add it with `reporting`, a try-and-rethrow in `TestService.kt`: Kotest's `withClue` did not reach the
assertions made after a call of Ktor's test client. To run the tests again with the seed:

```bash
../gradlew test --tests 'io.github.frikit.rdg.examples.customers.InvalidPayloadsTest' -PrdgSeed=<the seed> --rerun
```
