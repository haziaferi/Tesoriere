package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.statements.StatementImport
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.frame.FixedTextSize
import com.hazia.tesoriere.ui.text.Lang
import com.hazia.tesoriere.ui.text.MoneyText
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * An amount typed with the number keyboard (SPEC R16 Typing an amount, R20): while it has the focus
 * it shows what is typed over an accent underline; otherwise the amount as money, read with
 * [StatementImport.amount], or what was typed when it is no amount. [large] is Add payment's
 * headline figure at its fixed size; otherwise a part's amount in a field. [sign], when not 0,
 * shows the amount signed that way, as a row added at a break shows its direction (mockup `statement-missing-part`).
 * [plain] is an editor's field: the amount at the start, and nothing shown while it is empty (mockup `edit-goal`).
 */
@Composable
fun AmountEntry(text: String, lang: Lang, onText: (String) -> Unit, modifier: Modifier = Modifier, large: Boolean = false, sign: Int = 0, plain: Boolean = false) {
    val p = LocalPalette.current
    var focused by remember { mutableStateOf(false) }
    val shown = if (focused) text else StatementImport.amount(text)?.let {
        if (sign == 0 || it == 0L) MoneyText.format(it, lang) else MoneyText.format(if (sign < 0) -kotlin.math.abs(it) else kotlin.math.abs(it), lang, signed = true)
    } ?: text
    val style = (if (large) TesoriereType.figure else if (plain) TesoriereType.body else TesoriereType.body.copy(fontWeight = TesoriereType.strong.fontWeight))
        .copy(color = p.ink, textAlign = if (large || plain) TextAlign.Start else TextAlign.End)
    val field: @Composable () -> Unit = {
        BasicTextField(
            shown,
            { if (focused) onText(it) },
            modifier.heightIn(min = Dims.control).fieldName(shown).onFocusChanged { focused = it.isFocused }
                .then(if (large) Modifier else Modifier.clip(TesoriereShapes.field).background(p.surface))
                .drawBehind { val w = 2.dp.toPx(); drawRect(if (focused) p.accent else p.ink, Offset(0f, size.height - w), size.copy(height = w)) },
            textStyle = style,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            singleLine = true,
            cursorBrush = SolidColor(p.ink),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().padding(horizontal = if (large) 0.dp else 12.dp, vertical = if (large) 4.dp else 8.dp),
                    contentAlignment = if (large || plain) Alignment.CenterStart else Alignment.CenterEnd) {
                    if (shown.isEmpty() && !plain) Txt(MoneyText.format(0, lang), style, p.secondary)
                    inner()
                }
            },
        )
    }
    if (large) FixedTextSize(field) else field()
}
