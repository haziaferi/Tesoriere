package com.hazia.tesoriere.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.data.DamageNotice
import com.hazia.tesoriere.data.DamageReason
import com.hazia.tesoriere.data.StoreProblem
import com.hazia.tesoriere.ui.MOCKUP_BANDS
import com.hazia.tesoriere.ui.TesoriereApp
import com.hazia.tesoriere.ui.clickableUnder
import com.hazia.tesoriere.ui.frame.LocalSystemBands
import com.hazia.tesoriere.ui.overflowingText
import com.hazia.tesoriere.ui.pcTest
import com.hazia.tesoriere.ui.phoneTest
import com.hazia.tesoriere.ui.show
import com.hazia.tesoriere.ui.state.AppModel
import com.hazia.tesoriere.ui.state.Nav
import com.hazia.tesoriere.ui.state.StartHost
import com.hazia.tesoriere.ui.state.StartNotice
import com.hazia.tesoriere.ui.state.TestPlatform
import com.hazia.tesoriere.ui.state.freshStore
import com.hazia.tesoriere.ui.text.En
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The start-up notices (SPEC R144, R145; mockups `notice-*`). */
@OptIn(ExperimentalTestApi::class)
class StartNoticeTest {
    private val moved = StartNotice.MovedAside(DamageNotice("tesoriere-damaged-2026-12-02.db", 40960, LocalDate(2026, 12, 2), DamageReason.CHECK_FAILED))
    private val all = listOf(moved, StartNotice.UnreadableNotices(1), StartNotice.NoSpaceForSnapshot, StartNotice.StoreBusy, StartNotice.AlreadyOpen) +
        StoreProblem.entries.map { StartNotice.NotOpened(it, 3) }

    // SPEC:R144 SPEC:R145 SPEC:R16
    @Test
    fun `every notice says what happened with one way on, nothing cut at 200 percent`() {
        for (n in all) for (lang in Lang.entries) for (phone in listOf(true, false)) {
            val run: suspend androidx.compose.ui.test.DesktopComposeUiTest.() -> Unit = {
                show(fontScale = 2f, lang = lang) { StartNoticeScreen(n, phone, true) {} }
                val w = noticeWords(n, strings(lang))
                onNodeWithText(w.title).assertExists()
                onNodeWithText(w.body).assertExists()
                assertEquals(emptyList(), overflowingText(), "$n, $lang, phone $phone")
                assertEquals(emptyList(), clickableUnder())
            }
            if (phone) phoneTest(run) else pcTest(run)
        }
        assertTrue("schema 3" in noticeWords(StartNotice.NotOpened(StoreProblem.NEWER_SCHEMA, 3), En).body)
        assertTrue("tesoriere-damaged-2026-12-02.db" in noticeWords(moved, En).body)
    }

    // SPEC:R144
    @Test
    fun `notices show one at a time before the app, each let go when answered`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            phoneTest {
                val (repo, clock) = freshStore()
                val model = AppModel(repo, clock, { "x" }, TestPlatform("en"), scope, listOf(moved, StartNotice.UnreadableNotices(1)))
                val answered = mutableListOf<StartNotice>()
                setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, Nav(), StartHost({ it() }, {}, answered::add)) } }
                waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("notice")).fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Your data file was damaged").assertExists()
                onNodeWithText("Continue").performClick()
                waitForIdle()
                onNodeWithText("A data file was damaged").assertExists()
                onNodeWithText("Continue").performClick()
                waitForIdle()
                assertEquals(listOf(moved, StartNotice.UnreadableNotices(1)), answered)
                onNodeWithText("Start empty").assertExists()
            }
        } finally { scope.cancel() }
    }

    // SPEC:R145
    @Test
    fun `a store not opened offers to try again or to close, and never an empty app`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            for ((n, tag) in listOf(StartNotice.NoSpaceForSnapshot to "retry", StartNotice.AlreadyOpen to "close")) phoneTest {
                val model = AppModel(null, TestClock(LocalDate(2026, 12, 12)), { "x" }, TestPlatform("en"), scope, listOf(n))
                val did = mutableListOf<String>()
                setContent { CompositionLocalProvider(LocalSystemBands provides MOCKUP_BANDS) { TesoriereApp(model, Nav(), StartHost({ did += "retry"; it() }, { did += "close" }, {})) } }
                waitForIdle()
                onNodeWithTag("notice-action").performClick()
                waitForIdle()
                onNodeWithTag("notice-action").performClick()
                assertEquals(listOf(tag, tag), did)
                assertTrue(onAllNodes(androidx.compose.ui.test.hasText("Start empty")).fetchSemanticsNodes().isEmpty())
            }
        } finally { scope.cancel() }
    }
}
