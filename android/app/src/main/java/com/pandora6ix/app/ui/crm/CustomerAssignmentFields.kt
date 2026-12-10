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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerAssignmentFields(repository: CustomerRepository, loadOwners: suspend () -> List<RecipientDto>,
    value: CustomerTaskAssignmentDto?, onChange: (CustomerTaskAssignmentDto?) -> Unit,
    onOwnerResolved: (String, String) -> Unit = { _, _ -> },
) {
    var open by remember { mutableStateOf(value != null) }
    var picker by remember { mutableStateOf(false) }
    var keyword by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var cursor by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf<CustomerPage?>(null) }
    var profile by remember { mutableStateOf<CustomerProfile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var fieldsOpen by remember { mutableStateOf(false) }
    var owners by remember { mutableStateOf<List<RecipientDto>>(emptyList()) }
    var ownersLoading by remember { mutableStateOf(false) }
    var ownersError by remember { mutableStateOf<String?>(null) }
    var ownersRevision by remember { mutableIntStateOf(0) }
    val currentLoadOwners by rememberUpdatedState(loadOwners)
    val currentOnOwnerResolved by rememberUpdatedState(onOwnerResolved)
    LaunchedEffect(open, ownersRevision) {
        if (!open) return@LaunchedEffect
        ownersLoading = true; ownersError = null
        try { owners = currentLoadOwners() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { ownersError = (failure as? ApiException)?.friendlyMessage() ?: "加载员工失败" }
        finally { ownersLoading = false }
    }
    LaunchedEffect(picker, search, cursor, revision) {
        if (!picker) return@LaunchedEffect
        page = null; error = null
        try { page = repository.list("all", cursor, search) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = (failure as? ApiException)?.friendlyMessage() ?: "加载客户失败" }
    }
    LaunchedEffect(value?.customerId, revision) {
        profile = null
        val id = value?.customerId ?: return@LaunchedEffect
        try {
            val loaded = repository.profile(id)
            if (!loaded.ownerUserId.isNullOrBlank() && !loaded.ownerName.isNullOrBlank()) {
                currentOnOwnerResolved(loaded.ownerUserId, loaded.ownerName)
            }
            profile = loaded
        }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = (failure as? ApiException)?.friendlyMessage() ?: "加载客户失败" }
    }
    val current = profile
    if (open && value != null && current != null) LaunchedEffect(current.id, current.version) {
        val hydrated = hydrateCustomerAssignment(value, current)
        if (hydrated != value) onChange(hydrated)
    }
    CustomerAssignmentPanel(
        AssignmentPresentation(open,picker,keyword,page,current,error,value,fieldsOpen,owners,ownersLoading,ownersError),
        AssignmentActions(
            toggleOpen={open=!open},
            togglePicker={picker=!picker;cursor=null;revision++},
            refresh={error=null;revision++},
            remove={onChange(null);profile=null},
            keyword={keyword=it},
            search={search=keyword.trim();cursor=null;revision++},
            firstPage=if(cursor!=null) ({cursor=null}) else null,
            nextPage=if(page?.nextCursor!=null) ({cursor=page?.nextCursor}) else null,
            select={customer->profile=null;picker=false;onChange(CustomerTaskAssignmentDto(customer.id,-1,"",emptyList()))},
            toggleFields={fieldsOpen=!fieldsOpen},
            change={onChange(it)},
            retryOwners={ownersRevision++},
        ),
    )
}

