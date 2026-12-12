package com.pandora6ix.app.ui.crm

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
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
    var search by rememberSaveable { mutableStateOf("") }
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
        page = null; caps = null; error = null
        try {
            val capabilities = repository.capabilities()
            caps = capabilities
            val scopes = customerScopes(capabilities)
            if (scopes.none { it.first == ownership }) {
                ownership = scopes.first().first; cursor = null; backCursors = emptyList()
            } else page = repository.list(ownership, cursor, search)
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
        onKeyword = { keyword=it },
        onSearch = { search=keyword.trim(); cursor=null; backCursors=emptyList(); revision++ },
        onRefresh = { cursor=null; backCursors=emptyList(); revision++ },
        onCustomer = { selected=it },
        onPrevious = { cursor=backCursors.last(); backCursors=backCursors.dropLast(1) },
        onNext = { backCursors=backCursors+listOf(cursor); cursor=page?.nextCursor },
        onCreate = if (caps?.canAssignCustomer == true) ({ creating = true }) else null,
        onAllocate = if (caps?.canAssignCustomer == true && taskRepo!=null) ({ allocationTarget=it }) else null,
    )
}

@Composable
private fun CustomerDetails(repository: CustomerRepository, id: String, onBack: () -> Unit, onRefresh: () -> Unit,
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
    LaunchedEffect(repository, id, section, cursor, revision, allocating) {
        if(allocating)return@LaunchedEffect
        profile=null; records=null; error=null
        try {
            val capabilities=repository.capabilities()
            full=capabilities.canViewAll
            canAssign=capabilities.canAssignCustomer
            val current=repository.profile(id)
            profile=current
            if (section !in listOf("profile","orders")) records=repository.records(id,section,cursor)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { profile=null; records=null; error=(failure as? ApiException)?.friendlyMessage() ?: "加载失败，请重试" }
    }
    LaunchedEffect(profile?.ownerExpiresAt) {
        val expires=profile?.ownerExpiresAt ?: return@LaunchedEffect
        val until=runCatching {java.time.OffsetDateTime.parse(expires).toInstant().toEpochMilli()-System.currentTimeMillis()}.getOrNull() ?: return@LaunchedEffect
        delay(until.coerceAtLeast(0))
        if(!full) {profile=null;records=null;error="联系人有效期已结束"}
        onRefresh()
    }
    val loaded=profile
    if (allocating && loaded != null && taskRepo != null && canAssign) {
        CustomerContactScreen(repository,taskRepo,loaded,businessTimezone,{ allocating=false },{ allocating=false;onRefresh() })
        return
    }
    CustomerDetailContent(
        CustomerDetailUiState(profile,error,section,records,full,back.size+1),
        onBack,onRefresh,
        onSection={section=it;cursor=null;back=emptyList()},
        onPrevious={cursor=back.last();back=back.dropLast(1)},
        onNext={back=back+listOf(cursor);cursor=records?.nextCursor},
        onAllocate=if(canAssign && taskRepo!=null && profile!=null) ({allocating=true}) else null,
    )
}

internal data class CustomerDetailUiState(
    val profile:CustomerProfile?,val error:String?,val section:String,val records:CustomerRecordPage?,
    val fullAccess:Boolean,val pageIndex:Int,
)

@Composable
internal fun CustomerDetailContent(state:CustomerDetailUiState,onBack:()->Unit,onRefresh:()->Unit,
    onSection:(String)->Unit,onPrevious:()->Unit,onNext:()->Unit,onAllocate:(()->Unit)?=null) {
    Column(Modifier.fillMaxSize().background(PandoraTheme.colors.appBackground)) {
        PandoraTopBar("客户",onBack=onBack)
        if(onAllocate!=null) Box(Modifier.padding(horizontal=PandoraSpacing.space16)) { CrmAction("分配联系人",onAllocate,Modifier.fillMaxWidth()) }
        val failure=state.error
        if(failure!=null) {
            Box(Modifier.padding(PandoraSpacing.space16)) { CrmStatePanel(failure,onRetry=onRefresh) }
        } else {
            val current=state.profile
            if(current==null) Box(Modifier.padding(PandoraSpacing.space16)) { CrmStatePanel("正在加载客户资料…",loading=true) }
            else CustomerDetailLoaded(state,current,onSection,onPrevious,onNext)
        }
    }
}

@Composable
private fun ColumnScope.CustomerDetailLoaded(state:CustomerDetailUiState,current:CustomerProfile,
    onSection:(String)->Unit,onPrevious:()->Unit,onNext:()->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=PandoraSpacing.space16),
        horizontalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
        customerDetailSections(current,state.fullAccess).forEach { (key,label)->CrmChoice(label,state.section==key,{onSection(key)}) }
    }
    LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(PandoraSpacing.space16),
        verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
        item { CustomerProfileHeader(current) }
        when(state.section) {
            "profile"->item { CustomerProfileFields(current) }
            "orders"->customerOrderItems(current)
            else->customerRecordItems(state.records,state.section,state.pageIndex,onSection,onPrevious,onNext)
        }
    }
}

