package dev.goutham.chit

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [page] is settings, budget, categories, messages or excluded. */
@Composable internal fun SettingsPages(page:String,ui:UiState,vm:ChitViewModel,phone:PhoneActions,onOpen:(String)->Unit,onClose:()->Unit,onEntry:(Entry)->Unit){
 BackHandler(onBack=onClose)
 when(page){
  "budget"->BudgetPage(ui,vm,onClose)
  "categories"->CategoriesPage(ui,vm,onClose)
  "messages"->MessagesPage(ui,vm,phone,onClose)
  "excluded"->ExcludedPage(ui,vm,onClose)
  else->SettingsHome(ui,vm,phone,onOpen,onClose)
 }
}

private fun count(n:Int,one:String,many:String)="$n ${if(n==1)one else many}"
private fun messagesOn(ui:UiState)=ui.sms&&ui.smsPermission

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SettingsHome(ui:UiState,vm:ChitViewModel,phone:PhoneActions,onOpen:(String)->Unit,onClose:()->Unit){
 val p=LocalPaper.current;val context=LocalContext.current;var licence by rememberSaveable{mutableStateOf(false)}
 val excluded=remember(ui.entries){ui.entries.count{it.status=="excluded"}}
 val version=remember{runCatching{context.packageManager.getPackageInfo(context.packageName,0).versionName}.getOrNull().orEmpty()}
 FullPage("Settings",onClose){
  PaperRow("Monthly budget",icon=R.drawable.ic_symbol_budget,subtitle=inr(ui.budget),onClick={onOpen("budget")})
  PaperRow("Categories",icon=R.drawable.ic_symbol_category,subtitle=count(ui.categoryLabels.size,"category","categories"),onClick={onOpen("categories")})
  PaperRow("Bank messages",icon=R.drawable.ic_symbol_messages,subtitle=when{
   !messagesOn(ui)->"Off"
   ui.errors>0->"${ui.errors} couldn’t be read"
   ui.pending>0->if(ui.paused)"Paused, ${ui.pending} waiting" else "${ui.pending} waiting"
   else->"On"
  },onClick={onOpen("messages")})
  PaperRow("Not counted",icon=R.drawable.ic_symbol_hide,subtitle=if(excluded==0)"None" else count(excluded,"payment","payments"),onClick={onOpen("excluded")})
  PaperRow("Export as CSV",icon=R.drawable.ic_symbol_download,onClick=phone.export)
  SectionTitle("Appearance")
  val themes=listOf("system" to "System","light" to "Light","dark" to "Dark")
  // Three equal columns would break "System" mid-word at the largest text sizes.
  if(LocalDensity.current.fontScale>1.5f)FlowRow(Modifier.padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){themes.forEach{(key,label)->PaperChip(label,selected=ui.theme==key){vm.setting("theme",key)}}}
  else Choice(themes,ui.theme,Modifier.padding(top=8.dp)){vm.setting("theme",it)}
  Text("Podhum keeps everything on this phone. It has no internet access.",Modifier.padding(top=24.dp,bottom=8.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)
  PaperRow("Font licence",subtitle="Anek Latin, SIL Open Font License",divider=false,onClick={licence=true})
  if(version.isNotBlank())Text("Version $version",color=p.quiet,style=MaterialTheme.typography.bodySmall)
 }
 if(licence){
  val text by produceState(""){value=withContext(Dispatchers.IO){runCatching{context.assets.open("AnekLatin-OFL.txt").bufferedReader().use{it.readText()}}.getOrDefault("The licence text couldn’t be opened.")}}
  PaperSheet("Font licence",{licence=false}){Text(text,style=MaterialTheme.typography.bodySmall)}
 }
}

@Composable private fun BudgetPage(ui:UiState,vm:ChitViewModel,onClose:()->Unit){
 var amount by rememberSaveable{mutableStateOf(amountInput(ui.budget))};var error by rememberSaveable{mutableStateOf("")}
 fun save(){val paise=amountPaise(amount);if(paise==null)error="Enter an amount above zero, with up to 2 decimals." else{vm.setting("budget",paise.toString());vm.say("Monthly budget is ${inr(paise)}");onClose()}}
 FullPage("Monthly budget",onClose,footer={PrimaryButton("Save budget"){save()}}){
  OutlinedTextField(amount,{amount=it;error=""},Modifier.fillMaxWidth(),label={Text("Amount for each month")},prefix={Text("₹")},isError=error.isNotEmpty(),singleLine=true,
   keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal,imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={save()}))
  ErrorLine(error)
 }
}

