pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

val rdgCoreVersion = providers.gradleProperty("rdgCoreVersion").get()
val rdgKotlinVersion = providers.gradleProperty("rdgKotlinVersion").get()

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // A released version comes from Maven Central. When a pin is a development build, core, the Kotlin DSL and
        // the Kotest extensions come from Maven local, where scripts/install_core.sh and scripts/install_kotlin.sh
        // install them; nothing else may come from Maven local, and these three come from nowhere else.
        if (rdgCoreVersion.contains("-dev.") || rdgKotlinVersion.contains("-dev.")) {
            exclusiveContent {
                forRepository { mavenLocal() }
                filter {
                    includeModule("io.github.frikit", "random-data-generator-core")
                    includeModule("io.github.frikit", "random-data-generator-kotlin-dsl")
                    includeModule("io.github.frikit", "random-data-generator-kotest-extensions")
                }
            }
        }
        mavenCentral()
    }
}

val currentJava =
    org.gradle.api.JavaVersion
        .current()
if (!currentJava.isCompatibleWith(org.gradle.api.JavaVersion.VERSION_21)) {
    throw org.gradle.api.GradleException(
        "The showcases build with Java 21+ (the code targets Java 17). Current runtime: " +
            System.getProperty("java.version") +
            " at " +
            System.getProperty("java.home") +
            ". Set JAVA_HOME to a JDK 21 installation and retry.",
    )
}

// A development version must be the jar that the install script built: the script records the commit it built and
// the jar's SHA-256 next to the jar, and the version is <X.Y.Z>-dev.<the first 12 characters of that commit>, X.Y.Z
// being the next release, so a jar installed some other way fails here.
fun requireInstalledByScript(
    module: String,
    version: String,
    marker: String,
    script: String,
) {
    if (!version.contains("-dev.")) {
        return
    }
    val directory =
        File(System.getProperty("user.home"), ".m2/repository/io/github/frikit/random-data-generator-$module/$version")
    val jar = directory.resolve("random-data-generator-$module-$version.jar")
    val record = directory.resolve(marker)
    val installed =
        jar.isFile &&
            record.isFile &&
            run {
                val digest =
                    java.security.MessageDigest
                        .getInstance("SHA-256")
                        .digest(jar.readBytes())
                        .joinToString("") { byte -> "%02x".format(byte) }
                val (revision, recorded) =
                    record
                        .readText()
                        .trim()
                        .split(" ")
                        .let { it[0] to it.getOrElse(1) { "" } }
                val named = Regex("""[0-9]+\.[0-9]+\.[0-9]+-dev\.${Regex.escape(revision.take(12))}""")
                named.matches(version) && recorded == digest
            }
    if (!installed) {
        throw org.gradle.api.GradleException(
            "Maven local has no random-data-generator-$module $version installed by $script. " +
                "Run $script from the repository root and retry.",
        )
    }
}
requireInstalledByScript("core", rdgCoreVersion, "rdg-core-revision.txt", "scripts/install_core.sh")
requireInstalledByScript("kotlin-dsl", rdgKotlinVersion, "rdg-kotlin-revision.txt", "scripts/install_kotlin.sh")
requireInstalledByScript("kotest-extensions", rdgKotlinVersion, "rdg-kotlin-revision.txt", "scripts/install_kotlin.sh")

rootProject.name = "kotest-domain"
