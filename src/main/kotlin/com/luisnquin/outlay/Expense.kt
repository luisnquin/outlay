package com.luisnquin.outlay

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.SortedMap
import kotlin.math.absoluteValue
import org.json.JSONArray
import org.json.JSONObject

enum class Repeat(val unit: ChronoUnit, val perYear: Int, val label: Int) {
    WEEKLY(ChronoUnit.WEEKS, 52, R.string.weekly),
    MONTHLY(ChronoUnit.MONTHS, 12, R.string.monthly),
    YEARLY(ChronoUnit.YEARS, 1, R.string.yearly),
}

data class Expense(
    val id: String,
    val name: String,
    val amount: BigDecimal,
    val currency: String,
    val date: LocalDate,
    val repeat: Repeat,
    val until: LocalDate? = null,
    val icon: String? = null,
    val note: String? = null,
    val brand: String? = null,
    val source: String? = null,
    val method: String? = null,
    val moves: SortedMap<LocalDate, String> = sortedMapOf(),
    val amountMax: BigDecimal? = null,
    val billed: SortedMap<LocalDate, BigDecimal> = sortedMapOf(),
    val paid: SortedMap<LocalDate, BigDecimal> = sortedMapOf(),
)

data class Cost(val amount: BigDecimal, val estimated: Boolean = false) {
    operator fun plus(other: Cost) = Cost(amount + other.amount, estimated || other.estimated)
}

data class Charge(val date: LocalDate, val expense: Expense) {
    val open get() = expense.varies && date !in expense.paid
    val billed get() = expense.billed.entries.lastOrNull { expense.due(it.key) == date }?.value
    val cost get() = (expense.paid[date] ?: billed)?.let { Cost(it) } ?: expense.cost
    val method get() = expense.methodOn(date)
    val movedFrom: String? get() {
        val moved = expense.moves.keys.lastOrNull { it <= date } ?: return null
        return if (expense.charges(moved, date.minusDays(1)).any()) null else expense.methodOn(moved.minusDays(1))
    }
}

data class Move(val from: String, val to: String, val since: LocalDate? = null)

val Charge.move: Move? get() {
    val payer = method ?: return null
    movedFrom?.let { return Move(it, payer) }
    return expense.moves.entries.firstOrNull { it.key > date && (expense.until == null || it.key <= expense.until) }?.let { Move(payer, it.value, it.key) }
}

val Expense.varies get() = amountMax != null
val Expense.cost get() = if (amountMax == null) Cost(amount) else Cost(middle(paid.values.toList().takeLast(6).ifEmpty { listOf(amount, amountMax) }), true)

val Expense.yearly get() = cost.copy(amount = cost.amount * repeat.perYear.toBigDecimal())

private fun middle(amounts: List<BigDecimal>): BigDecimal {
    val sorted = amounts.sorted()
    return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]).divide(2.toBigDecimal(), 0, RoundingMode.HALF_UP).max(BigDecimal.ONE)
}

val Expense.latestMethod get() = moves.values.lastOrNull() ?: method

fun Expense.methodOn(day: LocalDate) = moves.entries.lastOrNull { it.key <= day }?.value ?: method

fun Expense.paidWith(payer: String?, from: LocalDate?): Expense {
    if (payer == null || from != null && from <= date) return copy(method = payer, moves = sortedMapOf())
    if (from == null) return if (moves.isEmpty()) copy(method = payer) else copy(moves = (moves + (moves.lastKey() to payer)).toSortedMap())
    val before = copy(moves = moves.filterKeys { it < from }.toSortedMap())
    return if (before.latestMethod == payer) before else before.copy(moves = (before.moves + (from to payer)).toSortedMap())
}

fun Expense.dates(from: LocalDate, to: LocalDate): Sequence<LocalDate> {
    val last = minOf(to, until ?: to)
    return generateSequence(maxOf(0, repeat.unit.between(date, from))) { it + 1 }.map { date.plus(it, repeat.unit) }
        .dropWhile { it < from }.takeWhile { it <= last }
}

fun Expense.due(day: LocalDate): LocalDate {
    val step = repeat.unit.between(date, day)
    return (maxOf(0, step - 1)..maxOf(0, step + 1)).map { date.plus(it, repeat.unit) }.minBy { ChronoUnit.DAYS.between(it, day).absoluteValue }
}

fun Expense.charges(from: LocalDate, to: LocalDate): List<Charge> {
    val settled = if (paid.isEmpty()) null else due(paid.lastKey())
    return (paid.keys.filter { it in from..to } + dates(from, to).filter { settled == null || it > settled }).map { Charge(it, this) }
}

fun Expense.next(today: LocalDate): Charge? =
    charges(if (varies) dates(date, today).lastOrNull() ?: today else today, today.plusYears(2)).firstOrNull { it.date !in paid }

fun Charge.orPaidIn(month: YearMonth): Charge {
    val last = expense.paid.keys.lastOrNull { YearMonth.from(it) == month } ?: return this
    return if (YearMonth.from(date) > month) Charge(last, expense) else this
}

fun Charge.billedAt(amount: BigDecimal?) =
    expense.copy(billed = (expense.billed.filterKeys { expense.due(it) != date } + listOfNotNull(amount?.let { date to it })).toSortedMap())

fun Charge.paidOn(day: LocalDate, amount: BigDecimal?) =
    billedAt(null).copy(paid = (expense.paid - date + listOfNotNull(amount?.let { day to it })).toSortedMap())

fun List<Expense>.after(old: Expense) = filter { old.until != null && it.name == old.name && it.date > old.until }.minByOrNull { it.date }

