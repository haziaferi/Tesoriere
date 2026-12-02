package com.hazia.tesoriere.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ComposeSmokeTest {
    // SPEC:R06
    @Test
    fun `a composable renders and is found by its text`() = runComposeUiTest {
        setContent { BasicText(UI_MODULE) }
        onNodeWithText(UI_MODULE).assertExists()
    }
}
