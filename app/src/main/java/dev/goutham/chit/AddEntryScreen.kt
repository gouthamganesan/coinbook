package dev.goutham.chit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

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
            amount = addAmountInput(incoming.amount), title = incoming.title,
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

private val addFormsSaver = listSaver<List<AddEntryForm>, String>(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEntryScreen(
    draft: String,
    suggestions: List<Entry>,
    analyzing: Boolean,
    saving: Boolean,
    message: String,
    answer: String,
    categoryLabels: Map<String, String>,
    categoryError: String,
    onDraftChanged: (String) -> Unit,
    onAnalyze: () -> Unit,
    onSave: (List<Entry>) -> Unit,
    onCancel: () -> Unit,
    onAddCategory: (String, (String) -> Unit) -> Unit,
    onClearCategoryError: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissAnswer: () -> Unit = {},
    onImport: () -> Unit = {},
) {
    var forms by rememberSaveable(stateSaver = addFormsSaver) { mutableStateOf(listOf(AddEntryForm())) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var lastSuggestion by rememberSaveable { mutableStateOf("") }
    var lastAnalyzedText by rememberSaveable { mutableStateOf("") }
    var removedKeys by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var showCategory by rememberSaveable { mutableStateOf(false) }
    var createCategory by rememberSaveable { mutableStateOf(false) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    var showDetails by rememberSaveable { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    val form = forms[selected.coerceIn(forms.indices)]
    val awaitingSuggestion = draft.isNotBlank() && lastAnalyzedText.trim() != draft.trim() && answer.isBlank()
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val hasChanges = draft.isNotBlank() || forms.any { it.touched.isNotEmpty() || it.amount.isNotBlank() || it.title.isNotBlank() }
    val cancel: () -> Unit = { if (!saving) { if (hasChanges) confirmCancel = true else onCancel() } }
    val update: (String, String) -> Unit = { field, value ->
        forms = forms.toMutableList().apply { set(selected, form.edit(field, value)) }
    }

    LaunchedEffect(suggestions) {
        if (suggestions.isNotEmpty()) {
            val fingerprint = suggestions.joinToString("\u001e")
            if (fingerprint != lastSuggestion) {
                val selectedId = forms.getOrNull(selected)?.localId
                forms = mergeAddEntrySuggestions(forms, suggestions, removedKeys)
                selected = forms.indexOfFirst { it.localId == selectedId }.takeIf { it >= 0 } ?: selected.coerceIn(forms.indices)
                lastSuggestion = fingerprint
            }
            lastAnalyzedText = suggestions.first().source.ifBlank { draft }
        }
    }
    BackHandler(enabled = LocalMotionPageActive.current, onBack = cancel)

    Column(modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = if (keyboardOpen) 0.dp else 8.dp, bottom = if (keyboardOpen) 0.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (forms.size > 1) "New entries" else "New entry",
                style = if (keyboardOpen) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = cancel, enabled = !saving) { Text("Cancel") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(if (keyboardOpen) 12.dp else 16.dp)) {
            if (!keyboardOpen) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Fill in the details, or describe it below.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
            TextButton(onClick = onImport, enabled = !saving, contentPadding = PaddingValues(0.dp)) {
                AddIcon(R.drawable.ic_symbol_download, "Import")
                Spacer(Modifier.width(8.dp)); Text("Import statement")
            }
            }
            if (forms.size > 1) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        forms.forEachIndexed { index, item ->
                            FilterChip(selected == index, { selected = index }, label = {
                                Text("${index + 1} · ${amountPaise(item.amount)?.let(::inr) ?: "New entry"}")
                            })
                        }
                    }
                    IconButton(onClick = {
                        forms[selected].suggestionKey.takeIf { it.isNotBlank() }?.let { removedKeys = ArrayList(removedKeys + it) }
                        forms = forms.toMutableList().apply { removeAt(selected) }
                        selected = selected.coerceAtMost(forms.lastIndex)
                    }, enabled = !saving) { AddIcon(R.drawable.ic_symbol_close, "Remove selected entry") }
                }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("out" to "Expense", "in" to "Income").forEachIndexed { index, (value, label) ->
                    SegmentedButton(selected = form.direction == value, onClick = { update("direction", value) },
                        shape = SegmentedButtonDefaults.itemShape(index, 2), enabled = !saving) { Text(label) }
                }
            }
            OutlinedTextField(form.amount, { update("amount", it) }, label = { Text("Amount") }, prefix = { Text("₹ ") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                textStyle = if (keyboardOpen) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), enabled = !saving,
                isError = form.amount.isNotBlank() && amountPaise(form.amount) == null,
                supportingText = if (form.amount.isNotBlank() && amountPaise(form.amount) == null) {
                    { Text("Enter an amount greater than zero, with up to 2 decimal places") }
                } else null)
            OutlinedTextField(form.title, { update("title", it) }, label = { Text(if (form.direction == "in") "From / description" else "Paid to / description") },
                placeholder = { Text(if (form.direction == "in") "Salary, a refund…" else "Coffee, a shop, a person…") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving,
                isError = "title" in form.touched && form.title.isBlank(),
                supportingText = if ("title" in form.touched && form.title.isBlank()) { { Text("Give this entry a name") } } else null)
            AddFieldRow("Category", categoryLabels[form.category] ?: "Other", R.drawable.ic_symbol_category, !saving) { showCategory = true }
            AddFieldRow("Date", addReadableDate(form.date), R.drawable.ic_symbol_calendar, !saving) { showDate = true }
            if (form.warning.isNotBlank()) Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                Text(form.warning, Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            if (runCatching { LocalDate.parse(form.date).isAfter(LocalDate.now()) }.getOrDefault(false)) {
                Text("This future entry will count in your totals from its date.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val optionalCount = listOf(form.time, form.payment, form.reference, form.details).count { it.isNotBlank() }
            TextButton(onClick = { showDetails = !showDetails }, enabled = !saving, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(if (showDetails) "Hide optional details" else "More details${if (optionalCount > 0) " · $optionalCount filled" else ""}")
                Spacer(Modifier.width(8.dp)); AddIcon(R.drawable.ic_symbol_expand, "Optional details")
            }
            if (showDetails) {
                AddFieldRow("Time", form.time.takeIf { it.isNotBlank() }?.let(::addReadableTime) ?: "Not set", R.drawable.ic_symbol_calendar, !saving) { showTime = true }
                OutlinedTextField(form.payment, { update("payment", it) }, label = { Text("Payment method") },
                    placeholder = { Text("UPI, card, cash…") }, singleLine = true, enabled = !saving, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(form.reference, { update("reference", it) }, label = { Text("Reference number") },
                    singleLine = true, enabled = !saving, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(form.details, { update("details", it) }, label = { Text("Note") },
                    maxLines = 4, enabled = !saving, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
        }
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (answer.isNotBlank()) Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(Modifier.heightIn(max = 132.dp).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                        Text(answer, Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        IconButton(onClick = onDismissAnswer) { AddIcon(R.drawable.ic_symbol_close, "Dismiss answer") }
                    }
                }
                if (message.isNotBlank()) Text(message, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (awaitingSuggestion && message.isNotBlank() && !analyzing) TextButton(onClick = { onDraftChanged("") }) { Text("Keep manual details") }
                Button(onClick = { onSave(forms.map { it.toEntry() }) }, enabled = forms.all { it.valid } && !saving && !analyzing && !awaitingSuggestion,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    if (saving) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)) }
                    Text(if (forms.size > 1) "Save ${forms.size} entries" else if (form.direction == "in") "Save income" else "Save expense")
                }
                Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
                        BasicTextField(draft, onDraftChanged, enabled = !saving, modifier = Modifier.weight(1f).semantics { contentDescription = "Describe an expense or ask a question" },
                            textStyle = textStyle, maxLines = if (keyboardOpen) 2 else 3, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { inner -> Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                                if (draft.isEmpty()) Text("250 coffee yesterday…", style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                                inner()
                            } })
                        FilledIconButton(onClick = onAnalyze, enabled = draft.isNotBlank() && !analyzing && !saving, modifier = Modifier.size(48.dp), shape = CircleShape) {
                            if (analyzing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            else AddIcon(R.drawable.ic_symbol_send, "Fill details from text")
                        }
                    }
                }
            }
        }
    }

    if (showCategory) AlertDialog(onDismissRequest = { showCategory = false }, title = { Text("Choose category") },
        text = { LazyColumn(Modifier.heightIn(max = 400.dp)) { items(categoryLabels.toList(), key = { it.first }) { (id, label) ->
            Row(Modifier.fillMaxWidth().selectable(form.category == id, onClick = { update("category", id); showCategory = false }, role = Role.RadioButton)
                .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                RadioButton(form.category == id, onClick = null)
            }
        } } },
        confirmButton = { TextButton(onClick = { showCategory = false; onClearCategoryError(); createCategory = true }) { Text("Create category") } },
        dismissButton = { TextButton(onClick = { showCategory = false }) { Text("Cancel") } })
    if (createCategory) AddCategoryDialog(categoryLabels, categoryError, saving,
        onClearError = onClearCategoryError, onDismiss = { createCategory = false; showCategory = true },
        onCreate = { name -> onAddCategory(name) { id -> update("category", id); createCategory = false } })
    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = LocalDate.parse(form.date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { showDate = false }, confirmButton = { TextButton(onClick = {
            state.selectedDateMillis?.let { update("date", Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }; showDate = false
        }, enabled = state.selectedDateMillis != null) { Text("Set date") } }, dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } }) { DatePicker(state) }
    }
    if (showTime) {
        val initial = runCatching { LocalTime.parse(form.time) }.getOrDefault(LocalTime.now())
        val time = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute)
        AlertDialog(onDismissRequest = { showTime = false }, title = { Text("Time") }, text = { TimeInput(time) },
            confirmButton = { TextButton(onClick = { update("time", "%02d:%02d".format(time.hour, time.minute)); showTime = false }) { Text("Set time") } },
            dismissButton = { Row { if (form.time.isNotBlank()) TextButton(onClick = { update("time", ""); showTime = false }) { Text("Clear") }; TextButton(onClick = { showTime = false }) { Text("Cancel") } } })
    }
    if (confirmCancel) AlertDialog(onDismissRequest = { confirmCancel = false }, title = { Text("Discard this draft?") },
        text = { Text("These entries haven’t been saved.") },
        confirmButton = { TextButton(onClick = onCancel) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Keep editing") } })
}

@Composable private fun AddFieldRow(label: String, value: String, icon: Int, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            AddIcon(icon, label)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyLarge)
            }
            AddIcon(R.drawable.ic_symbol_expand, "Choose $label")
        }
    }
}

