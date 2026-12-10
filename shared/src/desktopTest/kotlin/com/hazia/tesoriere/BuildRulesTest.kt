package com.hazia.tesoriere

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The rules the build files and sources keep rather than the engine: no way onto the network
 * (SPEC R08) and Android 11 as the oldest Android (SPEC R09). The build checks the merged manifest
 * on every assemble and bundle; this test reads what is committed.
 */
class BuildRulesTest {
    /** The repository's root, from the module's own folder or the root itself. */
    private val root: File = listOf(File(".."), File("."))
        .firstOrNull { File(it, "settings.gradle.kts").isFile && File(it, "androidApp").isDirectory }
        ?: error("repository root not found from ${File(".").absolutePath}")

    private fun sources(): List<File> = listOf("shared/src", "ui/src", "androidApp/src", "desktopApp/src")
        .flatMap { File(root, it).walkTopDown().filter { f -> f.isFile && f.extension == "kt" && "Test" !in f.path }.toList() }

    // SPEC:R08
    @Test fun `R08 the Android manifest asks for no Internet, and no app source reaches for the network`() {
        val manifest = File(root, "androidApp/src/main/AndroidManifest.xml").readText()
        assertFalse("android.permission.INTERNET" in manifest)
        val all = sources()
        assertTrue(all.size > 50, "the sources were found: ${all.size}")
        val reaching = all.filter { f -> f.readLines().any { l -> NETWORK.any { it in l } } }.map { it.name }
        assertEquals(emptyList(), reaching)
    }

    // SPEC:R09
    @Test fun `R09 the Android and shared builds take Android 11, minSdk 30`() {
        for (module in listOf("androidApp", "shared", "ui")) {
            val gradle = File(root, "$module/build.gradle.kts").readText()
            assertTrue(Regex("""minSdk\s*=\s*30\b""").containsMatchIn(gradle), module)
        }
    }

    private companion object {
        val NETWORK = listOf("java.net.", "javax.net.", "HttpURLConnection", "HttpClient", "okhttp3", "io.ktor")
    }
}
