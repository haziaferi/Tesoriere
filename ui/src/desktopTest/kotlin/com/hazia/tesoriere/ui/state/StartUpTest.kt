package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.data.DamageNotice
import com.hazia.tesoriere.data.DamageNotices
import com.hazia.tesoriere.data.DamageReason
import com.hazia.tesoriere.data.StoreOpening
import com.hazia.tesoriere.data.StoreProblem
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StartUpTest {
    private val moved = DamageNotice("tesoriere-2026-12-02-pc.db", 40960, LocalDate(2026, 12, 2), DamageReason.CHECK_FAILED)

    // SPEC:R144 SPEC:R145
    @Test
    fun `a store moved aside, a snapshot that failed for space and a busy store each give their notice and the app opens`() {
        val opened = StoreOpening.Opened("store", DamageNotices(listOf(moved), 0), null)
        assertEquals(listOf<StartNotice>(StartNotice.MovedAside(moved)), startNotices(opened))

        val noSpace = StoreOpening.NotOpened(StoreProblem.SNAPSHOT_FAILED, 1, DamageNotices.NONE)
        assertEquals(listOf<StartNotice>(StartNotice.NoSpaceForSnapshot), startNotices(noSpace))

        val busy = StoreOpening.NotOpened(StoreProblem.BUSY, null, DamageNotices.NONE)
        assertEquals(listOf<StartNotice>(StartNotice.StoreBusy), startNotices(busy))
    }

    // SPEC:R144 SPEC:R145
    @Test
    fun `an opened store with nothing owed gives no notice, and every notice owed is kept`() {
        assertTrue(startNotices(StoreOpening.Opened("store", DamageNotices.NONE, "snap-1")).isEmpty())
        val older = moved.copy(keptAs = "tesoriere-2026-11-30-pc.db", movedOn = LocalDate(2026, 11, 30))
        val notOpened = StoreOpening.NotOpened(StoreProblem.NEWER_SCHEMA, 2, DamageNotices(listOf(older, moved), 1))
        assertEquals(
            listOf(StartNotice.MovedAside(older), StartNotice.MovedAside(moved), StartNotice.UnreadableNotices(1), StartNotice.NotOpened(StoreProblem.NEWER_SCHEMA, 2)),
            startNotices(notOpened),
        )
    }
}
