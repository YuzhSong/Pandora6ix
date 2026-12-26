package com.pandora6ix.app.ui.crm

import android.icu.text.AlphabeticIndex
import android.icu.text.Collator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.pandora6ix.app.data.*
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val customerLetters = ('A'..'Z').map(Char::toString) + "#"
private val nameIndex = AlphabeticIndex<Unit>(Locale.SIMPLIFIED_CHINESE)
    .addLabels(Locale.ENGLISH).buildImmutableIndex()

private fun sectionsFor(customers: List<CustomerSummary>): Map<String, List<CustomerSummary>> {
    val collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)
    val groups = customers.sortedWith { first, second -> collator.compare(first.name.trim(), second.name.trim()) }
        .groupBy { customer ->
            val label = nameIndex.getBucket(nameIndex.getBucketIndex(customer.name.trim()))?.label
            label?.takeIf { it in customerLetters } ?: "#"
        }
    return customerLetters.mapNotNull { letter -> groups[letter]?.let { letter to it } }.toMap()
}

private fun customerSearchTerm(input: String): String = mentionSearchKeyword(input) ?: input.trim()

internal data class CustomerDirectoryUiState(
    val capabilities: CustomerCapabilities?,
    val ownership: String,
    val keyword: String,
    val customers: List<CustomerSummary>?,
    val error: String?,
    val memberFilter: Boolean? = null,
)

@Composable
internal fun CustomerDirectoryContent(
    state: CustomerDirectoryUiState,
    onBack: () -> Unit,
    onScope: (String) -> Unit,
    onKeyword: (String) -> Unit,
    onRetry: () -> Unit,
    onCustomer: (String) -> Unit,
    onCreate: (() -> Unit)? = null,
    onAllocate: ((String) -> Unit)? = null,
    onMembership: (Boolean?) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    val term = customerSearchTerm(state.keyword)
    val sections = remember(state.customers, state.memberFilter, term) {
        state.customers?.let { customers ->
            sectionsFor(customers.filter { customer ->
                (state.memberFilter == null || customer.isMember == state.memberFilter) &&
                    (customer.name.contains(term, ignoreCase = true) ||
                        customer.sourceCustomerId?.contains(term, ignoreCase = true) == true)
            })
        }
    }
    val matches = remember(sections) { sections?.values?.flatten() }
    CustomerPageFrame {
        PandoraTopBar("客户", onBack = onBack) {
            onCreate?.let { PandoraIconButton(Icons.Default.Add, "新增客户", it) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = PandoraSpacing.pageHorizontal),
            verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
            PandoraPanel(Modifier.fillMaxWidth(), tone = PandoraPanelTone.White,
                contentPadding = PaddingValues(horizontal = PandoraSpacing.space8)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val search: @Composable (Modifier) -> Unit = { width ->
                        MentionSearchField(state.keyword, onKeyword, "搜索客户", width,
                            clearOnClose = false, compactToolbar = true) { close ->
                            CustomerSearchResults(matches, state.error, onRetry) { customerId ->
                                close()
                                onCustomer(customerId)
                            }
                        }
                    }
                    if (maxWidth < 330.dp && LocalDensity.current.fontScale >= 1.5f) {
                        Column(horizontalAlignment = Alignment.End) {
                            search(Modifier.fillMaxWidth())
                            CustomerFilters(state, onScope, onMembership)
                        }
                    } else Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PandoraGrid.gutter),
                        verticalAlignment = Alignment.CenterVertically) {
                        search(Modifier.weight(1f))
                        CustomerFilters(state, onScope, onMembership)
                    }
                }
            }
            CrmSectionTitle("客户目录")
        }
        when {
            state.error != null -> Box(Modifier.padding(PandoraSpacing.space16)) {
                CrmStatePanel(state.error, onRetry = onRetry)
            }
            sections == null -> Box(Modifier.padding(PandoraSpacing.space16)) {
                CrmStatePanel("正在加载客户档案…", loading = true)
            }
            sections.isEmpty() -> Box(Modifier.padding(PandoraSpacing.space16)) {
                val message = if (state.memberFilter == null && term.isEmpty()) "暂无可查看的客户" else "未找到匹配的客户"
                CrmStatePanel(message)
            }
            else -> key(state.ownership, state.memberFilter, term) {
                CustomerAlphabeticalList(sections, onCustomer, onAllocate, listState, Modifier.weight(1f), showIndex = term.isEmpty())
            }
        }
    }
}

