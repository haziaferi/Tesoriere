package com.hazia.tesoriere.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.data.StoreProblem
import com.hazia.tesoriere.model.SCHEMA_VERSION
import com.hazia.tesoriere.ui.components.LocalPrimaryWidth
import com.hazia.tesoriere.ui.components.Monogram
import com.hazia.tesoriere.ui.components.PrimaryAction
import com.hazia.tesoriere.ui.components.Txt
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.state.StartNotice
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.text.Strings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereType

/** What a start-up notice's button does: go on to the app, open the store again, or close the app. */
enum class NoticeAction { CONTINUE, RETRY, CLOSE }

/** How a start-up notice reads: its title, its body and what its button does. */
data class NoticeWords(val title: String, val body: String, val action: NoticeAction)

/** The words of [n] (SPEC R144, R145; mockups `notice-*`). */
fun noticeWords(n: StartNotice, s: Strings): NoticeWords = when (n) {
    // the drawn button opens the restore, whose screen is phase 2b's: until then it goes on
    is StartNotice.MovedAside -> NoticeWords(s.movedTitle, s.movedBody(n.notice.keptAs), NoticeAction.CONTINUE)
    is StartNotice.UnreadableNotices -> NoticeWords(s.unreadableTitle, s.unreadableBody, NoticeAction.CONTINUE)
    StartNotice.NoSpaceForSnapshot -> NoticeWords(s.noSpaceTitle, s.noSpaceBody, NoticeAction.RETRY)
    StartNotice.StoreBusy, StartNotice.AlreadyOpen -> NoticeWords(s.busyTitle, s.busyBody, NoticeAction.CLOSE)
    is StartNotice.NotOpened -> when (n.problem) {
        StoreProblem.NOT_MOVED -> NoticeWords(s.notMovedTitle, s.notMovedBody, NoticeAction.RETRY)
        StoreProblem.NEWER_SCHEMA -> NoticeWords(s.newerTitle, s.newerBody(n.storedVersion ?: (SCHEMA_VERSION + 1), SCHEMA_VERSION), NoticeAction.CLOSE)
        StoreProblem.MIGRATION_FAILED -> NoticeWords(s.updateFailedTitle, s.updateFailedBody, NoticeAction.RETRY)
        StoreProblem.SNAPSHOT_FAILED -> NoticeWords(s.noSpaceTitle, s.noSpaceBody, NoticeAction.RETRY)
        StoreProblem.BUSY -> NoticeWords(s.busyTitle, s.busyBody, NoticeAction.CLOSE)
        StoreProblem.NOT_CHECKED, StoreProblem.OPEN_FAILED -> NoticeWords(s.notReadTitle, s.notReadBody, NoticeAction.RETRY)
    }
}

/**
 * A start-up notice, before any screen of the app: the monogram, what happened, and one way on; at
 * the foot on the phone, in a 480 dp column on the PC. [enabled] is false while the store is opened again.
 */
@Composable
fun StartNoticeScreen(notice: StartNotice, phone: Boolean, enabled: Boolean, on: (NoticeAction) -> Unit) {
    val s = LocalStrings.current
    val bands = LocalSystemBands.current
    val words = noticeWords(notice, s)
    val body = @Composable {
        Monogram(72.dp)
        Txt(words.title, TesoriereType.title, modifier = Modifier.padding(top = 24.dp).semantics { heading() })
        Txt(words.body, modifier = Modifier.padding(top = 8.dp))
        Box(Modifier.padding(top = 32.dp)) {
            val label = when (words.action) {
                NoticeAction.CONTINUE -> s.carryOn
                NoticeAction.RETRY -> s.tryAgain
                NoticeAction.CLOSE -> s.close
            }
            // as wide as its label, not the column
            CompositionLocalProvider(LocalPrimaryWidth provides Modifier) { PrimaryAction(label, enabled, Modifier.testTag("notice-action")) { on(words.action) } }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(LocalPalette.current.page).testTag("notice")) {
        val tall = maxHeight
        val scroll = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        if (phone) Column(
            scroll.heightIn(min = tall).padding(start = 16.dp + bands.start, end = 16.dp + bands.end, top = 24.dp + bands.top, bottom = 24.dp + bands.bottom),
            verticalArrangement = Arrangement.Bottom,
        ) { body() }
        else Box(scroll, contentAlignment = Alignment.TopCenter) {
            Column(Modifier.padding(top = 96.dp + bands.top, bottom = 32.dp + bands.bottom, start = 16.dp, end = 16.dp).widthIn(max = 480.dp).fillMaxWidth()) { body() }
        }
    }
}
