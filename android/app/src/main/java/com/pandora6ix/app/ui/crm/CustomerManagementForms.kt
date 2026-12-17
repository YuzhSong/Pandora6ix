package com.pandora6ix.app.ui.crm

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.pandora6ix.app.data.*
import com.pandora6ix.app.mock.DemoDate
import com.pandora6ix.app.ui.calendar.DateWheelDialog
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.ZoneId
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
            PandoraTopBar("分配客户",onBack=onBack)
            Box(Modifier.padding(PandoraSpacing.space16)) {
                CrmStatePanel(error ?: "正在加载客户资料…",loading=error==null,onRetry=if(error==null)null else ({retry++}))
            }
        }
    }
}

@Composable
internal fun CustomerContactScreen(repository: CustomerRepository, tasks: TaskRepository, profile: CustomerProfile,
    timezone: String?, onBack: () -> Unit, onSaved: () -> Unit) {
    var draft by remember(profile.id) { mutableStateOf(CustomerTaskAssignmentDto(profile.id,profile.version,
        profile.ownerUserId.orEmpty(),profile.visibleFields,profile.serviceInstruction)) }
    var people by remember { mutableStateOf<List<RecipientDto>>(emptyList()) }
    var retry by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var date by remember { mutableStateOf(profile.ownerExpiresAt?.let { runCatching {
        java.time.OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.of(timezone ?: "Asia/Shanghai")).toLocalDate()
    }.getOrNull() }) }
    var choosingDate by remember { mutableStateOf(false) }
    var fieldsOpen by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(tasks,retry) {
        loading=true;loadError=null
        try { people=tasks.recipientCandidates().items.filter { it.businessRank in 1..3 } }
        catch(cancelled:CancellationException) { throw cancelled }
        catch(failure:Exception) { loadError=(failure as? ApiException)?.friendlyMessage() ?: "加载员工失败" }
        finally { loading=false }
    }
    fun save(revoke:Boolean) {
        if(busy)return
        val selectedDate=date
        if(!revoke && (draft.ownerUserId.isBlank() || selectedDate==null)) { error="请选择联系人和有效期";return }
        val expiry=if(revoke) null else contactExpiry(selectedDate!!,timezone)
        if(expiry!=null && !java.time.Instant.parse(expiry).isAfter(java.time.Instant.now())) { error="请选择未来的有效期";return }
        busy=true;error=null
        scope.launch {
            try {
                repository.assign(profile.id,CustomerContactCommand(profile.version,if(revoke)null else draft.ownerUserId,
                    if(revoke)emptyList() else draft.visibleFields,if(revoke)null else draft.serviceInstruction,expiry))
                onSaved()
            } catch(cancelled:CancellationException) { throw cancelled }
            catch(failure:Exception) { error=(failure as? ApiException)?.friendlyMessage() ?: "保存失败，请刷新后重试" }
            finally { busy=false }
        }
    }
    BackHandler(enabled=!busy,onBack=onBack)
    Column(Modifier.fillMaxSize().background(PandoraTheme.colors.appBackground)) {
        PandoraTopBar("分配联系人",onBack={if(!busy)onBack()})
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(PandoraSpacing.space16),
            verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
            PandoraPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
                    Text(profile.name,style=PandoraTypography.titleSmall)
                    Text("有效期至",style=PandoraTypography.labelLarge)
                    CrmAction(date?.toString() ?: "选择有效期",{choosingDate=true},Modifier.fillMaxWidth(),enabled=!busy)
                    CustomerAssignmentEditor(draft,people,fieldsOpen,{fieldsOpen=!fieldsOpen},{if(!busy)draft=it},loading,loadError,{retry++})
                }
            }
            error?.let { Text(it,color=PandoraTheme.colors.error,style=PandoraTypography.bodyMedium) }
            CrmAction(if(busy)"正在保存…" else "保存分配",{save(false)},Modifier.fillMaxWidth(),primary=true,enabled=!busy && !loading && loadError==null)
            if(profile.ownerUserId!=null) CrmAction("撤销分配",{save(true)},Modifier.fillMaxWidth(),destructive=true,enabled=!busy)
        }
    }
    if(choosingDate) {
        val current=date ?: LocalDate.now(ZoneId.of(timezone ?: "Asia/Shanghai"))
        DateWheelDialog(DemoDate(current.year,current.monthValue,current.dayOfMonth),{choosingDate=false},{chosen ->
            date=LocalDate.of(chosen.year,chosen.month,chosen.day);choosingDate=false
        })
    }
}

private val customerInputFields=listOf(
    "contactName" to "客户联系姓名","phone" to "联系电话","email" to "电子邮箱",
    "membershipNumber" to "会员编号","membershipTier" to "会员等级","membershipStatus" to "会员状态",
    "membershipExpiresOn" to "会员到期日")
private val mallInputFields=customerGrantOptions.filter { it.first.startsWith("mall:") }.map { it.first.removePrefix("mall:") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomerCreateScreen(repository:CustomerRepository,onBack:()->Unit,onSaved:(String)->Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("PERSONAL") }
    var source by remember { mutableStateOf("OFFLINE") }
    var sourceId by remember { mutableStateOf("") }
    val generatedId=remember { UUID.randomUUID().toString() }
    val values=remember { mutableStateMapOf<String,String>() }
    val mall=remember { mutableStateListOf<Map<String,String>>() }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    fun save() {
        if(busy)return
        if(name.isBlank()) {error="请填写客户名称";return}
        busy=true;error=null
        val details=buildJsonObject {
            values.forEach { (key,value)->if(value.isNotBlank())put(key,value.trim()) }
            put("mallRecords",buildJsonArray { mall.forEach { row->add(buildJsonObject {row.forEach { (k,v)->if(v.isNotBlank())put(k,v.trim()) }}) } })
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
                        listOf("PERSONAL" to "个人","ENTERPRISE" to "企业").forEach { (key,label)->CrmChoice(label,type==key,{if(!busy)type=key}) }
                    }
                    Text("来源",style=PandoraTypography.labelLarge)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
                        listOf("OFFLINE" to "线下","MALL" to "商城","TICKETING" to "票务","OTHER" to "其他").forEach { (key,label)->CrmChoice(label,source==key,{if(!busy)source=key}) }
                    }
                    PandoraTextField(sourceId,{sourceId=it},Modifier.fillMaxWidth(),label={Text("来源客户编号（选填）")},enabled=!busy)
                }
            }
            CustomerProfileInputs(values,busy)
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
private fun CustomerProfileInputs(values:MutableMap<String,String>,busy:Boolean) {
    var choosingDate by remember { mutableStateOf(false) }
    PandoraPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space12)) {
            Text("联系与会员信息",style=PandoraTypography.labelLarge)
            customerInputFields.forEach { (field,label) ->
                if(field=="membershipStatus") {
                    Text(label,style=PandoraTypography.labelLarge)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
                        listOf("" to "未设置","ACTIVE" to "有效","EXPIRED" to "已到期","SUSPENDED" to "暂停").forEach { (key,text)->
                            CrmChoice(text,values[field].orEmpty()==key,{if(!busy)values[field]=key})
                        }
                    }
                } else if(field=="membershipExpiresOn") {
                    CrmAction(
                        values[field]?.takeIf { it.isNotBlank() } ?: "选择会员到期日",
                        { if(!busy) choosingDate=true }, Modifier.fillMaxWidth(), enabled=!busy,
                    )
                } else PandoraTextField(values[field].orEmpty(),{values[field]=it},Modifier.fillMaxWidth(),label={Text(label)},singleLine=true,enabled=!busy)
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
