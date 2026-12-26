package com.pandora6ix.app.ui.calendar

import com.pandora6ix.app.data.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import com.pandora6ix.app.mock.*
import com.pandora6ix.app.ui.theme.*
import com.pandora6ix.app.ui.components.*
import kotlin.math.abs

@Composable
fun CalendarScreen(
    mode: CalendarMode,
    cursor: DemoDate,
    tasks: List<TaskItem>,
    canCreatePersonal: Boolean,
    canCreateDelegated: Boolean,
    availableTags: List<TagDto>,
    taskRepo: TaskRepository,
    onModeChange: (CalendarMode) -> Unit,
    onCursorChange: (DemoDate) -> Unit,
    onCreated: (TaskDto) -> Unit,
    onOpen: (TaskItem) -> Unit,
    currentUser: UserDto? = null,
    businessTimezone: String? = null,
    loading: Boolean = false,
    error: String? = null,
    onRetry: () -> Unit = {},
    notice: String? = null,
    onOpenSummary: () -> Unit = {},
    onOpenContacts: () -> Unit = {},
    onOpenCustomers: () -> Unit = {}
) {
    var menu by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    // 标签筛选：选中的标签任务必须同时全部具备（AND）才在视图中显示
    var filterTags by rememberSaveable { mutableStateOf(listOf<String>()) }
    var showTagFilter by rememberSaveable { mutableStateOf(false) }
    val today = todayDate()
    // 月视图消费定位信号；年视图用导航版本直接重建目标网格，避免旧布局参与跳转。
    var gridJumpTarget by remember { mutableStateOf<DemoDate?>(null) }
    var monthAnchorYear by rememberSaveable { mutableIntStateOf(cursor.year) }
    var yearNavigationVersion by rememberSaveable { mutableIntStateOf(0) }
    var yearViewport by rememberSaveable { mutableIntStateOf(cursor.year) }
    LaunchedEffect(mode, yearNavigationVersion, cursor.year) { yearViewport = cursor.year }
    fun jumpToDate(date: DemoDate) {
        if (mode == CalendarMode.MONTH) monthAnchorYear = date.year
        if (mode == CalendarMode.YEAR) yearNavigationVersion++
        gridJumpTarget = if (mode == CalendarMode.MONTH) date else null
        onCursorChange(date)
    }
    // 每次进入卷轴视图都以当前日期定位，旧滚动位置不能覆盖 cursor。
    val onChangeModeRecenter: (CalendarMode) -> Unit = { target ->
        if (target == CalendarMode.MONTH) monthAnchorYear = cursor.year
        yearNavigationVersion++
        gridJumpTarget = if (target == CalendarMode.MONTH) cursor else null
        onModeChange(target)
    }
    val colors = PandoraTheme.colors
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.touchTarget)
                .horizontalScroll(rememberScrollState()).padding(horizontal = PandoraSpacing.space4),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box {
                    TextButton({ menu = true }, contentPadding = PaddingValues(horizontal = PandoraSpacing.space4),
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.textPrimary)) {
                        Text(mode.label, style = PandoraTypography.titleMedium, maxLines = 1, softWrap = false)
                        Icon(Icons.Default.ArrowDropDown, "选择视图",Modifier.size(PandoraDimensions.iconSmall + 2.dp))
                    }
                    PandoraDropdownMenu(menu, { menu = false }) {
                        CalendarMode.entries.forEach { option -> DropdownMenuItem({ Text(option.label) }, { menu = false; onChangeModeRecenter(option) }) }
                    }
                }
                TextButton(onOpenCustomers, contentPadding = PaddingValues(horizontal = PandoraSpacing.space4),
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.primary)) {
                    Icon(Icons.Default.ContactPage, null, Modifier.size(PandoraDimensions.iconSmall + 2.dp))
                    Spacer(Modifier.width(PandoraSpacing.space4))
                    Text("客户", style = PandoraTypography.labelLarge, maxLines = 1, softWrap = false)
                }
                TextButton(onOpenContacts, contentPadding = PaddingValues(horizontal = PandoraSpacing.space4),
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.primary)) {
                    Icon(Icons.Default.Contacts, null, Modifier.size(PandoraDimensions.iconSmall + 2.dp))
                    Spacer(Modifier.width(PandoraSpacing.space4))
                    Text("通讯录", style = PandoraTypography.labelLarge, maxLines = 1, softWrap = false)
                }
                TextButton(onOpenSummary, contentPadding = PaddingValues(horizontal = PandoraSpacing.space4),
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.primary)) {
                    Icon(Icons.Default.Checklist, null, Modifier.size(PandoraDimensions.iconSmall + 2.dp))
                    Spacer(Modifier.width(PandoraSpacing.space4))
                    Text("任务汇总", style = PandoraTypography.labelLarge, maxLines = 1, softWrap = false)
                }
            }
            val weekStart = mondayOfWeek(cursor)
            val dates = (0..6).map { weekStart.plusDays(it) }
            var showDatePick by rememberSaveable { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.touchTarget).padding(start = PandoraSpacing.pageHorizontal, end = PandoraSpacing.space4), verticalAlignment = Alignment.CenterVertically) {
                Text(if (mode == CalendarMode.YEAR) "${yearViewport}年" else calendarPeriodTitle(mode, cursor), style = PandoraTypography.titleMedium, color = colors.textPrimary, modifier = Modifier.weight(1f).clickable(onClickLabel = "选择日期") { showDatePick = true })
                IconButton({ showTagFilter = true }) {
                    Icon(Icons.Default.Search, "按标签筛选任务", tint = if (filterTags.isEmpty()) colors.textSecondary else colors.primary)
                }
            }
            if (showDatePick) DateWheelDialog(
                initial = cursor,
                onDismiss = { showDatePick = false },
                onConfirm = { d -> showDatePick = false; jumpToDate(d) }
            )
            if (notice != null) Text(notice, Modifier.fillMaxWidth().padding(horizontal = PandoraSpacing.pageHorizontal, vertical = PandoraSpacing.space2), style = PandoraTypography.caption, color = colors.textSecondary)
            if (filterTags.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = PandoraSpacing.pageHorizontal, vertical = PandoraSpacing.space2), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
                Text("仅显示：", style = PandoraTypography.caption, color = colors.textSecondary, maxLines = 1, softWrap = false)
                // 仅标签区域横向滚动，避免多选时换行挤占日历，并保持清除按钮可见。
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PandoraSpacing.space4)
                ) {
                    filterTags.forEach { name ->
                        PandoraTagChip(name, availableTags.firstOrNull { it.name == name }?.colorHex)
                    }
                }
                TextButton({ filterTags = emptyList() }, contentPadding = PaddingValues(horizontal = PandoraSpacing.space8)) { Text("清除", style = PandoraTypography.labelLarge, color = colors.primary, maxLines = 1, softWrap = false) }
            }
            // 应用标签筛选后的任务集合：空筛选 = 全部任务
            val taskSnapshot = tasks.toList()
            val visibleTasks = remember(taskSnapshot, filterTags) { if (filterTags.isEmpty()) taskSnapshot else taskSnapshot.filter { task -> filterTags.all { name -> task.tags.any { it.name == name } } } }
            val density = LocalDensity.current
            // 月视图卷轴：索引与滚动状态上提，供捏合缩放（月→周按手势所在行定位）使用
            val monthScrollIndex = remember(monthAnchorYear) { lazy { buildMonthScrollIndex(monthAnchorYear - MonthScrollSpanYears, monthAnchorYear + MonthScrollSpanYears) } }
            val monthScrollState = key(monthAnchorYear) {
                rememberLazyListState(initialFirstVisibleItemIndex = if (mode == CalendarMode.MONTH) monthScrollIndex.value.monthItemIndex[monthKey(cursor)] ?: 0 else 0)
            }
            // 月→周捏合放大：按捏合中心的纵向位置定位到手指所在的那一周
            val onPinchZoomInCenter: (Float) -> Unit = { centerY ->
                val y = centerY - with(density) { 20.dp.toPx() }  // 扣除卷轴上方的星期表头高度
                val info = monthScrollState.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }
                val row = info?.let { monthScrollIndex.value.items.getOrNull(it.index) }
                if (row != null && !row.isTitle) onCursorChange(row.week.first())
            }
            Box(Modifier.fillMaxWidth().weight(1f).pinchToZoom(mode, onChangeModeRecenter, onPinchZoomInCenter).swipeNavigate(mode) { forward ->
                onCursorChange(advanceCalendarDate(mode, cursor, forward))
            }) {
                when (mode) {
                    CalendarMode.YEAR -> key(yearNavigationVersion) {
                        val displayedVersion = yearNavigationVersion
                        YearGrid(cursor, visibleTasks, today,
                            onYearChange = { year ->
                                if (yearNavigationVersion == displayedVersion) yearViewport = year
                            },
                            onSettledYear = { year ->
                                // 确认新日期后、下一次重组前，旧网格的滚动回调也必须失效。
                                if (yearNavigationVersion == displayedVersion) onCursorChange(cursor.plusYears(year - cursor.year))
                            },
                            onSelectDate = onCursorChange,
                            onSelectMonth = { yearNavigationVersion++; monthAnchorYear = it.year; gridJumpTarget = it; onCursorChange(it); onModeChange(CalendarMode.MONTH) }
                        )
                    }
                    CalendarMode.MONTH -> MonthScroll(cursor, visibleTasks, today, monthScrollIndex.value, monthScrollState, jumpTarget = gridJumpTarget, onJumpConsumed = { gridJumpTarget = null }, onCursorChange = onCursorChange, onOpen = onOpen, onOpenDay = { date -> onCursorChange(date); onModeChange(CalendarMode.DAY) }, businessTimezone)
                    CalendarMode.WEEK, CalendarMode.DAY -> Column(Modifier.fillMaxSize()) {
                        val visibleDates = if (mode == CalendarMode.DAY) listOf(cursor) else dates
                        WeekDates(visibleDates, today) { date ->
                            onCursorChange(date)
                            if (mode == CalendarMode.WEEK) onModeChange(CalendarMode.DAY)
                        }
                        PandoraDivider()
                        key(mode, if (mode == CalendarMode.DAY) cursor else weekStart) {
                            if (mode == CalendarMode.WEEK) WeekTaskStacks(visibleDates, visibleTasks, businessTimezone, onOpen)
                            else TimeGrid(visibleDates, visibleTasks, true, today, businessTimezone, onSelect = { task, _ -> onOpen(task) })
                        }
                    }
                }
                // 加载/失败覆盖层：真实接口三态（不遮住顶部导航）
                if (loading) Box(Modifier.fillMaxSize().background(colors.appBackground.copy(alpha = .6f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
                        CircularProgressIndicator(color = colors.primary, strokeWidth = 3.dp)
                        Text("正在加载…", style = PandoraTypography.bodyMedium, color = colors.textSecondary)
                    }
                }
                if (error != null) Box(Modifier.fillMaxSize().background(colors.appBackground.copy(alpha = .6f)), contentAlignment = Alignment.Center) {
                    Column(Modifier.padding(PandoraSpacing.space24), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space12)) {
                        Text(error, style = PandoraTypography.bodyMedium, color = colors.textSecondary)
                        PandoraButton("重试", onRetry)
                    }
                }
            }
        }
        val art = com.pandora6ix.app.ui.theme.LocalAppTheme.current.art
        if ((canCreatePersonal || canCreateDelegated) && art != null) {
            // 卡通主题：手绘“+”按钮，触区不小于 64dp，保留读屏文字
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(art.fab), "添加任务",
                Modifier.align(Alignment.BottomEnd).padding(end = PandoraSpacing.space16, bottom = PandoraSpacing.space48)
                    .size(PandoraDimensions.avatarProfile).clip(PandoraShapes.circle)
                    .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "添加任务") { adding = true }
            )
        } else if (canCreatePersonal || canCreateDelegated) FloatingActionButton(onClick = { adding = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(end = PandoraSpacing.space16, bottom = PandoraSpacing.space48), shape = PandoraShapes.circle, containerColor = colors.primary, contentColor = colors.textOnPrimary) { Icon(Icons.Default.Add, "添加任务", Modifier.size(PandoraDimensions.icon)) }
        val atToday = when (mode) {
            CalendarMode.DAY -> cursor == today
            CalendarMode.WEEK -> mondayOfWeek(cursor) == mondayOfWeek(today)
            CalendarMode.MONTH -> cursor.year == today.year && cursor.month == today.month
            CalendarMode.YEAR -> yearViewport == today.year
        }
        val returnToCurrentLabel = when (mode) {
            CalendarMode.YEAR -> "回到今年"
            CalendarMode.MONTH -> "回到本月"
            CalendarMode.WEEK -> "回到本周"
            CalendarMode.DAY -> "回到今天"
        }
        // 贴右边缘的半胶囊入口：视觉 40dp 紧凑高度，Material 默认把命中区扩展到 48dp
        if (!atToday) Button(onClick = { jumpToDate(today) }, modifier = Modifier.align(Alignment.BottomEnd).fillMaxWidth(.25f).height(PandoraDimensions.compactButtonHeight), shape = RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50), contentPadding = PaddingValues(horizontal = PandoraSpacing.space4), colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.textOnPrimary)) { Text(returnToCurrentLabel, style = PandoraTypography.caption, maxLines = 1) }
    }
    if (adding && (canCreatePersonal || canCreateDelegated)) TaskEntrySheet(cursor, canCreatePersonal, canCreateDelegated, availableTags, taskRepo, businessTimezone, currentUser, onDismiss = { adding = false }, onCreated = { task -> onCreated(task) })
    if (showTagFilter) {
        var pending by remember { mutableStateOf(filterTags) }
        PandoraAlertDialog(
            onDismissRequest = { showTagFilter = false },
            title = { Text("按标签筛选") },
            text = {
                Column {
                    Text("可多选；任务需同时包含所选的全部标签才会显示。", style = PandoraTypography.bodyMedium, color = PandoraTheme.colors.textSecondary)
                    Spacer(Modifier.height(PandoraSpacing.space8))
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        availableTags.forEach { tag ->
                            val selected = tag.name in pending
                            Row(Modifier.fillMaxWidth().heightIn(min = PandoraDimensions.touchTarget).clip(PandoraShapes.small).clickable { pending = if (selected) pending - tag.name else pending + tag.name }.padding(horizontal = PandoraSpacing.space4), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(PandoraDimensions.iconSmall).clip(PandoraShapes.circle).background(tagHexColor(tag.colorHex)).border(PandoraDimensions.borderWidth, PandoraTheme.colors.border, PandoraShapes.circle))
                                Spacer(Modifier.width(PandoraSpacing.space12))
                                Text(tag.name, Modifier.weight(1f), style = PandoraTypography.bodyLarge)
                                if (selected) Icon(Icons.Default.Check, "已选", Modifier.size(PandoraDimensions.icon), tint = PandoraTheme.colors.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { PandoraDialogConfirm("确定", { filterTags = pending; showTagFilter = false }) },
            dismissButton = { PandoraDialogDismiss("取消", { showTagFilter = false }) }
        )
    }
}

@Composable private fun WeekDates(dates: List<DemoDate>, today: DemoDate, onSelect: (DemoDate) -> Unit) {
    val colors = PandoraTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = if (dates.size == 1) PandoraCalendarDimens.timeAxisWidth else PandoraCalendarDimens.contentHorizontal, end = PandoraCalendarDimens.contentHorizontal, bottom = PandoraSpacing.space8)) {
        dates.forEach { date ->
            Column(Modifier.weight(1f).clickable { onSelect(date) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("周${date.weekdayLabel()}", style = PandoraTypography.caption, color = colors.textSecondary)
                Box(Modifier.padding(top = PandoraSpacing.space2).size(32.dp).clip(PandoraShapes.circle).background(if (date == today) colors.primaryContainer else Color.Transparent), contentAlignment = Alignment.Center) {
                    Text("${date.day}", style = PandoraTypography.bodyLarge, fontWeight = if (date == today) FontWeight.SemiBold else FontWeight.Normal, color = colors.textPrimary)
                }
            }
        }
    }
}

// ===== 月视图卷轴：连续纵向滚动；每个月独立按星期列排布（上月尾不挤入下月首行），任务条裁剪在本月列内 =====
internal const val MonthScrollSpanYears = 5 // 以显式选定年份为基准构建

/** 卷轴内容项：月份大标题或该月的某一行（week 为含邻月补位的 7 列基准，渲染时只显示本月日） */
internal class MonthScrollItem(val month: DemoDate, val isTitle: Boolean, val week: List<DemoDate>) {
    val key: String = "${monthKey(month)}:${if (isTitle) "title" else week.first().toString()}"
}

/** 卷轴索引：全部内容项与「月份 → 项下标」映射 */
internal class MonthScrollIndex(val items: List<MonthScrollItem>, val monthItemIndex: Map<Long, Int>)

internal fun monthKey(d: DemoDate) = d.year * 12L + (d.month - 1)

internal fun buildMonthScrollIndex(startYear: Int, endYear: Int): MonthScrollIndex {
    val items = ArrayList<MonthScrollItem>()
    val monthItemIndex = HashMap<Long, Int>()
    var y = startYear
    while (y <= endYear) {
        var m = 1
        while (m <= 12) {
            val month = DemoDate(y, m, 1)
            monthItemIndex[monthKey(month)] = items.size
            items.add(MonthScrollItem(month, true, emptyList()))
            monthWeeks(month).forEach { week -> items.add(MonthScrollItem(month, false, week)) }
            m++
        }
        y++
    }
    return MonthScrollIndex(items, monthItemIndex)
}

@Composable
private fun MonthScroll(
    cursor: DemoDate,
    tasks: List<TaskItem>,
    today: DemoDate,
    index: MonthScrollIndex,
    state: LazyListState,
    jumpTarget: DemoDate?,
    onJumpConsumed: () -> Unit,
    onCursorChange: (DemoDate) -> Unit,
    onOpen: (TaskItem) -> Unit,
    onOpenDay: (DemoDate) -> Unit,
    businessTimezone: String?
) {
    val currentCursor by rememberUpdatedState(cursor)
    val currentJump by rememberUpdatedState(jumpTarget)
    val reportCursor by rememberUpdatedState(onCursorChange)
    // 滚动上报：首个可见项所属月份写回 cursor（按月平移，日期不变），驱动顶部标题与「回到本月」按钮
    LaunchedEffect(state, index) {
        snapshotFlow { state.firstVisibleItemIndex to state.isScrollInProgress }
            .collect { (idx, scrolling) ->
                if (!scrolling || currentJump != null) return@collect
                val item = index.items.getOrNull(idx) ?: return@collect
                if (monthKey(item.month) != monthKey(currentCursor)) reportCursor(currentCursor.plusMonths((monthKey(item.month) - monthKey(currentCursor)).toInt()))
            }
    }
    // 外部跳转（日期选择器/回到本月）：定位到目标月标题并置顶
    LaunchedEffect(jumpTarget, state, index) {
        val target = jumpTarget ?: return@LaunchedEffect
        index.monthItemIndex[monthKey(target)]?.let { state.scrollToItem(it) }
        onJumpConsumed()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = PandoraCalendarDimens.contentHorizontal)) {
        MonthWeekdayHeader()
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            items(index.items.size,
                key = { i -> index.items[i].key },
                contentType = { i -> index.items[i].isTitle }
            ) { i ->
                val item = index.items[i]
                if (item.isTitle) {
                    Text("${item.month.month}月", style = PandoraTypography.titleLarge, color = PandoraTheme.colors.textPrimary, modifier = Modifier.padding(start = PandoraSpacing.space8, top = PandoraSpacing.space16, bottom = PandoraSpacing.space4).semantics { heading() })
                } else {
                    MonthScrollRow(item.month, item.week, tasks, today, onOpen, onOpenDay, businessTimezone)
                }
            }
        }
    }
}

