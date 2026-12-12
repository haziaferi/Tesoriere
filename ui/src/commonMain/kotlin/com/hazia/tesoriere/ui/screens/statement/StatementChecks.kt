package com.hazia.tesoriere.ui.screens.statement

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.statements.SetAsideReason
import com.hazia.tesoriere.ui.components.NoteRow
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.screens.scifin.TextEntry
import com.hazia.tesoriere.ui.state.RowView
import com.hazia.tesoriere.ui.state.StatementModel
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlin.math.abs

/**
 * Why a row is left out (SPEC R154; mockups `statement-set-aside-reason`, `statement-set-aside-note`):
 * what setting a row aside does, then the four reasons, each with its line; a tap on one of the
 * first three sets the row aside and closes. Other stays, alone, with the note it needs and the
 * action that sets the row aside, off until a note is typed.
 */
@Composable
internal fun Reasons(m: StatementModel, r: RowView, phone: Boolean, lang: Lang, width: Dp, close: () -> Unit) {
    val s = LocalStrings.current
    val other = r.reason?.reason == SetAsideReason.OTHER
    var note by remember(r.key) { mutableStateOf(r.reason?.note ?: "") }
    val action: (@Composable () -> Unit)? = if (!other) null else {
        {
            PrimaryAction(s.setAsideAmount(MoneyText.format(abs(r.row.amount), lang)), note.isNotBlank(), Modifier.testTag("aside-save")) {
                m.setAside(r.key, SetAsideReason.OTHER, note.trim())
                close()
            }
        }
    }
    PickerFrame(s.whyLeftOut, rowLine(s, r, lang), phone, close, action, width) {
        if (other) {
            PickRow(s.reasonOther, s.reasonOtherSub, true) {}
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Txt(s.note, TesoriereType.small, LocalPalette.current.secondary)
                TextEntry(note, { note = it }, password = false, tag = "note")
            }
            return@PickerFrame
        }
        NoteRow(s.setAsideExplain)
        for ((reason, label, sub) in listOf(
            Triple(SetAsideReason.BETWEEN_OWN_ACCOUNTS, s.reasonOwnAccounts, s.reasonOwnAccountsSub),
            Triple(SetAsideReason.NOT_MINE, s.reasonNotMine, s.reasonNotMineSub),
            Triple(SetAsideReason.ALREADY_COUNTED, s.reasonCounted, s.reasonCountedSub),
        )) {
            PickRow(label, sub, r.reason?.reason == reason) { m.setAside(r.key, reason, null); close() }
        }
        PickRow(s.reasonOther, s.reasonOtherSub, false) { m.setAside(r.key, SetAsideReason.OTHER, null) }
    }
}
