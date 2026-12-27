package dev.goutham.chit

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** A repeat found while saving, and how to save anyway. */
internal class SaveRepeat(val duplicate:EntryDuplicate,val again:()->Unit)

/** id 0 is a new entry filled in by hand. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun EntrySheet(entry:Entry,ui:UiState,vm:ChitViewModel,onDismiss:()->Unit,onSplit:(Entry)->Unit,onOpen:(Entry)->Unit){
 val p=LocalPaper.current;val labels=LocalCategoryLabels.current;val saving by vm.saving.collectAsStateWithLifecycle();val categoryError by vm.categoryError.collectAsStateWithLifecycle()
 val fresh=entry.id==0L;val part=entry.splitId!=null;val startAmount=if(fresh&&entry.amount==0L)"" else amountInput(entry.amount)
 var amount by rememberSaveable{mutableStateOf(startAmount)};var title by rememberSaveable{mutableStateOf(entry.title)};var category by rememberSaveable{mutableStateOf(entry.category)}
 var way by rememberSaveable{mutableStateOf(entry.direction)};var date by rememberSaveable{mutableStateOf(entry.date)};var time by rememberSaveable{mutableStateOf(entry.transactionTime.orEmpty())}
 var method by rememberSaveable{mutableStateOf(entry.paymentMethod)};var ref by rememberSaveable{mutableStateOf(entry.transactionRef)};var details by rememberSaveable{mutableStateOf(entry.details)}
 var amountError by rememberSaveable{mutableStateOf<String?>(null)};var more by rememberSaveable{mutableStateOf(false)}
 var open by rememberSaveable{mutableStateOf("")} // category, date or time
 var repeat by remember{mutableStateOf<SaveRepeat?>(null)};var asking by rememberSaveable{mutableStateOf("")} // what "Discard changes?" leads to: close or join
 val amountFocus=remember{FocusRequester()};val repeatView=remember{BringIntoViewRequester()}
 LaunchedEffect(repeat){if(repeat!=null){withFrameNanos{};repeatView.bringIntoView()}}

 val dirty=amount!=startAmount||title!=entry.title||category!=entry.category||way!=entry.direction||date!=entry.date||time!=entry.transactionTime.orEmpty()||method!=entry.paymentMethod||ref!=entry.transactionRef||details!=entry.details
 val likely=rememberLikely(entry.copy(amount=typedPaise(amount)?:entry.amount,title=title,direction=way,date=date,transactionTime=time.ifBlank{null}),ui,settle=250).orEmpty().filter{it!="other"}

 PaperSheet(if(fresh)"New entry" else "Edit entry",onDismiss,canClose={if(dirty&&!saving)asking="close";!dirty},scrolls=false){close->
  fun submit(status:String,message:(Entry)->String,allowRepeat:Boolean=false,then:()->Unit={close(onDismiss)}){
   val paise=if(part)entry.amount else typedPaise(amount)
   if(paise==null){amountError="Enter an amount above zero, with up to 2 decimals.";amountFocus.requestFocus();return}
   val e=entry.copy(amount=paise,title=title.trim().ifBlank{labels[category]?:"Other"},category=category,direction=way,date=date,transactionTime=time.ifBlank{null},paymentMethod=method.trim(),transactionRef=ref.trim(),details=details.trim(),status=status)
   repeat=null
   vm.save(e,message(e),allowRepeat,onRepeat={repeat=SaveRepeat(it.duplicate){submit(status,message,true,then)}},onSaved=then)
  }
  fun join(){vm.join(entry){close(onDismiss)}}
  fun edited(){repeat=null}

  Column(Modifier.fillMaxWidth().weight(1f,fill=false).verticalScroll(rememberScrollState())){
  val original=remember(entry,ui.entries){originalOf(entry,ui.entries)};val copies=remember(entry,ui.entries){if(fresh)emptyList() else ui.entries.filter{originalOf(it,ui.entries)?.id==entry.id}}
  if(original!=null)LinkNote("Duplicate of ${(original.splitTitle?:original.title).ifBlank{"another payment"}}, ${inr(original.paid)}, ${dayLabel(original.date)}. Only the original can count.","See the original",!dirty&&!saving){close{onOpen(original)}}
  else if(entry.status=="excluded"&&CARD_BILL in entry.note)LinkNote("This paid your card bill. Purchases on the card are already counted.")
  copies.forEach{c->LinkNote("Another message about this payment was left out: ${c.title.ifBlank{"Untitled"}}, ${dayLabel(c.date)}.","See the duplicate",!dirty&&!saving){close{onOpen(c)}}}

  OutlinedTextField(amount,{amount=moneyChars(it);amountError=null;edited()},Modifier.fillMaxWidth().focusRequester(amountFocus),label={Text("Amount")},prefix={Text("₹")},singleLine=true,enabled=!part,isError=amountError!=null,supportingText=amountError?.let{{Text(it)}},
   textStyle=MaterialTheme.typography.titleMedium,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal,imeAction=ImeAction.Next),
   colors=OutlinedTextFieldDefaults.colors(disabledTextColor=p.ink,disabledPrefixColor=p.ink,disabledLabelColor=p.quiet,disabledBorderColor=p.line))
  if(part)Note(Modifier.padding(top=8.dp)){
   Text("Part of one ${inr(entry.paid)} payment.",style=MaterialTheme.typography.bodyMedium)
   FlowRow(Modifier.offset(x=(-12).dp)){
    QuietButton("Change split",enabled=!saving){if(dirty)submit(entry.status,{"Changes saved"}){close{onSplit(entry)}}else close{onSplit(entry)}}
    QuietButton("Join back into one",enabled=!saving){if(dirty)asking="join" else join()}
   }
  }
  OutlinedTextField(title,{title=it;edited()},Modifier.fillMaxWidth().padding(top=12.dp),label={Text(if(way=="in")"Received from" else "Paid to")},singleLine=true,keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences,imeAction=ImeAction.Done))
  FieldButton("Category",labels[category]?:"Other",categoryIcon(category),Modifier.padding(top=16.dp)){open="category"}
  Choice(listOf("out" to "Money out","in" to "Money in"),way,Modifier.padding(top=16.dp)){way=it;edited()}
  FieldButton("Date",dayLabel(date),R.drawable.ic_symbol_calendar,Modifier.padding(top=16.dp)){open="date"}
  Row(Modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.CenterVertically){
   FieldButton("Time",if(time.isBlank())entryTimeLabel(entry.copy(transactionTime=null,date=date)).let{if(it=="Time not recorded")"Not set" else it} else clockLabel(time)?:time,null,Modifier.weight(1f)){open="time"}
   if(time.isNotBlank())SymbolButton(R.drawable.ic_symbol_close,"Clear time"){time="";edited()}
  }
  Row(Modifier.fillMaxWidth().padding(top=8.dp).clickable(role=Role.Button){more=!more}.heightIn(min=48.dp).semantics{stateDescription=if(more)"Open" else "Closed"},verticalAlignment=Alignment.CenterVertically){
   Text("Payment method, reference and note",Modifier.weight(1f),color=p.accent,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight(600))
   Symbol(R.drawable.ic_symbol_expand,Modifier.rotate(if(more)180f else 0f),tint=p.accent)
  }
  if(more){
   val next=KeyboardOptions(imeAction=ImeAction.Next)
   OutlinedTextField(method,{method=it},Modifier.fillMaxWidth(),label={Text("Payment method")},placeholder={Text("UPI, card or cash")},singleLine=true,keyboardOptions=next)
   OutlinedTextField(ref,{ref=it;edited()},Modifier.fillMaxWidth().padding(top=12.dp),label={Text("Reference")},singleLine=true,keyboardOptions=next)
   OutlinedTextField(details,{details=it},Modifier.fillMaxWidth().padding(top=12.dp),label={Text("Note")},keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences))
  }
  OriginalWords(entry,Modifier.padding(top=12.dp))
  repeat?.let{RepeatNote(it,Modifier.padding(top=12.dp).bringIntoViewRequester(repeatView),!saving)}

  // Things to do to the payment itself. They act at once and rarely, so they sit apart from saving an edit and say what they do.
  if(!fresh){
   SectionTitle("This payment")
   if(entry.status=="excluded")ActionRow("Count it",R.drawable.ic_symbol_add,"Adds it back to your budget",!saving){submit("posted",{"Counted again"})}
   if(!part&&entry.status=="posted"&&entry.amount>1)ActionRow("Split into two",R.drawable.ic_symbol_split,"For two categories in one payment",!saving){if(dirty)submit(entry.status,{"Changes saved"}){close{onSplit(entry)}}else close{onSplit(entry)}}
   if(entry.status!="excluded")ActionRow("Don’t count it",R.drawable.ic_symbol_hide,"Stays in your records, out of your budget",!saving,last=part){submit("excluded",{"Left out of your budget"})}
   if(!part)ActionRow("Delete",R.drawable.ic_symbol_delete,"Removes it from your records",!saving,last=true,danger=true){vm.delete(entry){close(onDismiss)}}
  }
  }
  // Always in reach, and only there when there is something to save.
  AnimatedVisibility(fresh||dirty){PrimaryButton(if(fresh)"Save entry" else "Save changes",Modifier.padding(top=12.dp),busy=saving){submit(entry.status,{if(fresh)"${inr(it.amount)} saved" else "Changes saved"})}}

  if(open=="category")CategorySheet(category,likely,onDismiss={open="";vm.clearCategoryError()},onNew={name->vm.addCategory(name){category=it;open=""}},newError=categoryError){category=it;open=""}
  if(open=="date")DayDialog(date,{open=""}){date=it;open="";edited()}
  if(open=="time")ClockDialog(time.ifBlank{messageClock(entry.copy(date=date)).orEmpty()},{open=""}){time=it;open="";edited()}
  if(asking.isNotEmpty())DiscardDialog({asking=""}){val join=asking=="join";asking="";if(join)join()else close(onDismiss)}
 }
}

@Composable private fun ActionRow(title:String,@DrawableRes icon:Int,what:String,enabled:Boolean,last:Boolean=false,danger:Boolean=false,onClick:()->Unit){
 val p=LocalPaper.current;val ink=if(danger)p.red else p.ink
 Column(Modifier.fillMaxWidth().clickable(enabled,role=Role.Button,onClick=onClick)){
  Row(Modifier.fillMaxWidth().heightIn(min=60.dp).padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
   Symbol(icon,tint=if(danger)p.red else p.quiet)
   Column(Modifier.weight(1f)){Text(title,color=ink,style=MaterialTheme.typography.bodyLarge);Text(what,color=p.quiet,style=MaterialTheme.typography.bodySmall)}
  }
  if(!last)HorizontalDivider(color=p.line)
 }
}

/** Keeps only what an amount can contain. */
internal fun moneyChars(s:String)=s.filter{it in '0'..'9'||it=='.'||it==','}.take(16)
internal fun typedPaise(s:String):Long?=amountPaise(s)

