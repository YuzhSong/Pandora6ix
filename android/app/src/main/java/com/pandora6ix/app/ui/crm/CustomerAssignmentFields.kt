package com.pandora6ix.app.ui.crm

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.pandora6ix.app.data.*
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerAssignmentFields(repository: CustomerRepository, recipients: List<Pair<String,String>>,
    value: CustomerTaskAssignmentDto?, onChange: (CustomerTaskAssignmentDto?) -> Unit) {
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
        try { profile = repository.profile(id) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = (failure as? ApiException)?.friendlyMessage() ?: "加载客户失败" }
    }
    val current = profile
    if (open && value != null && current != null) LaunchedEffect(current.id, current.version) {
        if (value.expectedCustomerVersion != current.version || value.ownerUserId.isEmpty()) {
            onChange(value.copy(expectedCustomerVersion = current.version,
                ownerUserId = value.ownerUserId.ifEmpty { current.ownerUserId?.takeIf { id -> recipients.any { it.first == id } } ?: "" },
                visibleFields = if (value.ownerUserId.isEmpty()) current.visibleFields else value.visibleFields,
                serviceInstruction = value.serviceInstruction ?: current.serviceInstruction))
        }
    }
    CustomerAssignmentPanel(
        AssignmentPresentation(open,picker,keyword,page,current,error,value,fieldsOpen,recipients),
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
        ),
    )
}

private data class AssignmentPresentation(
    val open:Boolean,val picker:Boolean,val keyword:String,val page:CustomerPage?,
    val profile:CustomerProfile?,val error:String?,val value:CustomerTaskAssignmentDto?,
    val fieldsOpen:Boolean,val recipients:List<Pair<String,String>>,
)
private data class AssignmentActions(
    val toggleOpen:()->Unit,val togglePicker:()->Unit,val refresh:()->Unit,val remove:()->Unit,
    val keyword:(String)->Unit,val search:()->Unit,val firstPage:(()->Unit)?,val nextPage:(()->Unit)?,
    val select:(CustomerSummary)->Unit,val toggleFields:()->Unit,val change:(CustomerTaskAssignmentDto)->Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerAssignmentPanel(state:AssignmentPresentation,actions:AssignmentActions) {
    PandoraPanel(Modifier.fillMaxWidth(),tone=PandoraPanelTone.White) {
        Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
            CrmSectionTitle("客户分配")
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
    Text("客户只有一名负责人，其他任务接收人不会自动获得客户资料。",style=PandoraTypography.caption,color=PandoraTheme.colors.textSecondary)
    CrmAction(profile?.name ?: "选择客户",actions.togglePicker,Modifier.fillMaxWidth(),Icons.Default.ContactPage,primary=value==null)
    if(value!=null) FlowRow(horizontalArrangement=Arrangement.spacedBy(PandoraSpacing.space8),verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
        CrmAction("刷新客户资料",actions.refresh,icon=Icons.Default.Refresh)
        CrmAction("移除客户",actions.remove,icon=Icons.Default.Close,destructive=true)
    }
    if(state.picker) CustomerAssignmentPicker(state,actions)
    if(value!=null && profile!=null) CustomerAssignmentEditor(value,state.recipients,state.fieldsOpen,actions.toggleFields,actions.change)
    else if(value!=null && state.error==null) CrmStatePanel("正在加载客户资料…",loading=true)
    val failure=state.error
    if(failure!=null) CrmStatePanel(failure,onRetry=actions.refresh)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerAssignmentPicker(state:AssignmentPresentation,actions:AssignmentActions) {
    PandoraDivider()
    PandoraTextField(state.keyword,actions.keyword,Modifier.fillMaxWidth(),label={Text("客户名称")},singleLine=true)
    CrmAction("搜索客户",actions.search,Modifier.fillMaxWidth(),Icons.Default.Search,primary=true)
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
    value: CustomerTaskAssignmentDto, recipients: List<Pair<String,String>>, fieldsOpen: Boolean,
    onToggleFields: () -> Unit, onChange: (CustomerTaskAssignmentDto) -> Unit,
) {
    val c = PandoraTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space16)) {
        PandoraDivider()
        CrmSectionTitle("客户负责人")
        Text("从本次任务接收人中选择一位", style = PandoraTypography.caption, color = c.textSecondary)
        if (recipients.isEmpty()) Text("请先选择任务接收人", style = PandoraTypography.bodyMedium, color = c.textSecondary)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            recipients.forEach { (id, name) ->
                CrmSelectionRow(name, value.ownerUserId == id, radio = true, onClick = { onChange(value.copy(ownerUserId = id)) })
            }
        }
        if (value.ownerUserId.isNotBlank() && recipients.none { it.first == value.ownerUserId }) {
            Text("原负责人已不在接收人中，请重新选择。", style = PandoraTypography.bodyMedium, color = c.error)
        }
        PandoraTextField(value.serviceInstruction.orEmpty(), { onChange(value.copy(serviceInstruction = it)) },
            Modifier.fillMaxWidth(), label = { Text("服务说明") }, minLines = 2)
        PandoraDivider()
        CrmSectionTitle("员工可见信息")
        CrmAction("选择可见信息（已选 ${value.visibleFields.size} 项）", onToggleFields, Modifier.fillMaxWidth(),
            if (fieldsOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore)
        if (fieldsOpen) {
            customerGrantSections.forEach { (title, options) ->
                Text(title, style = PandoraTypography.labelLarge, color = c.textSecondary)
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

private val customerGrantSections = listOf(
    "联系资料" to customerGrantOptions.filter { it.first in setOf("customerType", "source", "contactName", "phone", "email") },
    "会员信息" to customerGrantOptions.filter { it.first.startsWith("membership") },
    "业务记录" to customerGrantOptions.filter { it.first.startsWith("records:") },
    "商城与物流" to customerGrantOptions.filter { it.first.startsWith("mall:") },
)
