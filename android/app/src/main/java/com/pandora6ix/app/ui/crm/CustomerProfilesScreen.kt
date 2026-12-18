package com.pandora6ix.app.ui.crm

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pandora6ix.app.data.*
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.*

@Composable
fun CustomerProfilesScreen(repository: CustomerRepository, onBack: () -> Unit, initialCustomerId: String? = null,
    taskRepo: TaskRepository? = null, businessTimezone: String? = null) {
    var selected by rememberSaveable { mutableStateOf(initialCustomerId) }
    var ownership by rememberSaveable { mutableStateOf("") }
    var keyword by rememberSaveable { mutableStateOf("") }
    val search = mentionSearchKeyword(keyword)
    var revision by remember { mutableIntStateOf(0) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var backCursors by remember { mutableStateOf<List<String?>>(emptyList()) }
    var caps by remember { mutableStateOf<CustomerCapabilities?>(null) }
    var page by remember { mutableStateOf<CustomerPage?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var allocationTarget by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(repository) { while (true) { delay(30_000); revision++ } }
    LaunchedEffect(page) {
        val next=page?.items?.mapNotNull { item->item.ownerExpiresAt?.let { time->
            runCatching {java.time.OffsetDateTime.parse(time).toInstant().toEpochMilli()}.getOrNull()
        } }?.minOrNull() ?: return@LaunchedEffect
        delay((next-System.currentTimeMillis()).coerceAtLeast(0))
        page=null;revision++
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) revision++ }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(repository, ownership, cursor, search, revision) {
        page = null; error = null
        try {
            if (!search.isNullOrEmpty() && cursor == null) delay(250)
            val capabilities = repository.capabilities()
            caps = capabilities
            val scopes = customerScopes(capabilities)
            // 员工账号无范围 tab：ownership 留空，后端按 mine 返回其跟进的客户。
            if (scopes.isNotEmpty() && scopes.none { it.first == ownership }) {
                ownership = scopes.first().first; cursor = null; backCursors = emptyList()
            } else page = repository.list(ownership, cursor, search.orEmpty())
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = (failure as? ApiException)?.friendlyMessage() ?: "加载客户失败，请重试" }
    }
    val goBack = { if (selected != null && initialCustomerId == null) selected = null else onBack() }
    BackHandler(onBack = goBack)
    val id = selected
    val contactTarget = allocationTarget
    if (contactTarget != null && taskRepo != null) {
        key(contactTarget) {
            CustomerContactRoute(repository,taskRepo,contactTarget,businessTimezone,
                {allocationTarget=null},{allocationTarget=null;revision++})
        }
        return
    }
    if (creating) {
        CustomerCreateScreen(repository, onBack = { creating = false }, onSaved = { creating = false; selected = it; revision++ })
        return
    }
    if (id != null) {
        key(id) { CustomerDetails(repository, id, goBack, { revision++ }, taskRepo, businessTimezone,revision) }
        return
    }
    CustomerDirectoryContent(
        CustomerDirectoryUiState(caps, ownership, keyword, page, error, backCursors.size + 1),
        onBack = onBack,
        onScope = { ownership=it; cursor=null; backCursors=emptyList() },
        onKeyword = {
            if (mentionSearchKeyword(it) != search) {
                page = null
                error = null
                cursor = null
                backCursors = emptyList()
            }
            keyword = it
        },
        onRetry = { cursor=null; backCursors=emptyList(); revision++ },
        onCustomer = { selected=it },
        onPrevious = { if(backCursors.isNotEmpty()) { cursor=backCursors.last(); backCursors=backCursors.dropLast(1) } },
        onNext = { page?.nextCursor?.let { next -> backCursors=backCursors+listOf(cursor); cursor=next } },
        onCreate = if (caps?.canAssignCustomer == true) ({ creating = true }) else null,
        onAllocate = if (caps?.canAssignCustomer == true && taskRepo!=null) ({ allocationTarget=it }) else null,
    )
}

@Composable
private fun CustomerDetails(repository: CustomerRepository, id: String, onBack: () -> Unit, onRetry: () -> Unit,
    taskRepo: TaskRepository?, businessTimezone: String?,revision:Int) {
    var profile by remember { mutableStateOf<CustomerProfile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var section by rememberSaveable { mutableStateOf("profile") }
    var cursor by remember { mutableStateOf<String?>(null) }
    var records by remember { mutableStateOf<CustomerRecordPage?>(null) }
    var back by remember { mutableStateOf<List<String?>>(emptyList()) }
    var full by remember { mutableStateOf(false) }
    var canAssign by remember { mutableStateOf(false) }
    var allocating by rememberSaveable { mutableStateOf(false) }
    var timelineType by rememberSaveable { mutableStateOf("") }
    var event by remember { mutableStateOf<Pair<String, String>?>(null) }
    var creatingRecord by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(repository, id, section, cursor, revision, allocating, timelineType) {
        if(allocating)return@LaunchedEffect
        profile=null; records=null; error=null
        try {
            val capabilities=repository.capabilities()
            full=capabilities.canViewAll
            canAssign=capabilities.canAssignCustomer
            val current=repository.profile(id)
            if (section == "profile" && timelineTypes(current, full).none { it.first == timelineType }) {
                timelineType = ""
                cursor = null
                back = emptyList()
                return@LaunchedEffect
            }
            profile=current
            records = when (section) {
                "profile" -> repository.timeline(id, timelineType, cursor)
                "orders" -> null
                else -> repository.records(id, section, cursor)
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { profile=null; records=null; event=null; error=(failure as? ApiException)?.friendlyMessage() ?: "加载失败，请重试" }
    }
    LaunchedEffect(profile?.ownerExpiresAt) {
        val expires=profile?.ownerExpiresAt ?: return@LaunchedEffect
        val until=runCatching {java.time.OffsetDateTime.parse(expires).toInstant().toEpochMilli()-System.currentTimeMillis()}.getOrNull() ?: return@LaunchedEffect
        delay(until.coerceAtLeast(0))
        if(!full) {profile=null;records=null;event=null;error="联系人有效期已结束"}
        onRetry()
    }
    val loaded=profile
    if (allocating && loaded != null && taskRepo != null && canAssign) {
        CustomerContactScreen(repository,taskRepo,loaded,businessTimezone,{ allocating=false },{ allocating=false;onRetry() })
        return
    }
    CustomerDetailContent(
        CustomerDetailUiState(profile,error,section,records,full,back.size+1),
        onBack,onRetry,
        onSection={section=it;cursor=null;back=emptyList()},
        onPrevious={cursor=back.last();back=back.dropLast(1)},
        onNext={back=back+listOf(cursor);cursor=records?.nextCursor},
        onAllocate=if(canAssign && taskRepo!=null && profile!=null) ({allocating=true}) else null,
        timelineType = timelineType,
        onTimelineType = { if (it != timelineType) { timelineType = it; cursor = null; back = emptyList() } },
        onEvent = { type, recordId -> event = type to recordId },
        onCreateRecord = if (!full && id.isNotBlank()) ({ creatingRecord = it }) else null,
    )
    event?.let { (type, recordId) ->
        CustomerTimelineDetail(repository, id, type, recordId) { event = null }
    }
    creatingRecord?.let { kind ->
        CustomerRecordCreateDialog(repository, id, kind, businessTimezone, { creatingRecord = null }) {
            creatingRecord = null; onRetry()
        }
    }
}

internal data class CustomerDetailUiState(
    val profile:CustomerProfile?,val error:String?,val section:String,val records:CustomerRecordPage?,
    val fullAccess:Boolean,val pageIndex:Int,
)

@Composable
internal fun CustomerDetailContent(state:CustomerDetailUiState,onBack:()->Unit,onRetry:()->Unit,
    onSection:(String)->Unit,onPrevious:()->Unit,onNext:()->Unit,
    timelineType: String = "", onTimelineType: (String) -> Unit = {}, onEvent: ((String, String) -> Unit)? = null,
    onAllocate:(()->Unit)?=null, onCreateRecord: ((String) -> Unit)? = null) {
    val sectionScroll = rememberScrollState()
    Column(Modifier.fillMaxSize().background(PandoraTheme.colors.appBackground)) {
        // 右上角不再提供“分配联系人”，分配统一从列表卡片“联系人：XXX”进入。
        PandoraTopBar("客户", onBack = onBack)
        val failure=state.error
        if(failure!=null) {
            Box(Modifier.padding(PandoraSpacing.space16)) { CrmStatePanel(failure,onRetry=onRetry) }
        } else {
            val current=state.profile
            if(current==null) Box(Modifier.padding(PandoraSpacing.space16)) { CrmStatePanel("正在加载客户资料…",loading=true) }
            else CustomerDetailLoaded(state,current,onSection,onPrevious,onNext,timelineType,onTimelineType,onEvent,
                sectionScroll,onCreateRecord)
        }
    }
}

@Composable
private fun ColumnScope.CustomerDetailLoaded(state:CustomerDetailUiState,current:CustomerProfile,
    onSection:(String)->Unit,onPrevious:()->Unit,onNext:()->Unit,
    timelineType: String, onTimelineType: (String) -> Unit, onEvent: ((String, String) -> Unit)?,
    sectionScroll: ScrollState, onCreateRecord: ((String) -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(sectionScroll)
            .padding(horizontal = PandoraSpacing.space16, vertical = PandoraSpacing.space4),
        horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
    ) {
        customerDetailSections(current,state.fullAccess).forEach { (key,label)->
            CrmChoice(label, state.section == key, { onSection(key) }, compact = true)
        }
    }
    LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(PandoraSpacing.space16),
        verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
        item { CustomerProfileHeader(current) }
        when(state.section) {
            "profile" -> {
                item { CustomerProfileFields(current) }
                item { CrmTimelineFilterSelector(timelineTypes(current, state.fullAccess), timelineType, onTimelineType) }
                customerRecordItems(state.records, "timeline", state.pageIndex, onSection, onPrevious, onNext, onEvent)
            }
            "orders"->customerOrderItems(current)
            // 保留 timeline 分区渲染以兼容既有设备测试；时间轴 tab 已从分区列表移除。
            "timeline" -> {
                item { CrmTimelineFilterSelector(timelineTypes(current, state.fullAccess), timelineType, onTimelineType) }
                customerRecordItems(state.records, "timeline", state.pageIndex, onSection, onPrevious, onNext, onEvent)
            }
            else -> {
                if (onCreateRecord != null && (state.section == "followups" || state.section == "activities")) {
                    item {
                        CrmAction(if (state.section == "followups") "新增跟进记录" else "新增活动记录",
                            { onCreateRecord(state.section) }, Modifier.fillMaxWidth(), primary = true)
                    }
                }
                customerRecordItems(state.records,state.section,state.pageIndex,onSection,onPrevious,onNext,onEvent)
            }
        }
    }
}

private fun customerDetailSections(profile:CustomerProfile,full:Boolean):List<Pair<String,String>> = buildList {
    add("profile" to "客户资料")
    if(profile.details.containsKey("mallRecords")) add("orders" to "订单消费")
    for(section in listOf("followups" to "跟进记录","activities" to "活动记录")) {
        if(full || "records:"+section.first in profile.visibleFields) add(section)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.customerOrderItems(profile:CustomerProfile) {
    val orders=(profile.details["mallRecords"] as? JsonArray).orEmpty()
    if(orders.isEmpty()) item { CrmStatePanel("暂无订单记录") }
    itemsIndexed(orders) { index,order->
        PandoraPanel(Modifier.fillMaxWidth(),tone=PandoraPanelTone.White) {
            Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
                CrmSectionTitle("商城订单 ${index+1}")
                val fields=order as? JsonObject
                fields?.forEach { (key,value)->CustomerValue(key,value) }
            }
        }
    }
}

private val timelineLabels = mapOf(
    "" to "全部", "FOLLOWUP" to "跟进", "ACTIVITY" to "活动", "SERVICE" to "权益使用", "ORDER" to "订单",
)

private fun timelineTypes(profile: CustomerProfile, full: Boolean): List<Pair<String, String>> {
    val grants = mapOf(
        "FOLLOWUP" to "records:followups", "ACTIVITY" to "records:activities",
        "SERVICE" to "records:entitlements", "ORDER" to "mall:下单时间",
    )
    return timelineLabels.filterKeys { key -> key != "SERVICE" && (key.isEmpty() || full || grants[key] in profile.visibleFields) }.toList()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CrmTimelineFilterSelector(types: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    if (types.size <= 1) return
    var expanded by remember { mutableStateOf(false) }
    val current = types.firstOrNull { it.first == selected }?.second ?: types.first().second
    Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
        CrmAction(
            "筛选：$current",
            { expanded = !expanded },
            icon = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
        )
        if (expanded) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
                verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
            ) {
                types.forEach { (type, label) ->
                    CrmChoice(label, type == selected, { onSelect(type); expanded = false }, compact = true)
                }
            }
        }
    }
}

@Composable
private fun CustomerTimelineCard(record: JsonObject, onEvent: ((String, String) -> Unit)?) {
    val type = (record["type"] as? JsonPrimitive)?.contentOrNull
    val recordId = (record["recordId"] as? JsonPrimitive)?.contentOrNull
    PandoraPanel(Modifier.fillMaxWidth(), tone = PandoraPanelTone.White) {
        Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            CrmSectionTitle(timelineLabels[type] ?: "客户记录")
            listOf("title", "occurredAt", "executorName", "note").forEach { key ->
                record[key]?.let { CustomerValue(customerLabels.getValue(key), it) }
            }
            if (type != null && recordId != null && onEvent != null && type in timelineLabels && type.isNotEmpty()) {
                CrmAction("查看原记录", { onEvent(type, recordId) })
            }
        }
    }
}

@Composable
private fun CustomerTimelineDetail(
    repository: CustomerRepository, customerId: String, type: String, recordId: String, onClose: () -> Unit,
) {
    var record by remember { mutableStateOf<JsonObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(repository, customerId, type, recordId, retry) {
        record = null
        error = null
        try {
            record = repository.serviceRecord(customerId, type, recordId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = (failure as? ApiException)?.friendlyMessage() ?: "加载原记录失败，请重试"
        }
    }
    Dialog(onDismissRequest = onClose) {
        PandoraPanel(Modifier.fillMaxWidth(), tone = PandoraPanelTone.White) {
            LazyColumn(
                Modifier.heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12),
            ) {
                item { CrmSectionTitle("${timelineLabels[type]}详情") }
                val failure = error
                val current = record
                when {
                    failure != null -> item { CrmStatePanel(failure, onRetry = { retry++ }) }
                    current == null -> item { CrmStatePanel("正在加载原记录…", loading = true) }
                    else -> {
                        val fields = (current["orderRecord"] as? JsonObject) ?: current
                        val visible = fields.entries.filter { (key, value) ->
                            value != JsonNull && (type == "ORDER" || key in customerLabels)
                        }
                        if (visible.isEmpty()) item { CrmStatePanel("暂无可查看的记录内容") }
                        items(visible) { (key, value) -> CustomerValue(customerLabels[key] ?: key, value) }
                    }
                }
                item { CrmAction("返回时间轴", onClose, Modifier.fillMaxWidth()) }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.customerRecordItems(page:CustomerRecordPage?,section:String,
    pageIndex:Int,onSection:(String)->Unit,onPrevious:()->Unit,onNext:()->Unit,onEvent: ((String, String) -> Unit)?) {
    if(page==null) { item { CrmStatePanel("正在加载记录…",loading=true) }; return }
    if(page.items.isEmpty()) item { CrmStatePanel("暂无记录") }
    items(page.items) { record ->
        if (section == "timeline") CustomerTimelineCard(record, onEvent)
        else CustomerRecordCard(record, section == "entitlements", onSection)
    }
    if(page.items.isNotEmpty() || pageIndex>1) item {
        CrmPagination(pageIndex,pageIndex>1,page.nextCursor!=null,onPrevious,onNext)
    }
}

@Composable
private fun CustomerRecordCard(record:JsonObject,showUses:Boolean,onSection:(String)->Unit) {
    PandoraPanel(Modifier.fillMaxWidth(),tone=PandoraPanelTone.White) {
        Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
            record.forEach { (key,value)->
                val label=customerLabels[key]
                if(label!=null) CustomerValue(label,value)
            }
            val entitlement=(record["id"] as? JsonPrimitive)?.contentOrNull
            if(showUses && entitlement!=null) CrmAction("查看使用记录",{onSection("entitlements/$entitlement/uses")},Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun CustomerProfileFields(profile: CustomerProfile) {
    val basic=buildMap<String,JsonElement> {
        profile.customerType?.let { put("customerType",JsonPrimitive(it)) }
        profile.source?.let { put("source",JsonPrimitive(it)) }
        profile.details.filterKeys { it!="mallRecords" && it!="isMember" && !it.startsWith("membership") }.forEach { (key,value)->put(key,value) }
    }
    val membership=profile.details.filterKeys { it=="isMember" || profile.details["isMember"]?.jsonPrimitive?.booleanOrNull!=false && it in setOf("membershipNumber","membershipExpiresOn") }
    Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
        listOf("基本资料" to basic,"会员信息" to membership).forEach { (title,fields)->
            // 只保留可显示的字段，避免空字段留下多余的横线。
            val visibleFields=fields.entries.filter { (_,value)->
                value!=JsonNull && (value as? JsonPrimitive)?.contentOrNull?.isNotBlank()==true
            }
            if(visibleFields.isNotEmpty()) PandoraPanel(Modifier.fillMaxWidth(),tone=PandoraPanelTone.White) {
                Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
                    CrmSectionTitle(title)
                    visibleFields.forEachIndexed { index, (key,value)->
                        if(index>0) PandoraDivider()
                        CustomerValue(customerLabels[key] ?: key,value)
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerValue(label: String, value: JsonElement) {
    if(value==JsonNull) return
    val raw=(value as? JsonPrimitive)?.contentOrNull ?: return
    if(label=="是否启用") { Text(if(raw=="true") "状态：可使用" else "状态：已停用",style=PandoraTypography.bodyMedium);return }
    val display=if(label=="是否为会员") { if(raw=="true") "是" else "否" } else if(label in dateTimeLabels) beijingDateTimeLabel(raw) else mapOf("PERSONAL" to "个人","ENTERPRISE" to "企业","MALL" to "线上商城","TICKETING" to "票务","OFFLINE" to "线下活动","OTHER" to "其他","ACTIVE" to "有效","EXPIRED" to "已过期","SUSPENDED" to "已暂停","PHONE" to "电话","WECHAT" to "微信","IN_PERSON" to "当面沟通","EMAIL" to "邮件","VISIT" to "参访","SALON" to "沙龙","SERVICE" to "服务","BENEFIT" to "会员权益","COMPLETED" to "已完成","CANCELLED" to "已取消")[raw] ?: raw
    Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space4)) {
        Text(label,style=PandoraTypography.caption,color=PandoraTheme.colors.textSecondary)
        Text(display.ifBlank { "未填写" },style=PandoraTypography.bodyLarge,color=PandoraTheme.colors.textPrimary)
    }
}

private val dateTimeLabels = setOf("发生时间", "录入时间", "下次联系")

internal fun beijingDateTimeLabel(raw: String): String = runCatching {
    java.time.OffsetDateTime.parse(raw.trim().replace(' ', 'T'))
        .atZoneSameInstant(java.time.ZoneId.of("Asia/Shanghai"))
        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
}.getOrDefault(raw)

private val customerLabels=mapOf("contactName" to "联系人","phone" to "联系电话","email" to "邮箱","membershipNumber" to "会员编号","isMember" to "是否为会员","membershipExpiresOn" to "会员到期日","customerType" to "客户类型","source" to "来源","occurredAt" to "发生时间","occurredOn" to "发生日期","createdAt" to "录入时间","executorName" to "执行人员","recorderName" to "录入人员","method" to "跟进方式","content" to "跟进内容","feedback" to "客户反馈","outcome" to "处理结果","nextContactAt" to "下次联系","activityType" to "活动类型","title" to "名称","note" to "说明","kind" to "类别","status" to "状态","result" to "服务结果","enabled" to "是否启用")
