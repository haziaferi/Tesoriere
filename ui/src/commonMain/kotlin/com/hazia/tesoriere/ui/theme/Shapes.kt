package com.hazia.tesoriere.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** SPEC R16 Look: 6 dp corners on controls; a cut on the top-right corner of the money surfaces. */
object TesoriereShapes {
    val control = RoundedCornerShape(6.dp)
    /** The money surfaces (Savings, the receipt, the payment) and the primary action. */
    val cut = CutCornerShape(topEnd = 12.dp)
    /** The selected place in the bottom bar and the side rail. */
    val cutSmall = CutCornerShape(topEnd = 8.dp)
}
