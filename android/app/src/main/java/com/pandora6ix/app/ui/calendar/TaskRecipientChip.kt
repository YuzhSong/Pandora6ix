package com.pandora6ix.app.ui.calendar

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.pandora6ix.app.ui.theme.*

@Composable
internal fun TaskRecipientChip(name: String, fixed: Boolean, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val c = PandoraTheme.colors
    FilterChip(selected = true, onClick = { if (!fixed) onRemove() }, enabled = !fixed,
        modifier = modifier.semantics { if (fixed) stateDescription = "客户负责人，固定接收人" },
        label = { Text(name, style = PandoraTypography.bodyMedium, color = c.textPrimary) },
        leadingIcon = if (fixed) ({ Icon(Icons.Default.Lock, null, Modifier.size(PandoraDimensions.iconSmall), tint = c.primary) }) else null,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = c.primaryContainer, selectedLabelColor = c.textPrimary,
            disabledSelectedContainerColor = c.primaryContainer, disabledLabelColor = c.textPrimary))
}
