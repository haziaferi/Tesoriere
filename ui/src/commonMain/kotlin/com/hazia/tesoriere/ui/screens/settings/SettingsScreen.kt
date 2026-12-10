package com.hazia.tesoriere.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.engine.LockState
import com.hazia.tesoriere.model.Accent
import com.hazia.tesoriere.model.LanguageChoice
import com.hazia.tesoriere.model.ThemeChoice
import com.hazia.tesoriere.receipts.PickupMode
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.SectionHead
import com.hazia.tesoriere.ui.components.Seg
import com.hazia.tesoriere.ui.components.SettingRow
import com.hazia.tesoriere.ui.components.TapRow
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.components.ruleBelow
import com.hazia.tesoriere.ui.frame.PcFrame
import com.hazia.tesoriere.ui.frame.PhoneFrame
import com.hazia.tesoriere.ui.screens.PcCols
import com.hazia.tesoriere.ui.screens.PlaceNav
import com.hazia.tesoriere.ui.text.DateText
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType

/** The data rows: phase 2b builds the first five, which until then show their state and open nothing (phase 2 plan, provisional choices); [SCIFIN] opens the Sci-Fin import (SPEC R19). */
enum class DataRow { BACKUP, LOCK, PROFILES, TRASH, SCIENCE, SCIFIN }

/**
 * What Settings' rows do: [accent] switches at once; the theme, language and folder steps, the
 * links on the phone and a link's change wait for the second set of mockups (Task 5); [data] rows
 * wait for phase 2b.
 */
data class SettingsActions(
    val theme: () -> Unit,
    val accent: (Accent) -> Unit,
    val language: () -> Unit,
    val folder: () -> Unit,
    val links: () -> Unit,
    val link: (String) -> Unit,
    val data: (DataRow) -> Unit,
    val nav: PlaceNav,
)

/**
 * Settings (SPEC R16, mockup `settings`): Look and language, Chatelaine receipts, Your data. No
 * Back button (R16): the phone's header has no left button, and Android's back gesture leaves. On
 * the PC the category links stand in their own column.
 */
@Composable
fun SettingsScreen(s: SettingsState, phone: Boolean, lang: Lang, on: SettingsActions) {
    val w = LocalStrings.current
    if (phone) {
        PhoneFrame(w.settings, null, null, emptyList(), null, on.nav.onPlace, {}, null) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { Rows(s, lang, on, linksOpen = false) }
        }
    } else {
        PcFrame(w.settings, null, {}, null, on.nav.onPlace, on.nav.onSettings) {
            val surface = LocalPalette.current.surface
            PcCols {
                // with no receipts section, no links column: one column at most 560 dp wide (mockup `settings-other-profile`)
                if (!s.receipts) {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxHeight().background(surface).verticalScroll(rememberScrollState())) {
                        Rows(s, lang, on, linksOpen = false)
                    }
                    return@PcCols
                }
                Column(Modifier.weight(1f).fillMaxHeight().background(surface).verticalScroll(rememberScrollState())) { Rows(s, lang, on, linksOpen = true) }
                Column(Modifier.weight(1f).fillMaxHeight().background(surface).verticalScroll(rememberScrollState())) {
                    SectionHead(w.categoryLinksHeader)
                    s.links.forEach { l ->
                        TapRow({ on.link(l.chatelaineId) }) {
                            Line2({ Txt(l.chatelaineName) }, {
                                Txt("→ ${l.categoryName ?: w.uncategorised} ›", TesoriereType.small, LocalPalette.current.secondary, align = TextAlign.End)
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Rows(s: SettingsState, lang: Lang, on: SettingsActions, linksOpen: Boolean) {
    val w = LocalStrings.current
    // a value with no words in the mockups yet (a theme or language chosen by hand, another pick-up,
    // a schedule other than weekly, a lock or Profiles switched on) shows empty until Task 5 words it
    SectionHead(w.lookAndLanguage)
    SettingRow(w.theme, if (s.choices.theme == ThemeChoice.DEVICE) w.asTheDevice else "", onClick = on.theme)
    AccentRow(s.choices.accent, on.accent)
    SettingRow(w.language, if (s.choices.language == LanguageChoice.DEVICE) w.languageValue(s.deviceLang) else "", onClick = on.language)

    if (s.receipts) {
        SectionHead(w.chatelaineReceipts)
        SettingRow(w.receiptFolder, s.folder ?: "", onClick = on.folder)
        SettingRow(w.pickUpReceipts, if (s.pickup == PickupMode.ON_OPEN) w.whenTheAppOpens else "") {}
        SettingRow(w.categoryLinks, w.linked(s.links.size), open = linksOpen, onClick = on.links)
    }

    SectionHead(w.yourData)
    val copies = when {
        s.copies.every == "off" -> w.off
        s.copies.every == "weekly" && s.copies.last != null -> w.weeklyLastOn(DateText.dayShort(s.copies.last, lang))
        else -> ""
    }
    SettingRow(w.backupAndCopies, copies) { on.data(DataRow.BACKUP) }
    SettingRow(w.appLock, if (s.lock == LockState.OFF) w.off else "") { on.data(DataRow.LOCK) }
    SettingRow(w.profiles, if (!s.profilesOn) w.off else "") { on.data(DataRow.PROFILES) }
    SettingRow(w.trash, w.items(s.trashItems)) { on.data(DataRow.TRASH) }
    SettingRow(w.scienceTopics, if (!s.scienceOn) w.off else "") { on.data(DataRow.SCIENCE) }
    // a Sci-Fin backup is read at any later time from the data settings (SPEC R19; owner, 2026-12-03)
    SettingRow(w.importSciFin, "", enabled = !s.reading) { on.data(DataRow.SCIFIN) }
}

@Composable
private fun AccentRow(accent: Accent, onAccent: (Accent) -> Unit) {
    val w = LocalStrings.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).ruleBelow().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(w.accent, TesoriereType.strong, modifier = Modifier.weight(1f))
        Seg(listOf(w.steel, w.mauve), if (accent == Accent.STEEL) 0 else 1) { i -> onAccent(if (i == 0) Accent.STEEL else Accent.MAUVE) }
    }
}
