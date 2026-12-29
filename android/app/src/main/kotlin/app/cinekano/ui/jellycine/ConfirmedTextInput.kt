// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun ConfirmedTextInput(
    tag: String,
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    field: @Composable (Modifier, () -> Unit) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    if (!tvUi) {
        field(modifier.testTag(tag)) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
        return
    }

    var editing by remember { mutableStateOf(false) }
    var restoreFocus by remember { mutableStateOf(false) }
    var editorFocused by remember { mutableStateOf(false) }
    var sawKeyboard by remember { mutableStateOf(false) }
    val restingFocus = remember { FocusRequester() }
    val editingFocus = remember { FocusRequester() }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    fun finishEditing(restore: Boolean) {
        keyboard?.hide()
        editorFocused = false
        sawKeyboard = false
        restoreFocus = restore
        editing = false
    }

    LaunchedEffect(editing) {
        withFrameNanos { }
        if (editing) {
            editingFocus.requestFocus()
            withFrameNanos { }
            if (editorFocused) keyboard?.show()
        } else if (restoreFocus) {
            restingFocus.requestFocus()
            restoreFocus = false
        }
    }
    LaunchedEffect(editing, keyboardVisible) {
        if (editing && keyboardVisible) sawKeyboard = true
        if (editing && !keyboardVisible && sawKeyboard) finishEditing(restore = true)
    }
    BackHandler(enabled = editing) { finishEditing(restore = true) }

    if (editing) {
        field(
            modifier.testTag(tag).focusRequester(editingFocus).onFocusChanged {
                if (editorFocused && !it.isFocused) finishEditing(restore = false)
                editorFocused = it.isFocused
            },
        ) { finishEditing(restore = true) }
    } else {
        val shape = RoundedCornerShape(14.dp)
        Surface(
            modifier = modifier.testTag(tag).focusRequester(restingFocus)
                .tvFocus(shape).tvFocusAction { editing = true },
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(Modifier.heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 7.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
                Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
