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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

private fun Map<String, BigDecimal>.text() = entries.sortedByDescending { it.value }.joinToString(" +\u00a0") { money(it.value, it.key) }

private fun plain(amount: BigDecimal, currency: String): String = NumberFormat.getNumberInstance().apply {
    minimumFractionDigits = Currency.getInstance(currency).defaultFractionDigits
    maximumFractionDigits = minimumFractionDigits
}.format(amount)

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
    val aMonth = stringResource(R.string.a_month)
    val cancelled = stringResource(R.string.cancelled)
    val ending = remember(expenses, today) { expenses.ending(today) }
    val current = day == null && month == YearMonth.from(today) && (upcoming.isNotEmpty() || ending.isNotEmpty())
    val next = upcoming.values.flatten().sortedBy { it.date }
    val switchable = current && next.any { it.expense.expected != null }
    val chosen = day
    val sections = when {
        expenses.isEmpty() -> emptyList()
        chosen != null -> listOf(Section(chosen.text("EEEE d MMMM"), charges.filter { it.date == chosen }, empty = R.string.empty_day, dated = false))
        current -> {
            val going = if (switchable && byMethod) {
                next.groupBy { it.expense.expected ?: noMethod }.toSortedMap(compareBy({ it == noMethod }, { it })).map { (method, charges) ->
                    Section(method, charges, aMonth.format(charges.map { it.expense }.yearly(today).monthly().text()), logo = method != noMethod)
                }
            } else upcoming.map { (repeat, charges) -> Section(repeats.getValue(repeat), charges, total = "", repeats = false) }
            if (ending.isEmpty()) going else going + Section(cancelled, ending, total = "", dated = false)
        }
        else -> listOf(Section(month.atDay(1).text("LLLL yyyy"), charges))
    }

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
                Movement(it, section.dated, section.repeats, today, Modifier.animateItem(placementSpec = null, fadeOutSpec = null)) { editing = it.expense }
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
            Calendar(pager, month, expenses, today, day) { day = if (day == it) null else it }
            if (expenses.isEmpty()) Starters { adding = it }
            val yearly = remember(expenses, today) { expenses.yearly(today) }
            if (yearly.isNotEmpty()) Totals(yearly)
        }
        Box(Modifier.fillMaxSize().padding(top = insets.calculateTopPadding()), Alignment.TopCenter) {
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
private fun Totals(yearly: Map<String, BigDecimal>) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val monthLabel = stringResource(R.string.per_month)
    val yearLabel = stringResource(R.string.per_year)
    val monthly = yearly.monthly()
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
        Row {
            Spacer(Modifier.weight(0.5f))
            listOf(monthLabel, yearLabel).forEach {
                Text(it, Modifier.weight(1f).clearAndSetSemantics {}, color = grey, fontSize = 13.sp, textAlign = TextAlign.End)
            }
        }
        yearly.entries.sortedByDescending { it.value }.forEach { (currency, sum) ->
            Row {
                Text(Currency.getInstance(currency).symbol, Modifier.weight(0.5f).alignByBaseline().clearAndSetSemantics {}, color = grey, fontSize = 15.sp)
                listOf(monthLabel to monthly.getValue(currency), yearLabel to sum).forEach { (label, amount) ->
                    val spoken = "$label: ${money(amount, currency)}"
                    Text(
                        plain(amount, currency),
                        Modifier.weight(1f).alignByBaseline().clearAndSetSemantics { contentDescription = spoken },
                        fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

@Composable
private fun Calendar(
    pager: PagerState, month: YearMonth, expenses: List<Expense>, today: LocalDate, selected: LocalDate?,
    onDay: (LocalDate) -> Unit,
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
    val title: String, val charges: List<Charge>, val total: String = charges.totals().text(), val empty: Int = R.string.empty,
    val dated: Boolean = true, val repeats: Boolean = true, val logo: Boolean = false,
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
private fun Movement(charge: Charge, dated: Boolean, repeats: Boolean, today: LocalDate, modifier: Modifier, onEdit: () -> Unit) {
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
            Tile(expense, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(expense.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val ended = when {
                    Store.expenses.any { it.name == expense.name && it.active(today) } -> null
                    expense.until != null && expense.until >= today -> stringResource(R.string.ends_on, expense.until.text("d MMM"))
                    else -> stringResource(R.string.inactive)
                }
                val moving = expense.nextMethod?.takeIf { date >= today }?.let { stringResource(R.string.expected_on, it.replace(' ', '\u00a0')) }
                val brand = expense.brand?.takeUnless { expense.name.contains(it, ignoreCase = true) }
                val repeat = stringResource(expense.repeat.label).takeIf { repeats && expense.repeat != Repeat.MONTHLY }
                val detail = listOfNotNull(date.near(today).takeIf { dated }, moving, repeat, brand, ended).joinToString(" · ")
                if (detail.isNotEmpty()) Text(detail, color = grey, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(money(expense.amount, expense.currency), fontWeight = FontWeight.SemiBold)
                Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp).rotate(turn), tint = grey)
            }
        }
        AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(Modifier.padding(start = 78.dp, end = 20.dp, top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                Detail(R.string.method, expense.method ?: stringResource(R.string.not_set), expense.method)
                expense.nextMethod?.let { Detail(R.string.next_method, it, it) }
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
private fun Detail(label: Int, value: String, logo: String? = null) {
    Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
        Text(stringResource(label), Modifier.weight(0.4f).alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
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
