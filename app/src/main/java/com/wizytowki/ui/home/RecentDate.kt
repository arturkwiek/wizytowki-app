package com.wizytowki.ui.home

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Date next to a recently added contact (docs/UI_REDESIGN.md, section 2): today, yesterday, "12 lis". */
object RecentDate {
    enum class Kind { TODAY, YESTERDAY, OTHER }

    fun kind(date: LocalDate, today: LocalDate): Kind = when (date) {
        today -> Kind.TODAY
        today.minusDays(1) -> Kind.YESTERDAY
        else -> Kind.OTHER
    }

    /** Day and short month; the year only when it is not this year. */
    fun short(date: LocalDate, today: LocalDate, locale: Locale): String {
        val pattern = if (date.year == today.year) "d MMM" else "d MMM yyyy"
        return DateTimeFormatter.ofPattern(pattern, locale).format(date).replace(".", "")
    }
}
