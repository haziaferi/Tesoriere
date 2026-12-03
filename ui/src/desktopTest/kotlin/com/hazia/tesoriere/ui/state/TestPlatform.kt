package com.hazia.tesoriere.ui.state

import com.hazia.tesoriere.TestClock
import com.hazia.tesoriere.data.ProfileRepository
import com.hazia.tesoriere.data.StoreOpening
import com.hazia.tesoriere.data.TesoriereDatabase
import com.hazia.tesoriere.data.openTesoriereDatabase
import com.hazia.tesoriere.receipts.FileReceiptFolder
import com.hazia.tesoriere.receipts.ReceiptFolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import java.io.File
import java.nio.file.Files

/** A device for the tests: its language and theme set by hand, no pickers. */
class TestPlatform(override val deviceLanguage: String = "en", dark: Boolean = false) : Platform {
    override val deviceDark = MutableStateFlow(dark)
    override val reducedMotion = false
    override suspend fun pickFolder(): String? = null
    /** As on Windows: a folder that is not there, or is no folder, cannot be reached (SPEC R30). */
    override fun receiptFolder(ref: String): ReceiptFolder? = File(ref).takeIf { it.isDirectory }?.let(::FileReceiptFolder)
    override fun folderName(ref: String): String = ref
    override suspend fun openFile(kind: FileKind): OpenedFile? = null
}

/** A store on a fresh temporary file, opened through the guard as the app opens it. */
suspend fun freshStore(today: LocalDate = LocalDate(2026, 12, 12)): Pair<ProfileRepository, TestClock> {
    val clock = TestClock(today)
    var n = 0
    return ProfileRepository(freshDatabase(today), clock) { "id-${++n}" } to clock
}

/** The database of a fresh store, for a test that opens it with repositories of its own. */
suspend fun freshDatabase(today: LocalDate = LocalDate(2026, 12, 12)): TesoriereDatabase {
    val dir = Files.createTempDirectory("tesoriere-ui-test").toFile().apply { deleteOnExit() }
    val opening = openTesoriereDatabase(File(dir, "tesoriere.db"), today, "test")
    return (opening as StoreOpening.Opened<TesoriereDatabase>).store
}

/** The model's state once [ready] holds, within five seconds. */
suspend fun AppModel.settled(ready: (AppUi) -> Boolean): AppUi = withTimeout(5_000) { state.first { !it.loading && ready(it) } }