fun List<Expense>.before(new: Expense) = filter { it.name == new.name && it.until != null && it.until < new.date }.maxByOrNull { it.date }

fun List<Expense>.soFar(expense: Expense, today: LocalDate): Map<String, Cost> =
    (generateSequence(expense) { before(it) }.toList()).flatMap { it.charges(it.date, today) }.filter { !it.open }.sum()

fun List<Expense>.charges(from: LocalDate, to: LocalDate): List<Charge> = flatMap { it.charges(from, to) }.sortedBy { it.date }

fun Expense.active(today: LocalDate) = dates(today.plusDays(1), today.plusYears(2)).any()

fun Expense.cancelled(today: LocalDate) =
    copy(until = dates(today.plusDays(1), today.plusYears(2)).first().minusDays(1))

fun List<Expense>.ended(from: LocalDate, to: LocalDate, today: LocalDate): List<Charge> =
    filter { e ->
        e.until != null && e.until >= from && e.date <= minOf(to, today) && !e.active(today) &&
            none { it.name == e.name && (it.active(today) || it.until != null && it.until > e.until) }
    }.sortedBy { it.until }.map { Charge(it.dates(it.date, minOf(to, today)).last(), it) }

fun Expense.resumed(today: LocalDate, newId: String): Expense {
    val open = copy(until = null)
    val missed = until != null && open.dates(until.plusDays(1), today.minusDays(1)).any()
    return if (missed) open.copy(id = newId, date = today) else open
}

fun List<Expense>.upcoming(today: LocalDate): Map<Repeat, List<Charge>> =
    filter { it.active(today) }.mapNotNull { it.next(today) }.sortedBy { it.date }.groupBy { it.expense.repeat }.toSortedMap()

fun List<Charge>.sum(cost: (Charge) -> Cost = Charge::cost): Map<String, Cost> =
    groupBy { it.expense.currency }.mapValues { (_, same) -> same.map(cost).reduce(Cost::plus) }

private val ID = Regex("[A-Za-z0-9._:-]+")

fun parseExpenses(json: String): List<Expense> {
    val array = JSONArray(json)
    return List(array.length()) { i ->
        try {
            array.getJSONObject(i).toExpense()
        } catch (e: Exception) {
            throw IllegalArgumentException("expense #$i: ${e.message}", e)
        }
    }
}

private fun JSONObject.text(key: String): String? = if (isNull(key)) null else getString(key).ifBlank { null }

private fun JSONObject.dated(key: String): SortedMap<LocalDate, String> =
    optJSONObject(key)?.let { all -> all.keys().asSequence().associate { LocalDate.parse(it) to all.get(it).toString().trim() } }.orEmpty().toSortedMap()

private fun JSONObject.toExpense(): Expense {
    val expense = Expense(
        id = getString("id"),
        name = getString("name").trim(),
        amount = BigDecimal(get("amount").toString()),
        currency = Currency.getInstance(getString("currency")).currencyCode,
        date = LocalDate.parse(getString("date")),
        repeat = requireNotNull(Repeat.entries.find { it.name.equals(text("repeat"), ignoreCase = true) }) { "repeat must be weekly, monthly or yearly" },
        until = text("until")?.let(LocalDate::parse),
        icon = text("icon"),
        note = text("note"),
        brand = text("brand")?.trim(),
        source = text("source")?.trim(),
        method = text("method")?.trim(),
        moves = dated("moves").ifEmpty { text("next_method")?.let { sortedMapOf(LocalDate.now() to it.trim()) } ?: sortedMapOf() },
        amountMax = text("amount_max")?.toBigDecimal(),
        billed = dated("billed").mapValues { it.value.toBigDecimal() }.toSortedMap(),
        paid = dated("paid").mapValues { it.value.toBigDecimal() }.toSortedMap(),
    )
    require(ID.matches(expense.id)) { "id must match $ID" }
    require(expense.name.isNotEmpty()) { "name is empty" }
    require(expense.amount.signum() > 0) { "amount must be positive" }
    require(expense.amountMax == null || expense.amountMax >= expense.amount) { "amount_max is below amount" }
    require((expense.billed.values + expense.paid.values).all { it.signum() > 0 }) { "billed and paid amounts must be positive" }
    require(expense.moves.values.none { it.isEmpty() }) { "moves need a payment method" }
    require(expense.until == null || expense.until >= expense.date) { "until is before date" }
    return expense
}

private fun SortedMap<LocalDate, BigDecimal>.amounts() =
    ifEmpty { null }?.let { all -> JSONObject(all.entries.associate { it.key.toString() to it.value.toPlainString() }) }

fun List<Expense>.toJson(): String = JSONArray(map { e ->
    JSONObject()
        .put("id", e.id)
        .put("name", e.name)
        .put("amount", e.amount.toPlainString())
        .put("currency", e.currency)
        .put("date", e.date.toString())
        .put("repeat", e.repeat.name.lowercase())
        .putOpt("until", e.until?.toString())
        .putOpt("icon", e.icon)
        .putOpt("note", e.note)
        .putOpt("brand", e.brand)
        .putOpt("source", e.source)
        .putOpt("method", e.method)
        .putOpt("moves", e.moves.ifEmpty { null }?.let { all -> JSONObject(all.mapKeys { it.key.toString() }) })
        .putOpt("amount_max", e.amountMax?.toPlainString())
        .putOpt("billed", e.billed.amounts())
        .putOpt("paid", e.paid.amounts())
}).toString(2)
