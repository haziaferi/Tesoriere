package com.hazia.tesoriere.desktop

import java.util.concurrent.TimeUnit

/** R16's cap: text grows up to 200 %. */
private const val MAX_SCALE = 2.0f

/**
 * The font scale from `reg.exe query`'s output for `TextScaleFactor` (Windows' "Text size", 100 to
 * 225): 100 reads as 1, 150 as 1.5, held at 2 from 200 up (SPEC R16: up to 200 %), and output
 * holding no such value as 1.
 */
fun parseTextScale(regOutput: String): Float {
    val m = Regex("""TextScaleFactor\s+REG_DWORD\s+0x([0-9a-fA-F]+)""").find(regOutput) ?: return 1f
    val percent = m.groupValues[1].toInt(16).coerceIn(100, 225)
    return (percent / 100f).coerceAtMost(MAX_SCALE)
}

/** Windows' text size, read once at start (phase 2 plan, provisional choices). */
object TextScale {
    fun read(): Float = regQuery("""HKCU\Software\Microsoft\Accessibility""", "TextScaleFactor")?.let(::parseTextScale) ?: 1f
}

/**
 * `reg.exe query <key> /v <value>`'s output, read-only, or null when it fails or takes over 5
 * seconds: the process is waited for first (its output is a few lines, well inside the pipe's
 * buffer) and killed on the timeout, so a hung query never holds up the start.
 */
internal fun regQuery(key: String, value: String): String? = runCatching {
    val p = ProcessBuilder("reg.exe", "query", key, "/v", value).redirectErrorStream(true).start()
    if (!p.waitFor(5, TimeUnit.SECONDS)) {
        p.destroyForcibly()
        null
    } else {
        p.inputStream.bufferedReader().readText()
    }
}.getOrNull()