/** Looks like a text field but opens a picker. */
@Composable internal fun FieldButton(label:String,value:String,@DrawableRes icon:Int?,modifier:Modifier=Modifier,onClick:()->Unit){
 val p=LocalPaper.current
 Surface(onClick=onClick,modifier=modifier.fillMaxWidth().semantics{role=Role.Button},shape=RoundedCornerShape(12.dp),color=p.sheet,contentColor=p.ink,border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline)){
  Row(Modifier.heightIn(min=56.dp).padding(start=16.dp,end=12.dp,top=8.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
   Column(Modifier.weight(1f)){Text(label,color=p.quiet,style=MaterialTheme.typography.bodySmall);Text(value,style=MaterialTheme.typography.bodyLarge)}
   Symbol(icon?:R.drawable.ic_symbol_expand,tint=p.quiet)
  }
 }
}

@Composable private fun LinkNote(text:String,action:String?=null,enabled:Boolean=true,onClick:()->Unit={})=Note(Modifier.padding(bottom=12.dp)){
 Text(text,style=MaterialTheme.typography.bodyMedium)
 if(action!=null)QuietButton(action,Modifier.offset(x=(-12).dp),enabled=enabled,onClick=onClick)
}
/** Shown in place when a save looks like something already recorded. */
@Composable internal fun RepeatNote(repeat:SaveRepeat,modifier:Modifier=Modifier,enabled:Boolean=true){
 val e=repeat.duplicate.existing
 Note(modifier){
  Text("${recordedBy(e).let{if(it=="Already recorded")it else "Already recorded. $it"}}: ${(e.splitTitle?:e.title).ifBlank{"Untitled"}}, ${inr(e.paid)}, ${dayLabel(e.date)}.",Modifier.semantics{liveRegion=LiveRegionMode.Polite},style=MaterialTheme.typography.bodyMedium)
  if(repeat.duplicate.blocking)Text("It has the same reference, so it can’t be saved twice.",Modifier.padding(top=4.dp),color=LocalPaper.current.quiet,style=MaterialTheme.typography.bodySmall)
  else QuietButton("Save anyway",Modifier.offset(x=(-12).dp),enabled=enabled,onClick=repeat.again)
 }
}

