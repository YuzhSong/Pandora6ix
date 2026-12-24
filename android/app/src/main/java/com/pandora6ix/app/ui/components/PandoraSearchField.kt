package com.pandora6ix.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.pandora6ix.app.ui.theme.*

/** Shared 40dp search input. Only search fields use this compact size; normal forms remain 56dp. */
@Composable
internal fun PandoraSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    outlined: Boolean = true,
    clearLabel: String? = "清除搜索",
    showLeadingIcon: Boolean = true,
    onFocusChange: (Boolean) -> Unit = {},
    onSearch: (() -> Unit)? = null,
) {
    val colors = PandoraTheme.colors
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().testTag("pandora-search-field")
            .onFocusChanged { focused = it.hasFocus; onFocusChange(it.hasFocus) },
        singleLine = true,
        textStyle = PandoraTypography.bodyMedium.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = if (onSearch == null) ImeAction.Done else ImeAction.Search),
        keyboardActions = KeyboardActions(
            onDone = { keyboard?.hide(); focusManager.clearFocus() },
            onSearch = { onSearch?.invoke() },
        ),
        decorationBox = { innerTextField ->
            val frame = if (outlined) Modifier
                .clip(PandoraShapes.medium)
                .background(colors.surface)
                .border(if (focused) PandoraDimensions.focusWidth else PandoraDimensions.borderWidth,
                    if (focused) colors.focus else colors.inputBorder, PandoraShapes.medium)
            else Modifier
            Box(Modifier.fillMaxWidth().then(frame)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.searchFieldHeight)
                        .padding(horizontal = if (outlined) PandoraSpacing.space12 else PandoraSpacing.space4),
                    horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showLeadingIcon) Icon(Icons.Default.Search, null, Modifier.size(PandoraDimensions.iconSmall + PandoraSpacing.space4),
                        tint = colors.textSecondary)
                    Box(Modifier.weight(1f).padding(vertical = PandoraSpacing.space4), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(placeholder, style = PandoraTypography.bodyMedium,
                            color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        innerTextField()
                    }
                    if (value.isNotEmpty() && clearLabel != null) {
                        IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(PandoraDimensions.chipButtonHeight)) {
                            Icon(Icons.Default.Close, clearLabel, Modifier.size(PandoraDimensions.iconSmall + PandoraSpacing.space4),
                                tint = colors.textSecondary)
                        }
                    }
                    if (onSearch != null) {
                        IconButton(onClick = onSearch, modifier = Modifier.size(PandoraDimensions.chipButtonHeight)) {
                            Icon(Icons.Default.Search, "搜索客户", Modifier.size(PandoraDimensions.iconSmall + PandoraSpacing.space4),
                                tint = colors.primary)
                        }
                    }
                }
                if (!outlined) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .height(if (focused) PandoraDimensions.focusWidth else PandoraDimensions.borderWidth)
                    .background(if (focused) colors.primary else colors.divider))
            }
        },
    )
}
