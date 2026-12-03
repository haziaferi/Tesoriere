package com.hazia.tesoriere.ui.screens.firstrun

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.LanguageChoice
import com.hazia.tesoriere.ui.components.Monogram
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.QuietButton
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.frame.FixedTextSize
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/** What first run's buttons do: Start empty, Import a Sci-Fin backup, and Change, which opens the language picker. */
class FirstRunActions(val startEmpty: () -> Unit, val import: () -> Unit, val changeLanguage: () -> Unit)

/**
 * First run (SPEC R16 First run, mockup `first-run`): the monogram, the name and its line, the two
 * ways in, and the language line with Change. No header, no bar and no action spot, on this one
 * screen; on the phone it sits at the foot, on the PC in a 480 dp column. [lang] is the language in
 * force: with [languageChoice] as the device it is the device's. On the PC a [panel], the language
 * picker, stands beside it.
 */
@Composable
fun FirstRunScreen(
    lang: Lang, languageChoice: LanguageChoice, on: FirstRunActions, phone: Boolean, panel: (@Composable () -> Unit)? = null,
    /** False while the first Profile is written or a file is read: the two ways in and Change do nothing (PR D review, M2). */
    enabled: Boolean = true,
) {
    val p = LocalPalette.current
    val bands = LocalSystemBands.current
    if (phone) {
        BoxWithConstraints(Modifier.fillMaxSize().background(p.page)) {
            val tall = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = tall)
                    .padding(start = 16.dp + bands.start, end = 16.dp + bands.end, top = 24.dp + bands.top, bottom = 24.dp + bands.bottom),
                verticalArrangement = Arrangement.Bottom,
            ) { Body(lang, languageChoice, on, enabled) }
        }
        return
    }
    Row(Modifier.fillMaxSize().background(p.page).padding(top = bands.top, bottom = bands.bottom, start = bands.start, end = bands.end)) {
        Box(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.padding(top = 96.dp, bottom = 32.dp, start = 16.dp, end = 16.dp).widthIn(max = 480.dp).fillMaxWidth()) {
                Body(lang, languageChoice, on, enabled)
            }
        }
        panel?.invoke()
    }
}

@Composable
private fun Body(lang: Lang, languageChoice: LanguageChoice, on: FirstRunActions, enabled: Boolean) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    Monogram(72.dp)
    FixedTextSize { Txt(s.appName, TesoriereType.figure, modifier = Modifier.padding(top = 24.dp)) }
    Txt(s.tagline, modifier = Modifier.padding(top = 8.dp))
    Column(Modifier.padding(top = 32.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Choice(s.startEmpty, s.startEmptyLine, enabled, on.startEmpty)
        Choice(s.importSciFin, s.importSciFinLine, enabled, on.import)
    }
    Row(Modifier.padding(top = 32.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val line = if (languageChoice == LanguageChoice.DEVICE) s.languageLine(lang) else s.languagePicked
        Txt(line, TesoriereType.small, p.secondary, Modifier.weight(1f).testTag("language-line"))
        QuietButton(s.change, enabled, onClick = on.changeLanguage)
    }
}

/** One way in (the mockups' `choice`): the surface with an edge, its name strong and its line under it, at least 88 dp high. */
@Composable
private fun Choice(title: String, line: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = TesoriereShapes.control
    Column(
        Modifier.fillMaxWidth().heightIn(min = 88.dp)
            .clickable(remember { MutableInteractionSource() }, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .border(1.dp, p.edge, shape).clip(shape).background(p.surface).padding(16.dp),
    ) {
        Txt(title, TesoriereType.strong)
        Txt(line, TesoriereType.small, p.secondary)
    }
}

/**
 * First run's language picker (SPEC R16 First run, mockup `first-run-language`): as the device,
 * naming the device's language, English and Italiano, the current one selected; a tap picks and
 * closes. On the phone a task screen, on the PC a panel beside first run.
 */
@Composable
fun FirstRunLanguagePicker(choice: LanguageChoice, deviceLang: Lang, phone: Boolean, onPick: (LanguageChoice) -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    PickerFrame(s.language, s.languagePickerLine, phone, onClose) {
        PickRow(s.asTheDeviceIs(deviceLang), null, choice == LanguageChoice.DEVICE) { onPick(LanguageChoice.DEVICE) }
        PickRow(s.english, null, choice == LanguageChoice.EN) { onPick(LanguageChoice.EN) }
        PickRow(s.italiano, null, choice == LanguageChoice.IT) { onPick(LanguageChoice.IT) }
    }
}