@Composable internal fun DiscardDialog(onStay:()->Unit,onDiscard:()->Unit)=
 AlertDialog(onStay,confirmButton={QuietButton("Discard",danger=true,onClick=onDiscard)},dismissButton={QuietButton("Keep editing",onClick=onStay)},title={Text("Discard changes?")},text={Text("What you changed here hasn’t been saved.")})

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun DayDialog(date:String,onDismiss:()->Unit,onPick:(String)->Unit){
 // The picker works in UTC days, so the date never shifts with the phone's time zone.
 val start=runCatching{LocalDate.parse(date)}.getOrDefault(LocalDate.now())
 val state=rememberDatePickerState(initialSelectedDateMillis=start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
 DatePickerDialog(onDismiss,confirmButton={QuietButton("Set date",enabled=state.selectedDateMillis!=null){state.selectedDateMillis?.let{onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString())}}},dismissButton={QuietButton("Cancel",onClick=onDismiss)}){
  DatePicker(state,Modifier.verticalScroll(rememberScrollState()))
 }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ClockDialog(time:String,onDismiss:()->Unit,onPick:(String)->Unit){
 val start=runCatching{LocalTime.parse(time)}.getOrDefault(LocalTime.now());val state=rememberTimePickerState(start.hour,start.minute)
 // The dial needs more width than a standard dialog leaves on a 360dp phone.
 BasicAlertDialog(onDismiss,Modifier.padding(16.dp),DialogProperties(usePlatformDefaultWidth=false)){
  Surface(shape=RoundedCornerShape(24.dp),color=LocalPaper.current.sheet,contentColor=LocalPaper.current.ink){
   Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally){
    Text("Choose a time",Modifier.align(Alignment.Start).padding(bottom=16.dp).semantics{heading()},style=MaterialTheme.typography.titleMedium)
    TimePicker(state)
    Row(Modifier.align(Alignment.End)){QuietButton("Cancel",onClick=onDismiss);QuietButton("Set time"){onPick("%02d:%02d".format(java.util.Locale.ROOT,state.hour,state.minute))}}
   }
  }
 }
}
