package com.hazia.tesoriere.ui.text

/**
 * A text of the app's own words holding names the user, a bank or another app gave (a payee, a
 * category, an expense, a file name, a bank row's text, a store), each name's place in [names].
 * A screen header shows it on one line, cutting only those names in the middle with "…" when the
 * whole does not fit (SPEC R16 Screen header, owner 2026-12-10); the app's own words are never cut.
 * It reads as its [text] wherever a plain text is taken.
 */
class Named(val text: String, val names: List<IntRange>) : CharSequence by text {
    override fun toString() = text
    override fun equals(other: Any?) = other is Named && other.text == text && other.names == names
    override fun hashCode() = text.hashCode() * 31 + names.hashCode()

    /**
     * The text as shown, [lines] measuring how many lines a text takes: whole when it takes one;
     * otherwise each name longer than a cap is cut in its middle to the cap, "…" included, the
     * longest names first, at the largest cap that takes one line. A cut keeps at least [keep]
     * characters on each side. When even that shortest cut takes more than one line, as at a large
     * text size, the names are cut to fill the lines that shortest cut takes and no more: the header
     * grows with the text size, never because of a name (SPEC R16 Screen header, Text size).
     */
    fun fitted(keep: Int = 3, lines: (String) -> Int): String {
        if (names.isEmpty() || lines(text) <= 1) return text
        val floor = 2 * keep + 1
        val longest = names.maxOf { it.last - it.first + 1 }
        if (longest <= floor) return text
        val target = maxOf(1, lines(capped(floor)))
        if (lines(text) <= target) return text
        val fits = { t: String -> lines(t) <= target }
        // the largest cap that fits: a shorter cap never makes the text longer
        var lo = floor
        var hi = longest - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (fits(capped(mid))) lo = mid else hi = mid - 1
        }
        return capped(lo)
    }

    /** The text with each name longer than [cap] characters cut in its middle to [cap], "…" included. */
    private fun capped(cap: Int): String = buildString {
        var at = 0
        for (r in names.sortedBy { it.first }) {
            append(text, at, r.first)
            val name = text.substring(r)
            append(if (name.length > cap) middleCut(name, cap) else name)
            at = r.last + 1
        }
        append(text, at, text.length)
    }

    companion object {
        private const val MARK = ''
        private const val END = ''
        private const val FIRST_INDEX = ''

        /**
         * The text [build] writes with the catalogue's words, each name passed through `name(...)`,
         * with each name's place marked: `Named.of { name -> s.toPairWith(name(row.text), day) }`.
         * A name reaches the catalogue as a placeholder keeping its first letter, which Italian reads
         * to write "ad" before a vowel; the catalogue only places a name, never changes it.
         */
        fun of(build: (name: (String) -> String) -> String): Named {
            val given = mutableListOf<String>()
            val template = build { n ->
                if (n.isEmpty()) n
                else {
                    given += n
                    n.substring(0, 1) + MARK + (FIRST_INDEX + (given.size - 1)) + END
                }
            }
            val names = mutableListOf<IntRange>()
            val out = StringBuilder()
            var i = 0
            while (i < template.length) {
                val c = template[i]
                // a placeholder: the name's first letter, the mark, its index and the end
                if (i + 3 < template.length && template[i + 1] == MARK && template[i + 3] == END) {
                    val name = given[template[i + 2] - FIRST_INDEX]
                    check(c == name[0]) { "a name changed on its way through the catalogue: $name" }
                    names += out.length until out.length + name.length
                    out.append(name)
                    i += 4
                } else {
                    out.append(c)
                    i++
                }
            }
            // a catalogue function that dropped or changed a name would show it wrong or cut its words: say so
            check(names.size == given.size) { "${given.size} name(s) given, ${names.size} placed in: $out" }
            return Named(out.toString(), names)
        }

        /** [name] cut in its middle to [cap] characters, "…" included, its start and end kept, no pair of a character split. */
        internal fun middleCut(name: String, cap: Int): String {
            var head = cap / 2
            var tail = cap - 1 - head
            if (head > 0 && name[head - 1].isHighSurrogate()) head--
            if (tail > 0 && name[name.length - tail].isLowSurrogate()) tail--
            return name.take(head).trimEnd() + "…" + name.takeLast(tail).trimStart()
        }
    }
}
