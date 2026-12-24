package com.pandora6ix.app.ui.crm

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.pandora6ix.app.data.*
import com.pandora6ix.app.mock.DemoDate
import com.pandora6ix.app.ui.calendar.DateWheelDialog
import com.pandora6ix.app.ui.calendar.TimeWheelDialog
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.LocalDateTime
import java.util.UUID

internal fun contactExpiry(date: LocalDate, timezone: String?): String =
    date.plusDays(1).atStartOfDay(ZoneId.of(timezone ?: "Asia/Shanghai")).toInstant().toString()

@Composable
internal fun CustomerContactRoute(repository:CustomerRepository,tasks:TaskRepository,id:String,timezone:String?,
    onBack:()->Unit,onSaved:()->Unit) {
    var profile by remember(id) { mutableStateOf<CustomerProfile?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(repository,id,retry) {
        error=null;profile=null
        try {
            if(!repository.capabilities().canAssignCustomer) error="当前账号没有客户分配权限"
            else profile=repository.profile(id)
        } catch(cancelled:CancellationException) { throw cancelled }
        catch(failure:Exception) { error=(failure as? ApiException)?.friendlyMessage() ?: "加载客户失败" }
    }
    val current=profile
    if(current!=null) {
        CustomerContactScreen(repository,tasks,current,timezone,onBack,onSaved)
    } else {
        BackHandler(onBack=onBack)
        Column(Modifier.fillMaxSize().background(PandoraTheme.colors.appBackground)) {
            PandoraTopBar("跟进权限",onBack=onBack)
            Box(Modifier.padding(PandoraSpacing.space16)) {
                CrmStatePanel(error ?: "正在加载客户资料…",loading=error==null,onRetry=if(error==null)null else ({retry++}))
            }
        }
    }
}

internal fun contactExpiryDate(raw: String?, timezone: String?): LocalDate? = raw?.let {
    runCatching {
        java.time.OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.of(timezone ?: "Asia/Shanghai")).toLocalDate()
    }.getOrNull()
}

