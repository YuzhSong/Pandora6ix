package com.pandora6ix.app.ui.crm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomerDirectoryContent(
    state: CustomerDirectoryUiState, onBack: () -> Unit, onScope: (String) -> Unit,
    onKeyword: (String) -> Unit, onSearch: () -> Unit, onRefresh: () -> Unit,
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
                        CrmSectionTitle("查找客户")
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
                            PandoraTextField(state.keyword, onKeyword, Modifier.weight(1f),
                                label = { Text("客户名称") }, singleLine = true,
                                leadingIcon = { Icon(Icons.Default.Search, null) })
                            CrmAction("搜索", onSearch, primary = true)
                        }
                        state.capabilities?.let { capabilities ->
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
                                verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
                                customerScopes(capabilities).forEach { (scope, label) ->
                                    CrmChoice(label, scope == state.ownership, { onScope(scope) })
                                }
                            }
                        }
                    }
                }
            }
            when {
                state.error != null -> item { CrmStatePanel(state.error, onRetry = onRefresh) }
                state.page == null -> item { CrmStatePanel("正在加载客户档案…", loading = true) }
                state.page.items.isEmpty() -> item { CrmStatePanel("暂无可查看的客户") }
                else -> {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            CrmSectionTitle("客户列表")
                            Spacer(Modifier.weight(1f))
                            Text("本页 ${state.page.items.size} 位", style = PandoraTypography.caption, color = PandoraTheme.colors.textSecondary)
                        }
                    }
                    items(state.page.items, key = { it.id }) { customer ->
                        CustomerSummaryCard(customer, { onCustomer(customer.id) },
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