@Composable private fun CategoriesPage(ui:UiState,vm:ChitViewModel,onClose:()->Unit){
 val p=LocalPaper.current;val error by vm.categoryError.collectAsStateWithLifecycle();val saving by vm.saving.collectAsStateWithLifecycle()
 var name by rememberSaveable{mutableStateOf("")};var renaming by rememberSaveable{mutableStateOf<String?>(null)}
 LaunchedEffect(Unit){vm.clearCategoryError()}
 fun add(){if(name.isNotBlank()&&!saving){val added=name.trim();vm.addCategory(name){name="";vm.say("$added added")}}}
 FullPage("Categories",onClose){
  CategoryField(name,"New category",if(renaming==null)error else ""){name=it;vm.clearCategoryError()}
  PrimaryButton("Add category",Modifier.padding(top=12.dp,bottom=16.dp),enabled=name.isNotBlank()&&!saving){add()}
  ui.categoryLabels.forEach{(id,label)->key(id){
   if(id.startsWith("custom:"))PaperRow(label,icon=categoryIcon(id),subtitle="Tap to rename",onClick={vm.clearCategoryError();renaming=id}){Symbol(R.drawable.ic_symbol_edit,tint=p.quiet)}
   else PaperRow(label,icon=categoryIcon(id))
  }}
 }
 renaming?.let{id->key(id){
  var next by rememberSaveable{mutableStateOf(ui.categoryLabels[id].orEmpty())}
  PaperSheet("Rename category",{renaming=null;vm.clearCategoryError()}){close->
   CategoryField(next,"Category name",error){next=it;vm.clearCategoryError()}
   PrimaryButton("Save name",Modifier.padding(top=16.dp),enabled=next.isNotBlank()&&!saving){vm.renameCategory(id,next){close{renaming=null}}}
  }
 }}
}
@Composable private fun CategoryField(value:String,label:String,error:String,onChange:(String)->Unit){
 OutlinedTextField(value,onChange,Modifier.fillMaxWidth(),label={Text(label)},isError=error.isNotEmpty(),singleLine=true,keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences,imeAction=ImeAction.Done))
 ErrorLine(error)
}

private class ReaderState(val text:String,val action:String="",val working:Boolean=false)
/** Turns the engine's own status line into plain words and the one thing you can do about it. */
private fun readerState(status:String):ReaderState=when{
 status.contains("unavailable",true)->ReaderState("This phone doesn’t have the on-device AI that reads bank messages, so they wait here. You can still type what you spend.","Check again")
 status.contains("paused",true)->ReaderState("Reading stopped for now. It tries again while the app is open.","Check again")
 status.contains("interrupted",true)->ReaderState("The download stopped. Bank messages wait until it finishes.","Download")
 status.contains("downloading",true)->ReaderState("Downloading the on-device AI. Bank messages wait until it’s ready. Typing works now.",working=true)
 status.contains("download",true)->ReaderState("Bank messages wait until you download the on-device AI. Typing works without it.","Download")
 status.contains("ready",true)->ReaderState("Ready. Messages are read on this phone.")
 status.startsWith("Checking",true)->ReaderState("Checking…",working=true)
 else->ReaderState("Couldn’t check the on-device AI. Typing still works.","Check again")
}
/** Reasons are saved with the message, so older wording has to be translated here. */
private fun plainReasons(summary:String):List<String> = summary.lines().filter{it.isNotBlank()}.groupBy({line->val s=line.lowercase();when{
 "timed out" in s||"busy" in s->"The on-device AI was busy"
 "limit" in s||"quota" in s->"The on-device AI reached its limit. Try later"
 "stay open" in s->"The app was closed too soon"
 "grounded" in s||"amount" in s->"The amount wasn’t clear"
 "direction" in s->"It wasn’t clear if money went out or came in"
 else->"The message couldn’t be read"
}},{it.substringBefore("·").trim().toIntOrNull()?:1}).map{(reason,n)->"$reason (${n.sum()})"}

