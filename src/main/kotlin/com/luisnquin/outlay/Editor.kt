package com.luisnquin.outlay

import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

private val SheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

val TileInset = PaddingValues(horizontal = 16.dp)

private fun Modifier.bleed(by: Dp) = layout { row, limits ->
    val extra = by.roundToPx()
    val placed = row.measure(limits.offset(horizontal = extra * 2))
    layout(placed.width - extra * 2, placed.height) { placed.place(-extra, 0) }
}

private val BANKS = listOf(
    "BCP", "BBVA", "Interbank", "Scotiabank", "Yape", "Plin", "iO", "BanBif", "Banco Pichincha", "Banco Falabella", "Banco Ripley",
    "Mibanco", "Banco de la Nación", "Caja Arequipa", "Compartamos", "Ligo", "Prex",
)

private fun localCurrency() = runCatching { Currency.getInstance(Locale.getDefault()) }.getOrNull()?.currencyCode ?: "USD"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(expense: Expense?, start: LocalDate, preset: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(expense?.name ?: preset) }
    var brand by remember { mutableStateOf(expense?.brand.orEmpty()) }
    var method by remember { mutableStateOf(expense?.method.orEmpty()) }
    var nextMethod by remember { mutableStateOf(expense?.nextMethod.orEmpty()) }
    var icon by remember { mutableStateOf(expense?.icon) }
    var amount by remember { mutableStateOf(expense?.amount?.toPlainString().orEmpty()) }
    var currency by remember { mutableStateOf(expense?.currency ?: Store.expenses.groupingBy { it.currency }.eachCount().maxByOrNull { it.value }?.key ?: localCurrency()) }
    var repeat by remember { mutableStateOf(expense?.repeat ?: Repeat.MONTHLY) }
    var date by remember { mutableStateOf(expense?.date ?: start) }
    var until by remember { mutableStateOf(expense?.until) }
    var picking by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var branding by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf<Int?>(null) }
    var linking by remember { mutableStateOf(false) }
    val amountFocus = remember { FocusRequester() }

    val value = amount.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val currencies = remember { (listOf(currency, "USD", localCurrency()) + Store.expenses.map { it.currency }).distinct() }
    val matches = remember(name) { Logos.search(context, name) }
    val known = remember(name) {
        if (expense != null) emptyList() else Store.expenses.groupBy { it.name.lowercase() to it.brand?.lowercase() }.values
            .sortedByDescending { it.size }.map { same -> same.maxBy { it.date } }
            .filter { it.name.contains(name.trim(), true) || it.brand.orEmpty().contains(name.trim(), true) }.take(20)
    }
    val brands = remember(brand) { Store.expenses.asReversed().mapNotNull { it.brand }.suggest(brand) }
    val payer = if (paying == R.string.next_method) nextMethod else method
    val methods = remember(payer) { Store.expenses.asReversed().flatMap { listOfNotNull(it.nextMethod, it.method) }.plus(BANKS).suggest(payer) }
    fun paying(field: Int, focused: Boolean) { if (focused) paying = field else if (paying == field) paying = null }

    val icons = name.isNotBlank() && (choosing || expense == null && matches.isNotEmpty())

    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = SheetShape, containerColor = colors.surface) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    Tile(
                        icon ?: name, name, 56.dp, brand = brand,
                        modifier = Modifier.clip(ControlShape).clickable(name.isNotBlank(), stringResource(R.string.change_icon), Role.Button) { choosing = !choosing },
                    )
                    if (!icons && name.isNotBlank()) Icon(
                        painterResource(R.drawable.ic_edit), null,
                        Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(20.dp).background(colors.primary, CircleShape).padding(5.dp),
                        tint = colors.onPrimary,
                    )
                }
                Field {
                    Input(
                        name, { name = it }, stringResource(R.string.name), Modifier.weight(1f), TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        keyboard = KeyboardOptions(KeyboardCapitalization.Words),
                    )
                }
            }
            if (icons) {
                LazyRow(Modifier.bleed(20.dp), contentPadding = TileInset) {
                    items(matches) { slug ->
                        Suggestion(Logos.title(slug), null, { Tile(slug, slug, 44.dp) }) {
                            if (Logos.title(slug).startsWith(name.trim(), ignoreCase = true)) name = Logos.title(slug)
                            icon = slug
                        }
                    }
                    item { Suggestion(stringResource(R.string.icon_from_url), null, { Mark(R.drawable.ic_link, 44.dp) }) { linking = !linking } }
                }
                if (linking) IconLink { icon = it; linking = false }
            }
            if (known.isNotEmpty()) {
                Caption(stringResource(R.string.reuse))
                LazyRow(Modifier.bleed(20.dp), contentPadding = TileInset) {
                    items(known) { old ->
                        Suggestion(old.name, money(old.amount, old.currency), { Tile(old, 44.dp) }) {
                            name = old.name
                            brand = old.brand.orEmpty()
                            method = old.method.orEmpty()
                            icon = old.icon
                            amount = old.amount.toPlainString()
                            currency = old.currency
                            repeat = old.repeat
                        }
                    }
                }
            }
            Field(error = amount.isNotEmpty() && value == null) {
                Input(
                    amount, { amount = it }, stringResource(R.string.amount), Modifier.weight(1f).padding(vertical = 8.dp).focusRequester(amountFocus),
                    TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold), placeholder = "0.00",
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(Modifier.widthIn(max = 180.dp).horizontalScroll(rememberScrollState())) {
                    Segmented(currencies, currency, { it }, spread = false) { currency = it }
                }
            }
            Segmented(Repeat.entries, repeat, { stringResource(it.label) }, Modifier.fillMaxWidth()) { repeat = it }
            Lines(listOfNotNull(
                { Line(stringResource(R.string.first), date.text("d MMM yyyy")) { picking = "date" } },
                {
                    Line(
                        stringResource(R.string.ends), until?.text("d MMM yyyy") ?: stringResource(R.string.never),
                        if (until?.let { it < date } == true) colors.error else colors.onSurface,
                    ) { picking = "until" }
                },
                { LineInput(stringResource(R.string.method), method, { method = it }, logo = true) { paying(R.string.method, it) } },
                expense?.let { { LineInput(stringResource(R.string.next_method), nextMethod, { nextMethod = it }, logo = true) { paying(R.string.next_method, it) } } },
                { LineInput(stringResource(R.string.brand), brand, { brand = it }) { branding = it } },
                expense?.note?.let { { Line(stringResource(R.string.note), it) } },
                expense?.source?.let { { Line(stringResource(R.string.source), it) } },
            ))
        }
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
            if (branding && brands.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
                Segmented(brands, brand, { it }, spread = false) { brand = it }
            }
            if (paying != null && methods.isNotEmpty()) LazyRow(Modifier.bleed(20.dp), contentPadding = TileInset) {
                items(methods) { Suggestion(it, null, { Tile(it, it, 44.dp) }) { if (paying == R.string.next_method) nextMethod = it else method = it } }
            }
            Action(stringResource(R.string.save), Modifier.fillMaxWidth(), enabled = name.isNotBlank() && value != null && until?.let { it < date } != true) {
                val base = expense ?: Expense(UUID.randomUUID().toString(), name, value!!, currency, date, repeat)
                Store.upsert(listOf(base.copy(
                    name = name.trim(), amount = value!!, currency = currency, date = date, repeat = repeat, until = until, icon = icon,
                    brand = brand.trim().ifEmpty { null }, method = method.trim().ifEmpty { null },
                    nextMethod = nextMethod.trim().takeUnless { it.isEmpty() || it == method.trim() },
                )))
                onClose()
            }
            if (expense != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val today = LocalDate.now()
                if (!confirming && expense.date <= today) {
                    val subscribed = expense.active(today)
                    Action(stringResource(if (subscribed) R.string.unsubscribe else R.string.resubscribe), Modifier.weight(1f), Tone.QUIET) {
                        val next = if (subscribed) expense.cancelled(today) else expense.resumed(today, UUID.randomUUID().toString())
                        Store.upsert(listOf(next))
                        onClose()
                    }
                }
                Action(stringResource(if (confirming) R.string.confirm else R.string.delete), Modifier.weight(1f), Tone.DANGER) {
                    if (confirming) { Store.remove(expense.id); onClose() } else confirming = true
                }
            }
        }
    }

    LaunchedEffect(Unit) { if (preset.isNotEmpty()) amountFocus.requestFocus() }

    picking?.let { field ->
        val shown = if (field == "date") date else until ?: maxOf(date, LocalDate.now())
        val state = rememberDatePickerState(shown.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        val pickerColors = DatePickerDefaults.colors(containerColor = colors.surface)
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                Action(stringResource(R.string.ok), Modifier.padding(end = 12.dp, bottom = 12.dp).widthIn(min = 96.dp)) {
                    val chosen = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    if (field == "until") until = chosen else if (chosen != null) date = chosen
                    picking = null
                }
            },
            dismissButton = {
                if (field == "until" && until != null) Action(stringResource(R.string.clear), Modifier.padding(bottom = 12.dp).widthIn(min = 96.dp), Tone.QUIET) { until = null; picking = null }
            },
            shape = CardShape, colors = pickerColors,
        ) { DatePicker(state, title = null, headline = null, showModeToggle = false, colors = pickerColors) }
    }
}

