package com.hazia.tesoriere.ui.screens.settings

import com.hazia.tesoriere.engine.AutoCopy
import com.hazia.tesoriere.engine.LockState
import com.hazia.tesoriere.model.AppState
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.receipts.PickupMode
import com.hazia.tesoriere.receipts.Receipts
import com.hazia.tesoriere.ui.state.DeviceState
import com.hazia.tesoriere.ui.state.LookChoices
import com.hazia.tesoriere.ui.text.Lang
import kotlinx.datetime.LocalDate

/** A Chatelaine category's link (SPEC R32, R34): its name as receipts carry it, and the Tesoriere category it files into. */
data class LinkLine(val chatelaineId: String, val chatelaineName: String, val categoryId: String, val categoryName: String?)

/** How the automatic copies run, as Settings shows it (SPEC R18): off, weekly with its last copy, or another schedule. */
data class CopiesLine(val every: String, val last: LocalDate?)

/**
 * Settings (SPEC R16, mockup `settings`): the look and language chosen, for the whole device; the
 * receipt folder, how receipts are picked up and the category links, held by the receipt Profile
 * (SPEC R28, R112); and the state of the data rows phase 2b builds (phase 2 plan, provisional choices).
 */
data class SettingsState(
    val choices: LookChoices,
    val deviceLang: Lang,
    /**
     * Whether the Chatelaine receipts section shows: not while another Profile holds the receipt
     * folder (SPEC R28, R112; mockup `settings-other-profile`).
     */
    val receipts: Boolean,
    /**
     * The receipt folder as the device names it (SPEC R16 Chatelaine receipts setup), null while none
     * is chosen or the open Profile is not the receipt Profile.
     */
    val folder: String?,
    val pickup: PickupMode?,
    val links: List<LinkLine>,
    val copies: CopiesLine,
    val lock: LockState,
    val profilesOn: Boolean,
    val trashItems: Int,
    val scienceOn: Boolean,
    /** A Sci-Fin backup is being picked or read: its row is off meanwhile (PR D whole-branch review, M2). */
    val reading: Boolean = false,
)

fun settingsState(
    d: ProfileData, app: AppState?, choices: LookChoices, deviceLang: Lang, device: DeviceState,
    folderName: (String) -> String = { it },
): SettingsState {
    val receipts = d.receiptSettings?.takeIf { app?.receiptProfileId == d.profileId }
    // a Chatelaine category's name is known from the receipts recorded with it
    val chatelaine = d.payments.flatMap { it.receiptLines }.associate { it.chatelaineCategoryId to it.chatelaineCategoryName }
    val names = d.categories.associate { it.id to it.name }
    val links = receipts?.categoryLinks.orEmpty().map { (ch, cat) -> LinkLine(ch, chatelaine[ch] ?: ch, cat, names[cat]) }
        .sortedBy { it.chatelaineName.lowercase() }
    return SettingsState(
        choices = choices,
        deviceLang = deviceLang,
        receipts = app == null || Receipts.offersFolder(app, d.profileId),
        folder = receipts?.folder?.let(folderName),
        pickup = receipts?.pickup,
        links = links,
        copies = CopiesLine(device.copies?.every ?: "off", AutoCopy.lastCopy(device.copies)),
        lock = device.lock,
        profilesOn = app?.profilesEnabled == true,
        trashItems = device.trashItems,
        scienceOn = d.settings.scienceEnabled,
    )
}
