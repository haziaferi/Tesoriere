package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import com.hazia.tesoriere.ui.text.Named
import com.hazia.tesoriere.ui.theme.LocalPalette

/**
 * A header's title or line (SPEC R16 Screen header): a [Named] text whose names would take it past
 * one line at the width it has and the current text size has them cut in the middle with "…"
 * (owner, 2026-12-10), measured as it is drawn ([Named.fitted]); [modifier] lays it out (padding,
 * height), [textModifier] tags the text; the whole text stays the node's content description,
 * so a screen reader reads every name. Any other text is shown as it is.
 */
@Composable
fun HeaderTxt(text: CharSequence, style: TextStyle, color: Color = LocalPalette.current.ink, modifier: Modifier = Modifier, textModifier: Modifier = Modifier) {
    if (text !is Named || text.names.isEmpty()) return Txt(text.toString(), style, color, modifier.then(textModifier))
    val measurer = rememberTextMeasurer(cacheSize = 0)
    // the caller's layout ([modifier], its padding included) on the box measured, so the width the
    // cut is measured at is the width the text has; its tag and semantics ([textModifier]) on the text
    BoxWithConstraints(Modifier.fillMaxWidth().then(modifier)) {
        val width = constraints.maxWidth
        val shown = remember(text, style, width, measurer) {
            if (!constraints.hasBoundedWidth) text.text
            else text.fitted { measurer.measure(it, style, constraints = Constraints(maxWidth = width)).lineCount }
        }
        Txt(shown, style, color, if (shown == text.text) textModifier else textModifier.semantics { contentDescription = text.text })
    }
}
