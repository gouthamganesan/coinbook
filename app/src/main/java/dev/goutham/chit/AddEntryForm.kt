package dev.goutham.chit

import androidx.compose.runtime.saveable.listSaver
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** The editable form is independent of model state. Touched fields belong to the user. */
internal data class AddEntryForm(
    val amount: String = "",
    val title: String = "",
    val category: String = "other",
    val direction: String = "out",
    val date: String = LocalDate.now().toString(),
    val time: String = "",
    val payment: String = "",
    val reference: String = "",
    val details: String = "",
    val source: String = "",
    val touched: Set<String> = emptySet(),
    val warning: String = "",
    val suggestionKey: String = "",
    val suggestionPayee: String = "",
    val localId: String = java.util.UUID.randomUUID().toString(),
) {
    val valid: Boolean get() = amountPaise(amount) != null && title.isNotBlank() &&
        runCatching { LocalDate.parse(date) }.isSuccess &&
        (time.isBlank() || runCatching { LocalTime.parse(time) }.isSuccess)

    fun edit(field: String, value: String): AddEntryForm {
        val next = when (field) {
            "amount" -> copy(amount = value)
            "title" -> copy(title = value)
            "category" -> copy(category = value)
            "direction" -> copy(direction = value)
            "date" -> copy(date = value)
            "time" -> copy(time = value)
            "payment" -> copy(payment = value)
            "reference" -> copy(reference = value)
            "details" -> copy(details = value)
            else -> this
        }
        return next.copy(touched = touched + field, warning = if (field == "date") "" else warning)
    }

    fun toEntry(): Entry = Entry(
        amount = amountPaise(amount)!!, title = title.trim(), category = category,
        direction = direction, date = date, source = source,
        transactionTime = time.ifBlank { null }, paymentMethod = payment.trim(),
        transactionRef = reference.trim(), details = details.trim(),
        note = warning.ifBlank { "Details confirmed by you" },
    )
}

internal fun addSuggestionKey(entry: Entry): String {
    val reference = entry.transactionRef.trim().lowercase()
    return if (reference.isNotBlank()) "ref:$reference:${entry.direction}" else
        listOf(entry.title.trim().lowercase().replace(Regex("\\s+"), " "), entry.amount.toString(), entry.date, entry.direction).joinToString("\u001f")
}
private fun addSuggestionPayee(entry: Entry) = entry.direction + ":" + entry.title.trim().lowercase().replace(Regex("\\s+"), " ")

internal fun mergeAddEntrySuggestions(
    forms: List<AddEntryForm>, suggestions: List<Entry>, removedKeys: List<String> = emptyList(),
): List<AddEntryForm> {
    if (suggestions.isEmpty()) return forms
    val removals = removedKeys.groupingBy { it }.eachCount().toMutableMap()
    val incomingRows = suggestions.filter { incoming ->
        val key = addSuggestionKey(incoming)
        val removed = removals[key] ?: 0
        if (removed > 0) { removals[key] = removed - 1; false } else true
    }
    val used = mutableSetOf<Int>()
    val merged = incomingRows.map { incoming ->
        val key = addSuggestionKey(incoming)
        val payee = addSuggestionPayee(incoming)
        val exact = forms.indices.firstOrNull { it !in used && forms[it].suggestionKey == key }
        val samePayee = if (incomingRows.count { addSuggestionPayee(it) == payee } == 1)
            forms.indices.filter { it !in used && forms[it].suggestionPayee == payee }.singleOrNull() else null
        // A genuinely manual form has no model identity yet; the first suggestion can fill its untouched fields.
        val manual = forms.indices.firstOrNull { it !in used && forms[it].suggestionKey.isBlank() }
        val index = exact ?: samePayee ?: manual
        val old = index?.let { used.add(it); forms[it] }
        val parsed = AddEntryForm(
            amount = amountInput(incoming.amount), title = incoming.title,
            category = incoming.category, direction = incoming.direction, date = incoming.date,
            time = incoming.transactionTime.orEmpty(), payment = incoming.paymentMethod,
            reference = incoming.transactionRef, details = incoming.details, source = incoming.source,
            warning = addDateWarning(incoming.note), suggestionKey = key, suggestionPayee = payee,
        )
        if (old == null) parsed else parsed.copy(
            amount = if ("amount" in old.touched) old.amount else parsed.amount,
            title = if ("title" in old.touched) old.title else parsed.title,
            category = if ("category" in old.touched) old.category else parsed.category,
            direction = if ("direction" in old.touched) old.direction else parsed.direction,
            date = if ("date" in old.touched) old.date else parsed.date,
            time = if ("time" in old.touched) old.time else parsed.time,
            payment = if ("payment" in old.touched) old.payment else parsed.payment,
            reference = if ("reference" in old.touched) old.reference else parsed.reference,
            details = if ("details" in old.touched) old.details else parsed.details,
            touched = old.touched, localId = old.localId,
            warning = if ("date" in old.touched) "" else parsed.warning,
        )
    }
    // Ambiguous/unmatched edited entries stay separate, never attaching their edits to another payment.
    return (merged + forms.filterIndexed { index, old -> index !in used && old.touched.isNotEmpty() })
        .ifEmpty { listOf(AddEntryForm()) }
}

internal val addFormsSaver = listSaver<List<AddEntryForm>, String>(
    save = { forms -> forms.map { f -> JSONObject().apply {
        put("amount", f.amount); put("title", f.title); put("category", f.category)
        put("direction", f.direction); put("date", f.date); put("time", f.time)
        put("payment", f.payment); put("reference", f.reference); put("details", f.details)
        put("source", f.source); put("touched", JSONArray(f.touched.toList())); put("warning", f.warning); put("suggestionKey", f.suggestionKey); put("suggestionPayee", f.suggestionPayee); put("localId", f.localId)
    }.toString() } },
    restore = { rows -> rows.map { row -> val o = JSONObject(row); val touched = o.getJSONArray("touched")
        AddEntryForm(o.getString("amount"), o.getString("title"), o.getString("category"),
            o.getString("direction"), o.getString("date"), o.optString("time"),
            o.optString("payment"), o.optString("reference"), o.optString("details"),
            o.optString("source"), (0 until touched.length()).map { touched.getString(it) }.toSet(), o.optString("warning"), o.optString("suggestionKey"), o.optString("suggestionPayee"), o.optString("localId").ifBlank { java.util.UUID.randomUUID().toString() })
    } },
)

internal fun addDateWarning(note: String): String = when {
    note.contains("ambiguous", true) || note.contains("invalid", true) -> "The date wasn’t clear. Check it before saving."
    note.contains("year assumed", true) -> "The year wasn’t stated. Check the selected date."
    note.contains("not present in source", true) -> "The date couldn’t be verified from your text. Check it before saving."
    note.contains("no date in source", true) -> "No date was given. Check the selected date."
    else -> ""
}
