# random-data-generator-kotlin-examples

Showcases of the Kotlin side of the random-data-generator family: small but real projects that use the Kotlin DSL and
the Kotest extensions of [random-data-generator-kotlin](https://github.com/frikit/random-data-generator-kotlin), on
top of [random-data-generator-core](https://github.com/frikit/random-data-generator-core), the way a team would. Each
showcase is a directory with its own build and a README that says what it shows and which API it uses; its tests are
the demonstration.

- **Documentation of the Kotlin API:** [frikit.github.io/random-data-generator-core/kotlin/](https://frikit.github.io/random-data-generator-core/kotlin/)
- **Status:** nothing of the family is on Maven Central yet; the first release will be 0.1.0. Until then, the
  showcases build against pinned development builds (`0.1.0-dev.<commit>`) that the scripts below build from source
  and install into Maven local. Once the family is on Maven Central, the builds name the released versions and the
  install scripts go.

## Showcases

| Showcase | Build | What it shows | API |
| --- | --- | --- | --- |
| [kotest-domain](kotest-domain/) | Gradle (Kotlin DSL), Kotlin, JVM 17 | Bookings for a small hotel (rooms, guests, stays, prices with discounts and city tax, a sealed payment hierarchy, value classes with invariants), tested with Kotest property tests whose every assertion is recalculated independently; a deliberately wrong property whose failure is replayed from the Kotest seed and the recipe in its message | `rdgArb`, `rdgReplayObjectArb`, `rdgIntArb`, `rdgLongArb`, `rdgPickArb`, `checkAllWithRecipe`, `rdg`, `rdgList`, `rdgGenerator`, `rdgConfig`, `rule`, `ruleForType`, `objectUniqueFields` |
| [ktor-service](ktor-service/) | Gradle (Kotlin DSL), Kotlin, JVM 17 | A Ktor 3 customer service with kotlinx.serialization: generated customers created and read back through `testApplication`, the JSON checked property by property, and generated invalid payloads, one per validation rule, refused with 400 | `rdgList`, `rdgConfig`, `rule`, `RdgBuilder` |

Neither showcase uses the Spring Boot starter. The DSL can start from the starter's configuration (`config(base)`
inside `rdg<T> { }`), but no showcase shows it.

## Running

Needs JDK 21 or later (the showcases compile for JVM 17), and the sibling checkouts `../random-data-generator-core` and
`../random-data-generator-kotlin`, or network access to clone them from GitHub.

```bash
export JAVA_HOME=/path/to/jdk-21
scripts/check.sh          # installs the pins, then builds and tests every showcase from clean
```

One showcase at a time, once the pins are installed:

```bash
scripts/install_core.sh && scripts/install_kotlin.sh
./gradlew -p kotest-domain check
./gradlew -p ktor-service check
./gradlew -p ktor-service run      # the service on http://localhost:8080/customers
```

## The pins

[`gradle.properties`](gradle.properties) pins the development builds every showcase uses:

| Property | What it is |
| --- | --- |
| `coreRevision`, `coreVersion` | The commit of random-data-generator-core, and its version `0.1.0-dev.<first 12 characters>` |
| `kotlinRevision`, `kotlinVersion` | The commit of random-data-generator-kotlin (its `kotlin-dsl` and `kotest-extensions` modules), and its version |

- `scripts/install_core.sh` and `scripts/install_kotlin.sh` build those commits from a fresh clone and install them
  into Maven local, recording the commit and each jar's SHA-256 beside the jar. They do nothing when the recorded jars
  are already there; `RDG_CORE_REINSTALL=1` and `RDG_KOTLIN_REINSTALL=1` build them again.
- The kotlin commit must be on the kotlin repository's `main` and pin the same core commit, because a showcase cannot
  take two versions of core: the pins move core first, then kotlin, then this repository. `install_kotlin.sh` refuses
  otherwise.
- Each showcase names the versions in its own build, as a consumer project does. `scripts/verify_pins.sh` fails when
  one differs from the pins, or when a `build.gradle.kts` spells a family version out instead of reading it from the
  showcase's `gradle.properties`.
- A showcase takes only the family's modules from Maven local, and refuses a jar that the scripts did not install.

## Versions

The showcases build with the Kotlin 2.4.21 compiler, as random-data-generator-kotlin does. The family's jars are
compiled for Kotlin language and API 2.2 and JVM 17, so any newer compiler reads them; Ktor 3.6.2 and
kotlinx.serialization 1.13.0 are compiled with Kotlin 2.3 and 2.4, which 2.4.21 reads too. Kotest is 6.2.7, the
version the Kotest extensions are built with.

## Repository layout

| Path | What it is |
| --- | --- |
| `kotest-domain/` | The Kotest property-testing showcase (Gradle) |
| `ktor-service/` | The Ktor service showcase (Gradle) |
| `scripts/` | `check.sh` (the gate), `install_core.sh`, `install_kotlin.sh`, `verify_pins.sh`, `require_java21.sh` |
| `gradle.properties` | The pins |
| `gradlew`, `gradle/wrapper/` | The Gradle wrapper the showcases share |

## License

MIT; see [LICENSE](LICENSE).