@Composable
private fun CustomerAlphabeticalList(
    sections: Map<String, List<CustomerSummary>>,
    onCustomer: (String) -> Unit,
    onAllocate: ((String) -> Unit)?,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    showIndex: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    var jump by remember { mutableStateOf<Job?>(null) }
    val sectionPositions = remember(sections) {
        var position = 0
        sections.mapValues { (_, customers) -> position.also { position += customers.size + 1 } }
    }
    Box(modifier.fillMaxWidth().padding(horizontal = PandoraSpacing.pageHorizontal)
        .padding(top = PandoraSpacing.space12)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().clipToBounds(),
            contentPadding = PaddingValues(end = if (showIndex) PandoraSpacing.space24 else 0.dp,
                bottom = PandoraSpacing.space16),
            verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12),
        ) {
            sections.forEach { (letter, customers) ->
                item(key = "letter:$letter", contentType = "letter") {
                    Text(letter, style = PandoraTypography.labelLarge, color = PandoraTheme.colors.primary,
                        modifier = Modifier.padding(start = PandoraSpacing.space4, top = PandoraSpacing.space4)
                            .semantics { heading() }.testTag("customer-section-$letter"))
                }
                items(customers, key = { "customer:${it.id}" }, contentType = { "customer" }) { customer ->
                    CustomerSummaryCard(customer, { onCustomer(customer.id) },
                        onAllocate?.let { allocate -> { allocate(customer.id) } })
                }
            }
        }
        if (showIndex) CustomerLetterIndex(sectionPositions.keys, Modifier.align(Alignment.CenterEnd)) { letter ->
            val position = sectionPositions[letter] ?: return@CustomerLetterIndex
            jump?.cancel()
            jump = scope.launch { listState.scrollToItem(position) }
        }
    }
}

@Composable
private fun CustomerLetterIndex(
    available: Set<String>,
    modifier: Modifier = Modifier,
    onLetter: (String) -> Unit,
) {
    val colors = PandoraTheme.colors
    val currentJump by rememberUpdatedState(onLetter)
    var selected by remember { mutableStateOf<Int?>(null) }
    BoxWithConstraints(modifier.heightIn(max = 486.dp).fillMaxHeight()) {
        val rowHeight = maxHeight / customerLetters.size
        Row(
            Modifier.width(PandoraSpacing.space24).fillMaxHeight().align(Alignment.CenterEnd).testTag("customer-letter-index")
                .pointerInput(available) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        try {
                            var pointer = down
                            while (pointer.pressed) {
                                val index = (pointer.position.y / size.height * customerLetters.size)
                                    .toInt().coerceIn(customerLetters.indices)
                                if (selected != index) {
                                    selected = index
                                    val target = customerLetters.drop(index).firstOrNull { it in available }
                                        ?: customerLetters.lastOrNull { it in available }
                                    target?.let(currentJump)
                                }
                                pointer.consume()
                                pointer = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            }
                        } finally {
                            selected = null
                        }
                    }
                },
        ) {
            Column(Modifier.fillMaxSize()) {
                customerLetters.forEachIndexed { index, letter ->
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(letter, style = PandoraTypography.caption,
                            color = if (index == selected || letter in available) colors.primary else colors.textTertiary,
                            maxLines = 1)
                    }
                }
            }
        }
        selected?.let { index ->
            val bubbleSize = PandoraSpacing.space40
            val offset = (rowHeight * (index + 0.5f) - bubbleSize / 2)
                .coerceIn(0.dp, (maxHeight - bubbleSize).coerceAtLeast(0.dp))
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = -PandoraSpacing.space32, y = offset)
                    .size(bubbleSize).background(colors.primary, PandoraShapes.medium).testTag("customer-letter-bubble"),
                contentAlignment = Alignment.Center,
            ) {
                Text(customerLetters[index], style = PandoraTypography.titleSmall, color = colors.textOnPrimary)
            }
        }
    }
}

