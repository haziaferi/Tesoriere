package com.hazia.tesoriere.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import com.hazia.tesoriere.ui.components.CategoryChoice
import com.hazia.tesoriere.ui.components.CategoryPicker
import com.hazia.tesoriere.ui.components.Line2
import com.hazia.tesoriere.ui.components.NoteRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.components.TapRow
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * The category links (SPEC R34, R16 Chatelaine receipts setup, mockup `category-links`): each
 * Chatelaine category and the category it files into, under a note that receipts recorded before
 * stay as they are; a tap changes the link.
 */
@Composable
fun CategoryLinks(links: List<LinkLine>, phone: Boolean, onLink: (String) -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    PickerFrame(s.categoryLinks, "Chatelaine → Tesoriere", phone, onClose, width = SETTINGS_PANEL) {
        NoteRow(s.linksNote)
        links.forEach { LinkRow(it, onLink) }
    }
}

/** One link, here and in Settings' own column on the PC: the Chatelaine name, then where it files. */
@Composable
internal fun LinkRow(l: LinkLine, onLink: (String) -> Unit) = TapRow({ onLink(l.chatelaineId) }) {
    val s = LocalStrings.current
    Line2({ Txt(l.chatelaineName) }, {
        Txt("→ ${l.categoryName ?: s.uncategorised} ›", TesoriereType.small, LocalPalette.current.secondary, align = TextAlign.End)
    })
}

/**
 * The category [link] files into (SPEC R34): the review's link step (mockup `link-category`) without
 * a receipt, so its note is the links' own.
 */
@Composable
fun LinkPicker(link: LinkLine, choices: List<CategoryChoice>, phone: Boolean, lang: Lang, onPick: (String) -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    CategoryPicker(choices, link.categoryId, null, phone, lang, onPick, null, onClose, SETTINGS_PANEL, s.linkNamed(link.chatelaineName), s.linksNote)
}
