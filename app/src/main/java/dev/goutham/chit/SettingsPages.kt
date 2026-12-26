package dev.goutham.chit

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
  "excluded"->ExcludedPage(ui,onEntry,onClose)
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
  PaperRow("Budget",icon=R.drawable.ic_symbol_budget,subtitle="${inr(ui.budget)} a month"+if(ui.categoryBudgets.isEmpty())"" else ", ${count(ui.categoryBudgets.size,"category budget","category budgets")}",onClick={onOpen("budget")})
  PaperRow("Categories",icon=R.drawable.ic_symbol_category,subtitle=count(ui.categoryLabels.size,"category","categories"),onClick={onOpen("categories")})
  PaperRow("Bank messages",icon=R.drawable.ic_symbol_messages,subtitle=when{
   !messagesOn(ui)->"Off"
   ui.errors>0->"${ui.errors} waiting in Check"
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
  Row(Modifier.fillMaxWidth().padding(top=16.dp).selectableGroup()){Accents.forEach{a->val on=ui.accent==a.key
   Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).selectable(on,role=Role.RadioButton){vm.setting("accent",a.key)}.padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
    Box(Modifier.size(44.dp).then(if(on)Modifier.border(2.dp,p.ink,CircleShape)else Modifier).padding(5.dp).clip(CircleShape).background(a.swatch(p.dark)))
    Text(a.label,color=if(on)p.ink else p.quiet,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight(if(on)600 else 400),maxLines=1)
   }}}
  Text("Coinbook keeps everything on this phone. It has no internet access.",Modifier.padding(top=24.dp,bottom=8.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)
  PaperRow("Font licence",subtitle="Anek Latin, SIL Open Font License",divider=false,onClick={licence=true})
  if(version.isNotBlank())Text("Version $version",color=p.quiet,style=MaterialTheme.typography.bodySmall)
 }
 if(licence){
  val text by produceState(""){value=withContext(Dispatchers.IO){runCatching{context.assets.open("AnekLatin-OFL.txt").bufferedReader().use{it.readText()}}.getOrDefault("The licence text couldn’t be opened.")}}
  PaperSheet("Font licence",{licence=false}){Text(text,style=MaterialTheme.typography.bodySmall)}
 }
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
    Text("Coinbook isn’t allowed to read messages on this phone. If turning this on doesn’t ask you, allow SMS in phone settings.",style=MaterialTheme.typography.bodyMedium)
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
@Composable private fun ExcludedPage(ui:UiState,onEntry:(Entry)->Unit,onClose:()->Unit){
 val p=LocalPaper.current
 val rows=remember(ui.entries){sortEntriesByChronology(ui.entries.filter{it.status=="excluded"})}
 val (twins,rest)=remember(rows){rows.partition{originalOf(it,ui.entries)!=null}}
 fun LazyListScope.section(title:String,part:List<Entry>,why:(Entry)->String){
  if(part.isEmpty())return
  if(title.isNotEmpty())item(key="title:$title"){SectionTitle(title)}
  items(part,key={it.id}){e->PaperRow(e.title.ifBlank{"Untitled"},Modifier.animateItem(),icon=categoryIcon(e.category),subtitle=why(e),onClick={onEntry(e)}){Text((if(e.direction=="in")"+" else "")+inr(e.amount),color=p.quiet,style=MaterialTheme.typography.titleSmall,maxLines=1)}}
 }
 Surface(Modifier.fillMaxSize(),color=p.sheet,contentColor=p.ink){Column(Modifier.fillMaxSize()){
  Board("Not counted",leading={SymbolButton(R.drawable.ic_symbol_back,"Back",onClick=onClose)})
  LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(start=EdgePadding,end=EdgePadding,top=8.dp,bottom=24.dp+WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())){
   if(rows.isEmpty())item{EmptyNote(R.drawable.art_nospend,"Payments you choose not to count are kept here.")}
   section("Duplicates",twins){e->originalOf(e,ui.entries)?.let{o->"Same as ${o.title.ifBlank{"another entry"}}, ${dayLabel(o.date)}"}?:dayLabel(e.date)}
   section(if(twins.isEmpty())"" else "Everything else",rest){e->if(CARD_BILL in e.note)"Card bill, ${dayLabel(e.date)}" else dayLabel(e.date)}

  }
 }}
}
