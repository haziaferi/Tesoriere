// :desktopApp -- the Windows host (SPEC R06) over :ui's screens: the main window, one instance at a
// time, Windows' text size. Its packaging (the MSI, the icon) comes with phase 2's Task 18.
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
    }
}