@Composable
internal fun CustomerContactScreen(repository: CustomerRepository, tasks: TaskRepository, profile: CustomerProfile,
    timezone: String?, onBack: () -> Unit, onSaved: () -> Unit) {
    var drafts by remember(profile.id) { mutableStateOf<List<ContactDraft>>(emptyList()) }
    var expectedVersion by remember(profile.id) { mutableLongStateOf(profile.version) }
    var people by remember { mutableStateOf<List<RecipientDto>>(emptyList()) }
    var retry by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var choosingDateFor by remember { mutableStateOf<String?>(null) }
    var fieldsOpenFor by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(repository,profile.id,profile.version,retry) {
        loading=true;loadError=null
        try {
            val view=repository.contacts(profile.id)
            expectedVersion=view.version
            drafts=view.items.map { entry -> ContactDraft(entry.userId,entry.visibleFields.toSet(),
                entry.serviceInstruction,contactExpiryDate(entry.ownerExpiresAt,timezone)) }
            people=tasks.recipientCandidates().items.filter { it.businessRank in 1..3 }
        } catch(cancelled:CancellationException) { throw cancelled }
        catch(failure:Exception) { loadError=(failure as? ApiException)?.friendlyMessage() ?: "加载联系人失败" }
        finally { loading=false }
    }
    fun updateDraft(userId: String, change: (ContactDraft) -> ContactDraft) {
        drafts=drafts.map { if(it.userId==userId) change(it) else it }
    }
    fun toggleEmployee(employee: RecipientDto) {
        error=null
        drafts=if(drafts.any { it.userId==employee.id }) drafts.filter { it.userId!=employee.id }
        else drafts+ContactDraft(employee.id,emptySet(),"",null)
    }
    fun save(revoke:Boolean) {
        if(busy)return
        val current=drafts
        if(!revoke && current.isEmpty()) { error="请选择至少一位联系人";return }
        if(!revoke && current.any { it.serviceInstruction.isBlank() }) { error="请为每位联系人填写服务说明";return }
        if(!revoke && current.any { it.expiresOn==null }) { error="请选择每位联系人的有效期";return }
        val entries=if(revoke) emptyList() else current.map { draft ->
            val expiry=contactExpiry(draft.expiresOn!!,timezone)
            if(!java.time.Instant.parse(expiry).isAfter(java.time.Instant.now())) {
                error="请选择未来的有效期";return
            }
            CrmContactEntryDto(draft.userId,draft.visibleFields.toList(),draft.serviceInstruction.trim(),expiry)
        }
        busy=true;error=null
        scope.launch {
            try {
                repository.changeContacts(profile.id,CustomerContactsCommand(expectedVersion,entries))
                onSaved()
            } catch(cancelled:CancellationException) { throw cancelled }
            catch(failure:Exception) { error=(failure as? ApiException)?.friendlyMessage() ?: "保存失败，请刷新后重试" }
            finally { busy=false }
        }
    }
    BackHandler(enabled=!busy,onBack=onBack)
    Column(Modifier.fillMaxSize().background(PandoraTheme.colors.appBackground)) {
        PandoraTopBar("跟进权限",onBack={if(!busy)onBack()})
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(PandoraSpacing.space16),
            verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
            PandoraPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
                    Text(profile.name,style=PandoraTypography.titleSmall)
                    Text("已选员工（${drafts.size}）",style=PandoraTypography.labelLarge)
                    Text("可选择多名员工，并分别设置可见信息和有效期。这里不创建单次跟进任务。",
                        style=PandoraTypography.bodyMedium, color=PandoraTheme.colors.textSecondary)
                    CustomerContactsOwnerGroups(drafts,people,loading,loadError,{retry++},{if(!busy)toggleEmployee(it)})
                }
            }
            drafts.forEach { draft ->
                val name=people.firstOrNull { it.id==draft.userId }?.displayName ?: draft.userId.takeLast(4)
                key(draft.userId) {
                    PandoraPanel(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
                            Text(name,style=PandoraTypography.titleSmall)
                            Text("服务说明",style=PandoraTypography.labelLarge)
                            PandoraTextField(draft.serviceInstruction,{value->updateDraft(draft.userId){it.copy(serviceInstruction=value)}},
                                Modifier.fillMaxWidth().semantics { contentDescription = "服务说明" },minLines=2,enabled=!busy)
                            val issue=if(draft.serviceInstruction.isBlank())"服务说明为必填项" else null
                            if(issue!=null) Text(issue,color=PandoraTheme.colors.error,style=PandoraTypography.bodyMedium)
                            PandoraDivider()
                            PandoraListItem("授权期限", supporting = draft.expiresOn?.toString() ?: "选择有效期",
                                onClick = if (busy) null else ({ choosingDateFor = draft.userId }))
                            PandoraDivider()
                            PandoraListItem("可见信息", supporting = "已选 ${draft.visibleFields.size} 项",
                                onClick = if (busy) null else ({
                                    fieldsOpenFor = if (fieldsOpenFor == draft.userId) null else draft.userId
                                }),
                                trailing = { Icon(if (fieldsOpenFor == draft.userId) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null) })
                            if (fieldsOpenFor == draft.userId) customerGrantSections.forEach { (title, options) ->
                                Text(title, style = PandoraTypography.labelLarge, color = PandoraTheme.colors.textPrimary)
                                options.forEach { (field, label) ->
                                    val checked = field in draft.visibleFields
                                    Row(Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.touchTarget)
                                        .toggleable(checked, enabled = !busy, role = Role.Checkbox) {
                                            updateDraft(draft.userId) { d ->
                                                d.copy(visibleFields = if (field in d.visibleFields) d.visibleFields - field else d.visibleFields + field)
                                            }
                                        }.padding(horizontal = PandoraSpacing.space8),
                                        horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked, onCheckedChange = null, enabled = !busy)
                                        Text(label, style = PandoraTypography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            error?.let { Text(it,color=PandoraTheme.colors.error,style=PandoraTypography.bodyMedium) }
            CrmAction(if(busy)"正在保存…" else "保存权限",{save(false)},Modifier.fillMaxWidth(),primary=true,
                enabled=!busy && !loading && loadError==null)
            if(drafts.isNotEmpty()) CrmAction("撤销全部授权",{save(true)},Modifier.fillMaxWidth(),destructive=true,enabled=!busy)
        }
    }
    choosingDateFor?.let { userId ->
        val current=drafts.firstOrNull { it.userId==userId }?.expiresOn
            ?: LocalDate.now(ZoneId.of(timezone ?: "Asia/Shanghai"))
        DateWheelDialog(DemoDate(current.year,current.monthValue,current.dayOfMonth),{choosingDateFor=null},{chosen ->
            updateDraft(userId){it.copy(expiresOn=LocalDate.of(chosen.year,chosen.month,chosen.day))}
            choosingDateFor=null
        })
    }
}

private val customerContactFields=listOf(
    "contactName" to "客户联系姓名","phone" to "联系电话","email" to "电子邮箱")

internal fun customerContactError(field: String, value: String): String? {
    val input=value.trim()
    if(input.isEmpty()) return if(field=="phone") "请填写联系电话（11 位数字）" else null
    return when {
        field=="phone" && !Regex("[0-9]{11}").matches(input) -> "联系电话须为 11 位数字"
        field=="email" && (input.length>254 || !Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(input)) -> "电子邮箱格式不正确，请输入如 name@example.com 的邮箱"
        else -> null
    }
}

internal fun customerMembershipDetails(values: Map<String,String>): JsonObject = buildJsonObject {
    val isMember=values["isMember"]=="true"
    put("isMember",isMember)
    values.forEach { (key,value) ->
        if(key in setOf("contactName","phone","email") || key in setOf("membershipNumber","membershipExpiresOn") && isMember)
            if(value.isNotBlank()) put(key,value.trim())
    }
}
/** 商城订单的 13 个字段（授权键仍覆盖全部 mall 白名单，但订单录入只展示这 13 项）。 */
internal val mallInputFields = listOf("订单编号", "收货人", "手机号", "收货地址", "交易单号", "快递公司",
    "快递单号", "商品信息", "订单金额", "实付金额", "订单状态", "下单时间", "支付状态")

/** 会员详情扩展的 4 个字段，按后端契约落在 mall_records 的中文键上。 */
internal val membershipExtraFields = listOf("会员备注", "会员权益已省金额", "活动参与次数", "未中奖次数")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomerCreateScreen(repository:CustomerRepository,onBack:()->Unit,onSaved:(String)->Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("PERSONAL") }
    var source by remember { mutableStateOf("OFFLINE") }
    var sourceDetail by remember { mutableStateOf("") }
    var sourceId by remember { mutableStateOf("") }
    val generatedId=remember { UUID.randomUUID().toString() }
    val values=remember { mutableStateMapOf<String,String>() }
    val memberExtras=remember { mutableStateMapOf<String,String>() }
    val mall=remember { mutableStateListOf<Map<String,String>>() }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var submitted by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    fun save() {
        if(busy)return
        submitted=true
        if(name.isBlank()) {error="请填写客户名称";return}
        customerContactFields.firstNotNullOfOrNull { (field,_) -> customerContactError(field,values[field].orEmpty()) }?.let { error=it;return }
        if(source=="OTHER" && sourceDetail.isBlank()) {error="请填写具体来源";return}
        busy=true;error=null
        val details=buildJsonObject {
            customerMembershipDetails(values).forEach { (key,value)->put(key,value) }
            if(source=="OTHER") put("sourceDetail",sourceDetail.trim())
            put("mallRecords",buildJsonArray {
                val extras=if(values["isMember"]=="true") memberExtras.filterValues { it.isNotBlank() } else emptyMap()
                if(extras.isNotEmpty()) add(buildJsonObject { extras.forEach { (k,v)->put(k,v.trim()) } })
                mall.forEach { row->add(buildJsonObject {row.forEach { (k,v)->if(v.isNotBlank())put(k,v.trim()) }}) }
            })
        }
        scope.launch {
            try { onSaved(repository.create(CustomerCreateCommand(name.trim(),type,source,sourceId.trim().ifBlank {generatedId},details)).id) }
            catch(cancelled:CancellationException) { throw cancelled }
            catch(failure:Exception) {error=(failure as? ApiException)?.friendlyMessage() ?: "保存客户失败"}
            finally {busy=false}
        }
    }
    BackHandler(enabled=!busy,onBack=onBack)
    Column(Modifier.fillMaxSize().background(PandoraTheme.colors.appBackground)) {
        PandoraTopBar("新增客户",onBack={if(!busy)onBack()})
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(PandoraSpacing.space16),
            verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
            PandoraPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
                    Text("基本信息",style=PandoraTypography.labelLarge)
                    PandoraTextField(name,{name=it},Modifier.fillMaxWidth(),label={Text("客户名称")},enabled=!busy)
                    Text("客户类型",style=PandoraTypography.labelLarge)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
                        listOf("PERSONAL" to "个人","ENTERPRISE" to "企业").forEach { (key,label)->PandoraChoiceChip(label,type==key,{if(!busy)type=key},enabled=!busy) }
                    }
                    Text("来源",style=PandoraTypography.labelLarge)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
                        listOf("OFFLINE" to "线下","MALL" to "商城","TICKETING" to "票务","OTHER" to "其他").forEach { (key,label)->PandoraChoiceChip(label,source==key,{if(!busy)source=key},enabled=!busy) }
                    }
                    if(source=="OTHER") PandoraTextField(sourceDetail,{sourceDetail=it;error=null},Modifier.fillMaxWidth(),
                        label={Text("具体来源（必填）")},singleLine=true,enabled=!busy,isError=submitted && sourceDetail.isBlank())
                    PandoraTextField(sourceId,{sourceId=it},Modifier.fillMaxWidth(),label={Text("来源客户编号（选填）")},enabled=!busy)
                    customerContactFields.forEach { (field,label) ->
                        val issue=customerContactError(field,values[field].orEmpty())
                        PandoraTextField(values[field].orEmpty(),{values[field]=it;error=null},Modifier.fillMaxWidth(),
                            label={Text(if(field=="phone") "$label（必填）" else if(field=="email") "$label（选填）" else label)},singleLine=true,enabled=!busy,isError=issue!=null && (submitted || values[field].orEmpty().isNotEmpty()),
                            supportingText=if(issue!=null && (submitted || values[field].orEmpty().isNotEmpty())) ({Text(issue)}) else null,
                            keyboardOptions=KeyboardOptions(keyboardType=when(field) {"phone"->KeyboardType.Phone;"email"->KeyboardType.Email;else->KeyboardType.Text}))
                    }
                }
            }
            CustomerProfileInputs(values,memberExtras,busy)
            mall.forEachIndexed { index,row ->
                key(index) { CustomerMallInputs(index,row,busy,{field,value->mall[index]=row+(field to value)},{mall.removeAt(index)}) }
            }
            CrmAction("添加商城与订单信息",{mall.add(emptyMap())},Modifier.fillMaxWidth(),enabled=!busy)
            error?.let {Text(it,color=PandoraTheme.colors.error,style=PandoraTypography.bodyMedium)}
            CrmAction(if(busy)"正在保存…" else "保存客户",{save()},Modifier.fillMaxWidth(),primary=true,enabled=!busy)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerProfileInputs(values:MutableMap<String,String>,memberExtras:MutableMap<String,String>,busy:Boolean) {
    var choosingDate by remember { mutableStateOf(false) }
    PandoraPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
            Text("会员详情",style=PandoraTypography.labelLarge)
            Text("是否为会员",style=PandoraTypography.labelLarge)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
                listOf(false to "否",true to "是").forEach { (member,label) ->
                    PandoraChoiceChip(label,(values["isMember"]=="true")==member,{
                        if(!busy) {
                            values["isMember"]=member.toString()
                            if(!member) { values.remove("membershipNumber");values.remove("membershipExpiresOn");choosingDate=false }
                        }
                    },enabled=!busy)
                }
            }

            if(values["isMember"]=="true") {
                    val field="membershipExpiresOn"
                    CrmAction(
                        values[field]?.takeIf { it.isNotBlank() } ?: "选择会员到期日",
                        { if(!busy) choosingDate=true }, Modifier.fillMaxWidth(), enabled=!busy,
                    )
                    if(!values[field].isNullOrBlank()) CrmAction("清空会员到期日",{values.remove(field)},Modifier.fillMaxWidth(),enabled=!busy)
                    PandoraTextField(values["membershipNumber"].orEmpty(),{values["membershipNumber"]=it},Modifier.fillMaxWidth(),label={Text("会员编号（选填）")},singleLine=true,enabled=!busy)
                    membershipExtraFields.forEach { field ->
                        PandoraTextField(memberExtras[field].orEmpty(),{memberExtras[field]=it},Modifier.fillMaxWidth(),
                            label={Text("$field（选填）")},singleLine=true,enabled=!busy)
                    }
            }
        }
    }
    if(choosingDate) {
        val current=runCatching { LocalDate.parse(values["membershipExpiresOn"]) }.getOrNull() ?: LocalDate.now()
        DateWheelDialog(DemoDate(current.year,current.monthValue,current.dayOfMonth),{choosingDate=false},{chosen ->
            values["membershipExpiresOn"]=LocalDate.of(chosen.year,chosen.month,chosen.day).toString()
            choosingDate=false
        })
    }
}

