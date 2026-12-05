package com.example.dz.domain.billing

import com.example.dz.core.time.localDate

/** The moment this long after [fromMillis], by the calendar: a month after 31 Jan is 28 or 29 Feb. */
fun StorePeriod.addTo(fromMillis: Long): Long {
    val period = this
    val days = when (period.unit) {
        StorePeriod.PeriodUnit.Day -> period.count.toLong()
        StorePeriod.PeriodUnit.Week -> period.count * 7L
        StorePeriod.PeriodUnit.Month, StorePeriod.PeriodUnit.Year -> {
            val months = if (period.unit == StorePeriod.PeriodUnit.Year) period.count * 12 else period.count
            val from = localDate(fromMillis)
            val monthIndex = from.month - 1 + months
            val year = from.year + monthIndex.floorDiv(12)
            val month = monthIndex.mod(12) + 1
            val day = minOf(from.day, daysInMonth(year, month))
            daysFromCivil(year, month, day) - daysFromCivil(from.year, from.month, from.day)
        }
    }
    return fromMillis + days * MILLIS_PER_DAY
}

private fun daysInMonth(year: Int, month: Int): Int = when (month) {
    2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

/** Days since 1970-01-01 for a calendar date; the inverse of `localDate`'s arithmetic. */
private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val y = (if (month <= 2) year - 1 else year).toLong()
    val era = (if (y >= 0) y else y - 399) / 400
    val yearOfEra = y - era * 400
    val dayOfYear = (153 * ((month + 9) % 12) + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era * 146097 + dayOfEra - 719468
}

private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
