package com.luisnquin.outlay

import java.time.LocalDate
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
        assertEquals(emptyMap<String, Any>(), listOf(ended).yearly(today))
        assertEquals(listOf("2026-11-22", "2026-12-22", "2027-01-22"), ended.within("2026-01-01", "2028-01-01"))
    }

    @Test
    fun cancellingRunsToTheEndOfWhatWasPaid() {
        val today = day("2027-01-22")
        val sub = expense("2026-11-22", Repeat.MONTHLY)
        val cancelled = sub.cancelled(today)
        assertEquals(day("2027-02-21"), cancelled.until)
        assertFalse(cancelled.active(today))
        assertEquals(listOf(Charge(today, cancelled)), listOf(cancelled).ending(day("2027-02-21")))
        assertEquals(emptyList<Charge>(), listOf(cancelled).ending(day("2027-02-22")))
        assertEquals(emptyList<Charge>(), listOf(cancelled, sub.copy(id = "b", date = day("2027-02-22"))).ending(today))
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
    fun yearlyCostAddsEveryRepeat() {
        val all = Repeat.entries.map { expense("2027-01-05", it) }
        assertEquals(mapOf("USD" to "1040.00".toBigDecimal()), all.yearly(day("2027-01-10")))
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
        val totals = listOf(usd, usd.copy(id = "b", currency = "PEN")).charges(day("2027-01-01"), day("2027-01-12")).totals()
        assertEquals(mapOf("USD" to "32.00".toBigDecimal(), "PEN" to "32.00".toBigDecimal()), totals)
    }

    @Test
    fun jsonRoundTrips() {
        val all = listOf(expense("2027-01-05", Repeat.MONTHLY, "2027-06-05").copy(icon = "figma", note = "ñ", brand = "Figma, Inc.", source = "gmail: billing@figma.com", method = "BCP 1234", nextMethod = "Yape"), expense("2027-01-05", Repeat.YEARLY))
        assertEquals(all, parseExpenses(all.toJson()))
    }

    @Test
    fun badImportsAreRefused() {
        val good = """{"id":"a","name":"X","amount":1.5,"currency":"USD","date":"2027-01-05","repeat":"monthly"}"""
        assertEquals("1.5", parseExpenses("[$good]").single().amount.toString())
        for ((from, to) in listOf("\"a\"" to "\"a;rm\"", "1.5" to "-1", "USD" to "ZZZZ", "2027-01-05" to "05/01/2027", "monthly" to "once", "\"repeat\"" to "\"other\"")) {
            assertThrows(IllegalArgumentException::class.java) { parseExpenses("[$good,${good.replace(from, to)}]") }
        }
    }
}