@Composable
private fun CustomerSearchResults(
    customers: List<CustomerSummary>?,
    error: String?,
    onRetry: () -> Unit,
    onCustomer: (String) -> Unit,
) {
    var expandedGroup by remember { mutableStateOf<String?>(null) }
    when {
        error != null -> TextButton(onRetry) { Text("客户加载失败，重试") }
        customers == null -> Text("正在加载客户…", Modifier.padding(PandoraSpacing.space12))
        customers.isEmpty() -> Text("没有匹配的客户", Modifier.padding(PandoraSpacing.space12))
        else -> {
            customers.groupBy { it.ownerUserId.orEmpty() }.forEach { (ownerId, customers) ->
                val isExpanded = ownerId == expandedGroup
                val owner = customers.first().ownerName ?: "未分配"
                Row(
                    Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.touchTarget)
                        .semantics { stateDescription = if (isExpanded) "已展开" else "已折叠" }
                        .clickable { expandedGroup = if (isExpanded) null else ownerId }
                        .padding(horizontal = PandoraSpacing.space12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    Spacer(Modifier.width(PandoraSpacing.space4))
                    Text(owner, Modifier.weight(1f), style = PandoraTypography.labelLarge)
                    Text("${customers.size} 位", style = PandoraTypography.caption)
                }
                if (isExpanded) {
                    key(ownerId) {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = PandoraDimensions.touchTarget * 2)) {
                            items(customers, key = { it.id }) { customer ->
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.touchTarget)
                                        .clickable { onCustomer(customer.id) }
                                        .padding(start = PandoraSpacing.space24, end = PandoraSpacing.space12),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) { Text(customer.name, style = PandoraTypography.bodyMedium) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerFilters(
    state: CustomerDirectoryUiState,
    onScope: (String) -> Unit,
    onMembership: (Boolean?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val scopes = state.capabilities?.let(::customerScopes).orEmpty()
    val defaultScope = scopes.firstOrNull()?.first
    val count = (if (state.ownership != defaultScope && defaultScope != null) 1 else 0) +
        (if (state.memberFilter != null) 1 else 0)
    Box {
        PandoraButton(onClick = { expanded = true }, modifier = if (LocalDensity.current.fontScale <= 1.2f)
                Modifier.height(PandoraDimensions.searchFieldHeight) else Modifier,
            variant = PandoraButtonVariant.Text, size = PandoraButtonSize.Compact) {
            Text(if (count == 0) "筛选" else "筛选 ($count)", style = PandoraTypography.labelLarge)
            Icon(Icons.Default.ArrowDropDown, null, Modifier.size(PandoraDimensions.iconSmall))
        }
        PandoraDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            if (scopes.size > 1) {
                Text("客户范围", Modifier.padding(horizontal = PandoraSpacing.space12), style = PandoraTypography.labelLarge)
                scopes.forEach { (scope, label) ->
                    DropdownMenuItem(
                        text = { Text(if (state.ownership == scope) "✓ $label" else label) },
                        onClick = { expanded = false; onScope(scope) },
                    )
                }
                HorizontalDivider()
            }
            Text("会员状态", Modifier.padding(horizontal = PandoraSpacing.space12), style = PandoraTypography.labelLarge)
            listOf(null to "全部会员状态", true to "会员", false to "非会员").forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(if (state.memberFilter == value) "✓ $label" else label) },
                    onClick = { expanded = false; onMembership(value) },
                )
            }
        }
    }
}
