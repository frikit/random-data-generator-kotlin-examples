# kotest-domain

The booking rules of a small hotel, as a plain Kotlin library: rooms on four floors, guests with a loyalty tier, stays
from a check-in to a later check-out, prices with a long-stay and a loyalty discount and a city tax, and payment by
card, transfer, voucher or at the desk. Its tests are Kotest property tests: they run the rules over hundreds of
generated rooms, guests and booking requests, and judge every answer with a second calculation written in the test.

Gradle (Kotlin DSL), Kotlin 2.4.21 compiling for JVM 17, built with JDK 21. It builds on its own:

```bash
../scripts/install_core.sh && ../scripts/install_kotlin.sh   # the pinned development builds, once
../gradlew check                                             # or, from the repository root: ./gradlew -p kotest-domain check
```

## The model

| Type | Kind | Rule it keeps |
| --- | --- | --- |
| `Money` | data class | Cents of one `Currency` (EUR, GBP, CHF); never negative; two currencies never meet; percentages round half up |
| `RoomNumber` | value class | 101 to 120 on floor 1, up to 401 to 420 on floor 4; refuses any other integer |
| `Room` | data class | A number, a `RoomType` (each sleeps 1 to 4) and a nightly rate |
| `StayPeriod` | data class | Check-out after check-in; `overlaps` treats a check-out and a check-in on the same day as no overlap |
| `EmailAddress` | value class | One `@`, a domain with a dot |
| `Guest`, `GuestDirectory` | data class, class | One guest per address, whatever its case; a later visit raises the tier, never lowers it |
| `PaymentMethod` | sealed interface | `Card`, `BankTransfer`, `Voucher` (with an amount) and the data object `PayAtDesk` |
| `Pricing`, `Quote` | object, data class | 10 % off from 7 nights, plus 5 % (silver) or 10 % (gold), 15 % at most; city tax per guest and night, never discounted |
| `Hotel` | class | Confirms a request unless its check-in has passed, it is longer than 21 nights, the room is too small, the room is taken on one of its nights, or a voucher is in another currency; gives every reason that applies |

## What the tests show

| Test | Shows | API |
| --- | --- | --- |
| `PricingPropertiesTest` | Every quote equals a decimal recalculation (`PriceList`) for every rate, length of stay, party size, tier and currency; the discount cap; one night more never costs less; and a wrong belief about the price list shrunk to its smallest counterexample, 7 nights | `rdgLongArb`, `rdgIntArb`, `rdgPickArb`, `checkAllWithRecipe` with one Arb |
| `GuestPropertiesTest` | Whole guests, value class included, with names and addresses checked by their own parse; the directory over lists of generated guests; a Kotest seed and a configuration seed replay the same guests, and either one changed gives others | `rdgReplayObjectArb`, `Arb.list` over it, `rdgConfig` |
| `HotelPropertiesTest` | 25 sequences of 150 generated requests each: the hotel confirms exactly the requests that a second model of the rules allows, with the reasons that model gives, prices them by the price list and never lets one room twice on a night; and a pinned run that reaches every rule and every payment subclass | `rdgArb` with a DSL generator inside, a configuration on a fixed clock |
| `DslRulesTest` | A value class that refuses most integers stops generation with its own message, and a rule fixes it; 40 rooms with distinct numbers; 500 requests whose stay checks out after it checks in, inside the booking window; same seed, same requests; a recipe rebuilds the configuration and the requests | `rdg`, `rdgList`, `rdgGenerator`, `rule`, `ruleForType`, `objectUniqueFields`, `rdgConfig`, `GenerationRecipe` |
| `ReplayFailureTest` | A deliberately wrong property (the two discounts always add up) fails; the test reads the Kotest seed and the recipe from the failure message, as from a CI log, runs the property again with them and gets the same first counterexample; with the Kotest seed alone it gets another | `checkAllWithRecipe` with an Arb factory and `PropTestConfig`, `rdgArb`, `GenerationRecipe.parse` |

The fixtures live in one place, `BookingFixtures`; `PriceList` is the price list written again in decimal
arithmetic, for the tests to compare with.

## What the DSL does not do for this domain, and how the fixtures handle it

- **A rule does not see the object.** It cannot read the object's other fields. Its receiver, a `RuleScope`, gives it
  a random source of its own that follows the configuration's seed; the fixtures leave it unused, and every rule draws
  from a core generator (`IntGenerator`, `DateGenerator`, `PickGenerator`) seeded from a named stream of the same
  configuration (`RandomDataGenerator.of(config).streamConfig("...")`), which keeps the fixtures reproducible from one
  seed. An invariant across fields, check-out after check-in, is generated as one value: a rule
  for the whole `StayPeriod`.
- **A field rule reaches the generated type's own fields only.** `rule("payment.amount")` is refused as an unknown
  field; the voucher's amount, inside the sealed `PaymentMethod`, comes from `ruleForType<Money>`, which applies to
  every `Money` of the object. For one field of a nested class, the family's guide shows a field override on a core
  configuration ([beyond the DSL](https://frikit.github.io/random-data-generator-core/guides/kotlin-dsl/#beyond-the-dsl));
  the Java `ObjectFaker` refuses every rule on a Kotlin `val`.
- **The fixtures give the DSL the seed and the locale only.** The DSL can start from a `GeneratorConfig` built
  elsewhere (`config(base)`) and has a clock setting (`clock(...)`), but the fixtures pass on the seed and the locale
  with `config { seed(...); locale(...) }`, so values the DSL generates itself use the system clock. Every date here comes from a rule over the configuration's
  clock instead, and the tests with a pinned seed set a fixed clock on the core builder (`BookingFixtures.config`),
  so they give the same bookings on any day.
- **A value class with an `init` check refuses most generated values.** `RoomNumber` needs a rule; without one,
  generation fails with the value class's own message in the cause.
- **Object Arbs do not shrink.** `rdgArb` and `rdgReplayObjectArb` report a failing object as generated; the range
  Arbs shrink within their range.
- **Uniqueness is per generator.** An email field is unique within one `rdgList`; `rdgReplayObjectArb` builds a
  generator per sample, so a list of samples can repeat an address, which `GuestPropertiesTest` allows for.
- **An email address does not follow the guest's name.** A generated `Guest` may be Zoey Perez with
  `brown.melissa@example.net`: the name and the address are generated independently, so no test relies on them
  matching.

## Replaying a failure

A failing property prints Kotest's seed and, through `checkAllWithRecipe`, the configuration's recipe:

```text
Repeat this test by using seed 4242

random-data-generator recipe (configuration portion with the clock snapshotted before sampling; combine with the Kotest seed above):
format=rdg-recipe
seed=20261130
locale=en-GB
clock-instant=2026-11-30T09%3A30%3A10.753890Z
...
```

Rebuild the configuration with `GenerationRecipe.parse(recipe).toGeneratorConfig()` and run the property with
`PropTestConfig(seed = 4242)`, as `ReplayFailureTest` does. The recipe fixes the clock, so dates relative to today come
out the same on any later day. The build sets `kotest.proptest.seed.write-failed=false`, so Kotest does not keep the
seeds of the deliberately failing properties in `~/.kotest`.