private data class AssignmentPresentation(
    val open:Boolean,val picker:Boolean,val keyword:String,val page:CustomerPage?,
    val profile:CustomerProfile?,val error:String?,val value:CustomerTaskAssignmentDto?,
    val fieldsOpen:Boolean,val recipients:List<RecipientDto>,
    val ownersLoading:Boolean,val ownersError:String?,
)
private data class AssignmentActions(
    val toggleOpen:()->Unit,val togglePicker:()->Unit,val refresh:()->Unit,val remove:()->Unit,
    val keyword:(String)->Unit,val search:()->Unit,val firstPage:(()->Unit)?,val nextPage:(()->Unit)?,
    val select:(CustomerSummary)->Unit,val toggleFields:()->Unit,val change:(CustomerTaskAssignmentDto)->Unit,
    val retryOwners:()->Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerAssignmentPanel(state:AssignmentPresentation,actions:AssignmentActions) {
    PandoraPanel(Modifier.fillMaxWidth(),tone=PandoraPanelTone.White) {
        Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
            AssignmentSectionTitle("客户分配")
            CrmAction(if(state.open) "收起客户分配" else "分配客户（可选）",actions.toggleOpen,
                Modifier.fillMaxWidth(),if(state.open) Icons.Default.ExpandLess else Icons.Default.PersonAdd)
            if(state.open) CustomerAssignmentBody(state,actions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerAssignmentBody(state:AssignmentPresentation,actions:AssignmentActions) {
    val value=state.value
    val profile=state.profile
    CrmAction(profile?.name ?: "选择客户",actions.togglePicker,Modifier.fillMaxWidth(),Icons.Default.ContactPage,primary=value==null)
    if(value!=null) FlowRow(horizontalArrangement=Arrangement.spacedBy(PandoraSpacing.space8),verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
        CrmAction("刷新客户资料",actions.refresh,icon=Icons.Default.Refresh)
        CrmAction("移除客户",actions.remove,icon=Icons.Default.Close,destructive=true)
    }
    if(state.picker) CustomerAssignmentPicker(state,actions)
    if(value!=null && profile!=null) CustomerAssignmentEditor(value,state.recipients,state.fieldsOpen,actions.toggleFields,actions.change,
        state.ownersLoading,state.ownersError,actions.retryOwners, profile.ownerUserId,profile.ownerName)
    else if(value!=null && state.error==null) CrmStatePanel("正在加载客户资料…",loading=true)
    val failure=state.error
    if(failure!=null) CrmStatePanel(failure,onRetry=actions.refresh)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerAssignmentPicker(state:AssignmentPresentation,actions:AssignmentActions) {
    PandoraDivider()
    CustomerAssignmentSearch(state.keyword,actions.keyword,actions.search)
    val page=state.page
    if(page==null) {
        if(state.error==null) CrmStatePanel("正在查找客户…",loading=true)
    } else if(page.items.isEmpty()) Text("没有匹配的客户",color=PandoraTheme.colors.textSecondary)
    else page.items.forEach { customer->CustomerSummaryCard(customer,{actions.select(customer)}) }
    FlowRow(horizontalArrangement=Arrangement.spacedBy(PandoraSpacing.space8),verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
        val first=actions.firstPage
        val next=actions.nextPage
        if(first!=null) CrmAction("返回第一页",first)
        if(next!=null) CrmAction("下一页",next)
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
        AssignmentSectionTitle("客户负责人")
        if (!assignedOwnerId.isNullOrBlank()) {
            val name = assignedOwnerName?.takeIf { it.isNotBlank() }
                ?: recipients.firstOrNull { it.id == assignedOwnerId }?.displayName?.takeIf { it.isNotBlank() }
                ?: "负责人姓名暂不可用"
            TaskRecipientChip(name, fixed = true, onRemove = {})
        } else CustomerOwnerGroups(value, recipients, ownersLoading, ownersError, onRetryOwners, onChange)
        if (assignedOwnerId.isNullOrBlank() && !ownersLoading && ownersError == null && value.ownerUserId.isNotBlank() && recipients.none { it.id == value.ownerUserId }) {
            Text("原负责人已不在可分配员工中，请重新选择。", style = PandoraTypography.bodyMedium, color = c.error)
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
                Text(title, style = PandoraTypography.caption, color = c.textSecondary)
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

private val customerGrantSections = listOf(
    "联系资料" to customerGrantOptions.filter { it.first in setOf("customerType", "source", "contactName", "phone", "email") },
    "会员信息" to customerGrantOptions.filter { it.first.startsWith("membership") },
    "业务记录" to customerGrantOptions.filter { it.first.startsWith("records:") },
    "商城与物流" to customerGrantOptions.filter { it.first.startsWith("mall:") },
)
