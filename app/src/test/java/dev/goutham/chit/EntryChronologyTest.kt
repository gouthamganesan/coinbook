package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class EntryChronologyTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun entry(id: Long, date: String = "2026-11-10", time: String? = null) =
        Entry(id = id, amount = 10000, title = "Payment", date = date, transactionTime = time)
    private fun sms(id: Long, received: String, date: String = "2026-11-10", time: String? = null) =
        entry(id, date, time).copy(sourceId = "sms:$id", occurredAt = Instant.parse(received).toEpochMilli())

    @Test fun dayPrecedesTimeAndTimesDescendWithinTheDay() {
        val result = sortEntriesByChronology(listOf(entry(1, time = "23:59"),
            entry(2, "2026-11-11", "00:01"), entry(3, time = "08:00")), zone)
        assertEquals(listOf(2L, 1L, 3L), result.map { it.id })
    }

    @Test fun unknownTimeSortsAfterGenuineMidnight() {
        val unknown = entry(2)
        assertEquals(listOf(1L, 2L), sortEntriesByChronology(listOf(unknown, entry(1, time = "00:00")), zone).map { it.id })
        assertEquals("Time not recorded", entryTimeLabel(unknown, zone))
        assertEquals("12:00 am", entryTimeLabel(entry(1, time = "00:00"), zone))
    }

    @Test fun sameDayReceiptOrdersEntriesButIsClearlyLabelled() {
        val received = sms(2, "2026-11-10T15:01:00Z")
        assertEquals("Received 8:31 pm", entryTimeLabel(received, zone))
        assertEquals(listOf(2L, 1L, 3L), sortEntriesByChronology(listOf(entry(1, time = "20:30"),
            entry(3), received), zone).map { it.id })
    }

    @Test fun delayedReceiptDoesNotPretendToBeTransactionTimeOrChangeItsDay() {
        val delayed = sms(3, "2026-11-11T16:00:00Z")
        assertEquals("Received 11 Nov, 9:30 pm", entryTimeLabel(delayed, zone))
        assertEquals(listOf(2L, 1L, 3L), sortEntriesByChronology(listOf(delayed,
            entry(1, time = "00:01"), entry(2, "2026-11-11", "00:01")), zone).map { it.id })
    }

    @Test fun transactionTimeTakesPriorityOverReceipt() {
        val received = sms(2, "2026-11-10T15:01:00Z", time = "08:15")
        assertEquals("8:15 am", entryTimeLabel(received, zone))
        assertEquals(listOf(1L, 2L), sortEntriesByChronology(listOf(received, entry(1, time = "09:00")), zone).map { it.id })
    }

    @Test fun receiptDayIsEvaluatedInTheDeviceTimezone() {
        val received = sms(1, "2026-11-09T19:00:00Z")
        assertEquals("Received 12:30 am", entryTimeLabel(received, zone))
        assertEquals("Received 9 Nov, 7:00 pm", entryTimeLabel(received, ZoneId.of("UTC")))
        assertEquals(listOf(1L, 2L), sortEntriesByChronology(listOf(entry(2), received), zone).map { it.id })
    }

    @Test fun nonSmsTimestampDoesNotInventTransactionTime() {
        val legacy = entry(1).copy(sourceId = "legacy:L:1", occurredAt = Instant.parse("2026-11-10T15:00:00Z").toEpochMilli())
        assertEquals("Time not recorded", entryTimeLabel(legacy, zone))
        assertEquals("Time not recorded", entryTimeLabel(legacy.copy(sourceId = null), zone))
    }

    @Test fun invalidValuesAreUnknownAndDoNotCrashSorting() {
        val invalid = entry(3, "not-a-date", "25:00")
        assertEquals("Time not recorded", entryTimeLabel(invalid, zone))
        assertEquals(listOf(1L, 2L, 3L), sortEntriesByChronology(listOf(invalid,
            entry(2, time = "24:00"), entry(1, time = "00:00")), zone).map { it.id })
    }

    @Test fun tiesHaveStableNewestIdOrder() {
        assertEquals(listOf(3L, 2L, 1L), sortEntriesByChronology(listOf(entry(1), entry(3), entry(2)), zone).map { it.id })
    }

    @Test fun receiptAcrossYearsIncludesTheYear() {
        val received = sms(1, "2027-01-01T00:00:00Z", date = "2026-12-31")
        assertEquals("Received 1 Jan 2027, 5:30 am", entryTimeLabel(received, zone))
    }
}
