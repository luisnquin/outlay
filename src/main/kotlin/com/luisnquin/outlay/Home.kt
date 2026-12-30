package com.luisnquin.outlay

import android.content.Context
import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit
import android.icu.text.RelativeDateTimeFormatter.Direction
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val FIRST_MONTH: YearMonth = YearMonth.of(2000, 1)

private val CODE_BEFORE_DIGIT = Regex("(?<=\\p{L})(?=\\d)")

fun money(amount: BigDecimal, currency: String): String =
    NumberFormat.getCurrencyInstance().apply { this.currency = Currency.getInstance(currency) }.format(amount).replace(CODE_BEFORE_DIGIT, "\u00a0")

private fun Cost.mark(text: String) = if (estimated) "≈\u00a0$text" else text

fun money(cost: Cost, currency: String): String = cost.mark(money(cost.amount, currency))

private fun Map<String, Cost>.text() = entries.sortedByDescending { it.value.amount }.joinToString(" +\u00a0") { money(it.value, it.key) }

fun plain(cost: Cost, currency: String): String {
    val digits = Currency.getInstance(currency).defaultFractionDigits
    return cost.mark(NumberFormat.getNumberInstance().apply { minimumFractionDigits = digits; maximumFractionDigits = digits }.format(cost.amount))
}

@Composable
fun Charge.state(): String? = when {
    !expense.varies -> null
    !open -> stringResource(R.string.paid)
    else -> stringResource(if (billed == null) R.string.estimate else R.string.to_pay)
}

fun LocalDate.text(pattern: String): String = format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

