package dev.goutham.chit

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Transaction dates own the day groups. A delayed SMS must not move a payment to its receipt day. */
fun sortEntriesByChronology(entries: List<Entry>, zone: ZoneId = ZoneId.systemDefault()): List<Entry> =
    entries.sortedWith(compareByDescending<Entry> { transactionDay(it) }
        .thenByDescending { chronologyTime(it, zone) }
        .thenByDescending { it.id })

/** When the message came, as HH:mm, if that was the day of the payment. Stored times stay separate, so repeats are still compared on stated times only. */
internal fun messageClock(entry: Entry, zone: ZoneId = ZoneId.systemDefault()): String? =
    smsReceipt(entry, zone)?.takeIf { it.toLocalDate() == transactionDay(entry) }?.toLocalTime()?.let { "%02d:%02d".format(java.util.Locale.ROOT, it.hour, it.minute) }

/** The stated time, or the message's own. "Received" is only said when the message came on another day. */
fun entryTimeLabel(entry: Entry, zone: ZoneId = ZoneId.systemDefault()): String {
    transactionClock(entry)?.let { return clockLabel(it) }
    messageClock(entry, zone)?.let { return clockLabel(java.time.LocalTime.parse(it)) }
    val receipt = smsReceipt(entry, zone) ?: return "Time not recorded"
    val day = transactionDay(entry)
    val receivedDay = receipt.toLocalDate()
    val dateLabel = if (receivedDay == day) "" else {
        val pattern = if (day != null && day.year == receivedDay.year) "d MMM" else "d MMM yyyy"
        receivedDay.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)) + ", "
    }
    return "Received $dateLabel${clockLabel(receipt.toLocalTime())}"
}

private fun transactionDay(entry: Entry): LocalDate? = runCatching { LocalDate.parse(entry.date) }.getOrNull()

private fun transactionClock(entry: Entry): LocalTime? {
    val value = entry.transactionTime ?: return null
    // Stored precision is minutes. Invalid legacy input remains unknown instead of silently becoming midnight.
    if (!Regex("\\d{2}:\\d{2}").matches(value)) return null
    return runCatching { LocalTime.parse(value) }.getOrNull()
}

private fun smsReceipt(entry: Entry, zone: ZoneId): ZonedDateTime? {
    if (entry.sourceId?.startsWith("sms:") != true) return null
    val stamp = entry.occurredAt ?: return null
    return runCatching { Instant.ofEpochMilli(stamp).atZone(zone) }.getOrNull()
}

private fun chronologyTime(entry: Entry, zone: ZoneId): LocalTime? =
    transactionClock(entry) ?: smsReceipt(entry, zone)
        ?.takeIf { it.toLocalDate() == transactionDay(entry) }?.toLocalTime()

private fun clockLabel(time: LocalTime): String =
    time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)).lowercase(Locale.ENGLISH)