@Composable private fun MessagesPage(ui:UiState,vm:ChitViewModel,phone:PhoneActions,onClose:()->Unit){
 val p=LocalPaper.current;val context=LocalContext.current;val on=messagesOn(ui);val status by vm.engine.status.collectAsStateWithLifecycle();val busy by vm.busy.collectAsStateWithLifecycle()
 val reader=remember(status){readerState(status)}
 // The status line may describe an old attempt, so look again whenever this page opens.
 LaunchedEffect(Unit){vm.engine.check()}
 FullPage("Bank messages",onClose){
  PaperRow("Read bank messages",Modifier.toggleable(on,role=Role.Switch){want->vm.setting("sms",if(want)"yes" else "no");if(want&&!ui.smsPermission)phone.scan()},icon=R.drawable.ic_symbol_messages,subtitle="One-time passcodes are never kept"){Switch(on,null)}
  if(ui.sms&&!ui.smsPermission){
   Note(Modifier.padding(vertical=12.dp)){
    Text("Podhum isn’t allowed to read messages on this phone. If turning this on doesn’t ask you, allow SMS in phone settings.",style=MaterialTheme.typography.bodyMedium)
    QuietButton("Open phone settings",Modifier.offset(x=(-12).dp)){runCatching{context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",context.packageName,null)))}}
   }
  }
  PaperRow("New payment alerts",icon=R.drawable.ic_symbol_notifications,subtitle="Get notified about new payments",onClick=phone.alerts)

  SectionTitle("Reading")
  Text(reader.text,Modifier.padding(vertical=8.dp).semantics{liveRegion=LiveRegionMode.Polite},color=p.quiet,style=MaterialTheme.typography.bodyMedium)
  if(reader.working)LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical=8.dp),color=p.accent,trackColor=p.tint)
  // Runs with the view model, so leaving this page doesn't stop a download.
  if(reader.action.isNotEmpty())QuietButton(reader.action,Modifier.offset(x=(-12).dp)){vm.viewModelScope.launch{if(reader.action=="Download")vm.engine.download()else vm.engine.check()}}

  Figure("Read",ui.done+ui.ignored);Figure("Payments found",ui.done);Figure("Waiting",ui.pending);Figure("Not payments",ui.ignored,divider=ui.errors>0)
  if(ui.errors>0){
   Figure("Couldn’t be read",ui.errors,divider=false)
   Note{
    plainReasons(ui.errorSummary).forEach{Text(it,style=MaterialTheme.typography.bodyMedium)}
    QuietButton("Try these again",Modifier.offset(x=(-12).dp)){vm.retry()}
   }
  }
  if(ui.pending>0)QuietButton(if(ui.paused)"Resume reading" else "Pause reading",Modifier.fillMaxWidth().padding(top=12.dp)){vm.pause()}
  if(on){
   QuietButton("Read all messages again",Modifier.fillMaxWidth().padding(top=4.dp),enabled=!busy,onClick=phone.scan)
   Text("Payments already here won’t be added twice.",color=p.quiet,style=MaterialTheme.typography.bodySmall)
  }
 }
}
@Composable private fun Figure(label:String,n:Int,divider:Boolean=true)=PaperRow(label,Modifier.semantics(mergeDescendants=true){},divider=divider){Text("$n",style=MaterialTheme.typography.titleSmall)}

/** Can hold thousands of rows, so it builds its own frame around a lazy list. */
@Composable private fun ExcludedPage(ui:UiState,vm:ChitViewModel,onClose:()->Unit){
 val p=LocalPaper.current;val saving by vm.saving.collectAsStateWithLifecycle()
 val rows=remember(ui.entries){sortEntriesByChronology(ui.entries.filter{it.status=="excluded"})}
 var asking by remember{mutableStateOf<Pair<Long,EntryDuplicate>?>(null)}
 fun restore(e:Entry,anyway:Boolean){if(!saving){asking=null;vm.save(e.copy(status="posted"),"Counted again",allowRepeat=anyway,onRepeat={asking=e.id to it.duplicate})}}
 Surface(Modifier.fillMaxSize(),color=p.sheet,contentColor=p.ink){Column(Modifier.fillMaxSize()){
  Board("Not counted",leading={SymbolButton(R.drawable.ic_symbol_back,"Back",onClick=onClose)})
  LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(start=EdgePadding,end=EdgePadding,top=8.dp,bottom=24.dp+WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())){
   if(rows.isEmpty())item{EmptyNote(R.drawable.art_nospend,"Payments you choose not to count are kept here.")}
   items(rows,key={it.id}){e->Column(Modifier.animateItem()){
    val repeat=asking?.takeIf{it.first==e.id}?.second
    PaperRow(e.title.ifBlank{"Untitled"},icon=categoryIcon(e.category),subtitle="${dayLabel(e.date)}. Tap to count it again",divider=repeat==null,onClick={restore(e,false)}){Text((if(e.direction=="in")"+" else "")+inr(e.amount),color=p.quiet,style=MaterialTheme.typography.titleSmall,maxLines=1)}
    if(repeat!=null){val other=repeat.existing
     Note(Modifier.padding(bottom=12.dp).semantics{liveRegion=LiveRegionMode.Polite}){
      Text("This looks like ${other.title.ifBlank{"another payment"}}, ${inr(other.paid)}, ${dayLabel(other.date).let{if(it=="Today"||it=="Yesterday")it.lowercase()else it}}. "+if(repeat.blocking)"It’s the same payment, so it can’t be counted twice." else "Counting both would add it twice.",style=MaterialTheme.typography.bodyMedium)
      if(!repeat.blocking)QuietButton("Count it anyway",Modifier.offset(x=(-12).dp),enabled=!saving){restore(e,true)}
     }
     HorizontalDivider(color=p.line)
    }
   }}
  }
 }}
}