@Composable
private fun CustomerMallInputs(index:Int,row:Map<String,String>,busy:Boolean,onValue:(String,String)->Unit,onRemove:()->Unit) {
    PandoraPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
            Text("商城与订单 ${index+1}",style=PandoraTypography.labelLarge)
            mallInputFields.forEach { field->PandoraTextField(row[field].orEmpty(),{onValue(field,it)},Modifier.fillMaxWidth(),label={Text(field)},enabled=!busy) }
            CrmAction("移除此条信息",onRemove,Modifier.fillMaxWidth(),destructive=true,enabled=!busy)
        }
    }
}

internal val followupMethodOptions = listOf("PHONE" to "电话", "WECHAT" to "微信", "IN_PERSON" to "当面沟通",
    "EMAIL" to "邮件", "OTHER" to "其他")
internal val activityTypeOptions = listOf("VISIT" to "参访", "SALON" to "沙龙", "SERVICE" to "服务", "OTHER" to "其他")

/** 业务时区下的日期+时间转 ISO instant（后端 CrmFollowupCreate.occurredAt 契约）。 */
internal fun recordInstant(date: LocalDate, time: String, timezone: String?): String = runCatching {
    LocalDateTime.parse("${date.toString()}T${time.ifBlank { "00:00" }}")
        .atZone(ZoneId.of(timezone ?: "Asia/Shanghai")).toInstant().toString()
}.getOrNull() ?: ""

