package com.pandora6ix.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.pandora6ix.app.ui.calendar.RecipientPopupPositionProvider
import com.pandora6ix.app.ui.theme.*

internal fun mentionSearchKeyword(input: String): String? {
    val normalized = input.replace('＠', '@')
    return normalized.substringAfter('@', missingDelimiterValue = "").trim().takeIf { '@' in normalized }
}

@Composable
internal fun MentionSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    clearOnClose: Boolean = true,
    compactToolbar: Boolean = false,
    candidates: @Composable ColumnScope.(onSelect: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val position = remember(density) {
        with(density) { RecipientPopupPositionProvider(8.dp.roundToPx(), 8.dp.roundToPx(), preferBelow = true) }
    }
    val close = {
        open = false
        if (clearOnClose) onValueChange("")
        keyboard?.hide()
        Unit
    }
    Box(modifier.onSizeChanged { width = it.width }) {
        val update: (String) -> Unit = { input ->
            onValueChange(input)
            open = mentionSearchKeyword(input) != null
        }
        if (compactToolbar) {
            val colors = PandoraTheme.colors
            TextField(
                value, update, Modifier.fillMaxWidth().onFocusChanged { if (!it.hasFocus) open = false }, singleLine = true,
                placeholder = { Text(placeholder, style = PandoraTypography.bodyMedium) },
                textStyle = PandoraTypography.bodyMedium,
                leadingIcon = { Icon(Icons.Default.Search, null, tint = colors.textSecondary) },
                trailingIcon = if (value.isBlank()) null else {
                    { PandoraIconButton(Icons.Default.Close, "清除搜索", onClick = { update("") }) }
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = colors.primary,
                    unfocusedIndicatorColor = colors.divider,
                ),
            )
        } else {
            PandoraTextField(value, update, Modifier.fillMaxWidth(),
                placeholder = { Text(placeholder) }, singleLine = true)
        }
        if (open && width > 0 && mentionSearchKeyword(value) != null) {
            // The IME (including the floating Chinese input toolbar) is outside this popup.
            // A tap there must not invoke the explicit Done/selection action that hides the IME.
            Popup(position,
                onDismissRequest = if (compactToolbar) ({ open = false }) else close,
                properties = PopupProperties(focusable = false, dismissOnClickOutside = !compactToolbar)) {
                Column(
                    Modifier.width(with(density) { width.toDp() }).heightIn(max = 280.dp)
                        .clip(PandoraShapes.medium).background(if (compactToolbar) PandoraTheme.colors.elevatedSurface else PandoraTheme.colors.primaryContainer)
                        .border(1.dp, PandoraTheme.colors.border, PandoraShapes.medium)
                        .padding(vertical = PandoraSpacing.space4),
                ) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        candidates(close)
                    }
                    TextButton(close, Modifier.fillMaxWidth()) {
                        Text("完成", style = PandoraTypography.bodyMedium, color = PandoraTheme.colors.textPrimary)
                    }
                }
            }
        }
    }
}
