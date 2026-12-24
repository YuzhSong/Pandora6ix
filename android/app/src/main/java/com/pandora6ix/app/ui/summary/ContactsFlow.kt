package com.pandora6ix.app.ui.summary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.pandora6ix.app.data.*
import com.pandora6ix.app.ui.calendar.DateWheelDialog
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * 通讯录：承接原任务汇总里的直属下属、组织架构、成员详情与下属日志；
 * 下属日志按工作日期筛选（服务端 from/to），切换筛选重新分页。
 */
@Composable
fun ContactsFlow(
    user: UserDto,
    calendarRepo: CalendarRepository,
    taskRepo: TaskRepository,
    journalRepo: JournalRepository,
    userRepo: UserRepository,
    readOnlyTaskDetail: @Composable (String, () -> Unit) -> Unit,
    journalDetail: @Composable (String, () -> Unit) -> Unit,
    onClose: () -> Unit
) {
    val canManage = user.capabilities.manage && user.capabilities.business
    val people = remember(user.id) {
        SummaryPager<RecipientDto>({ it.id }) { cursor ->
            taskRepo.recipientCandidatePage(cursor = cursor).let { SummaryPage(it.items, it.nextCursor) }
        }
    }
    // 成员详情的“最近日志”用不带日期的下属日志；日志列表页按所选日期另建分页器
    val recentJournals = remember(user.id) { journalPager(journalRepo, null) }
    var range by rememberSaveable(user.id) { mutableStateOf(JournalRange.ALL) }
    var pickedDay by rememberSaveable(user.id) { mutableStateOf<String?>(null) }
    var pickingDay by rememberSaveable(user.id) { mutableStateOf(false) }
    val today = businessTodayKey(user.businessTimezone)
    val bounds = journalRangeBounds(range, today, pickedDay)
    val filteredJournals = remember(user.id, bounds) { if (bounds == null) recentJournals else journalPager(journalRepo, bounds) }

    var page by rememberSaveable(user.id) { mutableStateOf("contacts") }
    var memberId by rememberSaveable(user.id) { mutableStateOf<String?>(null) }
    var memberParent by rememberSaveable(user.id) { mutableStateOf("contacts") }
    var listParent by rememberSaveable(user.id) { mutableStateOf("contacts") }
    var listMemberId by rememberSaveable(user.id) { mutableStateOf<String?>(null) }
    var journalNameQuery by rememberSaveable(user.id) { mutableStateOf("") }
    var directoryRetry by remember(user.id) { mutableIntStateOf(0) }
    var taskId by rememberSaveable(user.id) { mutableStateOf<String?>(null) }
    var journalId by rememberSaveable(user.id) { mutableStateOf<String?>(null) }
    var memberRefresh by remember(user.id) { mutableIntStateOf(0) }
    val uiStates = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val name: (String) -> String = { summaryPersonName(it, user, people.items) }

    LaunchedEffect(canManage) { if (canManage) people.ensureLoaded() }
    LaunchedEffect(page, canManage, filteredJournals) {
        if (!canManage) return@LaunchedEffect
        if (page == "member") recentJournals.ensureLoaded()
        if (page == "journals") filteredJournals.ensureLoaded()
    }

    // The managed endpoint filters dates, not authors. Preserve its authorization and cursor.
    // Resolve names from authorized candidates, then seek the first matching journal page.
    LaunchedEffect(page, canManage, listMemberId, journalNameQuery, filteredJournals, directoryRetry) {
        if (!canManage || page != "journals" || listMemberId != null || journalNameQuery.isBlank()) return@LaunchedEffect
        delay(300)
        snapshotFlow { people.loading }.first { !it }
        if (!people.initialized || people.error != null) people.load()
        while (people.nextCursor != null && people.error == null) people.load()
        snapshotFlow { filteredJournals.loading }.first { !it }
        if (!filteredJournals.initialized) filteredJournals.ensureLoaded()
        while (people.error == null && filteredJournals.nextCursor != null && filteredJournals.error == null &&
            filterJournalAuthors(filteredJournals.items, journalNameQuery, name).isEmpty()) {
            filteredJournals.load()
        }
    }

    fun back() {
        when {
            taskId != null -> taskId = null
            journalId != null -> journalId = null
            page == "journals" -> page = listParent
            page == "member" -> { page = memberParent; memberId = null }
            page != "contacts" -> page = "contacts"
            else -> onClose()
        }
    }
    fun openMember(person: RecipientDto) {
        memberParent = page
        memberId = person.id
        page = "member"
    }
    fun openJournals(personId: String?) {
        listParent = page
        listMemberId = personId
        journalNameQuery = ""
        page = "journals"
    }
    BackHandler { back() }
    val stateKey = when (page) {
        "member" -> "member:$memberId"
        "journals" -> "journals:$listMemberId"
        else -> page
    }
    when {
        taskId != null && canManage -> readOnlyTaskDetail(taskId!!) { taskId = null }
        journalId != null -> journalDetail(journalId!!) { journalId = null }
        else -> uiStates.SaveableStateProvider(stateKey) {
            Column(Modifier.fillMaxSize()) {
                val title = when (page) {
                    "organization" -> "组织架构"; "member" -> "成员详情"
                    "journals" -> "下属日志"; else -> "通讯录"
                }
                PandoraTopBar(title, onBack = { back() })
                if (!canManage) Box(Modifier.padding(PandoraSpacing.space16)) {
                    SummaryPanel { Note("当前账号没有下属查看权限") }
                } else when (page) {
                    "organization" -> OrganizationContent(people, canManage, userRepo, { openMember(it) }, { scope.launch { people.load() } })
                    "journals" -> SummaryPanel(Modifier.weight(1f).padding(PandoraSpacing.space16)) {
                        val records = listMemberId?.let { memberJournals(filteredJournals.items, it) }
                            ?: filterJournalAuthors(filteredJournals.items, journalNameQuery, name)
                        PanelHeading(listMemberId?.let { "${name(it)} · 日志" } ?: "下属日志")
                        if (listMemberId == null) {
                            JournalNameFilter(journalNameQuery) { journalNameQuery = it }
                            if (journalNameQuery.isNotBlank() && people.error != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Note("姓名加载失败")
                                    androidx.compose.material3.TextButton(onClick = { directoryRetry++ }) { Text("重试") }
                                }
                            }
                        }
                        JournalRangeBar(range, pickedDay, bounds, { range = it }, { pickingDay = true })
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
                            items(records, key = { it.id }) { journal -> JournalRow(journal, name(journal.authorUserId), user.businessTimezone, userRepo) { journalId = journal.id } }
                            item {
                                CollectionFooter(filteredJournals, records.isEmpty(), if (bounds == null) "暂无相关日志" else "所选日期范围内暂无日志",
                                    filtered = listMemberId != null || journalNameQuery.isNotBlank()) { scope.launch { filteredJournals.load() } }
                            }
                        }
                    }
                    "member" -> {
                        val member = people.items.firstOrNull { it.id == memberId }
                        if (member == null) Box(Modifier.padding(PandoraSpacing.space16)) { Note("成员信息不可用，请返回通讯录重新加载。") }
                        else LazyColumn(contentPadding = PaddingValues(PandoraSpacing.space16), verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space16)) {
                            item {
                                SummaryPanel {
                                    PanelHeading("个人信息")
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space16)) {
                                        RemoteAvatar(member.id, name(member.id), PandoraDimensions.avatarProfile, 24.sp, userRepo)
                                        Column(Modifier.weight(1f)) {
                                            Text(name(member.id), style = PandoraTypography.titleMedium)
                                            Text(member.organizationName ?: "未提供所属组织", color = PandoraTheme.colors.textSecondary)
                                        }
                                    }
                                    InfoLine("部门", member.departmentName ?: "未提供")
                                    InfoLine("职位", member.jobTitle?.takeIf { it.isNotBlank() } ?: "未设置")
                                    MemberPhone(member.id, userRepo, memberRefresh)
                                }
                            }
                            item {
                                SummaryPanel {
                                    MemberTaskMonth(member.id, calendarRepo, user.businessTimezone, name, userRepo) { taskId = it }
                                }
                            }
                            item {
                                SummaryPanel {
                                    PanelHeading("最近日志", { openJournals(member.id) })
                                    val records = memberJournals(recentJournals.items, member.id)
                                    records.take(PreviewLimit).forEach { journal ->
                                        JournalRow(journal, name(journal.authorUserId), user.businessTimezone, userRepo) { journalId = journal.id }
                                    }
                                    CollectionFooter(recentJournals, records.isEmpty(), "暂无相关日志", filtered = true, showMore = false,
                                        partialEmptyText = "已加载范围暂无相关日志，可查看全部") { scope.launch { recentJournals.load() } }
                                }
                            }
                        }
                    }
                    else -> LazyColumn(contentPadding = PaddingValues(PandoraSpacing.space16), verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space16)) {
                        item {
                            SummaryPanel {
                                EntryRow(Icons.Default.AccountTree, "组织架构", "按部门查看全部可见成员") { page = "organization" }
                                EntryRow(Icons.Default.Description, "下属日志", "按姓名和日期筛选下属日志") { openJournals(null) }
                            }
                        }
                        item {
                            SummaryPanel {
                                PanelHeading("直属下属")
                                val reports = directReports(people.items)
                                reports.forEach { person -> PersonRow(person, name(person.id), userRepo) { openMember(person) } }
                                CollectionFooter(people, reports.isEmpty(), "暂无直属下属", filtered = true,
                                    partialEmptyText = "已加载范围暂无直属下属，可继续加载") { scope.launch { people.load() } }
                            }
                        }
                    }
                }
            }
        }
    }
    if (pickingDay) DateWheelDialog(
        initial = parseIsoDate(pickedDay ?: today) ?: com.pandora6ix.app.mock.todayDate(),
        onDismiss = { pickingDay = false },
        onConfirm = { d ->
            pickingDay = false
            pickedDay = "%04d-%02d-%02d".format(d.year, d.month, d.day)
            range = JournalRange.DAY
        }
    )
}

