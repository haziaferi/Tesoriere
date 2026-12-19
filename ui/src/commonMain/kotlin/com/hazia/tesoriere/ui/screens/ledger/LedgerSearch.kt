package com.hazia.tesoriere.ui.screens.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.statements.StatementImport
import com.hazia.tesoriere.ui.components.EntryRow
import com.hazia.tesoriere.ui.components.LocalFieldLabel
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.TextEntry
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.frame.Place
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.theme.LocalPalette
import kotlin.math.abs
import kotlinx.datetime.LocalDate

/** Lower case and without Italian's accents, so `caffe` finds `CAFFÈ`. */
private fun plain(t: String) = t.lowercase().map { ACCENTS[it] ?: it }.joinToString("")
private val ACCENTS = mapOf('à' to 'a', 'á' to 'a', 'è' to 'e', 'é' to 'e', 'ì' to 'i', 'í' to 'i', 'ò' to 'o', 'ó' to 'o', 'ù' to 'u', 'ú' to 'u')

/**
 * The entries of every month, newest first, whose title or one of whose categories holds [query],
 * as shown in the words of [s], or whose amount is the one typed, its sign aside. Nothing for a blank one.
 */
fun ledgerSearch(d: ProfileData, query: String, s: Strings): List<LedgerLine> {
    val q = plain(query.trim())
    if (q.isEmpty()) return emptyList()
    val amount = StatementImport.amount(query)?.let(::abs)
    return ledgerLines(d, null).filter { l ->
        q in plain(ledgerTitle(l, s)) || l.detail.categoryIds.any { q in plain(categoryName(d, it, s)) } || (amount != null && abs(l.amount) == amount)
    }
}

/**
 * The Ledger's search (mockup `ledger-search`), over every month. On the phone a task screen whose
 * payments open their detail; on the PC the payment [selected] stands beside what was found.
 */
@Composable
fun LedgerSearch(
    d: ProfileData, query: String, onQuery: (String) -> Unit, found: List<LedgerLine>, selected: String?, today: LocalDate, phone: Boolean, lang: Lang,
    onOpen: (String) -> Unit, payment: PaymentActions, onClose: () -> Unit, nav: PlaceNav,
) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    val list = @Composable {
        val focus = remember { FocusRequester() }
        // ready to type when it opens; back from a payment the keyboard stays away
        LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus)) {
                CompositionLocalProvider(LocalFieldLabel provides s.search) { TextEntry(query, onQuery, password = false, tag = "search-text") }
            }
            if (query.isNotBlank()) SectionHead(s.foundInEveryMonth(found.size))
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(found, key = { it.id }) { l ->
                    EntryRow(ledgerTitle(l, s), entryDay(l, today, s, lang), MoneyText.format(l.amount, lang, signed = true),
                        if (!phone && l.id == selected) Modifier.background(p.selected) else Modifier, if (l.isPayment) ({ onOpen(l.id) }) else null)
                }
            }
        }
    }
    if (phone) {
        PhoneFrame(s.search, s.payeeCategoryOrAmount, HeaderAction(s.close, "close", onClose), emptyList(), null, {}, null, null) { list() }
        return
    }
    PcFrame(s.search, s.payeeCategoryOrAmount, { QuietButton(s.close, Modifier.testTag("close"), onClose) }, Place.LEDGER, nav.onPlace, nav.onSettings) {
        PcCols {
            Box(Modifier.weight(1f).fillMaxHeight().background(p.surface)) { list() }
            Column(Modifier.width(400.dp).fillMaxHeight().testTag("detail").verticalScroll(rememberScrollState())) {
                d.payments.firstOrNull { it.id == selected }?.let { PaymentBody(d, it, today, lang, payment) }
            }
        }
    }
}
