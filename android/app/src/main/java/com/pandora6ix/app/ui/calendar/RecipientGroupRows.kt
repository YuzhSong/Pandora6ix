package com.pandora6ix.app.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.pandora6ix.app.data.RecipientDto
import com.pandora6ix.app.ui.theme.*

/** Shared organization hierarchy for task recipients and the single customer owner. */
@Composable
internal fun RecipientGroupRows(
    group: RecipientOrganizationGroup,
    collapsedGroups: Set<String>,
    selectedIds: Set<String>,
    onToggleGroup: (String) -> Unit,
    onTogglePerson: (RecipientDto) -> Unit,
    fixedRecipientId: String? = null,
    singleSelection: Boolean = false,
) {
    val collapsed = group.key in collapsedGroups
    val c = PandoraTheme.colors
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.touchTarget)
            .semantics { stateDescription = if (collapsed) "已折叠" else "已展开" }
            .clickable { onToggleGroup(group.key) }
            .padding(horizontal = PandoraSpacing.space12, vertical = PandoraSpacing.space8),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(if (collapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess, if (collapsed) "展开" else "收起",
                Modifier.size(16.dp), tint = c.textTertiary)
            Spacer(Modifier.width(PandoraSpacing.space4))
            Text(group.name, Modifier.weight(1f), style = PandoraTypography.labelLarge)
            Text("${group.memberCount} 人", style = PandoraTypography.caption, color = c.textTertiary)
        }
        if (!collapsed) {
            group.members.forEach { candidate ->
                key(candidate.id) {
                    val selected = candidate.id in selectedIds
                    val enabled = candidate.id != fixedRecipientId
                    val selection = if (singleSelection) Modifier.selectable(selected, enabled, Role.RadioButton) { onTogglePerson(candidate) }
                        else Modifier.clickable(enabled = enabled) { onTogglePerson(candidate) }
                    Row(Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.touchTarget).then(selection)
                        .padding(start = PandoraSpacing.space24, end = PandoraSpacing.space12, top = PandoraSpacing.space8, bottom = PandoraSpacing.space8),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (singleSelection) RadioButton(selected, onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = c.primary, unselectedColor = c.inputBorder))
                        else Icon(if (selected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                            if (selected) "已选" else "未选", tint = c.textPrimary)
                        if (!enabled) Icon(Icons.Default.Lock, "客户负责人，固定接收人", Modifier.size(PandoraDimensions.iconSmall), tint = c.primary)
                        Column(Modifier.padding(start = PandoraSpacing.space8).weight(1f)) {
                            Text(candidate.displayName.ifBlank { "成员 ${candidate.id.takeLast(4)}" }, style = PandoraTypography.bodyMedium)
                            candidate.jobTitle?.takeIf { it.isNotBlank() }?.let { Text(it, style = PandoraTypography.caption, color = c.textTertiary) }
                        }
                    }
                }
            }
            Column(Modifier.padding(start = PandoraSpacing.space12)) {
                group.children.forEach { child ->
                    key(child.key) {
                        RecipientGroupRows(child, collapsedGroups, selectedIds, onToggleGroup, onTogglePerson, fixedRecipientId, singleSelection)
                    }
                }
            }
        }
    }
}
