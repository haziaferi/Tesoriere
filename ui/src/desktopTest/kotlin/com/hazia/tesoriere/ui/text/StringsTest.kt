package com.hazia.tesoriere.ui.text

import java.io.File
import kotlin.reflect.KProperty1
import kotlin.reflect.full.memberProperties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every word the app shows is the mockups' (SPEC R07, R13, R16): design/mockups/strings.tsv lists
 * each visible text of the mockups, English beside Italian, written by tools/mockup_strings.py.
 */
class StringsTest {
    private val rows: Set<Pair<String, String>> by lazy {
        val root = System.getProperty("tesoriere.root") ?: error("tesoriere.root is not set")
        File(root, "design/mockups/strings.tsv").readLines(Charsets.UTF_8).drop(1).filter { it.isNotBlank() }
            .map { it.split('\t') }
            // a row's chevron and arrow are drawn by the screen, not held in the words
            .map { bare(it[1]) to bare(it[2]) }
            // a line the mockups build from pieces joined by " · " (a date and a status, say) also
            // lends each piece, paired with the piece in the same place in the other language
            .flatMap { (en, it) ->
                val a = en.split(" · ")
                val b = it.split(" · ")
                listOf(en to it) + if (a.size == b.size && a.size > 1) a.zip(b) else emptyList()
            }.toSet()
    }
    private val en: Set<String> by lazy { rows.map { it.first }.toSet() }
    private val it: Set<String> by lazy { rows.map { it.second }.toSet() }

    private fun bare(s: String) = s.removeSuffix("›").removePrefix("→").trim()

    // SPEC:R07 SPEC:R16
    @Test
    fun `every fixed English string and its Italian twin stand on one row of the mockups' strings`() {
        val props = Strings::class.memberProperties.filter { it.returnType.classifier == String::class }
        assertTrue(props.size > 50, "found ${props.size} fixed strings")
        val missing = props.mapNotNull { p ->
            @Suppress("UNCHECKED_CAST") val q = p as KProperty1<Strings, String>
            val pair = q.get(En) to q.get(It)
            if (pair in rows) null else "${p.name}: $pair"
        }
        assertTrue(missing.isEmpty(), "not in design/mockups/strings.tsv:\n" + missing.joinToString("\n"))
    }

    private fun e(s: String) = assertTrue(s in en, "English not in the mockups: $s")
    private fun i(s: String) = assertTrue(s in it, "Italian not in the mockups: $s")
    private fun m(c: Long, l: Lang) = MoneyText.format(c, l)

    // SPEC:R07 SPEC:R16
    @Test
    fun `strings with figures on This month and the receipt read as the mockups`() {
        e(En.receiptsWaiting(3)); i(It.receiptsWaiting(3))
        e(En.fromChatelaineLast("12 December")); i(It.fromChatelaineLast("12 dicembre"))
        e(En.lastImportedFor("November")); i(It.lastImportedFor("novembre"))
        e(En.savingsLine(m(61000, Lang.EN), 2, 52)); i(It.savingsLine(m(61000, Lang.IT), 2, 52))
        e(En.of(m(30000, Lang.EN))); i(It.of(m(30000, Lang.IT)))
        e(En.amountOf(m(42000, Lang.EN), m(56000, Lang.EN))); i(It.amountOf(m(42000, Lang.IT), m(56000, Lang.IT)))
        e(En.receiptOf(1, 3)); i(It.receiptOf(1, 3))
        e(En.fromChatelaineMoreWaiting(2)); i(It.fromChatelaineMoreWaiting(2))
        e(En.linesFrom(8, 3)); i(It.linesFrom(8, 3))
        e(En.unlinkedNote(2)); i(It.unlinkedNote(2))
        e(En.needsCategory("Pet food")); i(It.needsCategory("Cibo animali"))
        e(En.record(m(4870, Lang.EN))); i(It.record(m(4870, Lang.IT)))
        e(En.noCategoryYet("Pet food")); i(It.noCategoryYet("Cibo animali"))
        e(En.closeReceiptBody(1)); i(It.closeReceiptBody(1))
    }

