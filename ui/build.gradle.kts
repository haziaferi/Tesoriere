// :ui -- Tesoriere's screens (SPEC R16) in Compose Multiplatform, over the engine in :shared, which
// stays free of Compose. Built on Compose Foundation with Tesoriere's own components: no Material 3,
// as the framework is plumbing, not the look (SPEC R14).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.compose)
}

group = "com.hazia.tesoriere"
version = "0.1.0"

kotlin {
    jvmToolchain(21)

    android {
        namespace = "com.hazia.tesoriere.ui"
        compileSdk = 37
        minSdk = 30   // SPEC R09
    }

    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":shared"))
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
        getByName("desktopMain").dependencies {
            implementation(libs.kotlinx.coroutines.swing)
        }
        // UI tests run headless on the desktop JVM (runComposeUiTest), beside the engine's tests.
        getByName("desktopTest") {
            kotlin.srcDir("../shared/src/desktopTestFixtures/kotlin")
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.junit)
                implementation(compose.desktop.currentOs)
                implementation(libs.compose.ui.test)
                implementation(libs.kotlinx.coroutines.test)
                implementation(kotlin("reflect"))
            }
        }
    }
}

// Tests pass the same on any machine, whatever its language; the repository root lets tests read
// the mockups' strings (design/mockups/strings.tsv).
tasks.withType<Test>().configureEach {
    // StringsTest reads it: a change to the mockups' words must re-run the tests, never come from the cache
    inputs.file(rootProject.file("design/mockups/strings.tsv")).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("user.language", "en")
    systemProperty("user.country", "US")
    systemProperty("tesoriere.root", rootProject.projectDir.absolutePath)
    // a failure's own message reaches the CI log, which keeps no test report
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