private fun List<String>.suggest(typed: String) = distinct().let { all -> if (typed in all) all else all.filter { it.contains(typed.trim(), true) } }

@Composable
private fun LineInput(label: String, value: String, onValue: (String) -> Unit, logo: Boolean = false, onFocus: (Boolean) -> Unit) = Line(label) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Input(
            value, onValue, label, Modifier.weight(1f).onFocusChanged { onFocus(it.isFocused) },
            TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End), placeholder = stringResource(R.string.optional),
            keyboard = KeyboardOptions(KeyboardCapitalization.Words),
        )
        if (logo && value.isNotBlank()) Tile(value, value, 24.dp)
    }
}

@Composable
fun Suggestion(title: String, detail: String?, tile: @Composable () -> Unit, onClick: () -> Unit) {
    Column(
        Modifier.width(88.dp).clip(ControlShape).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        tile()
        Text(title, Modifier.padding(top = 4.dp), fontSize = 12.sp, lineHeight = 16.sp, maxLines = if (detail == null) 2 else 1, overflow = TextOverflow.Ellipsis)
        if (detail != null) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
    }
}

@Composable
private fun IconLink(onIcon: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(Modifier.weight(1f), error = problem != null) {
            Input(
                url, { url = it; problem = null }, stringResource(R.string.icon_url), Modifier.weight(1f).focusRequester(focus), TextStyle(fontSize = 15.sp),
                placeholder = "https://…/logo.png", enabled = !checking, keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        }
        Action(
            stringResource(if (checking) R.string.icon_checking else R.string.icon_use), tone = Tone.QUIET,
            enabled = !checking && Patterns.WEB_URL.matcher(url.trim()).matches(),
        ) {
            checking = true
            scope.launch {
                try {
                    Logos.download(context, url)?.let(onIcon) ?: run { problem = R.string.icon_not_image }
                } catch (_: IOException) {
                    problem = R.string.icon_unreachable
                }
                checking = false
            }
        }
    }
    Text(stringResource(problem ?: R.string.icon_formats), color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
}