private fun journalPager(journalRepo: JournalRepository, bounds: Pair<String, String>?) =
    SummaryPager<JournalDto>({ it.id }) { cursor ->
        journalRepo.journals(from = bounds?.first, to = bounds?.second, scope = "managed", cursor = cursor, limit = 20)
            .let { SummaryPage(it.items, it.nextCursor) }
    }

@Composable
private fun JournalNameFilter(value: String, onChange: (String) -> Unit) {
    val colors = PandoraTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        singleLine = true,
        textStyle = PandoraTypography.bodyMedium.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            keyboard?.hide()
            focusManager.clearFocus()
        }),
        decorationBox = { innerTextField ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp)
                    .clip(PandoraShapes.medium)
                    .background(colors.surface)
                    .border(if (focused) PandoraDimensions.focusWidth else PandoraDimensions.borderWidth,
                        if (focused) colors.focus else colors.inputBorder, PandoraShapes.medium)
                    .padding(horizontal = PandoraSpacing.space12),
                horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, null, Modifier.size(20.dp), tint = colors.textSecondary)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text("筛选姓名", style = PandoraTypography.bodyMedium, color = colors.textTertiary)
                    innerTextField()
                }
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onChange("") }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, "清除姓名筛选", Modifier.size(20.dp), tint = colors.textSecondary)
                    }
                }
            }
        },
    )
}

