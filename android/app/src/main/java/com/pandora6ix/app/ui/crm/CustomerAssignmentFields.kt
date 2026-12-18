package com.pandora6ix.app.ui.crm

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pandora6ix.app.data.*
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*
import com.pandora6ix.app.ui.calendar.RecipientGroupRows
import com.pandora6ix.app.ui.calendar.recipientOrganizationTree
import com.pandora6ix.app.ui.calendar.TaskRecipientChip
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

/** A single contact being edited in the multi-contact assignment screen. */
internal data class ContactDraft(
    val userId: String,
    val visibleFields: Set<String>,
    val serviceInstruction: String,
    val expiresOn: LocalDate?,
)

/** Multi-select employee list for assigning several contacts to one customer. */
@Composable
internal fun CustomerContactsOwnerGroups(
    drafts: List<ContactDraft>, recipients: List<RecipientDto>, loading: Boolean,
    error: String?, onRetry: () -> Unit, onToggle: (RecipientDto) -> Unit,
) {
    val c = PandoraTheme.colors
    val groups = remember(recipients) { recipientOrganizationTree(recipients, sortMembersByRole = true) }
    var collapsed by remember(recipients) { mutableStateOf(groups.flatMap { it.groupKeys }.toSet()) }
    val selectedIds = drafts.map { it.userId }.toSet()
    when {
        loading -> CircularProgressIndicator(color = c.primary)
        error != null -> CrmStatePanel(error, onRetry = onRetry)
        recipients.isEmpty() -> Text("暂无可分配员工", style = PandoraTypography.bodyMedium, color = c.textPrimary)
        else -> Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()).selectableGroup()) {
            groups.forEach { group ->
                RecipientGroupRows(group, collapsed, selectedIds,
                    onToggleGroup = { key -> collapsed = if (key in collapsed) collapsed - key else collapsed + key },
                    onTogglePerson = { employee -> onToggle(employee) }, singleSelection = false)
            }
        }
    }
}

/** Presentation is shared with the device fixture; payload updates stay in the caller. */
@Composable
internal fun CustomerAssignmentEditor(
    value: CustomerTaskAssignmentDto, recipients: List<RecipientDto>, fieldsOpen: Boolean,
    onToggleFields: () -> Unit, onChange: (CustomerTaskAssignmentDto) -> Unit,
    ownersLoading: Boolean = false, ownersError: String? = null, onRetryOwners: () -> Unit = {},
    assignedOwnerId: String? = null, assignedOwnerName: String? = null,
) {
    val c = PandoraTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space16)) {
        PandoraDivider()
        AssignmentSectionTitle("客户联系人")
        if (!assignedOwnerId.isNullOrBlank()) {
            val name = assignedOwnerName?.takeIf { it.isNotBlank() }
                ?: recipients.firstOrNull { it.id == assignedOwnerId }?.displayName?.takeIf { it.isNotBlank() }
                ?: "联系人姓名暂不可用"
            TaskRecipientChip(name, fixed = true, onRemove = {})
        } else CustomerOwnerGroups(value, recipients, ownersLoading, ownersError, onRetryOwners, onChange)
        if (assignedOwnerId.isNullOrBlank() && !ownersLoading && ownersError == null && value.ownerUserId.isNotBlank() && recipients.none { it.id == value.ownerUserId }) {
            Text("原联系人已不在可分配员工中，请重新选择。", style = PandoraTypography.bodyMedium, color = c.error)
        }
        AssignmentSectionTitle("服务说明")
        PandoraTextField(value.serviceInstruction.orEmpty(), { onChange(value.copy(serviceInstruction = it)) },
            Modifier.fillMaxWidth().semantics { contentDescription = "服务说明" }, minLines = 2)
        PandoraDivider()
        AssignmentSectionTitle("员工可见信息")
        CrmAction("选择可见信息（已选 ${value.visibleFields.size} 项）", onToggleFields, Modifier.fillMaxWidth(),
            if (fieldsOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore)
        if (fieldsOpen) {
            customerGrantSections.forEach { (title, options) ->
                Text(title, style = PandoraTypography.labelLarge, color = c.textPrimary)
                Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
                    options.forEach { (field, label) ->
                        CrmSelectionRow(label, field in value.visibleFields, radio = false) {
                            onChange(value.copy(visibleFields = if (field in value.visibleFields) value.visibleFields - field else (value.visibleFields + field).distinct()))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerOwnerGroups(value: CustomerTaskAssignmentDto, recipients: List<RecipientDto>,
    loading: Boolean, error: String?, onRetry: () -> Unit, onChange: (CustomerTaskAssignmentDto) -> Unit) {
    val c = PandoraTheme.colors
    val groups = remember(recipients) { recipientOrganizationTree(recipients, sortMembersByRole = true) }
    var collapsed by remember(value.customerId, groups) { mutableStateOf(groups.flatMap { it.groupKeys }.toSet()) }
    when {
        loading -> CircularProgressIndicator(color = c.primary)
        error != null -> CrmStatePanel(error, onRetry = onRetry)
        recipients.isEmpty() -> Text("暂无可分配员工", style = PandoraTypography.bodyMedium, color = c.textPrimary)
        else -> Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()).selectableGroup()) {
            groups.forEach { group ->
                RecipientGroupRows(group, collapsed, setOf(value.ownerUserId),
                    onToggleGroup = { key -> collapsed = if (key in collapsed) collapsed - key else collapsed + key },
                    onTogglePerson = { employee -> onChange(value.copy(ownerUserId = employee.id)) }, singleSelection = true)
            }
        }
    }
}

@Composable
private fun AssignmentSectionTitle(title: String) {
    Text(title, style = PandoraTypography.labelLarge, color = PandoraTheme.colors.textPrimary)
}

@Composable
internal fun CustomerAssignmentSearch(keyword: String, onKeyword: (String) -> Unit, onSearch: () -> Unit) {
    val c = PandoraTheme.colors
    val cartoon = LocalAppTheme.current.art != null
    PandoraTextField(keyword, onKeyword, Modifier.fillMaxWidth(), singleLine = true,
        placeholder = { Text("搜索客户", style = PandoraTypography.bodyMedium, color = c.textTertiary) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        trailingIcon = {
            OutlinedIconButton(onSearch, Modifier.padding(end = PandoraSpacing.space4).size(PandoraDimensions.touchTarget),
                shape = PandoraShapes.small,
                border = BorderStroke(if (cartoon) PandoraDimensions.focusWidth else PandoraDimensions.borderWidth,
                    if (cartoon) c.cardBorder else c.inputBorder),
                colors = IconButtonDefaults.outlinedIconButtonColors(containerColor = c.panelSurface, contentColor = c.primary)) {
                Icon(Icons.Default.Search, contentDescription = "搜索客户", Modifier.size(PandoraDimensions.icon))
            }
        })
}

internal val customerGrantSections = listOf(
    "联系资料" to customerGrantOptions.filter { it.first in setOf("customerType", "source", "contactName", "phone", "email") },
    "会员信息" to customerGrantOptions.filter { it.first.startsWith("membership") || it.first=="isMember" },
    "业务记录" to customerGrantOptions.filter { it.first.startsWith("records:") },
    "商城与物流" to customerGrantOptions.filter { it.first.startsWith("mall:") },
)
