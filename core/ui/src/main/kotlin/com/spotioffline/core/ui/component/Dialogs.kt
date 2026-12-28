package com.spotioffline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.spotioffline.core.ui.theme.SpotiTheme

/** The frame every dialog shares: a dark rounded card with a centred title. */
@Composable
private fun DialogCard(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SpotiTheme.colors.surfaceRaised).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = SpotiTheme.type.title, color = SpotiTheme.colors.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}

@Composable
private fun DialogButtons(cancel: String, confirm: String, confirmEnabled: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
        OutlinePillButton(cancel, onCancel)
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(if (confirmEnabled) SpotiTheme.colors.accent else SpotiTheme.colors.placeholder)
                .pressScale { if (confirmEnabled) onConfirm() }
                .padding(horizontal = 20.dp, vertical = 9.dp),
        ) {
            Text(confirm, style = SpotiTheme.type.label, color = if (confirmEnabled) SpotiTheme.colors.onAccent else SpotiTheme.colors.textMuted)
        }
    }
}

/** Asks for one line of text - a playlist name - with the keyboard already open. */
@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    confirm: String,
    cancel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val submit = { if (value.text.isNotBlank()) onConfirm(value.text.trim()) }
    DialogCard(title, onDismiss) {
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            textStyle = SpotiTheme.type.headline.copy(color = SpotiTheme.colors.textPrimary, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(SpotiTheme.colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(1.dp).background(SpotiTheme.colors.textMuted))
        Spacer(Modifier.height(24.dp))
        DialogButtons(cancel, confirm, value.text.isNotBlank(), onDismiss, submit)
    }
}

/** Confirms an action that cannot be undone, saying in [message] exactly what happens. */
@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, cancel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    DialogCard(title, onDismiss) {
        Text(message, style = SpotiTheme.type.body, color = SpotiTheme.colors.textSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        DialogButtons(cancel, confirm, true, onDismiss) {
            onDismiss()
            onConfirm()
        }
    }
}
