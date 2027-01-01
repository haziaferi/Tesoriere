package com.hazia.tesoriere.ui.screens.receipt

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.Fixture
import com.hazia.tesoriere.Fixture.line
import com.hazia.tesoriere.Fixture.receipt
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.cents
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.receipts.ReceiptSettings
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.ui.FrameKind
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.PC_W
import com.hazia.tesoriere.ui.PHONE_W
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.boundsOf
import com.hazia.tesoriere.ui.checkScreen
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.pinned
import com.hazia.tesoriere.ui.screens.MockupData
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.screens.entry.withNames
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.ReceiptReviewModel
import com.hazia.tesoriere.ui.state.ReceiptStepKind
import com.hazia.tesoriere.ui.state.Screen
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The receipt review's screens (SPEC R16 Receipt review) on the mockups' sample Profile; every store, line and figure is made up. */
@OptIn(ExperimentalTestApi::class)
class ReceiptReviewScreenTest {
    private val today = MockupData.today
    private val day = LocalDate(2026, 12, 12)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** A model with no store: the screens read the sample Profile, and nothing is written. */
    private val writer = AppModel(null, TestClock(today), run { var n = 0; { "new-${++n}" } }, TestPlatform(), scope)

    @AfterTest
    fun done() = scope.cancel()

    private val app = Fixture.receiptApp

    /** The mockups' Profile, the receipt Profile, with a goal of 30.00 (mockup `receipt-goal-short`) and [more] payments. */
    private fun profile(lang: Lang, links: Map<String, String> = emptyMap(), more: List<com.hazia.tesoriere.payments.Payment> = emptyList()): ProfileData =
        MockupData.profile.withNames(lang).let { d ->
            d.copy(
                goals = d.goals + Fixture.goal("xmas", if (lang == Lang.EN) "Christmas" else "Natale", saved = "30.00"),
                payments = d.payments + more,
                receiptSettings = ReceiptSettings(d.profileId, "folder-1", categoryLinks = links),
            )
        }

    private fun t(lang: Lang, en: String, it: String) = if (lang == Lang.EN) en else it

    /** The mockups' Coop receipt, its names in [lang]: Groceries 11.58, Household 5.35 and Pet food 31.77, new in Chatelaine. */
    private fun coop(lang: Lang, id: String = "rc-31") = receipt(
        id, "Coop · Via Roma", day,
        line(t(lang, "Milk", "Latte"), "1.29", "ch-groc", t(lang, "Groceries", "Spesa"), pack = "1 l"),
        line("Pasta", "0.99", "ch-groc", t(lang, "Groceries", "Spesa"), pack = "500 g"),
        line(t(lang, "Tomatoes", "Pomodori"), "2.40", "ch-groc", t(lang, "Groceries", "Spesa")),
        line(t(lang, "Parmesan", "Parmigiano"), "6.90", "ch-groc", t(lang, "Groceries", "Spesa")),
        line(t(lang, "Washing-up liquid", "Detersivo piatti"), "2.15", "ch-home", t(lang, "Household", "Casa")),
        line(t(lang, "Bin bags", "Sacchi"), "3.20", "ch-home", t(lang, "Household", "Casa")),
        line(t(lang, "Dry food", "Crocchette"), "24.90", "ch-pet", t(lang, "Pet food", "Cibo animali"), pack = "2 kg"),
        line(t(lang, "Treats", "Snack"), "6.87", "ch-pet", t(lang, "Pet food", "Cibo animali")),
    )

    private fun queue(lang: Lang) = listOf(coop(lang), coop(lang, "rc-32"), coop(lang, "rc-33"))

    private fun bankRow(total: String) =
        MockupData.pay("bank-1", LocalDate(2026, 12, 14), total, "COOP VIA ROMA 0412", Part("groceries", cents(total)), bank = true)

