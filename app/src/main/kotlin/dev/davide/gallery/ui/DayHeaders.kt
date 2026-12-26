package dev.davide.gallery.ui

import dev.davide.gallery.model.MediaItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One row of the grid: either a day heading spanning the width, or a picture. */
sealed interface Entry {
    val key: String

    data class Header(val label: String, val day: Int) : Entry {
        override val key: String get() = "h$day"
    }

    data class Media(val item: MediaItem, val index: Int) : Entry {
        override val key: String get() = "m${item.id}"
    }
}

/**
 * Turns the flat, arrival-ordered list into dated sections.
 *
 * Labels are only ever formatted once per day boundary — a few hundred calls for a
 * whole library — so nothing here needs a cache.
 */
object DayHeaders {

    private val sameYear = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())
    private val otherYear = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())
    private val stamp = DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm", Locale.getDefault())
    private val searchable = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault())

    fun label(epochDay: Int, today: LocalDate): String {
        val date = LocalDate.ofEpochDay(epochDay.toLong())
        return when {
            date == today -> "Today"
            date == today.minusDays(1) -> "Yesterday"
            date.year == today.year -> date.format(sameYear)
            else -> date.format(otherYear)
        }
    }

    /**
     * The haystack for date search, lowercased: both the written-out date and the ISO
     * form, so "september" and "2026-09" each find the same day.
     */
    fun searchText(epochDay: Int): String {
        val date = LocalDate.ofEpochDay(epochDay.toLong())
        return "${date.format(searchable)} $date".lowercase()
    }

    /** "Tue 9 Sep 2026, 14:32" — used wherever a single moment is shown. */
    fun timestamp(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(stamp)

    fun flatten(items: List<MediaItem>, today: LocalDate): List<Entry> {
        if (items.isEmpty()) return emptyList()
        val entries = ArrayList<Entry>(items.size + 16)
        var currentDay = Int.MIN_VALUE
        items.forEachIndexed { index, item ->
            if (item.epochDay != currentDay) {
                currentDay = item.epochDay
                entries += Entry.Header(label(currentDay, today), currentDay)
            }
            entries += Entry.Media(item, index)
        }
        return entries
    }
}
