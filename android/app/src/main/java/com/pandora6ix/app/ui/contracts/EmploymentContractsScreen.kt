package com.pandora6ix.app.ui.contracts

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContract
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pandora6ix.app.data.ApiClient
import com.pandora6ix.app.data.ApiException
import com.pandora6ix.app.data.RecipientDto
import com.pandora6ix.app.data.UserRepository
import com.pandora6ix.app.ui.calendar.RecipientOrganizationGroup
import com.pandora6ix.app.ui.calendar.recipientOrganizationTree
import com.pandora6ix.app.ui.components.PandoraEmptyState
import com.pandora6ix.app.ui.components.PandoraPanel
import com.pandora6ix.app.ui.components.PandoraTopBar
import com.pandora6ix.app.ui.components.RemoteAvatar
import com.pandora6ix.app.ui.theme.PandoraSpacing
import com.pandora6ix.app.ui.theme.PandoraTheme
import com.pandora6ix.app.ui.theme.PandoraTypography
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.IOException

private const val CONTRACTS_PATH = "/employment-contracts"

@Serializable
private data class EmploymentContract(
    val id: String,
    val title: String,
    val startDate: String,
    val endDate: String,
    val expiry: String,
    val attachmentName: String? = null
) {
    val statusLabel get() = when (expiry) {
        "UPCOMING" -> "未开始"
        "ACTIVE" -> "有效"
        "EXPIRING" -> "30 天内到期"
        "EXPIRED" -> "已到期"
        else -> "未知"
    }
}

@Composable
internal fun EmploymentContractsScreen(api: ApiClient, userId: String, userRepo: UserRepository, onClose: () -> Unit) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val directoryScroll = rememberLazyListState()
    val back = { if (selectedId == null) onClose() else selectedId = null }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        ContractLoad({ api.get("$CONTRACTS_PATH/people", ListSerializer(RecipientDto.serializer())) },
            loadingHeader = { PandoraTopBar("劳动合同", onBack = back) }) { people ->
            val selected = people.firstOrNull { it.id == selectedId }
            if (selected != null) {
                key(selected.id) { PersonContracts(api, selected, back) }
            } else {
                PandoraTopBar("劳动合同", onBack = back)
                val orderedPeople = remember(people, userId) { people.sortedBy { it.id != userId } }
                val groups = remember(orderedPeople) { recipientOrganizationTree(orderedPeople) }
                if (groups.isEmpty()) {
                    PandoraEmptyState("暂无可查看的人员", Modifier.fillMaxSize())
                } else {
                    LazyColumn(state = directoryScroll, contentPadding = PaddingValues(PandoraSpacing.space16)) {
                        contractGroups(groups, 0, expanded, userId, userRepo, { group ->
                            expanded = ArrayList(expanded).apply {
                                if (!remove(group)) add(group)
                            }
                        }, { selectedId = it })
                    }
                }
            }
        }
    }
}

private fun LazyListScope.contractGroups(
    groups: List<RecipientOrganizationGroup>,
    depth: Int,
    expanded: List<String>,
    userId: String,
    userRepo: UserRepository,
    onToggle: (String) -> Unit,
    onSelect: (String) -> Unit
) {
    for (group in groups) {
        val open = group.key in expanded
        item(group.key) {
            DirectoryRow(group.name, depth, open) { onToggle(group.key) }
        }
        if (open) {
            items(group.members, key = { "person:${it.id}" }) { person ->
                val name = if (person.id == userId) "${person.displayName}（本人）" else person.displayName
                ContractMemberRow(person, name, depth + 1, userRepo) { onSelect(person.id) }
            }
            contractGroups(group.children, depth + 1, expanded, userId, userRepo, onToggle, onSelect)
        }
    }
}

@Composable
private fun DirectoryRow(label: String, depth: Int, expanded: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(start = (depth * 20).dp + PandoraSpacing.space8, end = PandoraSpacing.space8)
            .heightIn(min = 50.dp),
        horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (expanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
            if (expanded) "收起" else "展开",
            tint = PandoraTheme.colors.textSecondary
        )
        Text(label, Modifier.weight(1f), style = PandoraTypography.titleSmall)
    }
}

@Composable
private fun ContractMemberRow(person: RecipientDto, name: String, depth: Int, userRepo: UserRepository, onClick: () -> Unit) {
    PandoraPanel(
        modifier = Modifier.fillMaxWidth()
            .padding(start = (depth * 20).dp, bottom = PandoraSpacing.space8),
        contentPadding = PaddingValues(PandoraSpacing.space12),
        onClick = onClick
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space12),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RemoteAvatar(person.id, person.displayName, 36.dp, 16.sp, userRepo)
            Text(name, Modifier.weight(1f), style = PandoraTypography.bodyLarge)
            Icon(Icons.Default.ChevronRight, null, tint = PandoraTheme.colors.textTertiary)
        }
    }
}