    // SPEC:R07 SPEC:R16
    @Test
    fun `strings with figures on the statement and the payment screens read as the mockups`() {
        e(En.statementLine("ING", "1–14 December", 6)); i(It.statementLine("ING", "1–14 dicembre", 6))
        e(En.recordRows(3, m(5100, Lang.EN), m(4000, Lang.EN))); i(It.recordRows(3, m(5100, Lang.IT), m(4000, Lang.IT)))
        e(En.statementStrip(3, 2, 1)); i(It.statementStrip(3, 2, 1))
        e(En.pairsWithReceipt("Esselunga", "9 Dec", m(3860, Lang.EN))); i(It.pairsWithReceipt("Esselunga", "9 dic", m(3860, Lang.IT)))
        e(En.difference(MoneyText.format(-40, Lang.EN, true))); i(It.difference(MoneyText.format(-40, Lang.IT, true)))
        e(En.suggestionLine(listOf("Groceries", "Household", "Pet food"))); i(It.suggestionLine(listOf("Spesa", "Casa", "Cibo animali")))
        e(En.inAll(m(12000, Lang.EN))); i(It.inAll(m(12000, Lang.IT)))
        e(En.savePayment(m(2340, Lang.EN))); i(It.savePayment(m(2340, Lang.IT)))
        e(En.saveUncategorised(m(2000, Lang.EN))); i(It.saveUncategorised(m(2000, Lang.IT)))
        e(En.splitStrip(m(10000, Lang.EN), m(2000, Lang.EN))); i(It.splitStrip(m(10000, Lang.IT), m(2000, Lang.IT)))
        e(En.loggedByHandInto("December")); i(It.loggedByHandInto("dicembre"))
        e(En.categoryWithPayment("Health", m(3540, Lang.EN), m(4000, Lang.EN)))
        i(It.categoryWithPayment("Salute", m(3540, Lang.IT), m(4000, Lang.IT)))
        e(En.categoryThisMonth("Health")); i(It.categoryThisMonth("Salute"))
        e(En.today("Wednesday 2 December")); i(It.today("mercoledì 2 dicembre"))
    }

    // SPEC:R07 SPEC:R16
    @Test
    fun `strings with figures on Plan, Reports, Settings and the Ledger read as the mockups`() {
        e(En.monthlyUntil(m(10000, Lang.EN), "August")); i(It.monthlyUntil(m(10000, Lang.IT), "agosto"))
        e(En.monthlyUntil(m(6000, Lang.EN), "April 2028")); i(It.monthlyUntil(m(6000, Lang.IT), "aprile 2028"))
        e(En.dueMonthly("1 January")); i(It.dueMonthly("1 gennaio"))
        e(En.dueYearly("3 March", m(3850, Lang.EN))); i(It.dueYearly("3 marzo", m(3850, Lang.IT)))
        e(En.spendingIn("December")); i(It.spendingIn("dicembre"))
        e(En.monthSoFar("December")); i(It.monthSoFar("dicembre"))
        e(En.days(52)); i(It.days(52))
        e(En.ageOfMoneyLine(29)); i(It.ageOfMoneyLine(29))
        e(En.items(3)); i(It.items(3))
        e(En.linked(8)); i(It.linked(8))
        e(En.weeklyLastOn("7 Dec")); i(It.weeklyLastOn("7 dic"))
        e(En.languageValue(Lang.EN)); i(It.languageValue(Lang.IT))
        e(En.languageLine(Lang.EN)); i(It.languageLine(Lang.IT))
        e(En.toGoal("Holiday")); i(It.toGoal("Vacanze"))
        e(En.dot("12 Dec", En.receiptWord)); i(It.dot("12 dic", It.receiptWord))
        e(En.dot("9 Dec", En.receiptAndBank)); i(It.dot("9 dic", It.receiptAndBank))
        e(En.startMonth("January")); i(It.startMonth("gennaio"))
    }

    // SPEC:R07
    @Test
    fun `Italian elides before 8 and 11 and writes ad before a vowel`() {
        assertEquals("Si abbina allo scontrino Coop dell’8 dic, 9,00 €", It.pairsWithReceipt("Coop", "8 dic", "9,00 €"))
        assertEquals("Da Chatelaine, l’ultimo dell’11 dicembre", It.fromChatelaineLast("11 dicembre"))
        assertEquals("scade l’8 marzo · mensile", It.dueMonthly("8 marzo"))
        assertEquals("Inserito a mano, ad aprile", It.loggedByHandInto("aprile"))
        assertEquals("1 scontrino in attesa", It.receiptsWaiting(1))
        assertEquals("1 receipt waiting", En.receiptsWaiting(1))
    }

    // SPEC:R07
    @Test
    fun `Italian is chosen for an Italian device and an override wins`() {
        assertEquals(Lang.IT, resolve(LanguageChoice.DEVICE, "it"))
        assertEquals(Lang.IT, resolve(LanguageChoice.DEVICE, "it-CH"))
        assertEquals(Lang.EN, resolve(LanguageChoice.DEVICE, "de"))
        assertEquals(Lang.EN, resolve(LanguageChoice.EN, "it"))
        assertEquals(Lang.IT, resolve(LanguageChoice.IT, "en"))
        assertEquals(It, strings(Lang.IT))
        assertEquals(En, strings(Lang.EN))
    }
}