private fun customerDetailSections(profile:CustomerProfile,full:Boolean):List<Pair<String,String>> = buildList {
    add("profile" to "客户资料")
    if(profile.details.containsKey("mallRecords")) add("orders" to "订单消费")
    add("timeline" to "时间轴")
    for(section in listOf("followups" to "跟进记录","activities" to "活动记录","entitlements" to "会员权益")) {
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

private fun androidx.compose.foundation.lazy.LazyListScope.customerRecordItems(page:CustomerRecordPage?,section:String,
    pageIndex:Int,onSection:(String)->Unit,onPrevious:()->Unit,onNext:()->Unit) {
    if(page==null) { item { CrmStatePanel("正在加载记录…",loading=true) }; return }
    if(page.items.isEmpty()) item { CrmStatePanel("暂无记录") }
    items(page.items) { record->CustomerRecordCard(record,section=="entitlements",onSection) }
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
        profile.details.filterKeys { it!="mallRecords" && !it.startsWith("membership") }.forEach { (key,value)->put(key,value) }
    }
    val membership=profile.details.filterKeys { it.startsWith("membership") }
    Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
        listOf("基本资料" to basic,"会员信息" to membership).forEach { (title,fields)->
            if(fields.isNotEmpty()) PandoraPanel(Modifier.fillMaxWidth(),tone=PandoraPanelTone.White) {
                Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
                    CrmSectionTitle(title)
                    fields.entries.forEachIndexed { index, (key,value)->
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
    val display=mapOf("PERSONAL" to "个人","ENTERPRISE" to "企业","MALL" to "线上商城","TICKETING" to "票务","OFFLINE" to "线下活动","OTHER" to "其他","ACTIVE" to "有效","EXPIRED" to "已过期","SUSPENDED" to "已暂停","PHONE" to "电话","WECHAT" to "微信","IN_PERSON" to "当面沟通","EMAIL" to "邮件","VISIT" to "参访","SALON" to "沙龙","SERVICE" to "服务","BENEFIT" to "会员权益","COMPLETED" to "已完成","CANCELLED" to "已取消")[raw] ?: raw
    Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space4)) {
        Text(label,style=PandoraTypography.caption,color=PandoraTheme.colors.textSecondary)
        Text(display.ifBlank { "未填写" },style=PandoraTypography.bodyLarge,color=PandoraTheme.colors.textPrimary)
    }
}

private val customerLabels=mapOf("contactName" to "联系人","phone" to "联系电话","email" to "邮箱","membershipNumber" to "会员编号","membershipTier" to "会员等级","membershipStatus" to "会员状态","membershipExpiresOn" to "会员到期日","customerType" to "客户类型","source" to "来源","occurredAt" to "发生时间","occurredOn" to "发生日期","createdAt" to "录入时间","executorName" to "执行人员","recorderName" to "录入人员","method" to "跟进方式","content" to "跟进内容","feedback" to "客户反馈","outcome" to "处理结果","nextContactAt" to "下次联系","activityType" to "活动类型","title" to "名称","note" to "说明","kind" to "类别","status" to "状态","result" to "服务结果","enabled" to "是否启用")
