// :androidApp -- the Android host over :ui's screens (SPEC R16): the Application that holds the store
// and the app's state, and one edge-to-edge Activity. The icon is written by tools/build_icon.py.
// AGP 9 compiles Kotlin itself, so no Kotlin Android plugin is applied.
import com.android.build.api.artifact.SingleArtifact
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.compose)
}

// SPEC R155: the release key, read from local.properties (machine-local, git-ignored) and never
// committed. The four values are all there or all absent, a blank one counting as absent: some of
// them is a typo. With none the release APK is built unsigned, as in CI. A relative storeFile is
// read from the repository's root, and a Windows path is written with forward slashes.
//   tesoriere.signing.storeFile=…   tesoriere.signing.storePassword=…
//   tesoriere.signing.keyAlias=…    tesoriere.signing.keyPassword=…
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { reader -> load(reader) }
}
val signing: Map<String, String?> = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .associateWith { localProperties.getProperty("tesoriere.signing.$it")?.takeIf { value -> value.isNotBlank() } }
if (signing.values.any { it != null } && signing.values.any { it == null }) {
    throw GradleException(
        "local.properties sets only some of tesoriere.signing.*: missing " +
            signing.filterValues { it == null }.keys.joinToString { "tesoriere.signing.$it" },
    )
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

    if (signing.values.all { it != null }) {
        signingConfigs.create("local") {
            storeFile = rootProject.file(signing.getValue("storeFile")!!)
            storePassword = signing.getValue("storePassword")
            keyAlias = signing.getValue("keyAlias")
            keyPassword = signing.getValue("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("local")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // SPEC R155: the same APK from the same tag, whether built in a checkout or from its source archive
            vcsInfo.include = false
        }
        // SPEC R155: installed beside the release, on a store of its own, and named apart on the launcher
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    // SPEC R155: AGP's dependency list is encrypted for Google Play, and nobody else could check it
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // SPEC R155: AGP strips native libraries only where its NDK is installed, so the APK would depend on the machine
    packaging.jniLibs.keepDebugSymbols += "**/*.so"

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