    /** The review of [files] over [d], with [setUp] applied, as the app shows it at [screen]. */
    @Composable
    private fun Review(d: ProfileData, files: List<ReceiptFile>, phone: Boolean, lang: Lang, screen: Screen = Screen.ReceiptReview, w: AppModel = writer, setUp: (ReceiptReviewModel) -> Unit = {}) {
        val r = remember(d, files) { ReceiptReviewModel(files, w) { app to d }.also(setUp) }
        ReceiptReviewScreens(r, app, d, screen, today, phone, lang, go = {}, back = {}, nav = PlaceNav.NONE)
    }

    // SPEC:R16 SPEC:R31 SPEC:R32
    @Test
    fun `the review with Pet food unlinked keeps the frame's pinned elements, its targets and its text, and the note keeps Record off`() =
        checkScreen(FrameKind(null), dockGrows = true, texts = { lang ->
            if (lang == Lang.EN) listOf("Receipt 1 of 3", "From Chatelaine", "Saturday 12 December", "Coop · Via Roma", "€48.70", "8 lines from 3 Chatelaine categories",
                "Groceries", "€11.58", "Milk, 1 l", "Household", "€5.35", "Pet food · €31.77",
                "New in Chatelaine, with no category of this name here. Its 2 lines are in no category yet.", "Add as a category", "Link to a category",
                "Dry food, 2 kg", "Pet food needs a category before this can be recorded.", "Record €48.70", "Savings", "Close", "Later")
            else listOf("Scontrino 1 di 3", "sabato 12 dicembre", "Spesa", "Latte, 1 l", "Cibo animali · €31,77",
                "Nuova in Chatelaine, qui non c’è una categoria con questo nome. Le sue 2 righe non hanno ancora categoria.",
                "Cibo animali ha bisogno di una categoria prima di registrare.", "Registra €48,70", "Risparmi", "Chiudi", "Dopo")
        }) { phone, lang -> Review(profile(lang), queue(lang), phone, lang) }

    // SPEC:R16
    @Test
    fun `the phone names the receipts still waiting and the PC the records with Pet food in no category yet`() {
        phoneTest {
            show { Review(profile(Lang.EN), queue(Lang.EN), true, Lang.EN) }
            assertTrue(onAllNodes(hasText("From Chatelaine · 2 more waiting")).fetchSemanticsNodes().isNotEmpty())
            onNodeWithTag("record").assertIsNotEnabled()
        }
        pcTest {
            show { Review(profile(Lang.EN), queue(Lang.EN), false, Lang.EN) }
            for (t in listOf("Records as", "Pet food: no category yet", "€31.77", "Pet food needs a category before this can be recorded.")) {
                assertTrue(onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty(), t)
            }
        }
    }

    // SPEC:R16
    @Test
    fun `Close stands top left on the phone and top right on the PC, beside Later`() {
        phoneTest {
            show { Review(profile(Lang.EN), queue(Lang.EN), true, Lang.EN) }
            val header = pinned().header!!
            val close = boundsOf("close")!!
            val later = boundsOf("later")!!
            assertTrue(close.left < (PHONE_W / 4).dp && close.bottom <= header.bottom, "Close top left: $close")
            assertTrue(later.right > (PHONE_W * 3 / 4).dp && later.bottom <= header.bottom, "Later top right: $later")
        }
        pcTest {
            show { Review(profile(Lang.EN), queue(Lang.EN), false, Lang.EN) }
            val header = pinned().header!!
            val close = boundsOf("close")!!
            assertTrue(close.left > (PC_W / 2).dp && close.bottom <= header.bottom, "Close top right: $close")
            assertTrue(boundsOf("later")!!.left > close.left, "Later after Close")
        }
    }

