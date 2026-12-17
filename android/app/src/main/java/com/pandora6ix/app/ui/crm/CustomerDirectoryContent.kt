package com.pandora6ix.app.ui.crm

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.pandora6ix.app.data.*
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*

internal data class CustomerDirectoryUiState(
    val capabilities: CustomerCapabilities?, val ownership: String, val keyword: String,
    val page: CustomerPage?, val error: String?, val pageIndex: Int,
)

@Composable
internal fun CustomerDirectoryContent(
    state: CustomerDirectoryUiState, onBack: () -> Unit, onScope: (String) -> Unit,
    onKeyword: (String) -> Unit, onRetry: () -> Unit,
    onCustomer: (String) -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
    onCreate: (() -> Unit)? = null,
    onAllocate: ((String) -> Unit)? = null,
) {
    Column(Modifier.fillMaxSize().background(PandoraTheme.colors.appBackground)) {
        PandoraTopBar("客户", onBack = onBack) {
            if (onCreate != null) OutlinedIconButton(onCreate) { Icon(Icons.Default.Add, "新增客户") }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(PandoraSpacing.space16),
            verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space16)) {
            item {
                PandoraPanel(Modifier.fillMaxWidth(), tone = PandoraPanelTone.White) {
                    Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space16)) {
                        MentionSearchField(state.keyword, onKeyword, "@ 检索客户", Modifier.fillMaxWidth()) { close ->
                            when {
                                state.error != null -> CrmStatePanel(state.error, onRetry = onRetry)
                                state.page == null -> CrmStatePanel("正在加载客户…", loading = true)
                                state.page.items.isEmpty() -> CrmStatePanel("无匹配客户")
                                else -> state.page.items.forEach { customer ->
                                    TextButton(onClick = { close(); onCustomer(customer.id) }, Modifier.fillMaxWidth()) {
                                        Text(customer.name, Modifier.fillMaxWidth(), color = PandoraTheme.colors.textPrimary)
                                    }
                                }
                            }
                            if (state.page != null && (state.pageIndex > 1 || state.page.nextCursor != null)) {
                                CrmPagination(state.pageIndex, state.pageIndex > 1, state.page.nextCursor != null, onPrevious, onNext)
                            }
                        }
                        state.capabilities?.let { capabilities ->
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
                            ) {
                                customerScopes(capabilities).forEach { (scope, label) ->
                                    CrmChoice(
                                        label, scope == state.ownership, { onScope(scope) },
                                        compact = true, labelStyle = PandoraTypography.caption,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            when {
                state.error != null -> item { CrmStatePanel(state.error, onRetry = onRetry) }
                state.page == null -> item { CrmStatePanel("正在加载客户档案…", loading = true) }
                state.page.items.isEmpty() -> item {
                    CrmStatePanel(if (mentionSearchKeyword(state.keyword).isNullOrEmpty()) "暂无可查看的客户" else "未找到匹配的客户")
                }
                else -> {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            CrmSectionTitle("客户列表")
                            Spacer(Modifier.weight(1f))
                            Text("本页 ${state.page.items.size} 位", style = PandoraTypography.caption, color = PandoraTheme.colors.textSecondary)
                        }
                    }
                    items(state.page.items, key = { it.id }) { customer ->
                        CustomerSummaryCard(customer, { onKeyword(""); onCustomer(customer.id) },
                            onAllocate = onAllocate?.let { allocate -> { allocate(customer.id) } })
                    }
                }
            }
            if (state.page != null && (state.page.items.isNotEmpty() || state.pageIndex > 1)) item {
                CrmPagination(state.pageIndex, state.pageIndex > 1, state.page.nextCursor != null, onPrevious, onNext)
            }
        }
    }
}
