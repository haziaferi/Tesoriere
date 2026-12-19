package com.hazia.tesoriere.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.hazia.tesoriere.ui.frame.Dims
import com.hazia.tesoriere.ui.text.LocalStrings
import com.hazia.tesoriere.ui.theme.LocalPalette
import com.hazia.tesoriere.ui.theme.TesoriereShapes
import com.hazia.tesoriere.ui.theme.TesoriereType

/**
 * A Save that was not stored, in the phone's strip (mockup `add-payment-save-failed`); a screen
 * reader says it as it appears, the tap on Save having changed nothing else on the screen.
 */
@Composable
fun SaveFailedLine(modifier: Modifier = Modifier) =
    Txt(LocalStrings.current.saveFailed, TesoriereType.small,
        modifier = modifier.testTag("save-failed").semantics { liveRegion = LiveRegionMode.Polite })

/** The same, as a row at the top of the PC's form. */
@Composable
fun SaveFailedRow() =
    SaveFailedLine(Modifier.fillMaxWidth().ruleBelow().padding(horizontal = 16.dp, vertical = 12.dp))

/** A field with its small label above it (the mockups' `row` holding a `small` and a `field`). */
@Composable
fun Labelled(label: String, field: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Captioned(label, field)
    }
}

/** [label] over its [field], the field named by it for a screen reader. */
@Composable
fun Captioned(label: String, field: @Composable () -> Unit) {
    Txt(label, TesoriereType.small, LocalPalette.current.secondary)
    CompositionLocalProvider(LocalFieldLabel provides label, content = field)
}

/** The label of the field inside it, which a screen reader says with the field; null where a field has none. */
val LocalFieldLabel = compositionLocalOf<String?> { null }

/** The field named by its label and its [value], which a name alone would hide; a password passes none. */
@Composable
internal fun Modifier.fieldName(value: String? = null): Modifier {
    val label = LocalFieldLabel.current ?: return this
    return semantics { contentDescription = if (value.isNullOrEmpty()) label else "$label, $value" }
}

/** Takes the focus from the field typed into once [on], so the keyboard goes and shows what it covered. */
@Composable
internal fun LetKeyboardGo(on: Boolean) {
    val focus = LocalFocusManager.current
    LaunchedEffect(on) { if (on) focus.clearFocus() }
}

/** A field typed into, as the payee's: the surface with an ink underline, 48 dp high. */
@Composable
fun TextEntry(value: String, onValue: (String) -> Unit, password: Boolean, tag: String, onDone: () -> Unit = {}) {
    val p = LocalPalette.current
    BasicTextField(
        value, onValue,
        Modifier.fillMaxWidth().heightIn(min = Dims.control).testTag(tag).fieldName(value.takeUnless { password }).clip(TesoriereShapes.field).background(p.surface)
            .drawBehind { val w = 2.dp.toPx(); drawRect(p.ink, Offset(0f, size.height - w), size.copy(height = w)) },
        textStyle = TesoriereType.body.copy(color = p.ink),
        keyboardOptions = if (password) KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done)
        else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        cursorBrush = SolidColor(p.ink),
        decorationBox = { inner -> Box(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) { inner() } },
    )
}
