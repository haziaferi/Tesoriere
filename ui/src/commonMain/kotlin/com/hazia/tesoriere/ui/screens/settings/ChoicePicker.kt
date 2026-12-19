package com.hazia.tesoriere.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.model.LanguageChoice
import com.hazia.tesoriere.model.ThemeChoice
import com.hazia.tesoriere.ui.components.PickRow
import com.hazia.tesoriere.ui.components.PickerFrame
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.LocalStrings

/** The width of Settings' panel on the PC (the mockups' `pc_settings`). */
val SETTINGS_PANEL = 440.dp

/** The theme picker (SPEC R10, R16 Themes, mockup `pick-theme`): as the device, light or dark; a tap picks and closes. */
@Composable
fun ThemePicker(choice: ThemeChoice, phone: Boolean, onPick: (ThemeChoice) -> Unit, onClose: () -> Unit) {
    val s = LocalStrings.current
    PickerFrame(s.theme, s.themePickerLine, phone, onClose, width = SETTINGS_PANEL) {
        PickRow(s.asTheDevice, null, choice == ThemeChoice.DEVICE) { onPick(ThemeChoice.DEVICE) }
        PickRow(s.light, null, choice == ThemeChoice.LIGHT) { onPick(ThemeChoice.LIGHT) }
        PickRow(s.dark, null, choice == ThemeChoice.DARK) { onPick(ThemeChoice.DARK) }
    }
}

/**
 * The language picker of first run and of Settings (SPEC R07, R16, mockups `first-run-language`,
 * `pick-language`): as the device, naming the device's language, English and Italiano, the current
 * one selected; a tap picks and closes. On the phone a task screen, on the PC a panel.
 */
@Composable
fun LanguagePicker(
    choice: LanguageChoice, deviceLang: Lang, phone: Boolean,
    onPick: (LanguageChoice) -> Unit, onClose: () -> Unit, width: Dp = 420.dp,
) {
    val s = LocalStrings.current
    PickerFrame(s.language, s.languagePickerLine, phone, onClose, width = width) {
        PickRow(s.asTheDeviceIs(deviceLang), null, choice == LanguageChoice.DEVICE) { onPick(LanguageChoice.DEVICE) }
        PickRow(s.english, null, choice == LanguageChoice.EN) { onPick(LanguageChoice.EN) }
        PickRow(s.italiano, null, choice == LanguageChoice.IT) { onPick(LanguageChoice.IT) }
    }
}
