package com.hazia.tesoriere.ui.screens.statement

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.pairing.PAIR_TOLERANCE
import com.hazia.tesoriere.receipts.ReceiptFile
import com.hazia.tesoriere.ui.components.NoteRow
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.state.HandChoice
import com.hazia.tesoriere.ui.state.RowView
import com.hazia.tesoriere.ui.state.StatementModel
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * Pair by hand (SPEC R40, R153; mockups `pair-by-hand`, `pair-by-hand-empty`, `pair-by-hand-logged`):
 * the receipts the row can be paired with, those meeting it as R37 says first, then the newest
 * first, each recorded or still waiting; with payments logged by hand, those come first under
 * their own heading, the ones near the row's day first, each with its day and category, and the
 * receipts under theirs. A tap picks one, and the action pairs the row with it, naming it. With
 * none, the page says so and has no action. On the phone a task screen, on the PC a panel beside
 * the rows. [waiting] is the receipts waiting, as the app collects them; [names], the categories'.
 */
@Composable
fun PairByHand(
    m: StatementModel, r: RowView, waiting: List<ReceiptFile>, phone: Boolean, lang: Lang, width: Dp, names: Map<String, String>,
    onClose: () -> Unit, onPair: (String) -> Unit,
) {
    val s = LocalStrings.current
    val choices = m.handChoices(r.key, waiting)
    val picked = m.handPicked(r.key, choices)
    val chosen = choices.firstOrNull { it.id == picked }
    // the receipt shown picked is the one paired, and the action is off once it has acted (Task 17 review, M1)
    val action: (@Composable () -> Unit)? = chosen?.let { c ->
        { PrimaryAction(s.pairWith(c.store, DateText.dayShort(c.day, lang)), !m.writing && !m.handActed(r.key), Modifier.testTag("pair-confirm")) { onPair(c.id) } }
    }
    PickerFrame(s.pairByHand, rowLine(s, r, lang), phone, onClose, action, width) {
        if (choices.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Txt(s.noReceiptsToPair, TesoriereType.small, LocalPalette.current.secondary)
            }
            return@PickerFrame
        }
        val row = @Composable { c: HandChoice ->
            val sub = if (c.logged) c.categoryId?.let(names::get)?.let { s.dot(DateText.dayShort(c.day, lang), it) } ?: DateText.dayShort(c.day, lang)
            else s.dot(DateText.dayShort(c.day, lang), if (c.waiting) s.waiting else s.recorded)
            PickRow(c.store, sub, c.id == picked, end = MoneyText.format(-c.total, lang, signed = true)) { m.pickHand(r.key, c.id) }
        }
        val logged = choices.filter { it.logged }
        if (logged.isNotEmpty()) {
            NoteRow(s.nearDayFirst)
            SectionHead(s.loggedByYou)
            logged.forEach { row(it) }
            val receipts = choices.filter { !it.logged }
            if (receipts.isNotEmpty()) {
                SectionHead(s.receiptsSection)
                receipts.forEach { row(it) }
            }
            return@PickerFrame
        }
        m.handRange(r.key)?.let { (from, to) ->
            // `6` to `9 December` within one month, each with its month across two (owner's standing defaults, 2026-12-03)
            val start = if (from.month == to.month && from.year == to.year) "${from.day}" else DateText.dayMonth(from, lang)
            NoteRow(s.pairByHandNote(start, DateText.dayMonth(to, lang), MoneyText.format(PAIR_TOLERANCE, lang)))
        }
        choices.forEach { row(it) }
    }
}
