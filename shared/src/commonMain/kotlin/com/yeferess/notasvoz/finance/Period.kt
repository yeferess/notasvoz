package com.yeferess.notasvoz.finance

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Periodo del dashboard (FR-015): mes o año, con fechas locales inclusive. */
sealed interface Period {
    val start: LocalDate
    val end: LocalDate
    val label: String
    fun previous(): Period
    fun next(): Period
    operator fun contains(d: LocalDate): Boolean = d >= start && d <= end

    data class Month(val year: Int, val month: Int) : Period {
        init {
            require(month in 1..12)
        }

        override val start: LocalDate get() = LocalDate(year, month, 1)
        override val end: LocalDate get() = next().start.minus(DatePeriod(days = 1))
        override val label: String get() = "${MONTHS[month - 1]} de $year"
        val days: Int get() = end.day

        override fun previous() = if (month == 1) Month(year - 1, 12) else Month(year, month - 1)
        override fun next() = if (month == 12) Month(year + 1, 1) else Month(year, month + 1)
    }

    data class Year(val year: Int) : Period {
        override val start: LocalDate get() = LocalDate(year, 1, 1)
        override val end: LocalDate get() = LocalDate(year, 12, 31)
        override val label: String get() = year.toString()

        override fun previous() = Year(year - 1)
        override fun next() = Year(year + 1)
    }

    companion object {
        val MONTHS = listOf(
            "enero", "febrero", "marzo", "abril", "mayo", "junio",
            "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
        )

        fun monthOf(d: LocalDate) = Month(d.year, d.month.ordinal + 1)

        fun yearOf(d: LocalDate) = Year(d.year)

        fun LocalDate.plusDays(n: Int): LocalDate = plus(DatePeriod(days = n))
    }
}
