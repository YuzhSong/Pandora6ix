package com.pandora6ix.app.ui.crm

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.pandora6ix.app.data.*
import com.pandora6ix.app.ui.theme.*
import kotlinx.coroutines.CancellationException

/** Optional founder-only section inside the existing task form. */
@Composable
fun CustomerAssignmentFields(repository: CustomerRepository, recipients: List<Pair<String,String>>,
    value: CustomerTaskAssignmentDto?, onChange: (CustomerTaskAssignmentDto?) -> Unit) {
    var open by remember { mutableStateOf(value!=null) }
    var picker by remember { mutableStateOf(false) }
    var keyword by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var cursor by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf<CustomerPage?>(null) }
    var profile by remember { mutableStateOf<CustomerProfile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var fieldsOpen by remember { mutableStateOf(false) }
    LaunchedEffect(picker,search,cursor,revision) {
        if(!picker) return@LaunchedEffect
        page=null; error=null
        try { page=repository.list("all",cursor,search) }
        catch(cancelled: CancellationException) { throw cancelled }
        catch(failure: Exception) { error=(failure as? ApiException)?.friendlyMessage() ?: "加载客户失败" }
    }
    LaunchedEffect(value?.customerId,revision) {
        profile=null
        val id=value?.customerId ?: return@LaunchedEffect
        try { profile=repository.profile(id) }
        catch(cancelled: CancellationException) { throw cancelled }
        catch(failure: Exception) { error=(failure as? ApiException)?.friendlyMessage() ?: "加载客户失败" }
    }
    Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space8)) {
        TextButton(onClick={open=!open}) { Text(if(open) "收起客户分配" else "分配客户（可选）") }
        if(open) {
            Text("客户只有一名负责人；其他任务接收人不会自动获得客户资料。",style=PandoraTypography.caption)
            Row {
                TextButton(onClick={picker=!picker;cursor=null;revision++}) { Text(profile?.name ?: "选择客户") }
                if(value!=null) TextButton(onClick={error=null;revision++}) { Text("刷新客户资料") }
                if(value!=null) TextButton(onClick={onChange(null);profile=null}) { Text("移除客户") }
            }
            if(picker) {
                Row { OutlinedTextField(keyword,{keyword=it},Modifier.weight(1f),label={Text("客户名称")},singleLine=true);TextButton(onClick={search=keyword.trim();cursor=null;revision++}) { Text("搜索") } }
                if(page==null && error==null) CircularProgressIndicator()
                page?.items?.forEach { customer -> TextButton(onClick={
                    profile=null;picker=false
                    onChange(CustomerTaskAssignmentDto(customer.id,-1,"",emptyList()))
                }) { Text(listOfNotNull(customer.name,customer.membershipTier).joinToString(" · ")) } }
                if(page?.items?.isEmpty()==true) Text("没有匹配的客户")
                Row {
                    if(cursor!=null) TextButton(onClick={cursor=null}) { Text("返回第一页") }
                    if(page?.nextCursor!=null) TextButton(onClick={cursor=page?.nextCursor}) { Text("下一页") }
                }
            }
            if(value!=null && profile!=null) {
                val current=profile!!
                // The fetched version, never a fabricated version, accompanies submission.
                LaunchedEffect(current.id,current.version) {
                    if(value.expectedCustomerVersion!=current.version || value.ownerUserId.isEmpty()) {
                        onChange(value.copy(expectedCustomerVersion=current.version,
                            ownerUserId=value.ownerUserId.ifEmpty { current.ownerUserId?.takeIf { id->recipients.any { it.first==id } } ?: "" },
                            visibleFields=if(value.ownerUserId.isEmpty()) current.visibleFields else value.visibleFields,
                            serviceInstruction=value.serviceInstruction ?: current.serviceInstruction))
                    }
                }
                Text("选择客户负责人（任务接收人）",style=PandoraTypography.labelLarge)
                if(recipients.isEmpty()) Text("请先选择任务接收人")
                recipients.forEach { (id,name) -> Row {
                    RadioButton(selected=value.ownerUserId==id,onClick={onChange(value.copy(ownerUserId=id))})
                    TextButton(onClick={onChange(value.copy(ownerUserId=id))}) { Text(name) }
                } }
                if(value.ownerUserId.isNotBlank() && recipients.none { it.first==value.ownerUserId }) Text("原负责人已不在接收人中，请重新选择。",color=MaterialTheme.colorScheme.error)
                OutlinedTextField(value.serviceInstruction.orEmpty(),{onChange(value.copy(serviceInstruction=it))},Modifier.fillMaxWidth(),label={Text("服务说明")})
                TextButton(onClick={fieldsOpen=!fieldsOpen}) { Text("员工可见信息（已选 ${value.visibleFields.size} 项）") }
                if(fieldsOpen) customerGrantOptions.forEach { (field,label)->Row {
                    Checkbox(checked=field in value.visibleFields,onCheckedChange={checked->onChange(value.copy(visibleFields=if(checked) (value.visibleFields+field).distinct() else value.visibleFields-field))})
                    TextButton(onClick={onChange(value.copy(visibleFields=if(field in value.visibleFields) value.visibleFields-field else value.visibleFields+field))}) { Text(label) }
                } }
            }
            error?.let { Text(it,color=MaterialTheme.colorScheme.error);TextButton(onClick={revision++}) { Text("重新加载客户") } }
        }
    }
}
