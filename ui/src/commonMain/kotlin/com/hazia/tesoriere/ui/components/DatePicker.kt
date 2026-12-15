package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

/**
 * The date picker (SPEC R16, mockup `pick-date`): the month with the months either side to step to,
 * the days under the week's initials, Monday first, the picked day in ink, and Today at the foot; a
 * tap on a day picks it and closes. With [range], only its days can be picked: the others are shown
 * in the secondary ink and take no tap, and Today is off when it falls outside.
 */
@Composable
fun DatePicker(
    selected: LocalDate,
    today: LocalDate,
    line: CharSequence?,
    phone: Boolean,
    lang: Lang,
    onPick: (LocalDate) -> Unit,
    onClose: () -> Unit,
    width: Dp = 420.dp,
    range: ClosedRange<LocalDate>? = null,
    title: CharSequence? = null,
) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    var month by remember { mutableStateOf(LocalDate(selected.year, selected.month, 1)) }
    PickerFrame(title ?: s.date, line, phone, onClose, width = width) {
        val prev = month.minus(1, DateTimeUnit.MONTH)
        val next = month.plus(1, DateTimeUnit.MONTH)
        // the mockups' `row line2`: the three spread across, wrapping at large text sizes (SPEC R16 Text size)
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            QuietButton(DateText.monthName(prev.month.number, lang), Modifier.testTag("month-prev")) { month = prev }
            Txt(DateText.month("${month.year}-${month.month.number.toString().padStart(2, '0')}", lang), TesoriereType.strong)
            QuietButton(DateText.monthName(next.month.number, lang), Modifier.testTag("month-next")) { month = next }
        }
        val lead = month.dayOfWeek.isoDayNumber - 1
        val days = (next.minus(1, DateTimeUnit.DAY)).day
        val cells = List(lead) { null } + (1..days).map { it }
        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                s.weekdayInitials.forEach { Txt(it, TesoriereType.section, p.secondary, Modifier.weight(1f).padding(vertical = 4.dp), TextAlign.Center) }
            }
            cells.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { n ->
                        val day = n?.let { LocalDate(month.year, month.month, it) }
                        val on = day == selected
                        val open = day != null && (range == null || day in range)
                        Box(
                            Modifier.weight(1f).heightIn(min = 44.dp)
                                .then(if (open) Modifier.testTag("day-$n").clickable(role = Role.Button) { onPick(day!!) } else Modifier)
                                .clip(TesoriereShapes.control).then(if (on) Modifier.background(p.ink) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) { if (n != null) Txt("$n", TesoriereType.strong, if (on) p.page else if (open) p.ink else p.secondary) }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            SecondaryButton(s.today(DateText.dayLong(today, lang, today.year)), range == null || today in range, Modifier) { onPick(today) }
        }
    }
}
