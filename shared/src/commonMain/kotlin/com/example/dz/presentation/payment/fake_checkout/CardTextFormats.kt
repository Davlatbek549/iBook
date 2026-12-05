package com.example.dz.presentation.payment.fake_checkout

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Draws stored digits with separators the reader never types: "4242424242424242" as
 * "4242 4242 4242 4242", "0429" as "04/29". The digits stay as they are, so the cursor does too.
 */
internal class DigitGroups(private val groupSize: Int, private val separator: String, private val maxGroups: Int = Int.MAX_VALUE) :
    VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val shown = raw.chunked(groupSize).take(maxGroups).joinToString(separator)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val separators = if (offset == 0) 0 else (offset - 1) / groupSize
                return (offset + separators * separator.length).coerceAtMost(shown.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val separators = offset / (groupSize + separator.length)
                return (offset - separators * separator.length).coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(shown), mapping)
    }
}

internal val CardNumberFormat = DigitGroups(groupSize = 4, separator = " ")

/** "MMYY" shown as "MM/YY": the slash comes after the month, never more than once. */
internal val ExpiryFormat = DigitGroups(groupSize = 2, separator = "/", maxGroups = 2)