@Composable
internal fun MonthWeekdayHeader() {
    Row(Modifier.fillMaxWidth().height(20.dp)) {
        listOf("一", "二", "三", "四", "五", "六", "日").forEach { day ->
            Text("周$day", Modifier.weight(1f), style = PandoraTypography.caption,
                textAlign = TextAlign.Center, color = PandoraTheme.colors.textSecondary)
        }
    }
}

/** 月视图卷轴的一行：week 为 7 列基准（可含邻月补位日），仅渲染本月日期，任务条裁剪到本月列范围；
 *  行高固定：每天最多展示 3 条任务道，第 4 行按日显示灰色“+N”。 */
@Composable
internal fun MonthScrollRow(month: DemoDate, week: List<DemoDate>, tasks: List<TaskItem>, today: DemoDate, onOpen: (TaskItem) -> Unit, onOpenDay: (DemoDate) -> Unit, businessTimezone: String?) {
    val inMonth = week.map { it.year == month.year && it.month == month.month }
    val firstCol = inMonth.indexOfFirst { it }
    val lastCol = inMonth.lastIndexOf(true)
    if (firstCol < 0) return
    // 任务条按整周分道后裁剪到本月列范围，避免条带延伸进邻月的空白格
    val lanes = remember(month, week, tasks.toList()) {
        packTaskRows(tasks, week).mapNotNull { lane ->
            lane.mapNotNull { seg ->
                val f = maxOf(seg.first, firstCol); val l = minOf(seg.last, lastCol)
                if (f <= l) TaskSegment(seg.task, f, l) else null
            }
        }.filter { it.isNotEmpty() }
    }
    val capacity = PandoraCalendarDimens.monthVisibleItemCount
    val shownLanes = lanes.take(capacity)
    // 每日未展示任务数：超出容量的分道中覆盖该列的任务条数
    val hiddenPerDay = hiddenCalendarCounts(lanes, week.size, capacity)
    val laneHeight = PandoraCalendarDimens.monthBarMinHeight
    val laneGap = PandoraCalendarDimens.monthLaneGap
    val overflowRowHeight = PandoraCalendarDimens.monthOverflowRowHeight
    Column(Modifier.fillMaxWidth().height(PandoraCalendarDimens.monthWeekHeight)) {
        DayNumberRow(week, inMonth, today, onOpenDay)
        shownLanes.forEach { lane ->
            Box(Modifier.fillMaxWidth().height(laneHeight)) {
                DateLane(lane, week, 17, compact = true, businessTimezone) { task, _ -> onOpen(task) }
            }
            Spacer(Modifier.height(laneGap))
        }
        // 第 4 行：每日“+N”，居中正对该日列，与任务条不重叠；点击进入当天日视图
        BoxWithConstraints(Modifier.fillMaxWidth().height(overflowRowHeight)) {
            val cell = maxWidth / 7
            (0..6).forEach { c ->
                if (hiddenPerDay[c] > 0 && inMonth[c]) {
                    Box(Modifier.offset(x = cell * c).width(cell), contentAlignment = Alignment.Center) {
                        Text("+${hiddenPerDay[c]}", Modifier.clickable(onClickLabel = "查看当天其余${hiddenPerDay[c]}项任务") { onOpenDay(week[c]) }, style = PandoraTypography.calendarMicro, fontWeight = FontWeight.Medium, color = PandoraTheme.colors.textSecondary, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayNumberRow(week: List<DemoDate>, inMonth: List<Boolean>, today: DemoDate, onOpenDay: (DemoDate) -> Unit) {
    Row(Modifier.fillMaxWidth().height(PandoraCalendarDimens.monthDayRowHeight)) {
        week.forEachIndexed { col, date ->
            Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = inMonth[col]) { onOpenDay(date) }, contentAlignment = Alignment.Center) {
                if (inMonth[col]) Text("${date.day}", style = PandoraTypography.bodyMedium, fontWeight = if (date == today) FontWeight.SemiBold else FontWeight.Normal, color = PandoraTheme.colors.textPrimary, modifier = Modifier.clip(PandoraShapes.pill).background(if (date == today) PandoraTheme.colors.primaryContainer else Color.Transparent).padding(horizontal = PandoraSpacing.space8, vertical = PandoraSpacing.space2))
            }
        }
    }
}

@Composable private fun DateLane(lane: List<TaskSegment>, dates: List<DemoDate>, height: Int, compact: Boolean, businessTimezone: String?, onSelect: (TaskItem, DemoDate) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(height.dp)) {
        val cellWidth = maxWidth / dates.size
        lane.forEach { segment ->
            val barColor = taskColor(segment.task)
            Box(Modifier.offset(x = cellWidth * segment.first).width(cellWidth * (segment.last - segment.first + 1)).fillMaxHeight().padding(horizontal = 1.dp).clip(RoundedCornerShape(PandoraCalendarDimens.monthBarRadius)).background(barColor)
                .semantics { role = Role.Button; onClick("查看${segment.task.title}") { onSelect(segment.task, dates[segment.first]); true } }
                .pointerInput(segment.task.id, dates) { detectTapGestures { position -> val day = (position.x / (size.width.toFloat() / (segment.last - segment.first + 1))).toInt().coerceIn(0, segment.last - segment.first); onSelect(segment.task, dates[segment.first + day]) } }, contentAlignment = Alignment.CenterStart) {
                Text((if (segment.task.recurrenceLabel != null) "↻ " else "") + calendarTaskTitle(segment.task, businessTimezone), Modifier.padding(horizontal = PandoraSpacing.space4), style = if (compact) PandoraTypography.calendarMicro else PandoraTypography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, color = tagContentColor(barColor))
            }
        }
    }
}

private fun calendarTaskTitle(task: TaskItem, businessTimezone: String?): String = when {
    task.reviewStatus == "REJECTED" -> "被驳回 · ${task.title}"
    task.isOverdue(businessTimezone) -> "已逾期 · ${task.title}"
    else -> task.title
}

// 任务颜色：优先服务端 displayColor（主标签颜色），其次主标签目录 colorHex；
// 无标签的任务使用中性灰（不同于任何标签色），标签已改为可选
private fun taskColor(task: TaskItem): Color =
    task.displayColorHex?.let { hex -> runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull() }
        ?: task.tags.firstOrNull()?.let { tag -> tag.colorHex.takeIf { it.isNotBlank() }?.let { hex -> runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull() } }
        ?: WarmColors.neutralContainer
// 主标签已排在首位：保留色相生成深色版本，原色不透明时同样能区分。
private fun taskEdgeColor(task: TaskItem): Color {
    val rawColor = task.tags.firstOrNull()?.colorHex?.let { hex -> runCatching { android.graphics.Color.parseColor(hex) }.getOrNull() }
        ?: task.displayColorHex?.let { hex -> runCatching { android.graphics.Color.parseColor(hex) }.getOrNull() }
        ?: return WarmColors.textTertiary
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(rawColor, hsv)
    // 灰色保持中性；彩色适度提高饱和度并降低明度，不改变色相。
    if (hsv[1] > .02f) hsv[1] = (hsv[1] + .20f).coerceAtMost(1f)
    hsv[2] *= .70f
    return Color(android.graphics.Color.HSVToColor(hsv))
}
private fun Modifier.calendarGuides(): Modifier = drawBehind {
    val effect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
    for (i in 1..6) drawLine(WarmColors.divider, Offset(size.width * i / 7, 0f), Offset(size.width * i / 7, size.height), pathEffect = effect)
    drawLine(WarmColors.divider, Offset(0f, size.height), Offset(size.width, size.height), pathEffect = effect)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun TimeGrid(dates: List<DemoDate>, tasks: List<TaskItem>, dayMode: Boolean, today: DemoDate, businessTimezone: String?, onSelect: (TaskItem, DemoDate) -> Unit) {
    val hourHeight = if (dayMode) PandoraCalendarDimens.dayHourHeight else PandoraCalendarDimens.weekHourHeight
    val colors = PandoraTheme.colors
    val density = LocalDensity.current
    var selection by remember(dates) { mutableStateOf<Pair<DemoDate, Int>?>(null) }
    val selectAt by rememberUpdatedState({ date: DemoDate, minute: Int ->
        val candidates = timelineTasksAt(tasks, date, minute)
        if (candidates.size == 1) onSelect(candidates.single(), date)
        else if (candidates.size > 1) selection = date to minute
    })
    // 初始定位到当前时间上一小时半（按公司业务时区），不再从凌晨开始
    val nowMinute = businessNowMinute(businessTimezone)
    val initialHour = ((nowMinute - 90) / 60).coerceIn(0, 22)
    val scroll = rememberScrollState(with(density) { (hourHeight * initialHour).roundToPx() })
    val todayIndex = dates.indexOfFirst { it == today }
    Row(Modifier.fillMaxSize().padding(end = PandoraCalendarDimens.contentHorizontal).verticalScroll(scroll)) {
        Column(Modifier.width(PandoraCalendarDimens.timeAxisWidth)) {
            (0..23).forEach { hour -> Text("%02d".format(hour), Modifier.fillMaxWidth().height(hourHeight).padding(top = PandoraSpacing.space2), textAlign = TextAlign.Center, style = PandoraTypography.caption, color = colors.textTertiary) }
            // 底部留白：避免悬浮“添加任务”按钮遮挡 24:00 附近内容
            Spacer(Modifier.height(72.dp))
        }
        BoxWithConstraints(Modifier.weight(1f).height(hourHeight * 24 + 72.dp).drawBehind {
            val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
            for (day in 1 until dates.size) drawLine(colors.divider, Offset(size.width * day / dates.size, 0f), Offset(size.width * day / dates.size, size.height), pathEffect = dash)
        }.drawWithContent {
            drawContent()
            // 整点实线覆盖任务色块，长任务内仍能辨认每小时边界。
            for (hour in 0..24) {
                val y = hourHeight.toPx() * hour
                drawLine(colors.divider, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            // “现在”指示线：今天的列内一条 Info 色线（规范 2.2：不混用 Error 红），随时间实时对位
            if (todayIndex >= 0) {
                val y = hourHeight.toPx() * nowMinute / 60f
                val left = size.width * todayIndex / dates.size
                drawLine(colors.info, Offset(left, y), Offset(size.width * (todayIndex + 1) / dates.size, y), strokeWidth = 1.5.dp.toPx())
                drawCircle(colors.info, radius = 3.dp.toPx(), center = Offset(left, y))
            }
        }) {
            val dayWidth = maxWidth / dates.size
            dates.forEachIndexed { index, date ->
                // 日视图并列分栏；周视图保留错位叠放。全天任务仍占据整日高度。
                val placements = if (dayMode) parallelTimedTasks(tasks, date) else staggerTimedTasks(tasks, date)
                val maxDepth = placements.maxOfOrNull { it.depth } ?: 0
                val indentStep = if (maxDepth == 0) 0.dp else minOf(6.dp, dayWidth * .35f / maxDepth)
                placements.forEach { (task, range, depth, columnCount) ->
                    val cardWidth = if (dayMode) dayWidth / columnCount else dayWidth - indentStep * depth
                    val indent = if (dayMode) cardWidth * depth else indentStep * depth
                    val edgeColor = taskEdgeColor(task)
                    // 跨天任务在当天裁剪显示，并标注起止来源
                    val spansFrom = date > task.start
                    val spansInto = date < task.end
                    // 半透明任务色必须有实色衬底，否则同刻开始的底层标题会透出。
                    val blockColor = taskColor(task)
                    val blockContent = tagContentColor(blockColor, colors.textPrimary)
                    Box(Modifier.offset(x = dayWidth * index + indent, y = hourHeight * (range.first / 60f)).width(cardWidth).height(hourHeight * ((range.last - range.first + 1) / 60f)).padding(1.dp).clip(RoundedCornerShape(PandoraCalendarDimens.blockRadius)).background(colors.surface).background(blockColor)
                        .drawBehind {
                            val stroke = minOf(3.dp.toPx(), size.width)
                            drawLine(edgeColor, Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), strokeWidth = stroke)
                        }
                        .semantics {
                            role = Role.Button
                            onClick("选择${task.title}") {
                                if (dayMode) onSelect(task, date) else selectAt(date, range.first)
                                true
                            }
                        }
                        .pointerInput(task.id, date, range, hourHeight, dayMode) {
                            detectTapGestures { position ->
                                if (dayMode) {
                                    onSelect(task, date)
                                    return@detectTapGestures
                                }
                                val minute = (range.first + ((position.y + 1.dp.toPx()) / hourHeight.toPx() * 60).toInt())
                                    .coerceIn(range.first, range.last)
                                selectAt(date, minute)
                            }
                        }) {
                        Column(Modifier.padding(start = PandoraSpacing.space8, end = PandoraSpacing.space4, top = PandoraSpacing.space2, bottom = PandoraSpacing.space2)) {
                            Text(calendarTaskTitle(task, businessTimezone), style = if (dayMode) PandoraTypography.bodyMedium else PandoraTypography.calendarMicro, color = blockContent, maxLines = if (dayMode) 2 else 1, overflow = TextOverflow.Ellipsis)
                            if (dayMode && !isAllDay(task) && range.last - range.first >= 30) Text("${if (spansFrom) "自昨日 " else ""}${minuteLabel(range.first)}—${minuteLabel(range.last + 1)}${if (spansInto) " →次日" else ""}", style = PandoraTypography.caption, color = blockContent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    selection?.let { (date, minute) ->
        val candidates = timelineTasksAt(tasks, date, minute)
        LaunchedEffect(candidates.isEmpty()) { if (candidates.isEmpty()) selection = null }
        PandoraBottomSheet(
            onDismissRequest = { selection = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Text("选择任务", Modifier.padding(horizontal = PandoraSpacing.space16), style = PandoraTypography.titleMedium, color = colors.textPrimary)
            Text("${date.year}年${date.month}月${date.day}日 · ${minuteLabel(minute)} · ${candidates.size} 项任务",
                Modifier.padding(horizontal = PandoraSpacing.space16, vertical = PandoraSpacing.space8), style = PandoraTypography.bodyMedium, color = colors.textSecondary)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                items(candidates.size, key = { candidates[it].id }) { index ->
                    val candidate = candidates[index]
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable {
                        selection = null
                        onSelect(candidate, date)
                    }.padding(horizontal = PandoraSpacing.space16, vertical = PandoraSpacing.space12), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(PandoraShapes.circle).background(taskColor(candidate)).border(PandoraDimensions.borderWidth, colors.border, PandoraShapes.circle))
                        Spacer(Modifier.width(PandoraSpacing.space12))
                        Column(Modifier.weight(1f)) {
                            Text(calendarTaskTitle(candidate, businessTimezone), style = PandoraTypography.bodyLarge, color = colors.textPrimary)
                            Text(taskSelectionTimeLabel(candidate), Modifier.padding(top = PandoraSpacing.space4), style = PandoraTypography.caption, color = colors.textSecondary)
                        }
                    }
                    PandoraDivider()
                }
            }
            TextButton(onClick = { selection = null }, modifier = Modifier.fillMaxWidth().padding(PandoraSpacing.space8)) { Text("取消", style = PandoraTypography.labelLarge, color = colors.textSecondary) }
        }
    }
}

@Composable private fun WeekTaskStacks(dates: List<DemoDate>, tasks: List<TaskItem>, businessTimezone: String?, onOpen: (TaskItem) -> Unit) {
    val allDayRows = weekAllDayRows(tasks, dates)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = PandoraCalendarDimens.contentHorizontal, end = PandoraCalendarDimens.contentHorizontal, top = PandoraSpacing.space8, bottom = 80.dp)
    ) {
        allDayRows.forEach { lane ->
            DateLane(lane, dates, height = 28, compact = false, businessTimezone) { task, _ -> onOpen(task) }
            Spacer(Modifier.height(4.dp))
        }
        if (allDayRows.isNotEmpty()) Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
        dates.forEach { date ->
            Column(Modifier.weight(1f).padding(horizontal = PandoraSpacing.space2), verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space4)) {
                weekCardTasksOnDate(tasks, date).forEach { task ->
                    val edge = taskEdgeColor(task)
                    val cardColor = taskColor(task)
                    val cardContent = tagContentColor(cardColor)
                    Column(
                        Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(PandoraCalendarDimens.blockRadius))
                            .background(cardColor)
                            .clickable(role = Role.Button, onClickLabel = "查看${task.title}") { onOpen(task) }
                            .drawBehind {
                                drawLine(edge, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), strokeWidth = 2.dp.toPx())
                            }.padding(start = PandoraSpacing.space4, end = PandoraSpacing.space2, top = PandoraSpacing.space4, bottom = PandoraSpacing.space4)
                    ) {
                        Text(calendarTaskTitle(task, businessTimezone), Modifier.weight(1f), style = PandoraTypography.caption,
                            maxLines = 3, overflow = TextOverflow.Ellipsis, color = cardContent)
                        val time = (if (task.recurrenceLabel != null) "↻ " else "") + if (isAllDay(task)) "全天" else minuteLabel(timelineTimeRangeOnDate(task, date)?.first ?: task.startMinute!!)
                        Text(if (date > task.start) "续 $time" else time,
                            style = PandoraTypography.calendarMicro, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = cardContent)
                    }
                }
            }
        }
        }
    }
}

private fun taskSelectionTimeLabel(task: TaskItem): String {
    fun dateLabel(date: DemoDate) = "${date.year}/${date.month}/${date.day}"
    val dates = if (task.start == task.end) dateLabel(task.start) else "${dateLabel(task.start)}—${dateLabel(task.end)}"
    return if (isAllDay(task)) "$dates · 全天"
        else if (task.start == task.end) "$dates · ${taskTimeLabel(task)}"
        else "${dateLabel(task.start)} ${minuteLabel(task.startMinute!!)}—${dateLabel(task.end)} ${minuteLabel(task.endMinute!!)}"
}

// 双指缩放：两指张开（间距由短到长）切到更小时间周期，两指收拢切到更大周期
// 在 Initial 通道提前截获：一旦出现多指就消费该手势全部事件，避免两指分别触发子项点击（如月视图两行周）与触摸反馈
private fun Modifier.pinchToZoom(mode: CalendarMode, onModeChange: (CalendarMode) -> Unit, onZoomedInCenterY: ((Float) -> Unit)? = null): Modifier = pointerInput(mode, onZoomedInCenterY) {
    awaitEachGesture {
        var accumulated = 1f
        var multiTouch = false
        awaitFirstDown(requireUnconsumed = false)
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                multiTouch = true
                val current = (pressed[0].position - pressed[1].position).getDistance()
                val previous = (pressed[0].previousPosition - pressed[1].previousPosition).getDistance()
                if (previous > 1f && current > 1f) {
                    accumulated *= current / previous
                    val target = when {
                        accumulated >= 1.35f -> mode.zoomIn()
                        accumulated <= 0.74f -> mode.zoomOut()
                        else -> null
                    }
                    if (target != null) {
                        accumulated = 1f
                        if (target != mode) {
                            onModeChange(target)
                            // 月视图放大到周视图：上报捏合中心的纵向位置，用于定位到手指所在周
                            if (mode == CalendarMode.MONTH && target == CalendarMode.WEEK) {
                                onZoomedInCenterY?.invoke((pressed[0].position.y + pressed[1].position.y) / 2f)
                            }
                        }
                    }
                }
            }
            if (multiTouch) event.changes.forEach { it.consume() }
            if (event.changes.none { it.pressed }) break
        }
    }
}

// 单指滑动导航：月视图上下滑动切换月份，周/日视图左右滑动切换日期，替代原左右箭头
// 年视图不参与分片切换，其年份变化由网格的连续纵向滚动直接驱动
// 在 Initial 通道观察，触发后消费剩余事件避免误触子项点击；出现多指（交给双指缩放）或事件已被消费时放弃本次手势
@Composable
private fun Modifier.swipeNavigate(mode: CalendarMode, onAdvance: (Boolean) -> Unit): Modifier {
    val advance by rememberUpdatedState(onAdvance)
    return pointerInput(mode) {
        if (mode == CalendarMode.YEAR || mode == CalendarMode.MONTH) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var dx = 0f
            var dy = 0f
            var triggered = false
            val threshold = 48.dp.toPx()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.none { it.pressed }) break
                if (event.changes.count { it.pressed } > 1 || event.changes.any { it.isConsumed }) break
                val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                val delta = change.positionChange()
                dx += delta.x
                dy += delta.y
                if (!triggered) {
                    val horizontal = mode == CalendarMode.WEEK || mode == CalendarMode.DAY
                    val forward: Boolean? = when {
                        horizontal && abs(dx) > threshold && abs(dx) > abs(dy) -> dx < 0
                        !horizontal && abs(dy) > threshold && abs(dy) > abs(dx) -> dy < 0
                        else -> null
                    }
                    if (forward != null) {
                        advance(forward)
                        triggered = true
                    }
                }
                if (triggered) event.changes.forEach { it.consume() }
            }
        }
    }
}

