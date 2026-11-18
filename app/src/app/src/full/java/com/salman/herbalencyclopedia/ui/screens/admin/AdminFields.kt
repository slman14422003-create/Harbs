package com.salman.herbalencyclopedia.ui.screens.admin

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Text field for the admin forms.
 *
 * Fixes long text being hidden under the keyboard:
 * 1. The field height is capped by [maxLines], so the caret scrolls inside the field
 *    and the field itself can never grow taller than the visible area above the keyboard.
 * 2. While the field is focused and the caret is at the end of the text, the bottom
 *    of the field is brought into view of the parent scroll container on every change.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdminTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    maxLines: Int = 8,
    singleLine: Boolean = false
) {
    val requester = remember { BringIntoViewRequester() }
    var fieldValue by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var focused by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val tailPx = with(LocalDensity.current) { 96.dp.toPx() }

    if (fieldValue.text != value) {
        fieldValue = TextFieldValue(value, TextRange(value.length))
    }

    LaunchedEffect(fieldValue.text, fieldValue.selection, focused, size) {
        if (!focused || size.height == 0) return@LaunchedEffect
        if (fieldValue.selection.end < fieldValue.text.length) return@LaunchedEffect
        val top = (size.height - tailPx).coerceAtLeast(0f)
        requester.bringIntoView(Rect(0f, top, size.width.toFloat(), size.height.toFloat()))
    }

    OutlinedTextField(
        value = fieldValue,
        onValueChange = {
            fieldValue = it
            if (it.text != value) onValueChange(it.text)
        },
        label = { Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        maxLines = if (singleLine) 1 else maxLines,
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester)
            .onSizeChanged { size = it }
            .onFocusChanged { focused = it.isFocused }
    )
}