@Composable
private fun JournalRangeBar(
    range: JournalRange,
    pickedDay: String?,
    bounds: Pair<String, String>?,
    onRange: (JournalRange) -> Unit,
    onPickDay: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space4)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
            JournalRange.entries.forEach { option ->
                val label = if (option == JournalRange.DAY && range == JournalRange.DAY && pickedDay != null) pickedDay else option.label
                // 指定日期每次点按都重新选择日期
                PandoraChoiceChip(label, range == option, onClick = { if (option == JournalRange.DAY) onPickDay() else onRange(option) })
            }
        }
        Text(
            when {
                bounds == null -> "显示全部日期的下属日志"
                bounds.first == bounds.second -> "工作日期：${bounds.first}"
                else -> "工作日期：${bounds.first} 至 ${bounds.second}"
            },
            style = PandoraTypography.caption, color = PandoraTheme.colors.textSecondary
        )
    }
}

@Composable
private fun EntryRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().summaryEntry(onClick).padding(PandoraSpacing.space12), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
        Icon(icon, null, tint = PandoraTheme.colors.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = PandoraTypography.labelLarge)
            Text(subtitle, style = PandoraTypography.caption, color = PandoraTheme.colors.textSecondary)
        }
        Icon(Icons.Default.ChevronRight, null, tint = PandoraTheme.colors.textSecondary)
    }
}

@Composable
private fun PersonRow(person: RecipientDto, shownName: String, userRepo: UserRepository, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().summaryEntry(onClick).padding(PandoraSpacing.space12), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
        RemoteAvatar(person.id, shownName, PandoraDimensions.avatarList, 16.sp, userRepo)
        Column(Modifier.weight(1f)) {
            Text(shownName, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            val detail = listOfNotNull(person.jobTitle?.takeIf { it.isNotBlank() }, person.departmentName?.takeIf { it.isNotBlank() }).joinToString(" · ")
            if (detail.isNotEmpty()) Text(detail, style = PandoraTypography.caption, color = PandoraTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Default.ChevronRight, "查看$shownName", tint = PandoraTheme.colors.textSecondary)
    }
}