@Composable
private fun PersonContracts(api: ApiClient, person: RecipientDto, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDownload by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf<String?>(null) }
    val download = rememberLauncherForActivityResult(ContractCreateDocument()) { uri ->
        val id = pendingDownload
        pendingDownload = null
        if (uri != null && id != null) {
            saving = true
            scope.launch {
                try {
                    val bytes = contractAttachment(api, id)
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: throw IOException("无法打开保存位置")
                        output.use { it.write(bytes) }
                    }
                    downloadMessage = "附件已保存"
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    downloadMessage = "附件保存失败，请重试"
                } finally {
                    saving = false
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        val selectedPreview = previewId
        if (selectedPreview == null) {
            PandoraTopBar(person.displayName, onBack = onBack)
        }
        ContractLoad({ api.get("$CONTRACTS_PATH/people/${person.id}", ListSerializer(EmploymentContract.serializer())) },
            loadingHeader = {
                if (selectedPreview != null) {
                    PandoraTopBar("附件预览", onBack = { previewId = null })
                }
            }) { contracts ->
            val preview = contracts.firstOrNull { it.id == selectedPreview && it.attachmentName != null }
            if (selectedPreview != null) {
                val closePreview = { previewId = null }
                if (preview != null) {
                    if(preview.attachmentName.orEmpty().endsWith(".pdf",ignoreCase=true)) {
                        ContractPdfPreview(preview.attachmentName.orEmpty(), { contractAttachment(api, preview.id) }, closePreview)
                    } else ContractWordPreview(api,preview.id,preview.attachmentName.orEmpty(),closePreview)
                } else {
                    BackHandler(onBack = closePreview)
                    PandoraTopBar("合同附件", onBack = closePreview)
                    PandoraEmptyState("暂无附件", Modifier.fillMaxSize())
                }
            } else if (contracts.isEmpty()) {
                PandoraEmptyState("暂无劳动合同", Modifier.fillMaxSize())
            } else {
                (if (saving) "正在保存附件…" else downloadMessage)?.let {
                    Text(it, Modifier.padding(horizontal = PandoraSpacing.space16), color = PandoraTheme.colors.textSecondary)
                }
                LazyColumn(
                    contentPadding = PaddingValues(PandoraSpacing.space16),
                    verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)
                ) {
                    items(contracts, key = { it.id }) { contract ->
                        ContractCard(contract, saving || pendingDownload != null, { previewId = contract.id }) {
                            val name = contract.attachmentName ?: return@ContractCard
                            downloadMessage = null
                            pendingDownload = contract.id
                            try {
                                download.launch(name)
                            } catch (_: android.content.ActivityNotFoundException) {
                                pendingDownload = null
                                downloadMessage = "设备无法打开文件保存界面"
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContractCard(contract: EmploymentContract, saving: Boolean, onPreview: () -> Unit, onDownload: () -> Unit) {
    PandoraPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            Text(contract.title, style = PandoraTypography.titleMedium)
            Text("开始日期  ${contract.startDate}", style = PandoraTypography.bodyMedium)
            Text("到期日期  ${contract.endDate}", style = PandoraTypography.bodyMedium)
            Text("状态  ${contract.statusLabel}", style = PandoraTypography.bodyMedium)
            Text("附件  ${contract.attachmentName ?: "暂无附件"}", style = PandoraTypography.bodyMedium)
            if (contract.attachmentName != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
                    OutlinedButton(onClick = onPreview) { Text("预览") }
                    OutlinedButton(onClick = onDownload, enabled = !saving) { Text("下载") }
                }
            }
        }
    }
}

private suspend fun contractAttachment(api: ApiClient, id: String): ByteArray =
    api.getBytes("$CONTRACTS_PATH/$id/attachment") ?: throw IOException("附件不存在或无权访问")

internal fun contractMediaType(name:String):String = when {
    name.endsWith(".docx",ignoreCase=true)->"application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    name.endsWith(".doc",ignoreCase=true)->"application/msword"
    name.endsWith(".pdf",ignoreCase=true)->"application/pdf"
    else->"application/octet-stream"
}

private class ContractCreateDocument:ActivityResultContract<String,Uri?>() {
    override fun createIntent(context:Context,input:String):Intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE).setType(contractMediaType(input)).putExtra(Intent.EXTRA_TITLE,input)
    override fun parseResult(resultCode:Int,intent:Intent?):Uri? = if(resultCode==android.app.Activity.RESULT_OK) intent?.data else null
}

@Composable
internal fun <T : Any> ContractLoad(
    load: suspend () -> T,
    loadingHeader: @Composable () -> Unit = {},
    content: @Composable (T) -> Unit
) {
    var retry by remember { mutableIntStateOf(0) }
    val result by key(retry) {
        produceState<Result<T>?>(null) {
            value = try {
                Result.success(load())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
        }
    }
    val current = result
    when {
        current == null -> {
            loadingHeader()
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        current.isSuccess -> content(current.getOrThrow())
        else -> {
            loadingHeader()
            val error = current.exceptionOrNull()
            PandoraEmptyState((error as? ApiException)?.friendlyMessage() ?: error?.message ?: "加载失败，请重试",
                Modifier.fillMaxSize(), "重试") { retry++ }
        }
    }
}
