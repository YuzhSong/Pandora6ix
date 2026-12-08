package com.pandora6ix.app.ui.crm

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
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
import kotlinx.serialization.json.*

@Composable
fun CustomerProfilesScreen(repository: CustomerRepository, onBack: () -> Unit, initialCustomerId: String? = null) {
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
    if (id != null) {
        key(id, revision) { CustomerDetails(repository, id, onBack = goBack, onRefresh = { revision++ }) }
        return
    }
    Column(Modifier.fillMaxSize().background(PandoraTheme.colors.appBackground)) {
        PandoraTopBar("客户档案", onBack = onBack) { TextButton(onClick = { cursor = null; backCursors = emptyList(); revision++ }) { Text("刷新") } }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = PandoraSpacing.space16), horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            caps?.let { customerScopes(it) }?.forEach { (scope, label) ->
                FilterChip(selected = scope == ownership, onClick = { ownership = scope; cursor = null; backCursors = emptyList() }, label = { Text(label) })
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = PandoraSpacing.space16)) {
            OutlinedTextField(keyword, { keyword = it }, Modifier.weight(1f), label = { Text("搜索客户名称") }, singleLine = true)
            TextButton(onClick = { search = keyword.trim(); cursor = null; backCursors = emptyList(); revision++ }) { Text("搜索") }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(PandoraSpacing.space16), verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            if (error != null) item { PandoraEmptyState(error!!, actionText = "重试", onAction = { cursor=null; backCursors=emptyList(); revision++ }) }
            else if (page == null) item { CircularProgressIndicator() }
            else if (page!!.items.isEmpty()) item { PandoraEmptyState("暂无可查看的客户") }
            items(page?.items.orEmpty(), key = { it.id }) { customer ->
                PandoraPanel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
                        PandoraListItem(customer.name, onClick = { selected = customer.id })
                        customer.membershipTier?.let { Text(it, color = PandoraTheme.colors.textSecondary) }
                        Text("负责人：${customer.ownerName ?: "未分配"}", style = PandoraTypography.bodyMedium)
                    }
                }
            }
            item {
                Row {
                    TextButton(enabled = backCursors.isNotEmpty() && page != null, onClick = { cursor=backCursors.last(); backCursors=backCursors.dropLast(1) }) { Text("上一页") }
                    TextButton(enabled = page?.nextCursor != null, onClick = { backCursors=backCursors+listOf(cursor); cursor=page?.nextCursor }) { Text("下一页") }
                }
            }
        }
    }
}

@Composable
private fun CustomerDetails(repository: CustomerRepository, id: String, onBack: () -> Unit, onRefresh: () -> Unit) {
    var profile by remember { mutableStateOf<CustomerProfile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var section by rememberSaveable { mutableStateOf("profile") }
    var cursor by remember { mutableStateOf<String?>(null) }
    var records by remember { mutableStateOf<CustomerRecordPage?>(null) }
    var back by remember { mutableStateOf<List<String?>>(emptyList()) }
    var full by remember { mutableStateOf(false) }
    LaunchedEffect(repository, id, section, cursor) {
        profile=null; records=null; error=null
        try {
            full=repository.capabilities().canViewAll
            val current=repository.profile(id)
            profile=current
            if (section !in listOf("profile","orders")) records=repository.records(id,section,cursor)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { profile=null; records=null; error=(failure as? ApiException)?.friendlyMessage() ?: "加载失败，请重试" }
    }
    Column(Modifier.fillMaxSize().background(PandoraTheme.colors.appBackground)) {
        PandoraTopBar("客户档案", onBack = onBack) { TextButton(onClick = onRefresh) { Text("刷新") } }
        if (error != null) { PandoraEmptyState(error!!, actionText="重试", onAction=onRefresh); return@Column }
        val current=profile
        if(current==null) { CircularProgressIndicator(); return@Column }
        val sections=buildList {
            add("profile" to "客户资料")
            if(current.details.containsKey("mallRecords")) add("orders" to "订单消费")
            add("timeline" to "时间轴")
            listOf("followups" to "跟进记录","activities" to "活动记录","entitlements" to "会员权益").forEach { if(full || "records:${it.first}" in current.visibleFields) add(it) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=PandoraSpacing.space16)) {
            sections.forEach { (key,label) -> TextButton(onClick={section=key;cursor=null;back=emptyList()}) { Text(if(section==key) "• $label" else label) } }
        }
        LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(PandoraSpacing.space16),verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
            item { Text(current.name,style=PandoraTypography.titleLarge); Text("负责人：${current.ownerName ?: "未分配"}"); current.serviceInstruction?.let { Text("服务说明：$it") } }
            if(section=="profile") item {
                PandoraPanel(Modifier.fillMaxWidth()) { Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
                    current.customerType?.let { CustomerValue("客户类型",JsonPrimitive(it)) }
                    current.source?.let { CustomerValue("来源",JsonPrimitive(it)) }
                    current.details.filterKeys { it!="mallRecords" }.forEach { (key,value) -> CustomerValue(customerLabels[key] ?: key,value) }
                } }
            }
            else if(section=="orders") {
                val orders=current.details["mallRecords"] as? JsonArray
                items(orders?.toList().orEmpty()) { order -> PandoraPanel(Modifier.fillMaxWidth()) { Column { (order as? JsonObject)?.forEach { (key,value)->CustomerValue(key,value) } } } }
            } else {
                if(records==null) item { CircularProgressIndicator() }
                else if(records!!.items.isEmpty()) item { Text("暂无记录") }
                items(records?.items.orEmpty()) { record -> PandoraPanel(Modifier.fillMaxWidth()) { Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
                    record.forEach { (key,value) -> customerLabels[key]?.let { CustomerValue(it,value) } }
                    if(section=="entitlements") {
                        val entitlement=(record["id"] as? JsonPrimitive)?.contentOrNull
                        if(entitlement!=null) TextButton(onClick={section="entitlements/$entitlement/uses";cursor=null;back=emptyList()}) { Text("查看使用记录") }
                    }
                } } }
                item { Row {
                    TextButton(enabled=back.isNotEmpty() && records!=null,onClick={cursor=back.last();back=back.dropLast(1)}) { Text("上一页") }
                    TextButton(enabled=records?.nextCursor!=null,onClick={back=back+listOf(cursor);cursor=records?.nextCursor}) { Text("下一页") }
                } }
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
    Text("$label：$display",style=PandoraTypography.bodyMedium)
}

private val customerLabels=mapOf("contactName" to "联系人","phone" to "联系电话","email" to "邮箱","membershipNumber" to "会员编号","membershipTier" to "会员等级","membershipStatus" to "会员状态","membershipExpiresOn" to "会员到期日","customerType" to "客户类型","source" to "来源","occurredAt" to "发生时间","occurredOn" to "发生日期","createdAt" to "录入时间","executorName" to "执行人员","recorderName" to "录入人员","method" to "跟进方式","content" to "跟进内容","feedback" to "客户反馈","outcome" to "处理结果","nextContactAt" to "下次联系","activityType" to "活动类型","title" to "名称","note" to "说明","kind" to "类别","status" to "状态","result" to "服务结果","enabled" to "是否启用")