@Composable
fun Home(today: LocalDate) {
    val expenses = Store.expenses
    val pager = rememberPagerState(ChronoUnit.MONTHS.between(FIRST_MONTH, YearMonth.from(today)).toInt()) { 1200 }
    val month = FIRST_MONTH.plusMonths(pager.currentPage.toLong())
    var day by remember(month) { mutableStateOf<LocalDate?>(null) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    var adding by remember { mutableStateOf<String?>(null) }

    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val charges = remember(expenses, month) { expenses.charges(month.atDay(1), month.atEndOfMonth()) }
    val upcoming = remember(expenses, today) { expenses.upcoming(today) }
    var byMethod by rememberSaveable { mutableStateOf(false) }
    val repeats = Repeat.entries.associateWith { stringResource(it.label) }
    val noMethod = stringResource(R.string.no_method)
    val cancelled = stringResource(R.string.cancelled)
    val toSettle = stringResource(R.string.to_settle)
    var summing by remember { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val thisMonth = month == YearMonth.from(today)
    val ended = remember(expenses, today, month) {
        expenses.ended(month.atDay(1), month.atEndOfMonth(), today).filter { gone -> thisMonth || charges.none { it.expense.id == gone.expense.id } }
    }
    val current = day == null && thisMonth && (upcoming.isNotEmpty() || ended.isNotEmpty())
    val next = upcoming.values.flatten().sortedBy { it.date }
    val (unsettled, later) = next.partition { it.open && it.date <= month.atEndOfMonth() }
    val going = later.map { it.orPaidIn(month) }.sortedBy { it.date }
    val switchable = current && going.any { it.method != null }
    val chosen = day
    val sections = when {
        expenses.isEmpty() -> emptyList()
        chosen != null -> listOf(charges.filter { it.date == chosen }.let { Section(chosen.text("EEEE d MMMM"), it, if (it.size > 1) it.sum().text() else "", empty = R.string.empty_day, dated = false) })
        current -> {
            val rest = if (switchable && byMethod) {
                val (moving, staying) = going.partition { it.move != null }
                moving.groupBy { it.move?.copy(since = null) }.map { (move, charges) -> Section("${move?.from} → ${move?.to}", charges, move = move) } +
                    staying.groupBy { it.method ?: noMethod }.toSortedMap(compareBy({ it == noMethod }, { it })).map { (method, charges) -> Section(method, charges, logo = method != noMethod) }
            } else going.groupBy { it.expense.repeat }.toSortedMap().map { (repeat, charges) -> Section(repeats.getValue(repeat), charges, repeats = false) }
            if (unsettled.isEmpty()) rest else listOf(Section(toSettle, unsettled)) + rest
        }
        else -> listOf(Section(month.atDay(1).text("LLLL yyyy"), charges))
    } + if (day == null && ended.isNotEmpty()) listOf(Section(cancelled, ended, dated = false, gone = true)) else emptyList()

    val list = rememberLazyListState()
    val top = if (wide) 0 else 1
    val movements: LazyListScope.() -> Unit = {
        if (sections.isNotEmpty()) stickyHeader("top") {
            Pinned(list, sections, top) {
                if (switchable) Segmented(
                    listOf(false, true), byMethod, { stringResource(if (it) R.string.by_method else R.string.by_date) },
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
                ) {
                    if (it != byMethod && list.firstVisibleItemIndex > top) list.requestScrollToItem(top)
                    byMethod = it
                }
            }
        }
        sections.forEachIndexed { i, section ->
            if (i > 0) item { Heading(section) }
            if (section.charges.isEmpty()) item { Text(stringResource(section.empty), Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(section.charges, key = { "${it.expense.id} ${it.date}" }) {
                Movement(it, section, today, Modifier.animateItem(placementSpec = null, fadeOutSpec = null)) { editing = it.expense }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    val context = LocalContext.current
    LaunchedEffect(expenses) { withContext(Dispatchers.Default) { expenses.distinctBy { Triple(it.icon, it.name, it.brand) }.forEach { it.logo(context) } } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            val label = stringResource(R.string.add)
            AnimatedVisibility(wide || !list.lastScrolledForward || !list.canScrollForward, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                FloatingActionButton(
                    onClick = { adding = "" },
                    modifier = Modifier.padding(start = if (wide) 28.dp else 0.dp).semantics { contentDescription = label },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                ) { Icon(painterResource(R.drawable.ic_plus), null) }
            }
        },
        floatingActionButtonPosition = if (wide) FabPosition.Start else FabPosition.Center,
    ) { insets ->
        val overview = @Composable {
            Spacer(Modifier.height(16.dp))
            Calendar(pager, month, expenses, today, day, { settings = true }) { day = if (day == it) null else it }
            if (expenses.isEmpty()) Starters { adding = it }
            if (charges.isNotEmpty()) Total(month, charges.sum()) { summing = true }
            if (next.isNotEmpty()) Yearly(next.filter { expenses.after(it.expense) == null }.sum { it.expense.yearly })
        }
        Box(Modifier.fillMaxSize().padding(top = insets.calculateTopPadding()).imePadding(), Alignment.TopCenter) {
            val bottom = insets.calculateBottomPadding() + 96.dp
            if (wide) {
                Row(Modifier.widthIn(max = 1000.dp).padding(horizontal = 24.dp), Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = bottom)) { overview() }
                    LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 16.dp, bottom = bottom), content = movements)
                }
            } else {
                LazyColumn(state = list, contentPadding = PaddingValues(bottom = bottom)) {
                    item { Column { overview() } }
                    movements()
                }
            }
        }
    }

    if (adding != null || editing != null) {
        val start = day ?: if (month == YearMonth.from(today)) today else month.atDay(1)
        Editor(editing, start, adding.orEmpty()) { adding = null; editing = null }
    }
    if (settings) Settings { settings = false }
    if (summing) Breakdown(month, charges, ended.map { it.expense }) { summing = false }
}

private val POPULAR = listOf(
    "Netflix", "Spotify", "YouTube", "Disney Plus", "Prime Video", "HBO Max",
    "Google One", "iCloud", "ChatGPT", "Claude", "Xbox", "PlayStation",
)

@Composable
private fun Starters(onPick: (String) -> Unit) {
    Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(4.dp)) {
        Caption(stringResource(R.string.suggestions), Modifier.padding(horizontal = 20.dp))
        LazyRow(contentPadding = TileInset) {
            items(POPULAR) { name -> Suggestion(name, null, { Tile(name, name, 44.dp) }) { onPick(name) } }
        }
    }
}

@Composable
private fun Total(month: YearMonth, sums: Map<String, Cost>, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().clip(ControlShape).background(colors.surfaceContainerHighest)
            .clickable(role = Role.Button, onClick = onOpen).padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.month_total, month.atDay(1).text("MMMM")), Modifier.weight(1f), color = colors.onSurfaceVariant, fontSize = 14.sp)
        Column(horizontalAlignment = Alignment.End) {
            sums.entries.sortedByDescending { it.value.amount }.forEach { (currency, sum) -> Text(money(sum, currency), fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold) }
        }
        Icon(painterResource(R.drawable.ic_next), null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun Yearly(sums: Map<String, Cost>) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.padding(start = 36.dp, end = 60.dp, top = 4.dp, bottom = 12.dp).fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.per_year), Modifier.weight(1f).alignByBaseline(), color = grey, fontSize = 14.sp)
        Column(Modifier.alignByBaseline(), horizontalAlignment = Alignment.End) {
            sums.entries.sortedByDescending { it.value.amount }.forEach { (currency, sum) -> Text(money(sum, currency), color = grey, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun Calendar(
    pager: PagerState, month: YearMonth, expenses: List<Expense>, today: LocalDate, selected: LocalDate?,
    onSettings: () -> Unit, onDay: (LocalDate) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val firstWeekday = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val grey = MaterialTheme.colorScheme.onSurfaceVariant

    @Composable
    fun Arrow(icon: Int, label: String, step: Int) {
        IconButton({ scope.launch { pager.animateScrollToPage(pager.currentPage + step) } }) {
            Icon(painterResource(icon), label, Modifier.size(20.dp), tint = grey)
        }
    }

    Column(Modifier.padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).heightIn(min = 52.dp).padding(start = 8.dp), Arrangement.Center) {
                Text(month.atDay(1).text("LLLL yyyy").replaceFirstChar(Char::uppercase), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onSettings) { Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings), Modifier.size(20.dp), tint = grey) }
            Arrow(R.drawable.ic_previous, stringResource(R.string.previous), -1)
            Arrow(R.drawable.ic_next, stringResource(R.string.next), 1)
        }
        Row {
            repeat(7) {
                Box(Modifier.weight(1f), Alignment.Center) {
                    Text(firstWeekday.plus(it.toLong()).getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault()), color = grey, fontSize = 12.sp)
                }
            }
        }
        HorizontalPager(pager, beyondViewportPageCount = 1) { page ->
            val shown = FIRST_MONTH.plusMonths(page.toLong())
            val byDay = remember(expenses, shown) { expenses.charges(shown.atDay(1), shown.atEndOfMonth()).groupBy { it.date } }
            val blanks = (shown.atDay(1).dayOfWeek.value - firstWeekday.value + 7) % 7
            Column(Modifier.height(300.dp)) {
                repeat((blanks + shown.lengthOfMonth() + 6) / 7) { week ->
                    Row(Modifier.weight(1f)) {
                        repeat(7) { column ->
                            val number = week * 7 + column - blanks + 1
                            Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                                if (number in 1..shown.lengthOfMonth()) {
                                    val date = shown.atDay(number)
                                    Day(date, byDay[date].orEmpty(), date == today, date == selected) { onDay(date) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Day(date: LocalDate, charges: List<Charge>, today: Boolean, chosen: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val logos = remember(charges) { charges.map { it.expense }.distinctBy { it.logo(context) ?: it.id } }
    val label = (listOf(date.text("d MMMM")) + charges.map { it.expense.name }).joinToString()
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
            .border(1.5.dp, if (chosen && logos.isNotEmpty()) colors.onSurface else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .clearAndSetSemantics { contentDescription = label; selected = chosen; onClick { onClick(); true } },
        Alignment.Center,
    ) {
        if (logos.isEmpty()) {
            Text(
                "${date.dayOfMonth}", fontSize = 15.sp,
                color = if (chosen) colors.onPrimary else colors.onSurface,
                fontWeight = if (today || chosen) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.background(if (chosen) colors.primary else Color.Transparent, CircleShape)
                    .border(1.5.dp, if (today) colors.onSurface else Color.Transparent, CircleShape).size(34.dp).wrapContentSize(),
            )
        } else {
            if (logos.size > 1) Tile(logos[1], 30.dp, Modifier.offset(x = 4.dp, y = (-5).dp))
            Tile(logos[0], 32.dp, Modifier.offset(x = (-2).dp))
            Text(
                "${date.dayOfMonth}", fontSize = 10.sp, lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (today) colors.onPrimary else colors.onSurface,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .background(if (today) colors.primary else colors.background, RoundedCornerShape(6.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

private data class Section(
    val title: String, val charges: List<Charge>, val total: String = "", val empty: Int = R.string.empty,
    val dated: Boolean = true, val repeats: Boolean = true, val logo: Boolean = false, val gone: Boolean = false, val move: Move? = null,
)

@Composable
private fun Pinned(list: LazyListState, sections: List<Section>, top: Int, switcher: @Composable () -> Unit) {
    val starts = remember(sections) { sections.dropLast(1).runningFoldIndexed(top + 1) { i, at, it -> at + (if (i > 0) 1 else 0) + maxOf(1, it.charges.size) + 1 } }
    var above by remember { mutableIntStateOf(0) }
    fun line() = (list.layoutInfo.visibleItemsInfo.find { it.index == top }?.offset ?: 0) + above
    val reading by remember(sections) {
        derivedStateOf {
            val line = line()
            val item = list.layoutInfo.visibleItemsInfo.filter { it.index > top && it.offset <= line }.maxOfOrNull { it.index } ?: 0
            starts.indexOfLast { it <= item }.coerceAtLeast(0)
        }
    }
    Column(Modifier.pointerInput(Unit) {}) {
        Box(Modifier.zIndex(1f).background(MaterialTheme.colorScheme.background).onSizeChanged { above = it.height }) { switcher() }
        Heading(sections[reading], Modifier.graphicsLayer {
            val next = starts.getOrNull(reading + 1)?.let { start -> list.layoutInfo.visibleItemsInfo.find { it.index == start } }
            translationY = if (next == null) 0f else minOf(0f, next.offset - line() - size.height)
        })
    }
}

@Composable
private fun Movement(charge: Charge, section: Section, today: LocalDate, modifier: Modifier, onEdit: () -> Unit) {
    val (date, expense) = charge
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 270f else 90f)
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }
                .semantics { if (open) collapse { open = false; true } else expand { open = true; true } }
                .heightIn(min = 64.dp).padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Tile(expense, 44.dp, Modifier.alpha(if (section.gone) 0.5f else 1f))
            Column(Modifier.weight(1f)) {
                Text(expense.name, color = if (section.gone) grey else Color.Unspecified, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val ended = when {
                    Store.expenses.any { it.name == expense.name && it.active(today) } -> null
                    expense.until != null && expense.until >= today -> stringResource(R.string.ends_on, expense.until.text("d MMM"))
                    section.gone && expense.until != null -> stringResource(R.string.ended_on, expense.until.text("d MMM"))
                    else -> stringResource(R.string.inactive)
                }
                val move = charge.move?.takeUnless { section.gone || YearMonth.from(date) < YearMonth.from(today) }
                val state = charge.state()?.takeUnless { section.gone }
                val brand = expense.brand?.takeUnless { expense.name.contains(it, ignoreCase = true) }
                val repeat = stringResource(expense.repeat.label).takeIf { section.repeats && expense.repeat != Repeat.MONTHLY }
                val price = Store.expenses.after(expense)?.takeIf { it.date > today && it.cost != expense.cost }?.let { stringResource(R.string.price_from, money(it.cost, it.currency), it.date.text("d MMM")) }
                    ?: Store.expenses.before(expense)?.takeIf { date == expense.date && it.cost != expense.cost }?.let { stringResource(R.string.price_was, money(it.cost, it.currency)) }
                val detail = listOfNotNull(date.near(today).takeIf { section.dated }, state, price?.takeUnless { section.gone }, move?.since?.let { stringResource(R.string.changes_on, it.text("d MMM")) }, repeat, brand, ended).joinToString(" · ")
                if (detail.isNotEmpty()) Text(detail, color = grey, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (move != null && section.move == null) Route(move, Modifier.padding(top = 4.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    money(charge.cost, expense.currency), color = if (section.gone) grey else Color.Unspecified, fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.LineThrough.takeIf { section.gone },
                )
                Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp).rotate(turn), tint = grey)
            }
        }
        AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(Modifier.padding(start = 78.dp, end = 20.dp, top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                if (expense.varies && !section.gone && expense.due(minOf(date, today)) == expense.due(date)) Record(charge, today)
                if (!expense.varies && expense.until == null && expense.date <= today && charge == expense.next(today)) Leaving(expense, today)
                Detail(R.string.method, charge.method ?: stringResource(R.string.not_set), charge.method)
                charge.movedFrom?.let { Detail(R.string.before, it, it) }
                expense.moves.filterKeys { it > date }.forEach { (day, method) -> Detail(stringResource(R.string.from_day, day.text("d MMM yyyy")), method, method) }
                if (expense.paid.isNotEmpty()) Detail(
                    R.string.charged, expense.paid.entries.reversed().take(6).joinToString("\n") { "${it.key.text("d MMM")}: ${money(it.value, expense.currency)}" },
                )
                Store.expenses.soFar(expense, today).ifEmpty { null }?.let { Detail(R.string.so_far, it.text()) }
                Detail(R.string.repeats, stringResource(expense.repeat.label))
                Detail(R.string.first, expense.date.text("d MMM yyyy"))
                expense.until?.let { Detail(R.string.ends, it.text("d MMM yyyy")) }
                expense.brand?.let { Detail(R.string.brand, it) }
                expense.note?.let { Detail(R.string.note, it) }
                expense.source?.let { Detail(R.string.source, it) }
                Action(stringResource(R.string.edit), Modifier.fillMaxWidth().padding(top = 4.dp), Tone.QUIET, onClick = onEdit)
            }
        }
    }
}

@Composable
private fun Route(move: Move, modifier: Modifier = Modifier, size: TextUnit = 13.sp, logo: Dp = 18.dp, weight: FontWeight = FontWeight.Medium) {
    FlowRow(modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        @Composable
        fun Payer(name: String) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tile(name, name, logo)
            Text(name, fontSize = size, fontWeight = weight)
        }
        Payer(move.from)
        Text("→", fontSize = size, fontWeight = weight)
        Payer(move.to)
    }
}

@Composable
private fun Record(charge: Charge, today: LocalDate) {
    val known = if (charge.open) charge.billed else charge.cost.amount
    var text by remember(charge) { mutableStateOf(known?.toPlainString().orEmpty()) }
    val amount = text.amount()
    val focus = LocalFocusManager.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(Modifier.weight(1f), error = text.isNotEmpty() && amount == null) {
            Input(
                text, { text = it }, stringResource(if (charge.open) R.string.amount_billed else R.string.amount_paid), Modifier.weight(1f),
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        Action(stringResource(R.string.save), tone = Tone.QUIET, enabled = if (text.isEmpty()) known != null else amount != null && amount != known) {
            focus.clearFocus()
            Store.upsert(listOf(if (charge.open) charge.billedAt(amount) else charge.paidOn(charge.date, amount)))
        }
    }
    if (charge.open && amount != null) Action(stringResource(R.string.mark_paid), Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Store.upsert(listOf(charge.paidOn(minOf(charge.date, today), amount)))
    }
}

@Composable
private fun Leaving(expense: Expense, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val last = expense.cancelled(today).until ?: return
    val steps = listOf(
        today to stringResource(R.string.cancel_with, expense.brand ?: expense.name),
        last to stringResource(R.string.last_day),
        last.plusDays(1) to stringResource(R.string.not_charged, money(expense.cost, expense.currency)),
    )
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(ControlShape).background(colors.surfaceContainerHighest).padding(16.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.if_cancelled), Modifier.semantics { heading() }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Column {
            steps.forEachIndexed { i, (day, text) ->
                Row(
                    Modifier.semantics(mergeDescendants = true) {}.drawBehind {
                        val dot = Offset(4.dp.toPx(), 9.sp.toPx())
                        if (i < steps.lastIndex) drawLine(colors.outline, dot, dot.copy(y = dot.y + size.height), 1.5.dp.toPx())
                        drawCircle(if (i == 0) colors.primary else colors.outline, 4.dp.toPx(), dot)
                    }.padding(start = 18.dp, bottom = if (i < steps.lastIndex) 10.dp else 0.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    Text(day.text("d MMM yyyy"), Modifier.weight(0.4f).alignByBaseline(), color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
                    Text(text, Modifier.weight(0.6f).alignByBaseline(), fontSize = 14.sp, lineHeight = 18.sp)
                }
            }
        }
        Text(stringResource(R.string.saves, money(expense.yearly, expense.currency)), color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun Detail(label: Int, value: String, logo: String? = null) = Detail(stringResource(label), value, logo)

@Composable
private fun Detail(label: String, value: String, logo: String? = null) {
    Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(0.4f).alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
        Row(Modifier.weight(0.6f).alignByBaseline(), Arrangement.spacedBy(8.dp)) {
            if (logo != null) Tile(logo, logo, 20.dp)
            Text(value, Modifier.alignByBaseline(), fontSize = 14.sp, lineHeight = 18.sp)
        }
    }
}

private fun LocalDate.near(today: LocalDate): String {
    val direction = when (ChronoUnit.DAYS.between(today, this)) {
        -1L -> Direction.LAST
        0L -> Direction.THIS
        1L -> Direction.NEXT
        else -> null
    }
    val text = direction?.let { RelativeDateTimeFormatter.getInstance().format(it, AbsoluteUnit.DAY) } ?: text("EEE d MMM")
    return text.replaceFirstChar(Char::uppercase)
}

@Composable
private fun Heading(section: Section, modifier: Modifier = Modifier) {
    val page = MaterialTheme.colorScheme.background
    val text = section.title.replaceFirstChar(Char::uppercase)
    Row(
        modifier.fillMaxWidth().drawBehind {
            val fade = 12.dp.toPx()
            drawRect(page)
            drawRect(Brush.verticalGradient(listOf(page, page.copy(alpha = 0f)), size.height, size.height + fade), Offset(0f, size.height), Size(size.width, fade))
        }.padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        if (section.move != null) {
            Route(section.move, Modifier.semantics { heading() }, 18.sp, 28.dp, FontWeight.SemiBold)
            return@Row
        }
        if (section.logo) Tile(text, text, 28.dp, Modifier.align(Alignment.CenterVertically))
        Text(text, Modifier.alignByBaseline().semantics { heading() }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(section.total, Modifier.weight(1f).alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.End)
    }
}

private fun Expense.logo(context: Context) = listOfNotNull(icon, name, brand).firstNotNullOfOrNull { Logos.find(context, it) }

@Composable
fun Tile(expense: Expense, size: Dp, modifier: Modifier = Modifier) =
    Tile(expense.icon ?: expense.name, expense.name, size, modifier, expense.brand)

@Composable
fun Tile(icon: String, name: String, size: Dp, modifier: Modifier = Modifier, brand: String? = null) {
    val context = LocalContext.current
    val logo = remember(icon, name, brand) { listOfNotNull(icon, name, brand).firstNotNullOfOrNull { Logos.find(context, it) } }
    when {
        logo != null -> Tile(size, if (logo.light) Color(0xFF111111) else Color.White, modifier) {
            Image(logo.image, null, Modifier.fillMaxSize().padding(if (logo.full) 0.dp else size * 0.14f))
        }
        name.isBlank() -> Mark(R.drawable.ic_image, size, modifier)
        else -> Tile(size, MaterialTheme.colorScheme.surfaceContainerHighest, modifier) {
            Text(name.trim().take(1).uppercase(), color = MaterialTheme.colorScheme.onSurface, fontSize = (size.value * 0.45f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun Mark(icon: Int, size: Dp, modifier: Modifier = Modifier) = Tile(size, MaterialTheme.colorScheme.surfaceContainerHighest, modifier) {
    Icon(painterResource(icon), null, Modifier.size(size * 0.45f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Tile(size: Dp, fill: Color, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(size * 0.28f)
    Box(modifier.size(size).clip(shape).background(fill).border(0.5.dp, Color.Gray.copy(alpha = 0.3f), shape), Alignment.Center, content = content)
}
