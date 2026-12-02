// :desktopApp -- the Windows host (SPEC R06) over :ui's screens. No window yet: the main window and
// its packaging (Compose Desktop's application block) come with the hosts (phase 2 plan, Tasks 6 and 18).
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
}
