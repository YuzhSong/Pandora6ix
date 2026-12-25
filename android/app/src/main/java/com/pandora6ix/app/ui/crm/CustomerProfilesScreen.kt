package com.pandora6ix.app.ui.crm

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
    var memberFilter by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var caps by remember { mutableStateOf<CustomerCapabilities?>(null) }
    var customers by remember(repository, ownership) { mutableStateOf<List<CustomerSummary>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var allocationTarget by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(repository) { while (true) { delay(30_000); revision++ } }
    LaunchedEffect(customers, caps) {
        if (caps?.canViewAll != false) return@LaunchedEffect
        val expiries = customers.orEmpty().mapNotNull { customer ->
            customer.ownerExpiresAt?.let { time ->
                runCatching { java.time.OffsetDateTime.parse(time).toInstant().toEpochMilli() }
                    .getOrNull()?.let { customer.id to it }
            }
        }.toMap()
        val next = expiries.values.minOrNull() ?: return@LaunchedEffect
        delay((next - System.currentTimeMillis()).coerceAtLeast(0))
        val now = System.currentTimeMillis()
        customers = customers?.filter { (expiries[it.id] ?: Long.MAX_VALUE) > now }
        revision++
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) revision++ }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(repository, ownership, revision) {
        error = null
        try {
            val capabilities = repository.capabilities()
            caps = capabilities
            val scopes = customerScopes(capabilities)
            if (scopes.isNotEmpty() && scopes.none { it.first == ownership }) ownership = scopes.first().first
            else customers = repository.directory(ownership)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            customers = null
            error = (failure as? ApiException)?.friendlyMessage() ?: "加载客户失败，请重试"
        }
    }
    // Keep the state above the detail route. Only a different directory query resets it.
    val directoryState = rememberDirectoryPosition(ownership, keyword, memberFilter)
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
        key(id) { CustomerDetails(repository, id, goBack, { revision++ }, taskRepo, businessTimezone, revision) }
        return
    }
    CustomerDirectoryContent(
        CustomerDirectoryUiState(caps, ownership, keyword, customers, error, memberFilter),
        onBack = onBack,
        onScope = { ownership = it },
        onKeyword = { keyword = it },
        onRetry = { revision++ },
        onCustomer = { selected = it },
        onCreate = if (caps?.canAssignCustomer == true) ({ creating = true }) else null,
        onAllocate = if (caps?.canAssignCustomer == true && taskRepo!=null) ({ allocationTarget=it }) else null,
        onMembership = { memberFilter = it },
        listState = directoryState,
    )
}

@Composable
internal fun rememberDirectoryPosition(scope: String, keyword: String, member: Boolean?) =
    key(scope, keyword, member) { rememberLazyListState() }

