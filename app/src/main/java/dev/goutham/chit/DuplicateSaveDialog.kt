package dev.goutham.chit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class DuplicateSavePrompt(val conflicts:List<Pair<Entry,EntryDuplicate>>,val blocking:Boolean,val canUseExisting:Boolean)

@Composable internal fun DuplicateSaveDialog(vm:ChitViewModel){
 val prompt by vm.duplicatePrompt.collectAsStateWithLifecycle()
 val pending=prompt?:return
 AlertDialog(onDismissRequest={vm.resolveDuplicateSave(false)},
  title={Text(if(pending.blocking)"Already in your ledger" else "Could this be the same payment?")},
  text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(16.dp)){
   Text(if(pending.blocking)"This transaction is already recorded. It hasn’t been added again." else "Compare these with your existing entries. Save them separately only if they are different payments.")
   pending.conflicts.forEach{(candidate,match)->
    Surface(color=MaterialTheme.colorScheme.surfaceContainerHigh,shape=MaterialTheme.shapes.medium){
     Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
      DuplicateEntrySummary("You’re saving",candidate)
      HorizontalDivider()
      DuplicateEntrySummary("Already recorded",match.existing)
     }
    }
   }
   if(pending.canUseExisting&&!pending.blocking)TextButton(onClick=vm::useExistingDuplicate){Text(if(pending.conflicts.size>1)"Use existing entries" else "Use existing entry")}
  }},
  confirmButton={TextButton(onClick={if(pending.blocking&&pending.canUseExisting)vm.useExistingDuplicate()else vm.resolveDuplicateSave(!pending.blocking)}){
   Text(if(pending.blocking)if(pending.canUseExisting)"Use existing entry"else"Back to entry" else if(pending.conflicts.size>1)"Save as separate entries" else "Save as separate payment")
  }},
  dismissButton={if(!pending.blocking||pending.canUseExisting)TextButton(onClick={vm.resolveDuplicateSave(false)}){Text("Go back")}}
 )
}

@Composable private fun DuplicateEntrySummary(label:String,entry:Entry){
 Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
  Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
  Text(entry.title,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Medium)
  val date=runCatching{LocalDate.parse(entry.date).format(DateTimeFormatter.ofPattern("d MMM yyyy",Locale.getDefault()))}.getOrDefault(entry.date)
  Text("${if(entry.direction=="in")"+" else ""}${inr(entry.amount)} · $date",style=MaterialTheme.typography.bodyMedium)
  entry.transactionTime?.takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
 }
}
