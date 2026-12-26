package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test

class AddEntryFormTest {
    @Test fun newSuggestionFillsBlankFormIncludingStructuredDetails() {
        val suggestion = Entry(amount = 25050, title = "Cafe", category = "coffee", date = "2026-11-08",
            transactionTime = "08:35", paymentMethod = "UPI", transactionRef = "ref123", details = "Breakfast")
        val result = mergeAddEntrySuggestions(listOf(AddEntryForm()), listOf(suggestion)).single()
        assertEquals("250.5", result.amount)
        assertEquals("2026-11-08", result.date)
        assertEquals("08:35", result.time)
        assertEquals("UPI", result.payment)
        assertEquals("ref123", result.reference)
        assertEquals("Breakfast", result.details)
    }

    @Test fun subsequentInferenceCannotOverwriteUserEditedFields() {
        val edited = AddEntryForm().edit("title", "Our lunch").edit("category", "custom:team")
            .edit("date", "2026-11-02").edit("amount", "400.25")
        val result = mergeAddEntrySuggestions(listOf(edited), listOf(Entry(amount = 99900, title = "Different store",
            category = "shop", date = "2026-11-10", direction = "in"))).single()
        assertEquals("Our lunch", result.title)
        assertEquals("custom:team", result.category)
        assertEquals("2026-11-02", result.date)
        assertEquals("400.25", result.amount)
        assertEquals("in", result.direction)
    }

    @Test fun manualOptionalDetailsSurviveUnrelatedInference() {
        val edited = AddEntryForm().edit("time", "19:20").edit("payment", "Cash")
            .edit("reference", "My reference").edit("details", "Shared with a friend")
        val result = mergeAddEntrySuggestions(listOf(edited), listOf(Entry(amount = 10000, title = "Store",
            transactionTime = "10:00", paymentMethod = "Card", transactionRef = "Other", details = "Generated"))).single()
        assertEquals("19:20", result.time)
        assertEquals("Cash", result.payment)
        assertEquals("My reference", result.reference)
        assertEquals("Shared with a friend", result.details)
    }

    @Test fun shorterResultKeepsEditedRowsButDropsStaleUntouchedRows() {
        val forms = listOf(AddEntryForm(amount = "100", title = "First"),
            AddEntryForm(amount = "200", title = "Manual").edit("title", "Keep this"),
            AddEntryForm(amount = "300", title = "Stale"))
        val result = mergeAddEntrySuggestions(forms, listOf(Entry(amount = 15000, title = "Updated")))
        assertEquals(2, result.size)
        assertEquals("Updated", result[0].title)
        assertEquals("Keep this", result[1].title)
    }

    @Test fun emptyModelStateDuringDebounceDoesNotClearManualWork() {
        val forms = listOf(AddEntryForm().edit("title", "Train ticket").edit("amount", "120.50"))
        assertEquals(forms, mergeAddEntrySuggestions(forms, emptyList()))
        val entry = forms.single().toEntry()
        assertEquals(12050L, entry.amount)
        assertEquals("Train ticket", entry.title)
    }

    @Test fun additionalSuggestionsBecomeSeparateEditableEntries() {
        val entries = listOf(Entry(amount = 10000, title = "Coffee"), Entry(amount = 8000, title = "Parking"))
        val forms = mergeAddEntrySuggestions(listOf(AddEntryForm()), entries)
        assertEquals(2, forms.size)
        assertEquals("Parking", forms[1].title)
        assertTrue(forms.all { it.valid })
    }
    @Test fun dateAssumptionStaysVisibleUntilUserChoosesDate() {
        val result = mergeAddEntrySuggestions(listOf(AddEntryForm()), listOf(Entry(amount = 10025,
            title = "Coffee", note = "Year assumed from reference date; confirm."))).single()
        assertTrue(result.warning.contains("year"))
        assertEquals("100.25", result.amount)
        val corrected = result.edit("date", "2025-11-03")
        assertEquals("", corrected.warning)
        val refreshed = mergeAddEntrySuggestions(listOf(corrected), listOf(Entry(amount = 20025,
            title = "Coffee", note = "Date is ambiguous or invalid; confirm before saving."))).single()
        assertEquals("2025-11-03", refreshed.date)
        assertEquals("", refreshed.warning)
    }

    @Test fun reorderedSuggestionsKeepEditsWithTheOriginalTransaction() {
        val coffee = Entry(amount = 10000, title = "Coffee", category = "coffee")
        val parking = Entry(amount = 8000, title = "Parking", category = "park")
        val initial = mergeAddEntrySuggestions(listOf(AddEntryForm()), listOf(coffee, parking))
        val edited = initial.mapIndexed { i, form -> if (i == 1) form.edit("category", "custom:work") else form }
        val result = mergeAddEntrySuggestions(edited, listOf(parking, coffee))
        assertEquals("Parking", result[0].title)
        assertEquals("custom:work", result[0].category)
        assertEquals("coffee", result[1].category)
        assertEquals(initial[1].localId, result[0].localId)
    }

    @Test fun removedSuggestionDoesNotReturnAfterAnotherEntryChanges() {
        val coffee = Entry(amount = 10000, title = "Coffee")
        val parking = Entry(amount = 8000, title = "Parking")
        val initial = mergeAddEntrySuggestions(listOf(AddEntryForm()), listOf(coffee, parking))
        val result = mergeAddEntrySuggestions(listOf(initial[1]), listOf(coffee, parking.copy(amount = 9000)), listOf(addSuggestionKey(coffee)))
        assertEquals(1, result.size)
        assertEquals("Parking", result.single().title)
        assertEquals("90", result.single().amount)
    }

    @Test fun unrelatedNewPaymentDoesNotInheritAnotherPaymentsManualEdits() {
        val initial = mergeAddEntrySuggestions(listOf(AddEntryForm()), listOf(Entry(amount = 10000, title = "Coffee")))
        val edited = initial.single().edit("title", "Team coffee").edit("category", "custom:work")
        val result = mergeAddEntrySuggestions(listOf(edited), listOf(Entry(amount = 90000, title = "Train", category = "ride")))
        assertEquals(2, result.size)
        assertEquals("Train", result[0].title)
        assertEquals("ride", result[0].category)
        assertEquals("Team coffee", result[1].title)
        assertEquals("100", result[1].amount)
    }

    @Test fun changedAmountMatchesUniquePayeeAndKeepsManualCategory() {
        val coffee = Entry(amount = 10000, title = "Cafe")
        val edited = mergeAddEntrySuggestions(listOf(AddEntryForm()), listOf(coffee)).single().edit("category", "custom:work")
        val result = mergeAddEntrySuggestions(listOf(edited), listOf(coffee.copy(amount = 12550)))
        assertEquals(1, result.size)
        assertEquals("125.5", result.single().amount)
        assertEquals("custom:work", result.single().category)
    }

    @Test fun removingOneIdenticalSuggestionKeepsTheOther() {
        val coffee = Entry(amount = 10000, title = "Coffee")
        val initial = mergeAddEntrySuggestions(listOf(AddEntryForm()), listOf(coffee, coffee))
        val result = mergeAddEntrySuggestions(listOf(initial[1]), listOf(coffee, coffee), listOf(addSuggestionKey(coffee)))
        assertEquals(1, result.size)
        assertEquals(initial[1].localId, result.single().localId)
    }
}
