package com.hazia.tesoriere.ui.text

import com.hazia.tesoriere.ui.state.CadenceChoice
import java.io.File
import kotlin.reflect.KProperty1
import kotlin.reflect.full.declaredMemberFunctions
import kotlin.reflect.full.memberProperties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import com.hazia.tesoriere.ui.screens.ledger.ENGINE_LABELS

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

    private fun bare(s: String) = s.removeSuffix("›").removePrefix("→").trim()

    // SPEC:R07 SPEC:R16
    @Test
    fun `every fixed English string and its Italian twin stand on one row of the mockups' strings`() {
        // the one stated exception: the name Start empty gives its Profile is on no screen, so no
        // mockup holds it; SPEC R16 First run words it, Main or Principale
        val props = Strings::class.memberProperties.filter { it.returnType.classifier == String::class && it.name != "firstProfileName" }
        assertEquals("Main" to "Principale", En.firstProfileName to It.firstProfileName)
        assertTrue(props.size > 50, "found ${props.size} fixed strings")
        val missing = props.mapNotNull { p ->
            @Suppress("UNCHECKED_CAST") val q = p as KProperty1<Strings, String>
            val pair = q.get(En) to q.get(It)
            if (pair in rows) null else "${p.name}: $pair"
        }
        assertTrue(missing.isEmpty(), "not in design/mockups/strings.tsv:\n" + missing.joinToString("\n"))
    }

    /** The English and the Italian text stand together on one row of the mockups' strings. */
    private fun both(en: String, it: String) = assertTrue((en to it) in rows, "not a pair in the mockups: $en | $it")
    private fun m(c: Long, l: Lang) = MoneyText.format(c, l)

    // SPEC:R07 SPEC:R16
    @Test
    fun `why a button waits reads as the mockups`() {
        both(En.onlyCategory("Household"), It.onlyCategory("Casa"))
        both(En.partsNotTheAmount(m(5000, Lang.EN), m(4200, Lang.EN)), It.partsNotTheAmount(m(5000, Lang.IT), m(4200, Lang.IT)))
    }

    // SPEC:R07 SPEC:R16
    @Test
    fun `strings with figures on This month and the receipt read as the mockups`() {
        both(En.receiptsWaiting(3), It.receiptsWaiting(3))
        both(En.fromChatelaineLast("12 December"), It.fromChatelaineLast("12 dicembre"))
        both(En.lastImportedFor("November"), It.lastImportedFor("novembre"))
        both(En.savingsLine(m(61000, Lang.EN), 2, 52), It.savingsLine(m(61000, Lang.IT), 2, 52))
        both(En.of(m(30000, Lang.EN)), It.of(m(30000, Lang.IT)))
        both(En.amountOf(m(42000, Lang.EN), m(56000, Lang.EN)), It.amountOf(m(42000, Lang.IT), m(56000, Lang.IT)))
        both(En.receiptOf(1, 3), It.receiptOf(1, 3))
        both(En.fromChatelaineMoreWaiting(2), It.fromChatelaineMoreWaiting(2))
        both(En.linesFrom(8, 3), It.linesFrom(8, 3))
        both(En.unlinkedNote(2), It.unlinkedNote(2))
        both(En.needsCategory(listOf("Pet food")), It.needsCategory(listOf("Cibo animali")))
        both(En.record(m(4870, Lang.EN)), It.record(m(4870, Lang.IT)))
        both(En.noCategoryYet("Pet food"), It.noCategoryYet("Cibo animali"))
        both(En.closeReceiptBody(1, null, emptyList(), emptyList()), It.closeReceiptBody(1, null, emptyList(), emptyList()))
    }

    // SPEC:R07 SPEC:R16 SPEC:R70
    @Test
    fun `strings of New Month's dialog and the month picker read as the second set of mockups`() {
        both(En.startMonthAsk("January"), It.startMonthAsk("gennaio"))
        both(En.newMonthBody("December", "January", m(0, Lang.EN), listOf("Rent, " + m(65000, Lang.EN))),
            It.newMonthBody("dicembre", "gennaio", m(0, Lang.IT), listOf("Affitto, " + m(65000, Lang.IT))))
        both(En.amountSpent(m(151200, Lang.EN)), It.amountSpent(m(151200, Lang.IT)))
    }

    // SPEC:R07
    @Test
    fun `every label the engine stores reads as the ledger-labels mockup words it`() {
        assertEquals(21, ENGINE_LABELS.size)
        for (l in ENGINE_LABELS) both(En.stored(l), It.stored(l))
        assertEquals("Coop", It.stored("Coop"))
        // a template keeps the name in it as the user typed it
        for ((tpl, en, it) in listOf(Triple("Toward", "Holiday", "Vacanze"), Triple("Spent from", "Holiday", "Vacanze"), Triple("Payment to", "Visa", "Visa"))) both(En.stored("$tpl $en"), It.stored("$tpl $it"))
        both(En.stored("Visa payment"), It.stored("Visa payment"))
    }

    // SPEC:R07 SPEC:R16 SPEC:R49
    @Test
    fun `strings of Set Savings, a category's month and the search read as the second set of mockups`() {
        both(En.setSavingsTo(m(482000, Lang.EN)), It.setSavingsTo(m(482000, Lang.IT)))
        both(En.inMonth("December"), It.inMonth("dicembre"))
        both(En.foundInEveryMonth(2), It.foundInEveryMonth(2))
        // the builder's forms
        assertEquals("1 found, in every month" to "1 trovato, in tutti i mesi", En.foundInEveryMonth(1) to It.foundInEveryMonth(1))
        assertEquals("Ad agosto", It.inMonth("agosto"))
    }

    // SPEC:R07 SPEC:R16 SPEC:R33 SPEC:R114 SPEC:R118
    @Test
    fun `strings of the receipt review's notes, pair, steps and dialogs read as the fourth set of mockups`() {
        both(En.unlinkedMovedNote(1), It.unlinkedMovedNote(1))
        both(En.unlinkedNote(1), It.unlinkedNote(1))
        both(En.needsCategory(listOf("Pet food", "Garden")), It.needsCategory(listOf("Cibo animali", "Giardino")))
        // R33's dialog for each change kind the mockups word
        both(En.closeReceiptBody(2, "Holiday", emptyList(), listOf("Pet food")), It.closeReceiptBody(2, "Vacanze", emptyList(), listOf("Cibo animali")))
        both(En.closeReceiptBody(0, null, listOf("Pet food" to "Groceries"), listOf("Garden", "Flowers")),
            It.closeReceiptBody(0, null, listOf("Cibo animali" to "Spesa"), listOf("Giardino", "Fiori")))
        both(En.closeReceiptBody(0, "Holiday", emptyList(), emptyList()), It.closeReceiptBody(0, "Vacanze", emptyList(), emptyList()))
        both(En.leaveForLater, It.leaveForLater)
        both(En.laterAndLose, It.laterAndLose)
        both(En.lineLabel("Milk", "1 l", 2), It.lineLabel("Latte", "1 l", 2))
        both(En.lineLabel("Milk", "1 l", 1), It.lineLabel("Latte", "1 l", 1))
        both(En.lineLabel("Tomatoes", null, 1), It.lineLabel("Pomodori", null, 1))
        both(En.namesDiffer("Cleaning", "Household"), It.namesDiffer("Pulizie", "Casa"))
        both(En.renameInChatelaine("Flowers", "Gifts"), It.renameInChatelaine("Fiori", "Regali"))
        both(En.addedAsCategory("Pet food"), It.addedAsCategory("Cibo animali"))
        both(En.nameAndDay("COOP VIA ROMA 0412", "14 Dec"), It.nameAndDay("COOP VIA ROMA 0412", "14 dic"))
        both(En.fromTheBank(listOf("Groceries")), It.fromTheBank(listOf("Spesa")))
        both(En.pairsWithBankRow("COOP VIA ROMA 0412", "14 Dec", m(4900, Lang.EN)), It.pairsWithBankRow("COOP VIA ROMA 0412", "14 dic", m(4900, Lang.IT)))
        both(En.difference(MoneyText.format(30, Lang.EN, true)), It.difference(MoneyText.format(30, Lang.IT, true)))
        both(En.dot(En.dot("Parmesan", m(690, Lang.EN)), En.nowIn("Groceries")), It.dot(It.dot("Parmigiano", m(690, Lang.IT)), It.nowIn("Spesa")))
        both(En.dot(En.dot("Dry food, 2 kg", m(2490, Lang.EN)), En.inNoCategoryYet), It.dot(It.dot("Crocchette, 2 kg", m(2490, Lang.IT)), It.inNoCategoryYet))
        both(En.movesKeepsLink("Groceries"), It.movesKeepsLink("Spesa"))
        both(En.movesStaysUnlinked("Pet food"), It.movesStaysUnlinked("Cibo animali"))
        both(En.linkNamed("Pet food"), It.linkNamed("Cibo animali"))
        both(En.chatelaineCategoryWith(2), It.chatelaineCategoryWith(2))
        both(En.linkNote("Pet food"), It.linkNote("Cibo animali"))
        both(En.filedHere("Pet food"), It.filedHere("Cibo animali"))
        both(En.addNamed("Pet food"), It.addNamed("Cibo animali"))
        both(En.dot(MoneyText.format(-40, Lang.EN, true), En.nameAndDay("Esselunga", "9 Dec")),
            It.dot(MoneyText.format(-40, Lang.IT, true), It.nameAndDay("Esselunga", "9 dic")))
        // the builder's count forms and single changes no mockup shows
        assertEquals("New in Chatelaine, with no category of this name here. Its 2 lines are in categories on this receipt; nothing is linked.", En.unlinkedMovedNote(2))
        assertEquals("A Chatelaine category with 1 line on this receipt" to "Di Chatelaine · 1 riga in questo scontrino",
            En.chatelaineCategoryWith(1) to It.chatelaineCategoryWith(1))
        assertEquals("Your change here will be lost: Pet food added as a category. The receipt stays waiting.",
            En.closeReceiptBody(0, null, emptyList(), listOf("Pet food")))
        assertEquals("Le modifiche andranno perse: 1 riga spostata in un’altra categoria, Cibo animali collegata a Spesa. Lo scontrino resta in attesa.",
            It.closeReceiptBody(1, null, listOf("Cibo animali" to "Spesa"), emptyList()))
        assertEquals("Si abbina alla riga bancaria COOP 0412 dell’8 dic, €9,00", It.pairsWithBankRow("COOP 0412", "8 dic", "€9,00"))
        // more builder's drafts
        assertEquals("Le sue 2 righe hanno una categoria in questo scontrino; non viene collegato nulla.", It.unlinkedMovedNote(2).substringAfter("nome. "))
        assertEquals("Your change here will be lost: Pet food linked to Groceries. The receipt stays waiting.",
            En.closeReceiptBody(0, null, listOf("Pet food" to "Groceries"), emptyList()))
        assertEquals("La modifica andrà persa: Cibo animali aggiunta come categoria. Lo scontrino resta in attesa.",
            It.closeReceiptBody(0, null, emptyList(), listOf("Cibo animali")))
        assertEquals("Your changes here will be lost: Pet food linked to Groceries, Garden linked to Household. The receipt stays waiting.",
            En.closeReceiptBody(0, null, listOf("Pet food" to "Groceries", "Garden" to "Household"), emptyList()))
        assertEquals("Pet food, Garden and Flowers need a category before this can be recorded.", En.needsCategory(listOf("Pet food", "Garden", "Flowers")))
        assertEquals("Cibo animali, Giardino e Fiori hanno bisogno di una categoria prima di registrare.", It.needsCategory(listOf("Cibo animali", "Giardino", "Fiori")))
        assertEquals("Your changes here will be lost: Garden, Flowers and Pet food added as categories. The receipt stays waiting.",
            En.closeReceiptBody(0, null, emptyList(), listOf("Garden", "Flowers", "Pet food")))
    }

    // SPEC:R07 SPEC:R16 SPEC:R28 SPEC:R30
    @Test
    fun `strings of the receipt folder on This month and the files not taken read as the fourth set of mockups`() {
        both(En.receiptsWaiting(0), It.receiptsWaiting(0))
        both(En.folderGone("Documents/Chatelaine"), It.folderGone("Documents/Chatelaine"))
        both(En.folderGone("D:\\Sync\\Chatelaine"), It.folderGone("D:\\Sync\\Chatelaine"))
        both(En.filesNotTakenCount(3), It.filesNotTakenCount(3))
        both(En.folderFiles(3), It.folderFiles(3))
        both(En.needsNewerFormat(2), It.needsNewerFormat(2))
        both(En.inCurrency("USD", "EUR"), It.inCurrency("USD", "EUR"))
        // the builder's count form for one file, and a last receipt of another year
        assertEquals("1 file not taken" to "1 file non preso", En.filesNotTakenCount(1) to It.filesNotTakenCount(1))
        assertEquals("From Chatelaine, last on 12 December 2025" to "Da Chatelaine, l’ultimo del 12 dicembre 2025",
            En.fromChatelaineLast(En.dayAndYear("12 December", 2025)) to It.fromChatelaineLast(It.dayAndYear("12 dicembre", 2025)))
    }

    // SPEC:R07 SPEC:R16
    @Test
    fun `strings with figures on the statement and the payment screens read as the mockups`() {
        both(En.statementLine("movimenti-dicembre.csv", "1–14 December", 6), It.statementLine("movimenti-dicembre.csv", "1°–14 dicembre", 6))
        both(En.recordRows(3, m(5100, Lang.EN), m(4000, Lang.EN)), It.recordRows(3, m(5100, Lang.IT), m(4000, Lang.IT)))
        both(En.statementStrip(3, 2, 1), It.statementStrip(3, 2, 1))
        both(En.pairsWithReceipt("Esselunga", "9 Dec", m(3860, Lang.EN)), It.pairsWithReceipt("Esselunga", "9 dic", m(3860, Lang.IT)))
        both(En.difference(MoneyText.format(-40, Lang.EN, true)), It.difference(MoneyText.format(-40, Lang.IT, true)))
        both(En.suggestionLine(listOf("Groceries", "Household", "Pet food")), It.suggestionLine(listOf("Spesa", "Casa", "Cibo animali")))
        both(En.inAll(m(12000, Lang.EN)), It.inAll(m(12000, Lang.IT)))
        both(En.savePayment(m(2340, Lang.EN)), It.savePayment(m(2340, Lang.IT)))
        both(En.splitNote(m(2000, Lang.EN)), It.splitNote(m(2000, Lang.IT)))
        both(En.savePayment(m(12000, Lang.EN)), It.savePayment(m(12000, Lang.IT)))
        both(En.splitStrip(m(10000, Lang.EN), m(2000, Lang.EN)), It.splitStrip(m(10000, Lang.IT), m(2000, Lang.IT)))
        both(En.loggedByHandInto("December"), It.loggedByHandInto("dicembre"))
        both(En.categoryWithPayment("Health", m(3540, Lang.EN), m(4000, Lang.EN)), It.categoryWithPayment("Salute", m(3540, Lang.IT), m(4000, Lang.IT)))
        both(En.categoryThisMonth("Health"), It.categoryThisMonth("Salute"))
        both(En.today("Wednesday 2 December"), It.today("mercoledì 2 dicembre"))
    }

    // SPEC:R07 SPEC:R16 SPEC:R26 SPEC:R37 SPEC:R40 SPEC:R107 SPEC:R119
    @Test
    fun `strings of the statement's states, Pair by hand and the waiting receipt's review read as the fourth set of mockups`() {
        // a figure at zero left out (mockup `statement-paired`), and every count at zero but one (mockup `statement-nothing`)
        both(En.recordRows(3, m(8920, Lang.EN), null), It.recordRows(3, m(8920, Lang.IT), null))
        both(En.statementStrip(3, 0, 1), It.statementStrip(3, 0, 1))
        both(En.statementStrip(0, 0, 6), It.statementStrip(0, 0, 6))
        both(En.statementStrip(4, 1, 1), It.statementStrip(4, 1, 1))
        both(En.rowsNeedCategory(1), It.rowsNeedCategory(1))
        both(En.categoryDeletedSince(listOf("Household"), m(535, Lang.EN)), It.categoryDeletedSince(listOf("Casa"), m(535, Lang.IT)))
        both(En.pairByHandNote("6", "9 December", m(50, Lang.EN)), It.pairByHandNote("6", "9 dicembre", m(50, Lang.IT)))
        both(En.pairWith("Farmacia Centrale", "9 Dec"), It.pairWith("Farmacia Centrale", "9 dic"))
        both(En.toPairWith("FARMACIA CENTRALE", "9 Dec"), It.toPairWith("FARMACIA CENTRALE", "9 dic"))
        both(En.dot("9 Dec", En.waiting), It.dot("9 dic", It.waiting))
        both(En.dot("2 Dec", En.recorded), It.dot("2 dic", It.recorded))
        both(En.dot(En.dot("FARMACIA CENTRALE", "9 Dec"), m(-1200, Lang.EN)), It.dot(It.dot("FARMACIA CENTRALE", "9 dic"), m(-1200, Lang.IT)))
        // the builder's count forms and pieces no mockup shows
        assertEquals("Record 1 row: €40.00 in" to "Registra 1 riga: €40,00 entrano", En.recordRows(1, null, m(4000, Lang.EN)) to It.recordRows(1, null, m(4000, Lang.IT)))
        assertEquals("" to "", En.statementStrip(0, 0, 0) to It.statementStrip(0, 0, 0))
        assertEquals("3 rows need a category before this can be recorded." to "3 righe hanno bisogno di una categoria prima di registrare.",
            En.rowsNeedCategory(3) to It.rowsNeedCategory(3))
        assertEquals("Household and Garden were deleted since: pick a category for their €9.35." to
            "Casa e Giardino sono state eliminate: scegli una categoria per i loro €9,35.",
            En.categoryDeletedSince(listOf("Household", "Garden"), m(935, Lang.EN)) to It.categoryDeletedSince(listOf("Casa", "Giardino"), m(935, Lang.IT)))
        assertEquals("Prima gli scontrini dal 29 novembre al 2 dicembre con un totale entro €0,50; si può scegliere qualsiasi scontrino.",
            It.pairByHandNote("29 novembre", "2 dicembre", m(50, Lang.IT)))
        assertEquals("Prima gli scontrini dall’8 all’11 dicembre con un totale entro €0,50; si può scegliere qualsiasi scontrino.",
            It.pairByHandNote("8", "11 dicembre", m(50, Lang.IT)))
        assertEquals("Prima gli scontrini dal 1° al 4 dicembre con un totale entro €0,50; si può scegliere qualsiasi scontrino.",
            It.pairByHandNote("1", "4 dicembre", m(50, Lang.IT)))
        assertEquals("Da abbinare ad ESSELUNGA MI 22, 10 dic", It.toPairWith("ESSELUNGA MI 22", "10 dic"))
    }

    // SPEC:R07 SPEC:R16 SPEC:R54
    @Test
    fun `strings of the payment's pickers and the Goal short of it read as the mockups`() {
        both(En.partOf("Ikea San Giuliano", m(7000, Lang.EN)), It.partOf("Ikea San Giuliano", m(7000, Lang.IT)))
        both(En.spentThisMonth(m(21240, Lang.EN), m(30000, Lang.EN)), It.spentThisMonth(m(21240, Lang.IT), m(30000, Lang.IT)))
        both(En.comesFrom(m(4870, Lang.EN)), It.comesFrom(m(4870, Lang.IT)))
        both(En.goalSaved(m(40000, Lang.EN)), It.goalSaved(m(40000, Lang.IT)))
        both(En.dot("Ikea San Giuliano", En.nowOn("Friday 11 December")), It.dot("Ikea San Giuliano", It.nowOn("venerdì 11 dicembre")))
        both(En.useTyped("Farm"), It.useTyped("Farm"))
        both(En.dot("Health", En.lastOn("9 December")), It.dot("Salute", It.lastOn("9 dicembre")))
        both(En.goalHolds("Holiday", m(40000, Lang.EN)), It.goalHolds("Vacanze", m(40000, Lang.IT)))
        both(En.goalShortBody(m(5000, Lang.EN)), It.goalShortBody(m(5000, Lang.IT)))
        both(En.takeFromSavings(m(5000, Lang.EN)), It.takeFromSavings(m(5000, Lang.IT)))
        assertEquals(7, En.weekdayInitials.size)
        En.weekdayInitials.zip(It.weekdayInitials).forEach { (e, i) -> both(e, i) }
    }

    // SPEC:R07 SPEC:R16
    @Test
    fun `strings with figures on Plan, Reports, Settings and the Ledger read as the mockups`() {
        both(En.monthlyUntil(m(10000, Lang.EN), "August"), It.monthlyUntil(m(10000, Lang.IT), "agosto"))
        both(En.monthlyUntil(m(6000, Lang.EN), "December 2027"), It.monthlyUntil(m(6000, Lang.IT), "dicembre 2027"))
        both(En.dueLine(CadenceChoice.MONTH, "1 January", null, null), It.dueLine(CadenceChoice.MONTH, "1 gennaio", null, null))
        both(En.dueLine(CadenceChoice.YEAR, "3 March", m(3850, Lang.EN), null), It.dueLine(CadenceChoice.YEAR, "3 marzo", m(3850, Lang.IT), null))
        both(En.spendingIn("December"), It.spendingIn("dicembre"))
        both(En.monthSoFar("December"), It.monthSoFar("dicembre"))
        both(En.days(52), It.days(52))
        both(En.ageOfMoneyLine(29), It.ageOfMoneyLine(29))
        both(En.items(3), It.items(3))
        both(En.linked(8), It.linked(8))
        both(En.weeklyLastOn("7 Dec"), It.weeklyLastOn("7 dic"))
        both(En.languageValue(Lang.EN), It.languageValue(Lang.IT))
        both(En.languageLine(Lang.EN), It.languageLine(Lang.IT))
        both(En.asTheDeviceIs(Lang.EN), It.asTheDeviceIs(Lang.IT))
        both(En.toGoal("Holiday"), It.toGoal("Vacanze"))
        both(En.dot("12 Dec", En.receiptWord), It.dot("12 dic", It.receiptWord))
        both(En.dot("9 Dec", En.receiptAndBank), It.dot("9 dic", It.receiptAndBank))
        both(En.startMonth("January"), It.startMonth("gennaio"))
        both(En.categoryList(listOf("Household", "Gifts"), false), It.categoryList(listOf("Casa", "Regali"), false))
        both(En.categoryList(listOf(En.uncategorised), false), It.categoryList(listOf(It.uncategorised), false))
        both(En.categoryList(listOf("Groceries"), true), It.categoryList(listOf("Spesa"), true))
    }

    // SPEC:R07 SPEC:R16 SPEC:R19
    @Test
    fun `strings with figures of the Sci-Fin import read as the mockups`() {
        both(En.schemaLine(10, "1 December"), It.schemaLine(10, "1 dicembre"))
        both(En.dayAndYear("1 December", 2026), It.dayAndYear("1 dicembre", 2026))
        both(En.arrivesAsNew("Main"), It.arrivesAsNew("Main"))
        both(En.cardPaidOff("Orbita card"), It.cardPaidOff("Orbita card"))
        both(En.needCategory(listOf("Car insurance")), It.needCategory(listOf("Assicurazione auto")))
        both(En.needCategory(listOf("Car insurance", "Orbita card")), It.needCategory(listOf("Assicurazione auto", "Orbita card")))
        both(En.importProfiles(1), It.importProfiles(1))
        both(En.newerSchemaLine(11, 10), It.newerSchemaLine(11, 10))
        both(En.forItem("Car insurance"), It.forItem("Assicurazione auto"))
        both(En.dot(En.forAYear("Car insurance", m(46200, Lang.EN)), En.inProfile("Main")),
            It.dot(It.forAYear("Assicurazione auto", m(46200, Lang.IT)), It.inProfile("Main")))
        both(En.createdInProfile("Main", m(0, Lang.EN)), It.createdInProfile("Main", m(0, Lang.IT)))
        both(En.addNamed("Insurance"), It.addNamed("Assicurazioni"))
        // the builder's drafts of forms no mockup shows: no day, three names, two Profiles, a month
        assertEquals("Schema 10" to "Schema 10", En.schemaLine(10, null) to It.schemaLine(10, null))
        assertEquals("Rent, Car insurance and Orbita card need a category before this can be imported.", En.needCategory(listOf("Rent", "Car insurance", "Orbita card")))
        assertEquals("Affitto, Assicurazione auto e Orbita card hanno bisogno di una categoria prima di importare.",
            It.needCategory(listOf("Affitto", "Assicurazione auto", "Orbita card")))
        assertEquals("Import 2 Profiles" to "Importa 2 Profili", En.importProfiles(2) to It.importProfiles(2))
        assertEquals("For Rent, €650.00 a month" to "Per Affitto, €650,00 al mese",
            En.forAMonth("Rent", m(65000, Lang.EN)) to It.forAMonth("Affitto", m(65000, Lang.IT)))
        assertEquals("schema 10 · esportato l’8 marzo", It.schemaLine(10, "8 marzo").lowercase())
    }

    // SPEC:R07 SPEC:R16 SPEC:R55 SPEC:R59 SPEC:R60
    @Test
    fun `strings with figures of Plan's editors and their pickers read as the mockups`() {
        both(En.spentIn("December", m(21240, Lang.EN)), It.spentIn("dicembre", m(21240, Lang.IT)))
        both(En.saveNamed("Groceries"), It.saveNamed("Spesa"))
        both(En.aMonth(m(80000, Lang.EN)), It.aMonth(m(80000, Lang.IT)))
        both(En.goalNote(En.monthlyUntil(m(10000, Lang.EN), "August 2027")), It.goalNote(It.monthlyUntil(m(10000, Lang.IT), "agosto 2027")))
        both(En.dayNumber(15), It.dayNumber(15))
        both(En.setsAside(m(3850, Lang.EN), "Transport"), It.setsAside(m(3850, Lang.IT), "Trasporti"))
        both(En.dueThen("15 December", "22 December"), It.dueThen("15 dicembre", "22 dicembre"))
        both(En.twiceAMonthNote(m(4000, Lang.EN), "15 December", "1 January"), It.twiceAMonthNote(m(4000, Lang.IT), "15 dicembre", "1 gennaio"))
        CadenceChoice.entries.forEach { both(En.cadenceOption(it), It.cadenceOption(it)) }
        listOf(CadenceChoice.TWO_DAYS, CadenceChoice.MONTH, CadenceChoice.YEAR).forEach { both(En.cadenceValue(it), It.cadenceValue(it)) }
        both(En.howOften("Car insurance"), It.howOften("Assicurazione auto"))
        both(En.ofEveryMonthFor("Cleaning"), It.ofEveryMonthFor("Pulizie"))
        both(En.tapADay(1, true), It.tapADay(1, true))
        both(En.tapADay(15, false), It.tapADay(15, false))
        both(En.dueLine(CadenceChoice.WEEK, "Friday 18 December", null, null), It.dueLine(CadenceChoice.WEEK, "venerdì 18 dicembre", null, null))
        both(En.dueLine(CadenceChoice.TWO_WEEKS, "Monday 21 December", null, null), It.dueLine(CadenceChoice.TWO_WEEKS, "lunedì 21 dicembre", null, null))
        both(En.dueLine(CadenceChoice.TWO_DAYS, "15 December", null, 1 to 15), It.dueLine(CadenceChoice.TWO_DAYS, "15 dicembre", null, 1 to 15))
        both(En.dueLine(CadenceChoice.DAYS_30, "28 December", null, null), It.dueLine(CadenceChoice.DAYS_30, "28 dicembre", null, null))
        both(En.dueLine(CadenceChoice.TWO_MONTHS, "10 February", m(2100, Lang.EN), null), It.dueLine(CadenceChoice.TWO_MONTHS, "10 febbraio", m(2100, Lang.IT), null))
        both(En.dueLine(CadenceChoice.DAYS_60, "10 February", m(2100, Lang.EN), null), It.dueLine(CadenceChoice.DAYS_60, "10 febbraio", m(2100, Lang.IT), null))
        both(En.dueLine(CadenceChoice.DAYS_365, "3 March", m(3850, Lang.EN), null), It.dueLine(CadenceChoice.DAYS_365, "3 marzo", m(3850, Lang.IT), null))
    }

    // SPEC:R07 SPEC:R16 SPEC:R58 SPEC:R66 SPEC:R123 SPEC:R65 SPEC:R52
    @Test
    fun `strings with figures of the moves to the Trash and of a change to Savings read as the mockups`() {
        both(En.moveToTrashAsk("Holiday"), It.moveToTrashAsk("Vacanze"))
        both(En.goalTrashBody(m(40000, Lang.EN)), It.goalTrashBody(m(40000, Lang.IT)))
        both(En.moveAndReturn(m(40000, Lang.EN)), It.moveAndReturn(m(40000, Lang.IT)))
        both(En.moveWithIts(m(40000, Lang.EN)), It.moveWithIts(m(40000, Lang.IT)))
        both(En.keepItem("Car insurance"), It.keepItem("Assicurazione auto"))
        both(En.recurringTrashBody(m(34650, Lang.EN), "3 March", m(-34650, Lang.EN), "Transport", "December"),
            It.recurringTrashBody(m(34650, Lang.IT), "3 marzo", m(-34650, Lang.IT), "Trasporti", "dicembre"))
        both(En.linkedTrash("Car loan", m(400000, Lang.EN), true, true), It.linkedTrash("Prestito auto", m(400000, Lang.IT), true, true))
        assertEquals("The card Visa goes to the Trash with it.", En.linkedTrash("Visa", null, loan = false, alone = false))
        assertEquals("Con la spesa va nel Cestino anche la carta Visa.", It.linkedTrash("Visa", null, loan = false, alone = false))
        both(En.savingsInstead(m(3000, Lang.EN), true), It.savingsInstead(m(3000, Lang.IT), true))
        both(En.savingsInstead(m(1500, Lang.EN), false), It.savingsInstead(m(1500, Lang.IT), false))
        both(En.moveLeaveSpent(m(34650, Lang.EN)), It.moveLeaveSpent(m(34650, Lang.IT)))
        both(En.beforeTrash("Transport", "Car insurance"), It.beforeTrash("Trasporti", "Assicurazione auto"))
        both(En.beforeTrash("Household", null), It.beforeTrash("Casa", null))
        both(En.categoryTrashNote("Transport", "Car insurance", m(3850, Lang.EN)), It.categoryTrashNote("Trasporti", "Assicurazione auto", m(3850, Lang.IT)))
        both(En.categoryTrashNote("Household", null, null), It.categoryTrashNote("Casa", null, null))
        both(En.moveNamedToTrash("Household"), It.moveNamedToTrash("Casa"))
        both(En.spentOfIn(m(21240, Lang.EN), m(30000, Lang.EN), "December"), It.spentOfIn(m(21240, Lang.IT), m(30000, Lang.IT), "dicembre"))
        both(En.savingsNow(m(482000, Lang.EN)), It.savingsNow(m(482000, Lang.IT)))
        both(En.savingsCorrection(MoneyText.format(18000, Lang.EN, signed = true)), It.savingsCorrection(MoneyText.format(18000, Lang.IT, signed = true)))
        both(En.changeMonthToo("December"), It.changeMonthToo("dicembre"))
        both(En.monthDifference("December", "Phone", m(300, Lang.EN), true, listOf("18 December")), It.monthDifference("dicembre", "Telefono", m(300, Lang.IT), true, listOf("18 dicembre")))
        both(En.monthDifference("December", "Phone", m(300, Lang.EN), false, listOf("18 December")), It.monthDifference("dicembre", "Telefono", m(300, Lang.IT), false, listOf("18 dicembre")))
        both(En.returnToSavings(m(300, Lang.EN)), It.returnToSavings(m(300, Lang.IT)))
        both(En.leaveAsItIs("December"), It.leaveAsItIs("dicembre"))
        both(En.bankRowLine("ESSELUNGA MILANO", "10 Dec"), It.bankRowLine("ESSELUNGA MILANO", "10 dic"))
        both(En.removeNote(m(4000, Lang.EN)), It.removeNote(m(4000, Lang.IT)))
        both(En.removeAdded(m(1200, Lang.EN)), It.removeAdded(m(1200, Lang.IT)))
    }

    // SPEC:R07 SPEC:R144 SPEC:R145
    @Test
    fun `strings with figures of the start-up notices read as the mockups`() {
        both(En.movedBody("tesoriere-damaged-2026-12-02.db"), It.movedBody("tesoriere-damaged-2026-12-02.db"))
        both(En.newerBody(3, 2), It.newerBody(3, 2))
    }

    // SPEC:R07
    @Test
    fun `Italian elides before 8 and 11 and writes ad before a vowel`() {
        assertEquals("Si abbina allo scontrino Coop dell’8 dic, €9,00", It.pairsWithReceipt("Coop", "8 dic", "€9,00"))
        assertEquals("Da Chatelaine, l’ultimo dell’11 dicembre", It.fromChatelaineLast("11 dicembre"))
        assertEquals("scade l’8 marzo · mensile", It.dueLine(CadenceChoice.MONTH, "8 marzo", null, null))
        assertEquals("Inserito a mano, ad aprile", It.loggedByHandInto("aprile"))
        assertEquals("1 scontrino in attesa", It.receiptsWaiting(1))
        assertEquals("1 receipt waiting", En.receiptsWaiting(1))
        assertEquals("Inserito a mano, a ", It.loggedByHandInto(""))
        // the first of a month is "1°", and one more receipt is "ancora 1"
        assertEquals("scade il 1° gennaio · mensile", It.dueLine(CadenceChoice.MONTH, "1 gennaio", null, null))
        assertEquals("Si abbina allo scontrino Coop del 1° dic, €9,00", It.pairsWithReceipt("Coop", "1 dic", "€9,00"))
        assertEquals("scade il 18 dicembre · mensile", It.dueLine(CadenceChoice.MONTH, "18 dicembre", null, null))
        assertEquals("Da Chatelaine · ancora 1 in attesa", It.fromChatelaineMoreWaiting(1))
    }

    // SPEC:R07 SPEC:R13
    @Test
    fun `every function of the catalogue is held against the mockups by a line of this test`() {
        val root = System.getProperty("tesoriere.root") ?: error("tesoriere.root is not set")
        val source = File(root, "ui/src/desktopTest/kotlin/com/hazia/tesoriere/ui/text/StringsTest.kt").readText(Charsets.UTF_8)
        val tested = Regex("""\bEn\.(\w+)\(""").findAll(source).map { it.groupValues[1] }.toSet()
        val functions = Strings::class.declaredMemberFunctions.map { it.name }.toSet() - setOf("dot")
        assertTrue(functions.size > 30, "found ${functions.size} functions")
        val untested = functions - tested
        assertTrue(untested.isEmpty(), "no line of StringsTest checks: $untested")
    }

    // SPEC:R07 SPEC:R16 SPEC:R153 SPEC:R154
    @Test
    fun `strings of the statement checks read as the fifth set of mockups`() {
        both(En.loggedSuggestionLine(listOf("Eating out")), It.loggedSuggestionLine(listOf("Ristoranti")))
        both(En.rowsNeedReason(1), It.rowsNeedReason(1))
        both(En.setAsideAmount(m(50000, Lang.EN)), It.setAsideAmount(m(50000, Lang.IT)))
        both(En.recordRows(4, m(15100, Lang.EN), m(4000, Lang.EN), m(50000, Lang.EN)), It.recordRows(4, m(15100, Lang.IT), m(4000, Lang.IT), m(50000, Lang.IT)))
        both(En.recordRows(4, m(15100, Lang.EN), m(4000, Lang.EN), null), It.recordRows(4, m(15100, Lang.IT), m(4000, Lang.IT), null))
        both(En.statementStrip(4, 0, 1, 0, 1, null, 0), It.statementStrip(4, 0, 1, 0, 1, null, 0))
        both(En.statementStrip(4, 0, 1, 1, 0, null, 0), It.statementStrip(4, 0, 1, 1, 0, null, 0))
        both(En.statementStrip(0, 0, 3, 0, 0, null, 1), It.statementStrip(0, 0, 3, 0, 0, null, 1))
        both(En.statementStrip(4, 0, 1, 0, 0, m(1000, Lang.EN), 0), It.statementStrip(4, 0, 1, 0, 0, m(1000, Lang.IT), 0))
        both(En.breakLine(m(93180, Lang.EN), m(94180, Lang.EN), m(1000, Lang.EN)), It.breakLine(m(93180, Lang.IT), m(94180, Lang.IT), m(1000, Lang.IT)))
        both(En.breakNote("ATM MILANO", m(1000, Lang.EN)), It.breakNote("ATM MILANO", m(1000, Lang.IT)))
        both(En.missingAside(m(1000, Lang.EN), "Export cut short"), It.missingAside(m(1000, Lang.IT), "Esportazione troncata"))
        both(En.whereBreaks("ATM MILANO", "6 Nov"), It.whereBreaks("ATM MILANO", "6 nov"))
        both(En.missingAt(m(1000, Lang.EN), "ATM MILANO", "6 Nov"), It.missingAt(m(1000, Lang.IT), "ATM MILANO", "6 nov"))
        both(En.incompleteExplain(m(1000, Lang.EN)), It.incompleteExplain(m(1000, Lang.IT)))
        both(En.goalHeld(m(40000, Lang.EN)), It.goalHeld(m(40000, Lang.IT)))
        both(En.intoGoal("Cash"), It.intoGoal("Contanti"))
        both(En.closeStatementBody(1), It.closeStatementBody(1))
        both(En.lastStatement("30 Nov", m(240000, Lang.EN)), It.lastStatement("30 nov", m(240000, Lang.IT)))
        both(En.betweenNote("Current account", "30 Nov", m(240000, Lang.EN), m(239000, Lang.EN), m(1000, Lang.EN)),
            It.betweenNote("Conto corrente", "30 nov", m(240000, Lang.IT), m(239000, Lang.IT), m(1000, Lang.IT)))
    }

    // SPEC:R07 SPEC:R16 SPEC:R150 SPEC:R154
    @Test
    fun `strings of the owner's answers to the statement checks' open decisions read as their mockups`() {
        // D: money in missing at a break; G1: a statement that starts higher
        both(En.breakLine(m(95180, Lang.EN), m(94180, Lang.EN), null, m(1000, Lang.EN)), It.breakLine(m(95180, Lang.IT), m(94180, Lang.IT), null, m(1000, Lang.IT)))
        both(En.betweenNote("Current account", "30 Nov", m(240000, Lang.EN), m(241000, Lang.EN), null, m(1000, Lang.EN)),
            It.betweenNote("Conto corrente", "30 nov", m(240000, Lang.IT), m(241000, Lang.IT), null, m(1000, Lang.IT)))
        // F1: the count forms for 2
        both(En.statementStrip(3, 0, 1, 2, 2, null, 2), It.statementStrip(3, 0, 1, 2, 2, null, 2))
        both(En.rowsNeedReason(2), It.rowsNeedReason(2))
        both(En.closeStatementBody(2), It.closeStatementBody(2))
        both(En.recordRows(3, m(2600, Lang.EN), null, m(22500, Lang.EN)), It.recordRows(3, m(2600, Lang.IT), null, m(22500, Lang.IT)))
        // H1: Other with its note as typed
        both(En.otherNote("Loan to my brother"), It.otherNote("Prestito a mio fratello"))
        // I1: what Close would lose, as statement-close-note, -account, -notes and -incomplete draw it
        both(En.closeStatementBody(0, notes = 1), It.closeStatementBody(0, notes = 1))
        both(En.closeStatementBody(0, account = "Household account"), It.closeStatementBody(0, account = "Conto di casa"))
        both(En.closeStatementBody(0, notes = 2), It.closeStatementBody(0, notes = 2))
        both(En.closeStatementBody(0, incomplete = m(1000, Lang.EN)), It.closeStatementBody(0, incomplete = m(1000, Lang.IT)))
        // joined into one list, as R33's (statement-close-joined)
        both(En.closeStatementBody(1, notes = 1), It.closeStatementBody(1, notes = 1))
        // in Italian a bank account comes last, so its "conto bancario aggiunto: <nome>" ends the sentence (statement-close-joined-account)
        both(En.closeStatementBody(1, account = "Household account", incomplete = m(400, Lang.EN)),
            It.closeStatementBody(1, account = "Conto di casa", incomplete = m(400, Lang.IT)))
        // statement-close-notes' second note, its strip and Record
        both(En.otherNote("Shared dinner"), It.otherNote("Cena condivisa"))
        both(En.statementStrip(4, 0, 1, 0, 2, null, 0), It.statementStrip(4, 0, 1, 0, 2, null, 0))
        both(En.recordRows(4, m(15100, Lang.EN), m(4000, Lang.EN), m(52500, Lang.EN)), It.recordRows(4, m(15100, Lang.IT), m(4000, Lang.IT), m(52500, Lang.IT)))
    }

    // SPEC:R07 SPEC:R16 SPEC:R152
    @Test
    fun `strings of several rows at one break read as their mockups`() {
        // K1: the line under the amount, while part is left, once covered, and past the break
        both(En.missingHere(m(1000, Lang.EN), left = m(400, Lang.EN)), It.missingHere(m(1000, Lang.IT), left = m(400, Lang.IT)))
        both(En.missingHere(m(400, Lang.EN)), It.missingHere(m(400, Lang.IT)))
        both(En.missingHere(m(1000, Lang.EN), more = m(4000, Lang.EN)), It.missingHere(m(1000, Lang.IT), more = m(4000, Lang.IT)))
        both(En.missingHere(m(1000, Lang.EN), left = m(5000, Lang.EN)), It.missingHere(m(1000, Lang.IT), left = m(5000, Lang.IT)))
        // L1: the box once a row is added; M1, its button; the summary's figure; O2, the switch
        both(En.addedLeft(m(600, Lang.EN), left = m(400, Lang.EN)), It.addedLeft(m(600, Lang.IT), left = m(400, Lang.IT)))
        both(En.addedLeft(m(5000, Lang.EN), more = m(4000, Lang.EN)), It.addedLeft(m(5000, Lang.IT), more = m(4000, Lang.IT)))
        // past a break of money in, the money out comes next
        both(En.missingHere(m(1000, Lang.EN), moreOut = m(4000, Lang.EN)), It.missingHere(m(1000, Lang.IT), moreOut = m(4000, Lang.IT)))
        both(En.addedLeft(m(5000, Lang.EN), moreOut = m(4000, Lang.EN)), It.addedLeft(m(5000, Lang.IT), moreOut = m(4000, Lang.IT)))
        both(En.addAnotherRow, It.addAnotherRow)
        both(En.leftToAdd, It.leftToAdd)
        both(En.moneyOut, It.moneyOut)
        both(En.moneyIn, It.moneyIn)
        // the approved patterns with what is left
        both(En.breakNote("ATM MILANO", m(400, Lang.EN)), It.breakNote("ATM MILANO", m(400, Lang.IT)))
        both(En.breakNote("ATM MILANO", m(4000, Lang.EN)), It.breakNote("ATM MILANO", m(4000, Lang.IT)))
        both(En.missingAside(m(400, Lang.EN), "Export cut short"), It.missingAside(m(400, Lang.IT), "Esportazione troncata"))
        both(En.missingAt(m(400, Lang.EN), "ATM MILANO", "6 Nov"), It.missingAt(m(400, Lang.IT), "ATM MILANO", "6 nov"))
        both(En.incompleteExplain(m(400, Lang.EN)), It.incompleteExplain(m(400, Lang.IT)))
        both(En.setAsideAmount(m(400, Lang.EN)), It.setAsideAmount(m(400, Lang.IT)))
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
