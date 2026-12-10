// :androidApp -- the Android host over :ui's screens (SPEC R16): the Application that holds the store
// and the app's state, and one edge-to-edge Activity. No icon yet: it comes with phase 2's Task 18.
// AGP 9 compiles Kotlin itself, so no Kotlin Android plugin is applied.
import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.hazia.tesoriere"   // SPEC R03
    compileSdk = 37

    defaultConfig {
        applicationId = "com.hazia.tesoriere"   // SPEC R03
        minSdk = 30   // SPEC R09
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    kotlin {
        jvmToolchain(21)
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(libs.androidx.activity.compose)
}

/**
 * SPEC R08: while the spec lists no network feature, the app must not be able to open a socket.
 * Checked on the MERGED manifest, so a library that declares the permission fails the build too.
 */
abstract class VerifyNoNetworkPermission : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @TaskAction
    fun verify() {
        if (manifest.get().asFile.readText().contains("android.permission.INTERNET")) {
            throw GradleException("android.permission.INTERNET is declared; SPEC R08 lists no network feature")
        }
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val check = tasks.register<VerifyNoNetworkPermission>("verifyNoNetworkPermission$name") {
            manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
        }
        tasks.named("check") { dependsOn(check) }
        // every build of the app, not only `check`: an APK or bundle that could open a socket is never made
        tasks.matching { it.name == "assemble$name" || it.name == "bundle$name" }.configureEach { dependsOn(check) }
    }
}
