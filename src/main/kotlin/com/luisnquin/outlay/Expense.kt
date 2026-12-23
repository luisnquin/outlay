package com.luisnquin.outlay

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Currency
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
    val nextMethod: String? = null,
)

data class Charge(val date: LocalDate, val expense: Expense)

fun Expense.dates(from: LocalDate, to: LocalDate): Sequence<LocalDate> {
    val last = minOf(to, until ?: to)
    return generateSequence(maxOf(0, repeat.unit.between(date, from))) { it + 1 }.map { date.plus(it, repeat.unit) }
        .dropWhile { it < from }.takeWhile { it <= last }
}

fun List<Expense>.charges(from: LocalDate, to: LocalDate): List<Charge> =
    flatMap { e -> e.dates(from, to).map { Charge(it, e) } }.sortedBy { it.date }

fun Expense.active(today: LocalDate) = dates(today.plusDays(1), today.plusYears(2)).any()

val Expense.expected get() = nextMethod ?: method

fun Expense.cancelled(today: LocalDate) =
    copy(until = dates(today.plusDays(1), today.plusYears(2)).first().minusDays(1), nextMethod = null)

fun List<Expense>.ending(today: LocalDate): List<Charge> =
    filter { it.until != null && it.until >= today && it.date <= today && !it.active(today) && none { other -> other.name == it.name && other.active(today) } }
        .sortedBy { it.until }.map { Charge(it.dates(it.date, today).last(), it) }

fun Expense.resumed(today: LocalDate, newId: String): Expense {
    val open = copy(until = null)
    val missed = until != null && open.dates(until.plusDays(1), today.minusDays(1)).any()
    return if (missed) open.copy(id = newId, date = today) else open
}

fun List<Expense>.yearly(today: LocalDate): Map<String, BigDecimal> =
    filter { it.active(today) }.groupingBy { it.currency }.fold(BigDecimal.ZERO) { sum, e -> sum + e.amount * e.repeat.perYear.toBigDecimal() }

fun Map<String, BigDecimal>.monthly(): Map<String, BigDecimal> = mapValues { it.value.divide(BigDecimal(12), 2, RoundingMode.HALF_UP) }

fun List<Expense>.upcoming(today: LocalDate): Map<Repeat, List<Charge>> =
    filter { it.active(today) }.map { Charge(it.dates(today, today.plusYears(2)).first(), it) }.sortedBy { it.date }.groupBy { it.expense.repeat }.toSortedMap()

fun List<Charge>.totals(): Map<String, BigDecimal> =
    groupingBy { it.expense.currency }.fold(BigDecimal.ZERO) { sum, c -> sum + c.expense.amount }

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
        nextMethod = text("next_method")?.trim(),
    )
    require(ID.matches(expense.id)) { "id must match $ID" }
    require(expense.name.isNotEmpty()) { "name is empty" }
    require(expense.amount.signum() > 0) { "amount must be positive" }
    require(expense.until == null || expense.until >= expense.date) { "until is before date" }
    return expense
}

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
        .putOpt("next_method", e.nextMethod)
}).toString(2)
