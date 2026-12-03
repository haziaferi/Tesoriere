package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * The payee picker (SPEC R16, mockup `payee`): the payee as it is typed, the payees [used] before
 * that hold it, each with its line (its category and its last day); a tap picks one and closes, and Use takes
 * what is typed.
 */
@Composable
fun PayeePicker(typed: String, used: (String) -> List<Pair<String, String>>, phone: Boolean, onUse: (String) -> Unit, onClose: () -> Unit, width: Dp = 420.dp) {
    val s = LocalStrings.current
    val p = LocalPalette.current
    var text by remember { mutableStateOf(typed) }
    val action: (@Composable () -> Unit)? = if (text.isBlank()) null else ({ PrimaryAction(s.useTyped(text.trim()), true, Modifier.testTag("use")) { onUse(text.trim()) } })
    PickerFrame(s.payee, s.whoWasPaid, phone, onClose, action, width) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Txt(s.payee, TesoriereType.small, p.secondary)
            BasicTextField(
                text, { text = it },
                Modifier.fillMaxWidth().heightIn(min = Dims.control).testTag("payee-text").clip(TesoriereShapes.field).background(p.surface)
                    .drawBehind { val w = 2.dp.toPx(); drawRect(p.ink, Offset(0f, size.height - w), size.copy(height = w)) },
                textStyle = TesoriereType.body.copy(color = p.ink),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                cursorBrush = SolidColor(p.ink),
                decorationBox = { inner -> Box(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) { inner() } },
            )
        }
        val before = used(text)
        if (before.isNotEmpty()) SectionHead(s.usedBefore)
        before.forEach { (name, line) -> PickRow(name, line, false) { onUse(name) } }
    }
}
