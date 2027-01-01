// :desktopApp -- the Windows host (SPEC R06) over :ui's screens: the main window, one instance at a
// time, Windows' text size. Packaged as a per-user MSI (SPEC R155).
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":ui"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "com.hazia.tesoriere.desktop.MainKt"
        // `./gradlew :desktopApp:run -Ptesoriere.dataDir=<folder>` runs on a store of its own
        (findProperty("tesoriere.dataDir") as String?)?.let { jvmArgs += "-Dtesoriere.dataDir=${rootProject.file(it).absolutePath}" }

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "Tesoriere"
            // jpackage takes no 0.x: this is the installer's version, raised with each release like versionCode
            packageVersion = "1.0.0"
            description = "Savings, the monthly plan and receipts, offline"
            vendor = "haziaferi"
            // The first two come from `:desktopApp:suggestRuntimeModules`. It cannot see the third, the bridge
            // Windows screen readers use, which Java loads by name once the bridge is switched on.
            modules("java.instrument", "jdk.unsupported", "jdk.accessibility")
            windows {
                // Under %LOCALAPPDATA%, and never the store's folder, %LOCALAPPDATA%\Tesoriere, which is jpackage's
                // default: uninstalling, and so every update, deletes the install folder with all it holds (SPEC R141)
                installationPath = "TesoriereApp"   // one folder: jpackage's MSI fails on a nested one
                dirChooser = false   // nor can another folder be picked: it would be deleted whole too
                // Windows knows an update by it: never changed once any build has been installed
                upgradeUuid = "7a6c965c-c176-4b5b-a8f5-0dc2f89b0ad7"
                menuGroup = "Tesoriere"
                perUserInstall = true
                shortcut = true
                iconFile.set(project.file("icon/tesoriere.ico"))   // from tools/build_icon.py
            }
        }
    }
}
