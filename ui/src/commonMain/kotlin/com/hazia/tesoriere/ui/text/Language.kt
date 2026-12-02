package com.hazia.tesoriere.ui.text

/** The interface's two languages (SPEC R07). */
enum class Lang { EN, IT }

/** The language setting: as the device, with an override (SPEC R16 First run). Stored in the app state. */
typealias LanguageChoice = com.hazia.tesoriere.model.LanguageChoice

/** [choice], or for [LanguageChoice.DEVICE] Italian on an Italian device ([deviceLanguage] such as `it` or `it-CH`) and English otherwise. */
fun resolve(choice: LanguageChoice, deviceLanguage: String): Lang = when (choice) {
    LanguageChoice.EN -> Lang.EN
    LanguageChoice.IT -> Lang.IT
    LanguageChoice.DEVICE -> if (deviceLanguage.lowercase().substringBefore('-').substringBefore('_') == "it") Lang.IT else Lang.EN
}