@Composable
private fun CustomerDetails(repository: CustomerRepository, id: String, onBack: () -> Unit, onRetry: () -> Unit,
    taskRepo: TaskRepository?, businessTimezone: String?, revision: Int) {
    var profile by remember { mutableStateOf<CustomerProfile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var section by rememberSaveable { mutableStateOf("followups") }
    var cursor by remember { mutableStateOf<String?>(null) }
    var records by remember { mutableStateOf<CustomerRecordPage?>(null) }
    var timelineError by remember { mutableStateOf<String?>(null) }
    var back by remember { mutableStateOf<List<String?>>(emptyList()) }
    var full by remember { mutableStateOf(false) }
    var canAssign by remember { mutableStateOf(false) }
    var allocating by rememberSaveable { mutableStateOf(false) }
    var event by remember { mutableStateOf<Pair<String, String>?>(null) }
    var creatingRecord by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(repository, id, revision, allocating) {
        if (allocating) return@LaunchedEffect
        error = null
        try {
            val capabilities = repository.capabilities()
            full = capabilities.canViewAll
            canAssign = capabilities.canAssignCustomer
            val updated = repository.profile(id)
            if (profile?.visibleFields != updated.visibleFields) {
                event = null
                cursor = null
                back = emptyList()
                records = null
            }
            profile = updated
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            profile = null; records = null; event = null
            error = (failure as? ApiException)?.friendlyMessage() ?: "加载客户资料失败，请重试"
        }
    }
    val activeSection = profile?.let { customerRecordViews(it).firstOrNull { view -> view.first == section }?.first } ?: "followups"
    LaunchedEffect(repository, id, activeSection, cursor, revision, allocating, profile?.visibleFields) {
        records = null
        timelineError = null
        if (allocating || profile == null || activeSection == "orders") return@LaunchedEffect
        try {
            // One history view; the backend already applies field grants to all event types.
            records = repository.timeline(id, "", cursor)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            timelineError = (failure as? ApiException)?.friendlyMessage() ?: "加载跟进历史失败，请重试"
        }
    }
    LaunchedEffect(profile?.ownerExpiresAt) {
        val expires=profile?.ownerExpiresAt ?: return@LaunchedEffect
        val until=runCatching {java.time.OffsetDateTime.parse(expires).toInstant().toEpochMilli()-System.currentTimeMillis()}.getOrNull() ?: return@LaunchedEffect
        delay(until.coerceAtLeast(0))
        if(!full) {profile=null;records=null;event=null;error="跟进授权已到期"}
        onRetry()
    }
    val loaded=profile
    if (allocating && loaded != null && taskRepo != null && canAssign) {
        CustomerContactScreen(repository,taskRepo,loaded,businessTimezone,{ allocating=false },{ allocating=false;onRetry() })
        return
    }
    CustomerDetailContent(
        CustomerDetailUiState(profile,error,activeSection,records,full,back.size+1,timelineError),
        onBack,onRetry,
        onSection={ if (section != it) { cursor=null;back=emptyList();records=null;timelineError=null;section=it } },
        onPrevious={ if (back.isNotEmpty()) { cursor=back.last();back=back.dropLast(1) } },
        onNext={ records?.nextCursor?.let { next -> back=back+listOf(cursor);cursor=next } },
        onAllocate=if(canAssign && taskRepo!=null && profile!=null) ({allocating=true}) else null,
        onEvent = { type, recordId -> event = type to recordId },
        onCreateRecord = if (!full && id.isNotBlank()) ({ creatingRecord = it }) else null,
    )
    event?.let { (type, recordId) ->
        key(revision) { CustomerTimelineDetail(repository, id, type, recordId) { event = null } }
    }
    creatingRecord?.let { kind ->
        CustomerRecordCreateDialog(repository, id, kind, businessTimezone, { creatingRecord = null }) {
            creatingRecord = null; onRetry()
        }
    }
}

internal data class CustomerDetailUiState(
    val profile:CustomerProfile?,val error:String?,val section:String,val records:CustomerRecordPage?,
    val fullAccess:Boolean,val pageIndex:Int,val timelineError:String? = null,
)

@Composable
internal fun CustomerDetailContent(state:CustomerDetailUiState,onBack:()->Unit,onRetry:()->Unit,
    onSection:(String)->Unit,onPrevious:()->Unit,onNext:()->Unit,
    onEvent: ((String, String) -> Unit)? = null,
    onAllocate:(()->Unit)?=null, onCreateRecord: ((String) -> Unit)? = null) {
    CustomerPageFrame {
        PandoraTopBar(if (state.profile != null) "客户详情" else "客户", onBack = onBack)
        val failure = state.error
        val current = state.profile
        when {
            failure != null -> Box(Modifier.padding(PandoraSpacing.pageHorizontal)) {
                CrmStatePanel(failure, onRetry = onRetry)
            }
            current == null -> Box(Modifier.padding(PandoraSpacing.pageHorizontal)) {
                CrmStatePanel("正在加载客户资料…", loading = true)
            }
            else -> CustomerDetailLoaded(state, current, onSection, onPrevious, onNext, onEvent, onCreateRecord, onRetry)
        }
    }
}

internal fun customerRecordViews(profile: CustomerProfile): List<Pair<String, String>> = buildList {
    add("followups" to "跟进历史")
    if (profile.orderRecords != null || profile.details.containsKey("mallRecords")) add("orders" to "订单记录")
}

@Composable
private fun CustomerViewPicker(
    current: String, choices: List<Pair<String, String>>, onSection: (String) -> Unit,
) {
    val colors = PandoraTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val currentOnSection by rememberUpdatedState(onSection)
    val canSwitch = choices.size > 1
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val anchorWidth = maxWidth
        val swipe = if (canSwitch) Modifier.pointerInput(current, choices) {
            var dx = 0f
            detectHorizontalDragGestures(
                onDragStart = { dx = 0f },
                onDragEnd = {
                    val threshold = 48.dp.toPx()
                    val index = choices.indexOfFirst { it.first == current }
                    if (dx < -threshold) choices.getOrNull(index + 1)?.let { currentOnSection(it.first) }
                    if (dx > threshold) choices.getOrNull(index - 1)?.let { currentOnSection(it.first) }
                }
            ) { change, distance -> change.consume(); dx += distance }
        } else Modifier
        PandoraPanel(
            Modifier.fillMaxWidth().then(swipe).testTag("customer-view-picker"),
            tone = PandoraPanelTone.White,
            contentPadding = PaddingValues(horizontal = PandoraSpacing.space12, vertical = PandoraSpacing.space4),
            onClick = if (canSwitch) ({ expanded = true }) else null
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.touchTarget),
                verticalAlignment = Alignment.CenterVertically) {
                Text(choices.firstOrNull { it.first == current }?.second ?: "跟进历史", Modifier.weight(1f),
                    color = colors.textPrimary, style = PandoraTypography.titleSmall)
                if (canSwitch) Icon(Icons.Default.ArrowDropDown, "切换客户记录视图", tint = colors.primary)
            }
        }
        if (canSwitch) {
            PandoraDropdownMenu(expanded, { expanded = false }, modifier = Modifier.width(anchorWidth)) {
                choices.forEach { (key, label) ->
                    DropdownMenuItem(text = { Text(label) }, modifier = Modifier.semantics { selected = key == current },
                        trailingIcon = if (key == current) ({ Text("✓", color = colors.primary) }) else null,
                        onClick = { expanded = false; onSection(key) })
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.CustomerDetailLoaded(state: CustomerDetailUiState, current: CustomerProfile,
    onSection: (String) -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
    onEvent: ((String, String) -> Unit)?, onCreateRecord: ((String) -> Unit)?, onRetry: () -> Unit) {
    val choices = customerRecordViews(current)
    val section = choices.firstOrNull { it.first == state.section }?.first ?: "followups"
    val scroll = rememberLazyListState()
    LazyColumn(Modifier.weight(1f).testTag("customer-detail-list"), state = scroll,
        contentPadding = PaddingValues(PandoraSpacing.pageHorizontal),
        verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
        item(key = "identity") { CustomerProfileHeader(current) { CustomerProfileFields(current) } }
        item(key = "sections") { CustomerViewPicker(section, choices, onSection) }
        item(key = section) {
            if (section == "orders") CustomerOrdersTable(current)
            else CustomerTimelinePanel(state, onPrevious, onNext, onEvent, onRetry,
                if (!state.fullAccess && "records:followups" in current.visibleFields) onCreateRecord else null)
        }
    }
}

private val timelineLabels = mapOf(
    "FOLLOWUP" to "跟进", "ACTIVITY" to "活动", "SERVICE" to "权益使用", "ORDER" to "订单",
)

private fun JsonObject.displayValue(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

@Composable
private fun CustomerTimelinePanel(state: CustomerDetailUiState, onPrevious: () -> Unit, onNext: () -> Unit,
    onEvent: ((String, String) -> Unit)?, onRetry: () -> Unit, onCreateRecord: ((String) -> Unit)?) {
    val c = PandoraTheme.colors
    val page = state.records
    val records = page?.items.orEmpty()
    val failure = state.timelineError
    PandoraPanel(Modifier.fillMaxWidth(), tone = PandoraPanelTone.White) {
        Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            if (onCreateRecord != null) {
                PandoraPanelHeader("跟进记录") {
                    PandoraButton("新增跟进", { onCreateRecord("followups") },
                        variant = PandoraButtonVariant.Text, size = PandoraButtonSize.Compact)
                }
            }
            when {
                failure != null -> {
                    Text(failure, color = c.textSecondary, style = PandoraTypography.bodyMedium)
                    PandoraButton("重试", onRetry, variant = PandoraButtonVariant.Text)
                }
                page == null -> Text("正在加载跟进历史…", color = c.textSecondary, style = PandoraTypography.bodyMedium)
                records.isEmpty() -> Text("暂无记录", color = c.textSecondary, style = PandoraTypography.bodyMedium)
                else -> Column {
                    records.forEachIndexed { index, record ->
                        CustomerTimelineEntry(record, index == 0, index == records.lastIndex, onEvent)
                    }
                }
            }
            if (page != null) {
                CrmPagination(state.pageIndex, state.pageIndex > 1, page.nextCursor != null, onPrevious, onNext)
            }
        }
    }
}

@Composable
private fun CustomerTimelineEntry(record: JsonObject, first: Boolean, last: Boolean,
    onEvent: ((String, String) -> Unit)?) {
    val c = PandoraTheme.colors
    val type = record.displayValue("type")
    val id = record.displayValue("recordId")
    val label = timelineLabels[type] ?: "客户记录"
    val action = if (type in timelineLabels && type != null && id != null && onEvent != null)
        ({ onEvent(type, id) }) else null
    val tint = when (type) { "ORDER" -> c.warning; "SERVICE" -> c.info; else -> c.primary }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Canvas(Modifier.width(PandoraSpacing.space24).fillMaxHeight()) {
            val point = Offset(size.width / 2, 20.dp.toPx().coerceAtMost(size.height))
            if (!first) drawLine(c.border, Offset(point.x, 0f), point, strokeWidth = 1.dp.toPx())
            if (!last) drawLine(c.border, point, Offset(point.x, size.height), strokeWidth = 1.dp.toPx())
            drawCircle(tint, radius = 4.dp.toPx(), center = point)
        }
        Column(Modifier.weight(1f).then(if (action != null) Modifier.clickable(role = Role.Button, onClick = action) else Modifier)
            .padding(top = PandoraSpacing.space8, bottom = PandoraSpacing.space12),
            verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space4)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PandoraGrid.gutter),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = tint, style = PandoraTypography.labelLarge)
                record.displayValue("occurredAt")?.let { raw ->
                    Text(beijingDateTimeLabel(raw).let { if (it.length == 19) it.take(16) else it },
                        Modifier.weight(1f), color = c.textSecondary, style = PandoraTypography.caption)
                }
            }
            Text(record.displayValue("title") ?: label, style = PandoraTypography.bodyLarge, color = c.textPrimary)
            record.displayValue("note")?.let {
                Text(it, style = PandoraTypography.bodyMedium, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (action != null) Text("查看详情 ›", color = c.primary, style = PandoraTypography.caption)
        }
    }
}

