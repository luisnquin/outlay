package com.luisnquin.outlay

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseTest {
    private fun day(text: String) = LocalDate.parse(text)

    private fun expense(date: String, repeat: Repeat, until: String? = null) =
        Expense("a", "Figma", "16.00".toBigDecimal(), "USD", day(date), repeat, until?.let(::day))

    private fun Expense.within(from: String, to: String) = dates(day(from), day(to)).map { it.toString() }.toList()

    @Test
    fun monthlyOnThe31stClampsAndRecovers() = assertEquals(
        listOf("2027-01-31", "2027-02-28", "2027-03-31"),
        expense("2026-12-31", Repeat.MONTHLY).within("2027-01-01", "2027-03-31"),
    )

    @Test
    fun yearlyOnLeapDay() = assertEquals(
        listOf("2027-02-28", "2028-02-29"),
        expense("2024-02-29", Repeat.YEARLY).within("2026-12-01", "2028-12-01"),
    )

    @Test
    fun repeatsStayBetweenStartAndEnd() {
        assertEquals(listOf("2027-01-05", "2027-01-12"), expense("2027-01-05", Repeat.WEEKLY, "2027-01-15").within("2026-01-01", "2028-01-01"))
        assertEquals(emptyList<String>(), expense("2027-01-05", Repeat.MONTHLY, "2027-01-15").within("2027-02-01", "2027-02-28"))
    }

    @Test
    fun unsubscribingKeepsThePastAndStopsTheRest() {
        val today = day("2027-01-22")
        val sub = expense("2026-11-22", Repeat.MONTHLY)
        assertTrue(sub.active(today))
        val ended = sub.copy(until = today)
        assertFalse(ended.active(today))
        assertEquals(emptyMap<Repeat, Any>(), listOf(ended).upcoming(today))
        assertEquals(listOf("2026-11-22", "2026-12-22", "2027-01-22"), ended.within("2026-01-01", "2028-01-01"))
    }

    @Test
    fun cancellingRunsToTheEndOfWhatWasPaid() {
        val today = day("2027-01-22")
        val sub = expense("2026-11-22", Repeat.MONTHLY)
        val cancelled = sub.cancelled(today)
        assertEquals(day("2027-02-21"), cancelled.until)
        assertFalse(cancelled.active(today))
        fun List<Expense>.february(on: LocalDate) = ended(day("2027-02-01"), day("2027-02-28"), on)
        assertEquals(listOf(Charge(today, cancelled)), listOf(cancelled).february(today))
        assertEquals(listOf(Charge(today, cancelled)), listOf(cancelled).february(day("2027-02-25")))
        assertEquals(emptyList<Charge>(), listOf(cancelled).ended(day("2027-03-01"), day("2027-03-31"), today))
        assertEquals(emptyList<Charge>(), listOf(cancelled, sub.copy(id = "b", date = day("2027-02-22"))).february(today))
        assertEquals(emptyList<Charge>(), listOf(cancelled, sub.copy(id = "b", date = day("2027-02-22"), until = day("2027-03-21"))).february(day("2027-04-01")).filter { it.expense.id == "a" })
        assertEquals(sub, cancelled.resumed(day("2027-02-10"), "b"))
    }

    @Test
    fun resubscribingLeavesTheGapEmpty() {
        val sub = expense("2026-11-22", Repeat.MONTHLY)
        val ended = sub.copy(until = day("2027-01-22"))
        assertEquals(sub, ended.resumed(day("2027-02-10"), "b"))
        assertEquals(sub.copy(id = "b", date = day("2027-04-01")), ended.resumed(day("2027-04-01"), "b"))
    }

    @Test
    fun aMoveKeepsThePastOnTheOldCard() {
        val sub = expense("2026-11-22", Repeat.MONTHLY).copy(method = "BBVA 1234")
        val moved = sub.paidWith("BCP 5678", day("2026-12-24"))
        assertEquals(listOf("BBVA 1234", "BBVA 1234", "BCP 5678", "BCP 5678"), moved.charges(day("2026-11-01"), day("2027-02-28")).map { it.method })
        assertEquals(listOf(null, null, "BBVA 1234", null), moved.charges(day("2026-11-01"), day("2027-02-28")).map { it.movedFrom })
        val until = day("2026-12-24")
        val move = Move("BBVA 1234", "BCP 5678")
        assertEquals(
            listOf(move.copy(since = until), move.copy(since = until), move, null),
            moved.charges(day("2026-11-01"), day("2027-02-28")).map { it.move },
        )
        assertEquals(null, Charge(day("2026-12-22"), moved.copy(until = day("2026-12-23"))).move)
        assertEquals(sub, moved.paidWith("BBVA 1234", day("2026-12-24")))
        assertEquals(listOf("BCP 5678", "Yape"), moved.paidWith("Yape", day("2027-02-01")).moves.values.toList())
        assertEquals("Yape", moved.paidWith("Yape", null).moves[day("2026-12-24")])
        assertEquals(sub.copy(method = "Yape"), sub.paidWith("Yape", day("2026-11-22")))
    }

    @Test
    fun aPriceChangeLinksBothEntries() {
        val today = day("2027-01-22")
        val old = expense("2026-11-05", Repeat.MONTHLY, "2027-01-04")
        val new = expense("2027-01-05", Repeat.MONTHLY).copy(id = "b", amount = "20.00".toBigDecimal())
        val all = listOf(new, old, new.copy(id = "c", name = "Other"))
        assertEquals(new, all.after(old))
        assertEquals(old, all.before(new))
        assertEquals(null, all.after(new))
        assertEquals(null, all.before(old))
        assertEquals(mapOf("USD" to Cost("52.00".toBigDecimal())), all.soFar(new, today))
        val bill = expense("2026-12-05", Repeat.MONTHLY).copy(amountMax = "40.00".toBigDecimal(), paid = sortedMapOf(day("2026-12-05") to "24.10".toBigDecimal()))
        assertEquals(mapOf("USD" to Cost("24.10".toBigDecimal())), listOf(bill).soFar(bill, today))
    }

    @Test
    fun yearlyCostAddsEveryRepeat() {
        val next = Repeat.entries.map { expense("2027-01-05", it) }.upcoming(day("2027-01-10")).values.flatten()
        assertEquals(mapOf("USD" to Cost("1040.00".toBigDecimal())), next.sum { it.expense.yearly })
        val bill = expense("2027-01-05", Repeat.MONTHLY).copy(amountMax = "40.00".toBigDecimal())
        assertEquals(Cost("336".toBigDecimal(), true), bill.yearly)
    }

    @Test
    fun aBillIsEstimatedThenBilledThenPaid() {
        val bill = expense("2026-10-27", Repeat.MONTHLY).copy(amountMax = "40.00".toBigDecimal(), paid = sortedMapOf(day("2026-10-27") to "20.00".toBigDecimal(), day("2026-12-03") to "31.50".toBigDecimal()))
        val estimate = Cost("26".toBigDecimal(), true)
        fun month(from: String, to: String, of: Expense = bill) = listOf(of).charges(day(from), day(to)).map { it.date.toString() to it.cost }
        assertEquals(emptyList<Any>(), month("2026-11-01", "2026-11-30"))
        assertEquals(listOf("2026-12-03" to Cost("31.50".toBigDecimal()), "2026-12-27" to estimate), month("2026-12-01", "2026-12-31"))
        assertEquals(day("2026-12-27"), bill.next(day("2026-12-20"))?.date)
        val open = bill.next(day("2027-01-10"))!!
        assertEquals(day("2026-12-27"), open.date)

        val billed = open.billedAt("97.00".toBigDecimal())
        assertEquals(listOf("2026-12-27" to Cost("97.00".toBigDecimal()), "2027-01-27" to estimate), month("2026-12-27", "2027-01-31", billed))
        assertEquals(true, billed.next(day("2027-01-10"))!!.open)
        assertEquals(bill, billed.next(day("2027-01-10"))!!.billedAt(null))

        val paid = billed.next(day("2026-12-25"))!!.paidOn(day("2026-12-25"), "97.00".toBigDecimal())
        assertEquals(emptyMap<Any, Any>(), paid.billed)
        assertEquals(day("2027-01-27") to Cost("32".toBigDecimal(), true), paid.next(day("2026-12-25"))?.let { it.date to it.cost })
        val next = paid.next(day("2026-12-25"))!!
        assertEquals(day("2026-12-25") to Cost("97.00".toBigDecimal()), next.orPaidIn(YearMonth.of(2026, 12)).let { it.date to it.cost })
        assertEquals(next, next.orPaidIn(YearMonth.of(2027, 1)))
        assertEquals(open, open.orPaidIn(YearMonth.of(2026, 12)))
        assertEquals(mapOf("USD" to Cost("129".toBigDecimal().setScale(2), true)), listOf(paid).charges(day("2026-12-25"), day("2027-01-31")).sum())
        assertEquals(estimate.copy(amount = "28".toBigDecimal()), bill.copy(paid = sortedMapOf()).cost)
    }

    @Test
    fun upcomingGroupsActiveSubscriptionsByRepeat() {
        val today = day("2027-01-10")
        val monthly = expense("2027-01-05", Repeat.MONTHLY)
        val sooner = expense("2026-12-10", Repeat.MONTHLY)
        val yearly = expense("2027-01-05", Repeat.YEARLY)
        val ended = expense("2026-11-05", Repeat.MONTHLY, "2027-01-06")
        assertEquals(
            listOf(
                Repeat.MONTHLY to listOf(Charge(today, sooner), Charge(day("2027-02-05"), monthly)),
                Repeat.YEARLY to listOf(Charge(day("2028-01-05"), yearly)),
            ),
            listOf(yearly, monthly, ended, sooner).upcoming(today).toList(),
        )
    }

    @Test
    fun totalsKeepCurrenciesApart() {
        val usd = expense("2027-01-05", Repeat.WEEKLY)
        val totals = listOf(usd, usd.copy(id = "b", currency = "PEN")).charges(day("2027-01-01"), day("2027-01-12")).sum()
        assertEquals(mapOf("USD" to Cost("32.00".toBigDecimal()), "PEN" to Cost("32.00".toBigDecimal())), totals)
    }

    @Test
    fun jsonRoundTrips() {
        val all = listOf(expense("2027-01-05", Repeat.MONTHLY, "2027-06-05").copy(icon = "figma", note = "ñ", brand = "Figma, Inc.", source = "gmail: billing@figma.com", method = "BCP 1234", moves = sortedMapOf(day("2027-02-01") to "Yape"), amountMax = "20.50".toBigDecimal(), billed = sortedMapOf(day("2027-02-05") to "19.00".toBigDecimal()), paid = sortedMapOf(day("2027-01-05") to "18.20".toBigDecimal())), expense("2027-01-05", Repeat.YEARLY))
        assertEquals(all, parseExpenses(all.toJson()))
    }

    @Test
    fun badImportsAreRefused() {
        val good = """{"id":"a","name":"X","amount":1.5,"currency":"USD","date":"2027-01-05","repeat":"monthly"}"""
        assertEquals("1.5", parseExpenses("[$good]").single().amount.toString())
        for ((from, to) in listOf("\"a\"" to "\"a;rm\"", "1.5" to "-1", "USD" to "ZZZZ", "2027-01-05" to "05/01/2027", "monthly" to "once", "\"repeat\"" to "\"other\"", "\"id\"" to "\"amount_max\":1,\"id\"", "\"id\"" to "\"paid\":{\"2027-01-05\":0},\"id\"", "\"id\"" to "\"billed\":{\"2027-01-05\":0},\"id\"")) {
            assertThrows(IllegalArgumentException::class.java) { parseExpenses("[$good,${good.replace(from, to)}]") }
        }
    }
}