    // SPEC:R16 SPEC:R114 SPEC:R118
    @Test
    fun `a bank row recorded first is offered under the card with Pair and Not this, Record staying on`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Bank row to pair", "COOP VIA ROMA 0412, 14 Dec", "−€48.70", "Groceries, from the bank · pairing records it now, as one payment",
                "Not this", "Pair", "Pet food added as a category.", "Change", "Record €48.70")
            else listOf("Riga bancaria da abbinare", "COOP VIA ROMA 0412, 14 dic", "Spesa, dalla banca · abbinare lo registra subito, come un solo pagamento",
                "Non questo", "Abbina", "Cibo animali aggiunta come categoria.", "Cambia")
        }) { phone, lang -> Review(profile(lang, more = listOf(bankRow("48.70"))), queue(lang), phone, lang) { it.addAsNew("ch-pet") } }

    // SPEC:R16 SPEC:R39 SPEC:R118
    @Test
    fun `a bank row of another total asks for the difference's category before Pair`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Bank row to pair", "Pairs with the bank row COOP VIA ROMA 0412 of 14 Dec, €49.00", "Difference +€0.30", "File under…", "Not this")
            else listOf("Si abbina alla riga bancaria COOP VIA ROMA 0412 del 14 dic, €49,00", "Differenza +€0,30", "Archivia in…")
        }) { phone, lang -> Review(profile(lang, more = listOf(bankRow("49.00"))), queue(lang), phone, lang) { it.addAsNew("ch-pet") } }

    // SPEC:R118 SPEC:R39
    @Test
    fun `Pair stays off until the difference is filed, then pairs`() = phoneTest {
        show { Review(profile(Lang.EN, more = listOf(bankRow("49.00"))), queue(Lang.EN), true, Lang.EN) { it.addAsNew("ch-pet") } }
        onNodeWithTag("pair").assertIsNotEnabled()
        show { Review(profile(Lang.EN, more = listOf(bankRow("49.00"))), queue(Lang.EN), true, Lang.EN) { it.addAsNew("ch-pet"); it.fileDifference("groceries") } }
        onNodeWithTag("pair").assertIsEnabled()
        assertTrue(onAllNodes(hasText("Groceries")).fetchSemanticsNodes().isNotEmpty(), "the field names the category")
    }

    /** The mockups' Carrefour receipt (mockup `receipt-notes`): Cleaning linked before to Household, Flowers linked here to Gifts, Pet food added, Garden's line moved by hand. */
    private fun carrefour(lang: Lang) = receipt(
        "rc-40", "Carrefour Express", LocalDate(2026, 12, 10),
        line(t(lang, "Milk", "Latte"), "2.58", "ch-groc", t(lang, "Groceries", "Spesa"), pack = "1 l", quantity = 2),
        line(t(lang, "Bread", "Pane"), "1.90", "ch-groc", t(lang, "Groceries", "Spesa")),
        line(t(lang, "Sponges", "Spugne"), "1.99", "ch-clean", t(lang, "Cleaning", "Pulizie")),
        line(t(lang, "Basil seeds", "Semi di basilico"), "2.40", "ch-garden", t(lang, "Garden", "Giardino")),
        line(t(lang, "Tulips", "Tulipani"), "6.50", "ch-flowers", t(lang, "Flowers", "Fiori")),
        line(t(lang, "Treats", "Snack"), "3.20", "ch-pet", t(lang, "Pet food", "Cibo animali")),
    )

    // SPEC:R16 SPEC:R114 SPEC:R32
    @Test
    fun `the notes read as the mockup, names differ, rename in Chatelaine, added, and an unlinked category moved by hand`() =
        checkScreen(FrameKind(null), texts = { lang ->
            if (lang == Lang.EN) listOf("Thursday 10 December", "6 lines from 5 Chatelaine categories", "2 × Milk, 1 l",
                "Called Cleaning in Chatelaine; linked here to Household.", "Flowers is linked to Gifts. Rename it Gifts in Chatelaine so the names match.",
                "Pet food added as a category.", "Garden", "New in Chatelaine, with no category of this name here. Its line is in a category on this receipt; nothing is linked.",
                "Record €18.57")
            else listOf("giovedì 10 dicembre", "2 × Latte, 1 l", "In Chatelaine si chiama Pulizie; qui è collegata a Casa.",
                "Fiori è collegata a Regali. Rinominala Regali in Chatelaine perché i nomi coincidano.", "Cibo animali aggiunta come categoria.",
                "La sua riga ha una categoria in questo scontrino; non viene collegato nulla.", "Registra €18,57")
        }) { phone, lang ->
            Review(profile(lang, links = mapOf("ch-clean" to "household")), listOf(carrefour(lang)), phone, lang) {
                it.link("ch-flowers", "gifts")
                it.addAsNew("ch-pet")
                it.moveLine(3, "household")
            }
        }

    // SPEC:R16 SPEC:R31 SPEC:R32 SPEC:R35 SPEC:R39 SPEC:R114
    @Test
    fun `each step of the review keeps the frame's pinned elements, its targets and its text at every size, theme and language`() {
        val cases = listOf(
            Screen.ReceiptStep(ReceiptStepKind.MOVE_LINE, line = 3) to { l: Lang ->
                if (l == Lang.EN) listOf("Move a line", "Parmesan · €6.90 · now in Groceries", "Moves this line on this receipt only. Groceries from Chatelaine keeps its link.", "€212.40 of €300.00 this month")
                else listOf("Sposta una riga", "Parmigiano · €6,90 · ora in Spesa", "Sposta la riga solo in questo scontrino. Spesa di Chatelaine resta collegata come prima.")
            },
            Screen.ReceiptStep(ReceiptStepKind.MOVE_LINE, line = 6) to { l: Lang ->
                if (l == Lang.EN) listOf("Dry food, 2 kg · €24.90 · in no category yet", "Moves this line on this receipt only. Pet food from Chatelaine stays unlinked.")
                else listOf("Crocchette, 2 kg · €24,90 · senza categoria", "Sposta la riga solo in questo scontrino. Cibo animali di Chatelaine resta senza collegamento.")
            },
            Screen.ReceiptStep(ReceiptStepKind.LINK, chatelaineId = "ch-pet") to { l: Lang ->
                if (l == Lang.EN) listOf("Link Pet food", "A Chatelaine category with 2 lines on this receipt",
                    "Pet food from Chatelaine goes into the category you pick, on this receipt and the next ones. You can change it in the settings.", "Gifts")
                else listOf("Collega Cibo animali", "Di Chatelaine · 2 righe in questo scontrino")
            },
            Screen.ReceiptStep(ReceiptStepKind.ADD, chatelaineId = "ch-pet") to { l: Lang ->
                if (l == Lang.EN) listOf("Add a category", "From Chatelaine", "Name", "Pet food", "Plan per month", "€0.00",
                    "Pet food from Chatelaine will be filed here, on this receipt and the next ones.", "Add Pet food")
                else listOf("Aggiungi una categoria", "Nome", "Piano al mese", "€0,00", "Aggiungi Cibo animali")
            },
            Screen.ReceiptStep(ReceiptStepKind.SOURCE) to { l: Lang ->
                if (l == Lang.EN) listOf("From", "Where the €48.70 comes from", "€4,820.00", "Goals", "Holiday", "€400.00 saved")
                else listOf("Da dove vengono i €48,70", "Vacanze")
            },
        )
        for ((step, texts) in cases) checkScreen(FrameKind(null), texts) { phone, lang -> Review(profile(lang), queue(lang), phone, lang, step) }
        checkScreen(FrameKind(null), { l ->
            // the line names the receipt, as the mockup's shape does
            if (l == Lang.EN) listOf("File the difference", "+€0.30 · Coop · Via Roma, 12 Dec", "Groceries") else listOf("Archivia la differenza", "+€0,30 · Coop · Via Roma, 12 dic")
        }) { phone, lang -> Review(profile(lang, more = listOf(bankRow("49.00"))), queue(lang), phone, lang, Screen.ReceiptStep(ReceiptStepKind.DIFFERENCE)) }
    }

    // SPEC:R33
    @Test
    fun `R33's dialog names each change, and Later's names Later`() {
        phoneTest {
            show { Review(profile(Lang.EN), queue(Lang.EN), true, Lang.EN) { it.moveLine(3, "household"); it.close() } }
            for (t in listOf("Close this receipt?", "Your change here will be lost: 1 line moved to another category. The receipt stays waiting.",
                "Stay in the review", "Close and lose the changes")) assertTrue(onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty(), t)
        }
        phoneTest {
            show {
                Review(profile(Lang.EN), queue(Lang.EN), true, Lang.EN) {
                    it.moveLine(3, "household"); it.moveLine(5, "groceries"); it.setSource(PaymentSource.Goal("holiday")); it.addAsNew("ch-pet"); it.close()
                }
            }
            val body = "Your changes here will be lost: 2 lines moved to another category, the source changed to Holiday, Pet food added as a category. The receipt stays waiting."
            assertTrue(onAllNodes(hasText(body)).fetchSemanticsNodes().isNotEmpty(), body)
        }
        pcTest {
            show(lang = Lang.IT) { Review(profile(Lang.IT), queue(Lang.IT), false, Lang.IT) { it.moveLine(3, "household"); it.later() } }
            for (t in listOf("Lasciare questo scontrino per dopo?", "La modifica andrà persa: 1 riga spostata in un’altra categoria. Lo scontrino resta in attesa.",
                "Resta nella revisione", "Dopo, e perdi le modifiche")) assertTrue(onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty(), t)
        }
    }

    // SPEC:R33
    @Test
    fun `while Record's write runs, Close, Later, the lines and the source are off and no question shows`() {
        val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
        val held = java.util.concurrent.CountDownLatch(1)
        val busy = CoroutineScope(SupervisorJob() + pool.asCoroutineDispatcher())
        try {
            val slow = AppModel(null, TestClock(today), { "new-1" }, TestPlatform(), busy)
            pool.submit { held.await() }
            for (phone in listOf(true, false)) {
                val run: suspend DesktopComposeUiTest.() -> Unit = {
                    show { Review(profile(Lang.EN), queue(Lang.EN), phone, Lang.EN, w = slow) { it.addAsNew("ch-pet"); it.confirm() } }
                    for (tag in listOf("close", "later", "record", "source", "line-0")) onNodeWithTag(tag).assertIsNotEnabled()
                    onNodeWithTag("close").performClick()
                    onNodeWithTag("later").performClick()
                    waitForIdle()
                    assertTrue(onAllNodes(hasText("Close this receipt?")).fetchSemanticsNodes().isEmpty())
                    assertTrue(onAllNodes(hasText("Leave this receipt for later?")).fetchSemanticsNodes().isEmpty())
                }
                if (phone) phoneTest(run) else pcTest(run)
            }
        } finally {
            held.countDown()
            busy.cancel()
            pool.shutdownNow()
        }
    }

    // SPEC:R54 SPEC:R115
    @Test
    fun `Record from a Goal short of the total asks first, as Save does`() = phoneTest {
        show { Review(profile(Lang.EN), queue(Lang.EN), true, Lang.EN) { it.addAsNew("ch-pet"); it.setSource(PaymentSource.Goal("xmas")) } }
        onNodeWithTag("record").assertIsEnabled().performClick()
        waitForIdle()
        for (t in listOf("Christmas holds €30.00", "This payment takes all of it, and the other €18.70 comes from Savings.", "Take €18.70 from Savings", "Change the payment")) {
            assertTrue(onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty(), t)
        }
        onNodeWithText("Change the payment").performClick()
        waitForIdle()
        assertTrue(onAllNodes(hasText("Christmas holds €30.00")).fetchSemanticsNodes().isEmpty())
    }

    /** The whole app on a store whose receipt folder holds the Coop receipt, on the phone; [generation] composes it anew, as an Activity recreated. */
    private fun appOn(block: suspend DesktopComposeUiTest.(AppModel, Nav, androidx.compose.runtime.MutableState<Int>) -> Unit) {
        val run = File("build/receipt-review-screen-test/${UUID.randomUUID()}").absoluteFile
        val dir = File(run, "Chatelaine").apply { mkdirs() }
        val lines = """[{"name":"Parmesan","quantity":1,"pricePaid":690,"categoryId":"ch-groc","categoryName":"Groceries"},""" +
            """{"name":"Bin bags","quantity":1,"pricePaid":320,"categoryId":"ch-home","categoryName":"Household"}]"""
        File(dir, "chatelaine-receipt-rc-31.json").writeText(
            """{"format":1,"receiptId":"rc-31","store":"Coop · Via Roma","date":"2026-12-12","currency":"EUR","totalPaid":1010,"lines":$lines}""")
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            phoneTest {
                val (repo, clock) = freshStore(LocalDate(2026, 12, 14))
                runBlocking {
                    repo.createProfile("Main", "p-1")
                    repo.updateWithApp("p-1") { a, d ->
                        Receipts.chooseFolder(a, d.copy(categories = listOf(Fixture.category("groceries", "Groceries"), Fixture.category("household", "Household"))), dir.path)
                    }
                }
                val model = AppModel(repo, clock, { "m-1" }, TestPlatform("en"), appScope)
                val nav = Nav()
                val generation = androidx.compose.runtime.mutableStateOf(0)
                setContent {
                    androidx.compose.runtime.key(generation.value) {
                        CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, nav) }
                    }
                }
                waitUntil(timeoutMillis = 5_000) { model.receipts.waiting.value.ready.isNotEmpty() }
                block(model, nav, generation)
            }
        } finally {
            appScope.cancel()
            run.deleteRecursively()
        }
    }

    // SPEC:R16 SPEC:R33 (the review held above the Activity; back leaves through Close)
    @Test
    fun `Review opens the receipt, a recreated screen keeps the moved line, and the back gesture asks before leaving`() = appOn { model, nav, generation ->
        onNodeWithText("Review").performClick()
        waitForIdle()
        assertEquals(Screen.ReceiptReview, nav.current)
        onNodeWithTag("line-0").performClick()
        waitForIdle()
        onNodeWithText("Household").performClick()
        waitForIdle()
        assertEquals(Screen.ReceiptReview, nav.current)
        generation.value++
        waitForIdle()
        assertEquals(Screen.ReceiptReview, nav.current)
        assertEquals(listOf<String?>("household", "household"), model.review.value?.current()?.lineCategories, "the moved line is kept")
        assertTrue(onAllNodes(hasText("Groceries")).fetchSemanticsNodes().isEmpty(), "no Groceries group left")

        assertTrue(nav.systemBack())
        waitForIdle()
        assertTrue(onAllNodes(hasText("Close this receipt?")).fetchSemanticsNodes().isNotEmpty(), "back asks first")
        assertTrue(nav.systemBack())
        waitForIdle()
        assertTrue(onAllNodes(hasText("Close this receipt?")).fetchSemanticsNodes().isEmpty(), "back again stays")
        assertEquals(Screen.ReceiptReview, nav.current)
        assertTrue(nav.systemBack())
        waitForIdle()
        onNodeWithText("Close and lose the changes").performClick()
        waitUntil(timeoutMillis = 5_000) { nav.current == Screen.AtPlace(Place.THIS_MONTH) }
        assertEquals(null, model.review.value)
        model.awaitWrites()
        assertTrue(model.state.value.profile!!.payments.isEmpty(), "nothing recorded (SPEC R33)")
    }

    // SPEC:R16 (the stack is then the one drawn last, so nothing drawn says the review was ever open)
    @Test
    fun `a place picked before the review is drawn once lets the review go too`() = appOn { model, nav, _ ->
        waitForIdle()
        assertTrue(model.startReview())
        nav.go(Screen.ReceiptReview)
        nav.toPlace(Place.THIS_MONTH)
        waitUntil(timeoutMillis = 5_000) { model.review.value == null }
    }

    // SPEC:R16 SPEC:R115 (never a review with no queue)
    @Test
    fun `Record of the last receipt goes back to This month, and a review with no queue shows This month`() = appOn { model, nav, _ ->
        nav.go(Screen.ReceiptReview)
        waitUntil(timeoutMillis = 5_000) { nav.current == Screen.AtPlace(Place.THIS_MONTH) }

        onNodeWithText("Review").performClick()
        waitForIdle()
        onNodeWithTag("record").assertIsEnabled().performClick()
        waitUntil(timeoutMillis = 5_000) { nav.current == Screen.AtPlace(Place.THIS_MONTH) }
        model.awaitWrites()
        val p = model.state.value.profile!!.payments.single()
        assertEquals("rc-31", p.receiptId)
        assertEquals(listOf(Part("groceries", cents("6.90")), Part("household", cents("3.20"))), p.parts)
    }
}