private data class CustomerOrderColumn(val name: String, val width: Int)
private val orderColumns = listOf(
    CustomerOrderColumn("订单编号", 132), CustomerOrderColumn("实付金额", 88),
    CustomerOrderColumn("下单时间", 128), CustomerOrderColumn("商品信息", 144),
    CustomerOrderColumn("订单金额", 88), CustomerOrderColumn("本单已省金额", 104),
    CustomerOrderColumn("订单状态", 92), CustomerOrderColumn("支付状态", 92),
    CustomerOrderColumn("收货人", 96), CustomerOrderColumn("手机号", 128), CustomerOrderColumn("收货地址", 160),
    CustomerOrderColumn("交易单号", 144), CustomerOrderColumn("快递公司", 100), CustomerOrderColumn("快递单号", 144),
)
private const val orderRowsPerPage = 8

@Composable
private fun CustomerOrdersTable(profile: CustomerProfile) {
    val colors = PandoraTheme.colors
    val orders = profile.orderRecords ?: (profile.details["mallRecords"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    var requestedPage by rememberSaveable(profile.id) { mutableIntStateOf(1) }
    val totalPages = ((orders.size + orderRowsPerPage - 1) / orderRowsPerPage).coerceAtLeast(1)
    val page = requestedPage.coerceIn(1, totalPages)
    val offset = (page - 1) * orderRowsPerPage
    val shown = orders.drop(offset).take(orderRowsPerPage)
    val columns = remember(orders) { orderColumns.filter { column ->
        orders.any { it.displayValue(column.name) != null }
    } }
    var detailIndex by remember(profile.id, orders) { mutableStateOf<Int?>(null) }
    val orderScroll = rememberScrollState()
    val headerHeight = (40f * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
    PandoraPanel(Modifier.fillMaxWidth().testTag("customer-order-table"), tone = PandoraPanelTone.White,
        contentPadding = PaddingValues(vertical = PandoraSpacing.space12)) {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = PandoraSpacing.space12),
                verticalAlignment = Alignment.CenterVertically) {
                Text("共 ${orders.size} 笔", Modifier.weight(1f), style = PandoraTypography.labelLarge, color = colors.textPrimary)
                if (orders.isNotEmpty()) Text("横滑查看更多列", style = PandoraTypography.caption, color = colors.textSecondary)
            }
            Spacer(Modifier.height(PandoraSpacing.space8))
            if (orders.isEmpty()) {
                Text("暂无订单记录", Modifier.padding(horizontal = PandoraSpacing.space12), style = PandoraTypography.bodyMedium,
                    color = colors.textSecondary)
            } else {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val tableWidth = columns.sumOf { it.width }.dp.coerceAtLeast(maxWidth - 88.dp)
                    Row(Modifier.fillMaxWidth()) {
                        // 固定操作列，其余表头和订单行用同一个横向滚动位置。
                        Column(Modifier.weight(1f).horizontalScroll(orderScroll).width(tableWidth)) {
                            Row(Modifier.fillMaxWidth().height(headerHeight).background(colors.primaryContainer),
                                verticalAlignment = Alignment.CenterVertically) {
                                columns.forEach { CustomerOrderCell(if (it.name == "手机号") "收货电话" else it.name, it.width, header = true) }
                            }
                            shown.forEach { order ->
                                PandoraDivider()
                                Row(Modifier.fillMaxWidth().height(orderRowHeight()), verticalAlignment = Alignment.CenterVertically) {
                                    columns.forEach { column ->
                                        val rawValue = order.displayValue(column.name)
                                        val value = if (column.name == "下单时间" && rawValue != null)
                                            beijingDateTimeLabel(rawValue) else rawValue
                                        CustomerOrderCell(value ?: "—", column.width)
                                    }
                                }
                            }
                        }
                        Column(Modifier.width(88.dp).background(colors.surface)) {
                            Box(Modifier.fillMaxWidth().height(headerHeight).background(colors.primaryContainer),
                                contentAlignment = Alignment.Center) {
                                Text("操作", style = PandoraTypography.caption, color = colors.textPrimary, maxLines = 1)
                            }
                            shown.forEachIndexed { index, _ ->
                                PandoraDivider()
                                Box(Modifier.fillMaxWidth().height(orderRowHeight()), contentAlignment = Alignment.Center) {
                                    PandoraButton("查看详情", { detailIndex = offset + index },
                                        variant = PandoraButtonVariant.Text, size = PandoraButtonSize.Compact)
                                }
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = PandoraSpacing.space12)) {
                    CrmPagination(page, page > 1, page < totalPages,
                        { requestedPage = page - 1 }, { requestedPage = page + 1 }, totalPages)
                }
            }
        }
    }
    val selected = detailIndex?.let(orders::getOrNull)
    if (selected != null) {
        PandoraDialog(onDismissRequest = { detailIndex = null }) {
            LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
                item {
                    PandoraPanelHeader("订单详情") {
                        PandoraButton("关闭", { detailIndex = null },
                            variant = PandoraButtonVariant.Text, size = PandoraButtonSize.Compact)
                    }
                }
                item {
                    val keys = listOf("订单编号", "商品信息", "下单时间", "订单金额", "实付金额", "本单已省金额")
                    val fields = (keys + selected.keys.filterNot { it in keys }).mapNotNull { name ->
                        selected[name]?.let { (if (name == "手机号") "收货电话" else name) to it }
                    }
                    CustomerFieldGrid(fields)
                }
            }
        }
    }
}

