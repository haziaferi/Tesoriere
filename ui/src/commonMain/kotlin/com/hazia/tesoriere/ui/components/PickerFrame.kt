package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.frame.HeaderAction
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * Where a picker or a payment's step stands (SPEC R16): on the phone a task screen in the one
 * frame, Close at the top left, the list, and the action's spot, empty when a tap picks and closes;
 * on the PC a panel [width] wide beside the screen it came from, its title and Close at the top and
 * its action, when it has one, at the foot. [failed] says the last save was not stored, right above
 * the action's spot (mockup `set-savings-save-failed`).
 */
@Composable
fun PickerFrame(
    title: CharSequence,
    line: CharSequence?,
    phone: Boolean,
    onClose: () -> Unit,
    action: (@Composable () -> Unit)? = null,
    width: Dp = 420.dp,
    failed: Boolean = false,
    body: @Composable ColumnScope.() -> Unit,
) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    if (phone) {
        // the strip gives way to the keyboard, so the keyboard goes when the strip has this to say
        LetKeyboardGo(failed)
        PhoneFrame(title, line, HeaderAction(s.close, "close", onClose), emptyList(), null, {}, if (failed) ({ SaveFailedLine(Modifier.weight(1f)) }) else null, action) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), content = body)
        }
        return
    }
    Column(
        Modifier.width(width).fillMaxHeight().testTag("panel").background(p.surface)
            .drawBehind { drawRect(p.rule, size = size.copy(width = 1.dp.toPx())) },
    ) {
        Row(Modifier.fillMaxWidth().ruleBelow().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                // the PC panel has no pinned height: its title and line wrap, names whole (SPEC R16 Screen header covers the screen's header)
                Txt(title.toString(), TesoriereType.title)
                Txt(line?.toString() ?: "", TesoriereType.small, p.secondary)
            }
            QuietButton(s.close, Modifier.testTag("close"), onClose)
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), content = body)
        if (action != null) {
            Column(Modifier.fillMaxWidth().ruleAbove().padding(16.dp)) {
                if (failed) SaveFailedLine(Modifier.padding(bottom = 12.dp))
                CompositionLocalProvider(LocalPrimaryWidth provides Modifier.fillMaxWidth()) { action() }
            }
        }
    }
}

/** One choice of a picker (the mockups' `opt`): a tap picks it and closes; the current one sits on the selected colour. */
@Composable
fun PickRow(label: String, sub: String?, current: Boolean, end: String? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val ink = p.ink
    TapRow(onClick, if (current) Modifier.semantics { selected = true }.background(p.selected).drawBehind { drawRect(ink, size = size.copy(width = 3.dp.toPx())) } else Modifier) {
        Line2({ Txt(label, TesoriereType.strong) }, { if (end != null) Txt(end, TesoriereType.strong, align = TextAlign.End) })
        if (sub != null) Txt(sub, TesoriereType.small, p.secondary)
    }
}

/** A note over a picker's list (the mockups' `row rule-b small`): small text, a rule below. */
@Composable
fun NoteRow(text: String) {
    Box(Modifier.fillMaxWidth().ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Txt(text, TesoriereType.small, LocalPalette.current.secondary)
    }
}

/** A secondary button on a row of its own, such as New category (the mockups' `row` holding a `secondary`). */
@Composable
fun ButtonRow(label: String, rule: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().then(if (rule) Modifier.ruleBelow() else Modifier).heightIn(min = Dims.row).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart) {
        SecondaryButton(label, onClick = onClick)
    }
}
