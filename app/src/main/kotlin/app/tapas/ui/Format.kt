package app.tapas.ui

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** Locale-aware date text used across screens. */
object Dates {
    private val locale: Locale get() = Locale.getDefault()

    /** "3 Mar" */
    fun short(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("d MMM", locale))

    /** "3 March" */
    fun dayMonth(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("d MMMM", locale))

    /** "Tuesday 3 March" */
    fun weekdayDayMonth(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))

    /** "3 March 2026", in the locale's long style. */
    fun long(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))

    /** "December 2026" */
    fun monthYear(month: YearMonth): String = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))

    fun weekday(date: LocalDate): String = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)

    fun range(start: LocalDate, end: LocalDate): String =
        if (start == end) short(start) else "${short(start)} – ${short(end)}"
}
