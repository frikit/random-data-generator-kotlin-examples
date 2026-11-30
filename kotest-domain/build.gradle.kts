import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.4.21"
    id("com.diffplug.spotless") version "8.12.0"
}

group = "io.github.frikit.rdg.examples"

val rdgCoreVersion = providers.gradleProperty("rdgCoreVersion").get()
val rdgKotlinVersion = providers.gradleProperty("rdgKotlinVersion").get()

dependencies {
    testImplementation("io.github.frikit:random-data-generator-core:$rdgCoreVersion")
    testImplementation("io.github.frikit:random-data-generator-kotlin-dsl:$rdgKotlinVersion")
    testImplementation("io.github.frikit:random-data-generator-kotest-extensions:$rdgKotlinVersion")
    // The Kotest version the Kotest extensions are built with; they bring kotest-property at the same version.
    testImplementation("io.kotest:kotest-runner-junit5:6.2.7")
    testImplementation("io.kotest:kotest-assertions-core:6.2.7")
    testImplementation("io.kotest:kotest-property:6.2.7")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.3")
}

kotlin {
    compilerOptions {
        // Built with JDK 21, compiled for Java 17, the oldest Java the family supports.
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjdk-release=17")
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

tasks.test {
    useJUnitPlatform()
    // Kotest writes the seed of a failed property to ~/.kotest/seeds and reuses it on the next run. The tests that
    // fail a property on purpose would leave a file there on every run; a failure prints its seed instead.
    systemProperty("kotest.proptest.seed.write-failed", "false")
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint("1.8.0").setEditorConfigPath(rootProject.file("../.editorconfig"))
        licenseHeaderFile(rootProject.file("../LICENSE_HEADER"))
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint("1.8.0").setEditorConfigPath(rootProject.file("../.editorconfig"))
    }
}