@Composable private fun AddIcon(resource: Int, label: String) {
    Icon(painterResource(resource), contentDescription = label, modifier = Modifier.size(24.dp))
}

@Composable private fun AddCategoryDialog(labels: Map<String, String>, error: String, saving: Boolean,
    onClearError: () -> Unit, onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val normalized = name.trim().replace(Regex("\\s+"), " ")
    val localError = when {
        normalized.length > 40 -> "Use 40 characters or fewer"
        normalized.any { it.isISOControl() } -> "Use letters, numbers or punctuation"
        normalized.isNotEmpty() && labels.values.any { it.equals(normalized, true) } -> "A category with that name already exists"
        else -> ""
    }
    val helper = localError.ifBlank { error }
    AlertDialog(onDismissRequest = { if (!saving) onDismiss() }, title = { Text("Create category") },
        text = { OutlinedTextField(name, { name = it; onClearError() }, label = { Text("Category name") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving,
            isError = helper.isNotBlank(), supportingText = { Text(helper.ifBlank { "Up to 40 characters" }) }) },
        confirmButton = { TextButton(onClick = { onCreate(normalized) }, enabled = normalized.isNotEmpty() && localError.isEmpty() && !saving) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } })
}

private fun addAmountInput(amount: Long) = amount.toBigDecimal().movePointLeft(2).stripTrailingZeros().toPlainString()
private fun addReadableDate(date: String) = runCatching { LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")) }.getOrDefault(date)
private fun addReadableTime(time: String) = runCatching { LocalTime.parse(time).format(DateTimeFormatter.ofPattern("h:mm a")) }.getOrDefault(time)

internal fun addDateWarning(note: String): String = when {
    note.contains("ambiguous", true) || note.contains("invalid", true) -> "The date wasn’t clear. Check it before saving."
    note.contains("year assumed", true) -> "The year wasn’t stated. Check the selected date."
    note.contains("not present in source", true) -> "The date couldn’t be verified from your text. Check it before saving."
    note.contains("no date in source", true) -> "No date was given. Check the selected date."
    else -> ""
}