// 年窗口与初始位置一起生效。显式导航由父级 key 重建；边缘重锚保留首月和像素偏移。
@Composable private fun YearGrid(
    cursor: DemoDate,
    tasks: List<TaskItem>,
    today: DemoDate,
    onYearChange: (Int) -> Unit,
    onSettledYear: (Int) -> Unit,
    onSelectDate: (DemoDate) -> Unit,
    onSelectMonth: (DemoDate) -> Unit
) {
    var window by rememberSaveable(stateSaver = listSaver(
        save = { listOf(it.anchorYear, it.initialMonth, it.scrollOffset) },
        restore = { YearGridWindow(it[0], it[1], it[2]) }
    )) { mutableStateOf(YearGridWindow(cursor.year, cursor.month)) }
    val taskSnapshot = tasks.toList()
    val currentCursor by rememberUpdatedState(cursor)
    val reportYear by rememberUpdatedState(onYearChange)
    val reportSettledYear by rememberUpdatedState(onSettledYear)
    key(window) {
        val activeWindow = window
        // 显式日期导航由父级 key 重建窗口；二级页面返回则恢复当前窗口的精确滚动位置。
        val state = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState(activeWindow.initialIndex, activeWindow.scrollOffset) }
        LaunchedEffect(state) {
            snapshotFlow { state.firstVisibleItemIndex to state.isScrollInProgress }
                .collect { (index, scrolling) ->
                    val year = activeWindow.monthAt(index).year
                    reportYear(year)
                    if (!scrolling) {
                        if (year != currentCursor.year) reportSettledYear(year)
                        window = activeWindow.recenteredAt(index, state.firstVisibleItemScrollOffset)
                    }
                }
        }
        LazyVerticalGrid(state = state, columns = GridCells.Fixed(2), modifier = Modifier.fillMaxSize().padding(horizontal = PandoraCalendarDimens.contentHorizontal), contentPadding = PaddingValues(bottom = 96.dp), horizontalArrangement = Arrangement.spacedBy(PandoraGrid.gutter), verticalArrangement = Arrangement.spacedBy(PandoraGrid.gutter)) {
            items(activeWindow.itemCount, key = { monthKey(activeWindow.monthAt(it)) }, contentType = { "year-month" }) { index ->
                val month = activeWindow.monthAt(index)
                val weeks = remember(month) { monthWeeks(month) }
                val dayTaskColors = remember(month, taskSnapshot) {
                    val lastDay = month.plusMonths(1).plusDays(-1)
                    val monthTasks = taskSnapshot.filter { it.end >= month && it.start <= lastDay }
                    (1..lastDay.day).associateWith { day ->
                        val date = month.copy(day = day)
                        monthTasks.firstOrNull { date >= it.start && date <= it.end }?.let(::taskColor) ?: Color.Transparent
                    }
                }
                val colors = PandoraTheme.colors
                Column(Modifier.fillMaxWidth().clip(PandoraShapes.small).background(colors.surface).border(PandoraDimensions.borderWidth, colors.border, PandoraShapes.small).padding(PandoraSpacing.space4)) {
                    Text(if (month.month == 1) "${month.year}年1月" else "${month.month}月", style = PandoraTypography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "打开${month.month}月") { onSelectMonth(month) }.padding(horizontal = PandoraSpacing.space2))
                    Row(Modifier.fillMaxWidth()) { listOf("一", "二", "三", "四", "五", "六", "日").forEach { Text(it, Modifier.weight(1f), style = PandoraTypography.calendarMicro, textAlign = TextAlign.Center, color = colors.textTertiary) } }
                    YearMonthDates(month, weeks, dayTaskColors, today, onSelectDate)
                }
            }
        }
    }
}