@Composable
private fun orderRowHeight() = (52f * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp

@Composable
private fun CustomerOrderCell(value: String, width: Int, header: Boolean = false) {
    val colors = PandoraTheme.colors
    Box(Modifier.width(width.dp).padding(horizontal = PandoraSpacing.space12), contentAlignment = Alignment.CenterStart) {
        Text(value, style = if (header) PandoraTypography.caption else PandoraTypography.bodyMedium,
            color = if (header) colors.textSecondary else colors.textPrimary, maxLines = if (header) 1 else 2,
            overflow = TextOverflow.Ellipsis, softWrap = !header)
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
    CustomerTimelineDetailDialog(type, record, error, { retry++ }, onClose)
}

@Composable
internal fun CustomerTimelineDetailDialog(
    type: String, record: JsonObject?, error: String?, onRetry: () -> Unit, onClose: () -> Unit,
) {
    PandoraDialog(onDismissRequest = onClose) {
        LazyColumn(
                Modifier.heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12),
            ) {
                item { CrmSectionTitle("${timelineLabels[type]}详情") }
                val failure = error
                val current = record
                when {
                    failure != null -> item { CrmStatePanel(failure, onRetry = onRetry) }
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
                item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    PandoraDialogConfirm("关闭", onClose)
                } }
        }
    }
}