/** 跟进校验：下次联系时间必须晚于发生时间（与 Web validateTimes 一致）。 */
internal fun followupValidationError(occurredAt: String, nextContactAt: String): String? {
    val occurred = runCatching { java.time.Instant.parse(occurredAt) }.getOrNull()
        ?: return "请选择有效的发生时间"
    if (nextContactAt.isBlank()) return null
    val next = runCatching { java.time.Instant.parse(nextContactAt) }.getOrNull()
        ?: return "下次联系时间无效"
    if (!next.isAfter(occurred)) return "下次联系时间必须晚于发生时间"
    return null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomerRecordCreateDialog(repository: CustomerRepository, customerId: String, kind: String,
    timezone: String?, onClose: () -> Unit, onSaved: () -> Unit) {
    var occurredDate by remember { mutableStateOf(LocalDate.now(ZoneId.of(timezone ?: "Asia/Shanghai"))) }
    var occurredTime by remember { mutableStateOf("09:00") }
    var method by remember { mutableStateOf("PHONE") }
    var methodDetail by remember { mutableStateOf("") }
    var activityType by remember { mutableStateOf("VISIT") }
    var typeDetail by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var choosingDate by remember { mutableStateOf(false) }
    var choosingTime by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val isFollowup = kind == "followups"
    fun save() {
        if (busy) return
        val occurredAt = recordInstant(occurredDate, occurredTime, timezone)
        if (isFollowup) {
            if (method == "OTHER" && methodDetail.isBlank()) { error = "请填写具体跟进方式"; return }
            if (content.isBlank()) { error = "请填写跟进内容"; return }
        } else {
            if (activityType == "OTHER" && typeDetail.isBlank()) { error = "请填写具体活动方式"; return }
            if (title.isBlank()) { error = "请填写活动名称"; return }
        }
        busy = true; error = null
        val requestId = UUID.randomUUID().toString()
        scope.launch {
            try {
                if (isFollowup) {
                    // 选择“其他”时直接用具体跟进方式作为跟进方式保存。
                    val submittedMethod = if (method == "OTHER") methodDetail.trim() else method
                    repository.createFollowup(customerId, CustomerFollowupCommand(
                        requestId, occurredAt, submittedMethod, content.trim(),
                        feedback.takeIf { it.isNotBlank() }?.trim(), outcome.takeIf { it.isNotBlank() }?.trim()))
                } else {
                    // 选择“其他”时直接用具体活动方式作为活动类型保存。
                    val submittedType = if (activityType == "OTHER") typeDetail.trim() else activityType
                    repository.createActivity(customerId, CustomerActivityCommand(
                        submittedType, title.trim(), occurredDate.toString(), note.takeIf { it.isNotBlank() }?.trim()))
                }
                onSaved()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                error = (failure as? ApiException)?.friendlyMessage() ?: "保存失败，请稍后重试"
            } finally { busy = false }
        }
    }
    val colors = PandoraTheme.colors
    Dialog(onDismissRequest = { if (!busy) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !busy, dismissOnClickOutside = !busy)) {
        Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding().padding(vertical = PandoraSpacing.space24), contentAlignment = Alignment.Center) {
            PandoraOverlaySurface(Modifier.padding(horizontal = PandoraSpacing.space16)
                .widthIn(max = PandoraDimensions.dialogMaxWidth).fillMaxWidth().fillMaxHeight(.82f)) {
                Column(Modifier.fillMaxSize().padding(horizontal = PandoraSpacing.space16, vertical = PandoraSpacing.space12)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isFollowup) "新增跟进记录" else "新增活动记录",
                            Modifier.weight(1f), style = PandoraTypography.titleMedium)
                        PandoraIconButton(Icons.Default.Close, "关闭", onClick = onClose, enabled = !busy)
                    }
                    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space4)) {
                            Text("记录时间", Modifier.weight(1f), style = PandoraTypography.labelLarge)
                            TextButton(onClick = { choosingDate = true }, enabled = !busy,
                                contentPadding = PaddingValues(horizontal = PandoraSpacing.space4)) {
                                Text(occurredDate.toString(), style = PandoraTypography.bodyMedium, color = colors.primary)
                            }
                            TextButton(onClick = { choosingTime = true }, enabled = !busy,
                                contentPadding = PaddingValues(horizontal = PandoraSpacing.space4)) {
                                Text(occurredTime, style = PandoraTypography.bodyMedium, color = colors.primary)
                            }
                        }
                        PandoraDivider()
                        Text(if (isFollowup) "跟进方式" else "活动类型", style = PandoraTypography.labelLarge)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space4)) {
                            val options = if (isFollowup) followupMethodOptions else activityTypeOptions
                            options.forEach { (key, label) ->
                                val checked = key == if (isFollowup) method else activityType
                                Surface(onClick = { if (isFollowup) method = key else activityType = key },
                                    enabled = !busy, shape = PandoraShapes.pill,
                                    modifier = Modifier.heightIn(min = PandoraDimensions.chipButtonHeight)
                                        .semantics { selected = checked },
                                    color = if (checked) colors.primaryContainer else colors.surface,
                                    border = if (checked) null else BorderStroke(1.dp, colors.border)) {
                                    Box(Modifier.padding(horizontal = PandoraSpacing.space8, vertical = PandoraSpacing.space4),
                                        contentAlignment = Alignment.Center) {
                                        Text(label, style = PandoraTypography.caption, color = if (checked) colors.textPrimary else colors.textSecondary,
                                            maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                        if (isFollowup) {
                            if (method == "OTHER") PandoraTextField(methodDetail, { methodDetail = it }, Modifier.fillMaxWidth(),
                                label = { Text("具体跟进方式（必填）") }, singleLine = true, enabled = !busy)
                            Text("跟进内容（必填）", style = PandoraTypography.labelLarge)
                            PandoraTextField(content, { content = it }, Modifier.fillMaxWidth(), placeholder = { Text("记录本次跟进的主要内容") },
                                minLines = 4, enabled = !busy)
                            Text("客户反馈（选填）", style = PandoraTypography.labelLarge)
                            PandoraTextField(feedback, { feedback = it }, Modifier.fillMaxWidth(), placeholder = { Text("记录客户意见或需求") }, minLines = 2, enabled = !busy)
                            Text("处理结果（选填）", style = PandoraTypography.labelLarge)
                            PandoraTextField(outcome, { outcome = it }, Modifier.fillMaxWidth(), placeholder = { Text("记录本次处理结果") }, minLines = 2, enabled = !busy)
                        } else {
                            if (activityType == "OTHER") PandoraTextField(typeDetail, { typeDetail = it }, Modifier.fillMaxWidth(),
                                label = { Text("具体活动方式（必填）") }, singleLine = true, enabled = !busy)
                            PandoraTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("活动名称（必填）") }, singleLine = true, enabled = !busy)
                            PandoraTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("活动说明（选填）") }, minLines = 4, enabled = !busy)
                        }
                    }
                    error?.let { Text(it, color = colors.error, style = PandoraTypography.bodyMedium,
                        modifier = Modifier.padding(top = PandoraSpacing.space8)) }
                    Row(Modifier.fillMaxWidth().padding(top = PandoraSpacing.space12),
                        horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
                        PandoraButton("取消", onClose, Modifier.weight(1f), variant = PandoraButtonVariant.Secondary, enabled = !busy)
                        PandoraButton("保存记录", { save() }, Modifier.weight(1f), enabled = !busy,
                            loading = busy, loadingText = "保存中…")
                    }
                }
            }
        }
    }
    if (choosingDate) DateWheelDialog(
        DemoDate(occurredDate.year, occurredDate.monthValue, occurredDate.dayOfMonth), { choosingDate = false }, { chosen ->
            occurredDate = LocalDate.of(chosen.year, chosen.month, chosen.day)
            choosingDate = false
        })
    if (choosingTime) {
        val parts = occurredTime.split(":")
        val initialMinute = (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
        TimeWheelDialog(initialMinute, { choosingTime = false }, { minute ->
            occurredTime = "%02d:%02d".format(minute / 60, minute % 60)
            choosingTime = false
        })
    }
}