/** One cached date layer per month; transparent cells retain independent accessible actions. */
@Composable private fun YearMonthDates(
    month: DemoDate,
    weeks: List<List<DemoDate>>,
    dayTaskColors: Map<Int, Color>,
    today: DemoDate,
    onSelectDate: (DemoDate) -> Unit
) {
    val colors = PandoraTheme.colors
    val dates = remember(weeks) { weeks.flatten() }
    val labels = remember(dates) { dates.map { it.day.toString() } }
    val fontSize = PandoraTypography.calendarMicro.fontSize
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(Modifier.fillMaxWidth().drawWithCache {
        val normal = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fontSize.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT
        }
        val emphasized = android.graphics.Paint(normal).apply {
            typeface = if (android.os.Build.VERSION.SDK_INT >= 28)
                android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 600, false)
            else android.graphics.Typeface.DEFAULT_BOLD
        }
        val rowHeight = 24.dp.toPx()
        val columnWidth = size.width / 7
        val normalBaseline = (20.dp.toPx() - normal.fontMetrics.ascent - normal.fontMetrics.descent) / 2
        val emphasizedBaseline = (20.dp.toPx() - emphasized.fontMetrics.ascent - emphasized.fontMetrics.descent) / 2
        onDrawBehind {
            dates.forEachIndexed { index, date ->
                val column = if (rightToLeft) 6 - index % 7 else index % 7
                val x = (column + .5f) * columnWidth
                val y = (index / 7) * rowHeight
                val inMonth = date.month == month.month
                val isToday = date == today
                if (isToday) drawCircle(colors.primaryContainer, 10.dp.toPx(), Offset(x, y + 10.dp.toPx()))
                val marker = if (inMonth) dayTaskColors[date.day] ?: Color.Transparent else Color.Transparent
                if (marker != Color.Transparent) drawCircle(marker, 2.dp.toPx(), Offset(x, y + 22.dp.toPx()))
                val paint = if (isToday) emphasized else normal
                paint.color = (if (inMonth) colors.textPrimary else colors.textDisabled).toArgb()
                drawContext.canvas.nativeCanvas.drawText(labels[index], x, y + if (isToday) emphasizedBaseline else normalBaseline, paint)
            }
        }
    }) {
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(Modifier.weight(1f).height(24.dp)
                        .semantics {
                            contentDescription = "${date.year}年${date.month}月${date.day}日"
                            if (date == today) stateDescription = "今天"
                        }
                        .clickable(role = Role.Button) { onSelectDate(date) })
                }
            }
        }
    }
}
