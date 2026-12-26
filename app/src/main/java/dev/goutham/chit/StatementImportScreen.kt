package dev.goutham.chit

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun StatementImportScreen(
    vm: ChitViewModel,
    onClose: () -> Unit,
    onEdit: (Entry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by vm.imports.state.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    var showSources by rememberSaveable { mutableStateOf(true) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var allCategories by rememberSaveable { mutableStateOf(false) }
    var showExtracted by rememberSaveable { mutableStateOf(false) }
    val hasSource = state.attachments.isNotEmpty() || state.pastedText.isNotBlank()
    val hasContent = hasSource || state.entries.isNotEmpty()
    val selected = state.entries.filterIndexed { index, _ -> index in state.selected && index !in state.alreadyImported }
    val selectable = state.entries.indices.filter { it !in state.alreadyImported }
    val expense = selected.filter { it.direction == "out" }.sumOf { it.amount }
    val income = selected.filter { it.direction == "in" }.sumOf { it.amount }
    val keyboard = LocalSoftwareKeyboardController.current
    val analyze: () -> Unit = { keyboard?.hide(); vm.imports.analyze() }
    val close: () -> Unit = { if (!state.saving) { if (state.working) vm.imports.pause(); onClose() } }
    val cancel: () -> Unit = { if (!state.saving) { if (hasContent) discard = true else { vm.imports.reset(); onClose() } } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.imports.addAttachments(uris)
    }
    LaunchedEffect(state.entries.isNotEmpty()) { if (state.entries.isNotEmpty()) showSources = false }
    BackHandler(enabled = LocalMotionPageActive.current, onBack = close)

    Column(modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close, enabled = !state.saving) { ImportIcon(R.drawable.ic_symbol_back, "Back") }
            Text("Import statement", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = cancel, enabled = !state.saving) { Text("Cancel") }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
            item(key = "overview", contentType = "overview") {
                Column(Modifier.padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (state.entries.isEmpty()) {
                Text("Bring your transactions together", style = MaterialTheme.typography.headlineSmall)
                Text("Choose a statement, a payment screenshot, or paste transaction text. You’ll review the entries before anything is saved.",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${state.entries.size} ${if (state.entries.size == 1) "entry" else "entries"} found", Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { showSources = !showSources }) { Text(if (showSources) "Hide sources" else "View sources") }
                }
            }
            if (showSources || state.entries.isEmpty()) {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledTonalButton(onClick = { picker.launch(arrayOf("image/*", "application/pdf", "application/vnd.ms-excel",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/*", "application/csv")) },
                            enabled = !state.working && state.attachments.size < 6, modifier = Modifier.fillMaxWidth()) {
                            ImportIcon(R.drawable.ic_symbol_add, "Choose files"); Spacer(Modifier.width(8.dp)); Text("Choose files")
                        }
                        Text("Images, PDF, XLS, XLSX or text · Up to 6 files", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        state.attachments.forEach { file ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ImportIcon(R.drawable.ic_symbol_home, "Attached statement")
                                Text(file.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                IconButton(onClick = { vm.imports.removeAttachment(file.uri) }, enabled = !state.working) {
                                    ImportIcon(R.drawable.ic_symbol_close, "Remove ${file.name}")
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(state.pastedText, vm.imports::setText, label = { Text("Or paste transaction text") },
                    placeholder = { Text("Paste rows from your bank statement or a payment message") },
                    modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 7, enabled = !state.working)
                if (state.attachments.any { it.name.endsWith(".pdf", ignoreCase = true) } || state.password.isNotBlank() || state.error.contains("password", ignoreCase = true) || state.warnings.any { it.contains("password", ignoreCase = true) }) {
                    if (!showPassword && state.password.isBlank()) TextButton(onClick = { showPassword = true }, enabled = !state.working) {
                        Text("Add a PDF password")
                    } else OutlinedTextField(state.password, vm.imports::setPassword, label = { Text("PDF password") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.working,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            ImportIcon(R.drawable.ic_symbol_hide, if (passwordVisible) "Hide password" else "Show password")
                        } }, supportingText = { Text("Used only to open this statement on your phone") })
                }
                if (state.entries.isNotEmpty()) OutlinedButton(onClick = analyze, enabled = hasSource && !state.working,
                    modifier = Modifier.fillMaxWidth()) { Text("Analyze sources again") }
            }
            if (state.working) Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (state.saving) "Adding selected entries…" else state.progress.ifBlank { "Reading your statement…" }, style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(if (state.saving) "Saving your selected entries to this device." else "Keep Chit open while this finishes. You can stop and keep the entries found so far.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            if (state.error.isNotBlank()) Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.errorContainer) {
                Text(state.error, Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer)
            }
            if (state.extractedText.isNotBlank()) {
                TextButton(onClick = { showExtracted = !showExtracted }) { Text(if (showExtracted) "Hide extracted text" else "View extracted text") }
                if (showExtracted) Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(state.extractedText, Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (state.columnMappings.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("How columns were read", style = MaterialTheme.typography.titleSmall)
                    state.columnMappings.forEach { mapping ->
                        Text(mapping, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (state.entries.any { it.note.contains("Check column mapping") }) Text(
                        "Check this mapping against your statement, then select the entries you want to add.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (state.entries.isNotEmpty() || state.complete) Text("Only detected entries are shown. Check them against your statement.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.warnings.isNotEmpty()) Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Before you add these", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    state.warnings.distinct().forEach { warning -> Text(warning, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer) }
                }
            }
            if (state.entries.isNotEmpty()) {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("${selected.size} selected", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Expenses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(inr(expense), style = MaterialTheme.typography.titleLarge)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Income", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(inr(income), style = MaterialTheme.typography.titleLarge)
                            }
                        }
                        val breakdown = selected.filter { it.direction == "out" }.groupBy { it.category }
                            .mapValues { (_, entries) -> entries.sumOf { it.amount } }.toList().sortedByDescending { it.second }
                        if (breakdown.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.surface)
                            Text("Selected expenses by category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            (if (allCategories) breakdown else breakdown.take(4)).forEach { (category, amount) ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(ui.categoryLabels[category] ?: "Other", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Text(inr(amount), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            if (breakdown.size > 4) TextButton(onClick = { allCategories = !allCategories }) { Text(if (allCategories) "Show fewer" else "Show all categories") }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Check the details", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { vm.imports.selectAll(!selectable.all { it in state.selected }) }, enabled = !state.working && selectable.isNotEmpty()) {
                        Text(if (selectable.isNotEmpty() && selectable.all { it in state.selected }) "Clear selection" else "Select all")
                    }
                }
                if (state.duplicates.isNotEmpty()) Text("Possible duplicates start unselected. Compare them with your ledger before including them.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (state.complete && !state.working) {
                Text("No completed transactions found", style = MaterialTheme.typography.titleMedium)
                Text("Try a clearer statement or paste the transaction text.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
                }
            }
            itemsIndexed(state.entries, key = { index, entry -> "${entry.sourceId.orEmpty()}:$index" }, contentType = { _, _ -> "transaction" }) { index, entry ->
                val first = index == 0
                val last = index == state.entries.lastIndex
                Surface(shape = RoundedCornerShape(topStart = if (first) 24.dp else 0.dp, topEnd = if (first) 24.dp else 0.dp,
                    bottomStart = if (last) 24.dp else 0.dp, bottomEnd = if (last) 24.dp else 0.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column {
                            val imported = index in state.alreadyImported
                            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Checkbox(checked = index in state.selected && !imported,
                                    onCheckedChange = { vm.imports.toggle(index) }, enabled = !imported && !state.working)
                                Column(Modifier.weight(1f).clickable(enabled = !imported && !state.working) { onEdit(entry) },
                                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("${ui.categoryLabels[entry.category] ?: "Other"} · ${importDate(entry.date)}", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (imported || index in state.duplicates) Text(if (imported) "Already in your ledger" else "Possible duplicate",
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    if (entry.note.contains("Balance check failed")) Text("Balance doesn’t match · Check the statement",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    else if (entry.note.contains("Statement totals differ")) Text("Statement totals differ · Check for missing rows",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    else if (entry.note.contains("Check column mapping")) Text("Check the column mapping before selecting",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    val dateWarning = addDateWarning(entry.note)
                                    if (dateWarning.isNotBlank() && !imported) Text(dateWarning, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text((if (entry.direction == "in") "+" else "") + inr(entry.amount), style = MaterialTheme.typography.titleMedium)
                                }
                                if (!imported) IconButton(onClick = { onEdit(entry) }, enabled = !state.working) {
                                    ImportIcon(R.drawable.ic_symbol_edit, "Edit ${entry.title}")
                                } else ImportIcon(R.drawable.ic_symbol_check, "Already imported")
                            }
                            if (index < state.entries.lastIndex) HorizontalDivider(Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.surface)
                    }
                }
            }
            if (state.entries.isNotEmpty()) item(key = "review-note", contentType = "note") {
                Text("Only selected entries are saved. The totals above describe this import, not your full ledger.",
                    Modifier.padding(top = 20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (state.saving) Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Adding entries…")
                } else if (state.working) OutlinedButton(onClick = vm.imports::cancelWork, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Stop analysis")
                } else if (state.entries.isNotEmpty()) Button(onClick = { vm.imports.saveSelected(onClose) },
                    enabled = selected.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Add ${selected.size} ${if (selected.size == 1) "entry" else "entries"}")
                } else Button(onClick = analyze, enabled = hasSource,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Find transactions") }
                TextButton(onClick = cancel, enabled = !state.saving, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Cancel import") }
            }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { if (!state.saving) discard = false }, title = { Text("Discard this import?") },
        text = { Text("The selected files, pasted text and unsaved entries will be cleared. Your saved ledger stays unchanged.") },
        confirmButton = { TextButton(onClick = { vm.imports.reset(); onClose() }, enabled = !state.saving) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("Keep reviewing") } })
}

@Composable private fun ImportIcon(resource: Int, label: String) {
    Icon(painterResource(resource), contentDescription = label, modifier = Modifier.size(24.dp))
}
private fun importDate(date: String) = runCatching { LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM yyyy")) }.getOrDefault(date)