@Composable
internal fun CustomerProfileFields(profile: CustomerProfile) {
    val basic=buildMap<String,JsonElement> {
        profile.source?.let { put("source",JsonPrimitive(it)) }
        profile.details.filterKeys { it!="mallRecords" && it!="isMember" && !it.startsWith("membership") }.forEach { (key,value)->put(key,value) }
    }
    val membership = if ((profile.details["isMember"] as? JsonPrimitive)?.booleanOrNull == false) emptyMap()
        else profile.details.filterKeys { it in setOf("membershipNumber", "membershipExpiresOn") }
    val groups = listOf("基本资料" to basic, "会员信息" to membership).map { (title, fields) ->
        title to fields.mapNotNull { (key, value) ->
            if ((value as? JsonPrimitive)?.contentOrNull?.isNotBlank() == true) (customerLabels[key] ?: key) to value else null
        }
    }.filter { it.second.isNotEmpty() }
    if (groups.isNotEmpty()) {
        PandoraDivider()
        Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
            groups.forEachIndexed { index, (title, fields) ->
                if (index > 0) PandoraDivider()
                CrmSectionTitle(title)
                CustomerFieldGrid(fields)
            }
        }
    }

}

/** 与导图相同等宽双列，在窄屏大字时收为单列。 */
@Composable
private fun CustomerFieldGrid(fields: List<Pair<String, JsonElement>>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 292.dp || LocalDensity.current.fontScale >= 1.45f) 1 else 2
        Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            fields.filter { (_, v) -> (v as? JsonPrimitive)?.contentOrNull?.isNotBlank() == true }
                .chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PandoraGrid.gutter)) {
                        row.forEach { (label, value) ->
                            Box(Modifier.weight(1f)) { CustomerValue(label, value) }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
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
    val display=if(label=="是否为会员") { if(raw=="true") "是" else "否" } else if(label in dateTimeLabels) beijingDateTimeLabel(raw) else mapOf("MALL" to "线上商城","TICKETING" to "票务","OFFLINE" to "线下活动","OTHER" to "其他","ACTIVE" to "有效","EXPIRED" to "已过期","SUSPENDED" to "已暂停","PHONE" to "电话","WECHAT" to "微信","IN_PERSON" to "当面沟通","EMAIL" to "邮件","VISIT" to "参访","SALON" to "沙龙","SERVICE" to "服务","BENEFIT" to "会员权益","COMPLETED" to "已完成","CANCELLED" to "已取消")[raw] ?: raw
    Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space4)) {
        Text(label,style=PandoraTypography.caption,color=PandoraTheme.colors.textSecondary)
        Text(display.ifBlank { "未填写" },style=PandoraTypography.bodyLarge,color=PandoraTheme.colors.textPrimary)
    }
}

private val dateTimeLabels = setOf("发生时间", "录入时间", "下次联系", "下单时间")

internal fun beijingDateTimeLabel(raw: String): String = runCatching {
    java.time.OffsetDateTime.parse(raw.trim().replace(' ', 'T'))
        .atZoneSameInstant(java.time.ZoneId.of("Asia/Shanghai"))
        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
}.getOrDefault(raw)

private val customerLabels=mapOf("sourceDetail" to "具体来源","contactName" to "客户联系人","phone" to "联系电话","email" to "邮箱","membershipNumber" to "会员编号","isMember" to "是否为会员","membershipExpiresOn" to "会员到期日","source" to "来源","occurredAt" to "发生时间","occurredOn" to "发生日期","createdAt" to "录入时间","executorName" to "执行人员","recorderName" to "录入人员","method" to "跟进方式","content" to "跟进内容","feedback" to "客户反馈","outcome" to "处理结果","nextContactAt" to "下次联系","activityType" to "活动类型","title" to "名称","note" to "说明","kind" to "类别","status" to "状态","result" to "服务结果","enabled" to "是否启用")
