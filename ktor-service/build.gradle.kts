import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    application
    id("com.diffplug.spotless") version "8.12.0"
}

group = "io.github.frikit.rdg.examples"

val rdgCoreVersion = providers.gradleProperty("rdgCoreVersion").get()
val rdgKotlinVersion = providers.gradleProperty("rdgKotlinVersion").get()

application {
    mainClass.set("io.github.frikit.rdg.examples.customers.ApplicationKt")
}

dependencies {
    implementation(platform("io.ktor:ktor-bom:3.6.2"))
    implementation("io.ktor:ktor-server-core")
    implementation("io.ktor:ktor-server-netty")
    implementation("io.ktor:ktor-server-content-negotiation")
    implementation("io.ktor:ktor-server-status-pages")
    implementation("io.ktor:ktor-serialization-kotlinx-json")
    // Ktor 3.6.2 brings kotlinx.serialization 1.11.0; the BOM aligns every serialization module on the latest.
    implementation(platform("org.jetbrains.kotlinx:kotlinx-serialization-bom:1.13.0"))
    runtimeOnly("ch.qos.logback:logback-classic:1.6.8")

    testImplementation("io.github.frikit:random-data-generator-core:$rdgCoreVersion")
    testImplementation("io.github.frikit:random-data-generator-kotlin-dsl:$rdgKotlinVersion")
    testImplementation("io.ktor:ktor-server-test-host")
    testImplementation("io.ktor:ktor-client-content-negotiation")
    testImplementation("io.kotest:kotest-runner-junit5:6.2.7")
    testImplementation("io.kotest:kotest-assertions-core:6.2.7")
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
    // Each test generates with a new seed and names it when it fails; -PrdgSeed=<seed> runs the tests with that one.
    providers.gradleProperty("rdgSeed").orNull?.let { seed -> systemProperty("rdg.seed", seed) }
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
