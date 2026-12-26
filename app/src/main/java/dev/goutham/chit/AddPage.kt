package dev.goutham.chit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDate

private val Examples=listOf("250 coffee at Blue Tokai","90 auto and 140 lunch yesterday","where did my money go last week?","payments over 500 in December")

/** What the view model made of the sentence. Kept as one value so a closing page can hold its last look. */
private class SentenceState(val text:String,val analyzing:Boolean,val message:String,val previews:List<Entry>,val answer:LedgerAnswer?)

/** One draft with its repeat check. [entry] is null while the amount can't be read. */
private class DraftRow(val form:AddEntryForm,val entry:Entry?,val repeat:EntryDuplicate?,val repeatKey:String,val separate:Boolean){
 val included:Boolean get()=entry!=null&&(repeat==null||(separate&&!repeat.blocking))
}
/** Later drafts are compared with saved entries and with the earlier drafts that will be saved. */
private fun draftRows(forms:List<AddEntryForm>,saved:List<Entry>,separate:List<String>,labels:Map<String,String>):List<DraftRow>{
 val known=saved.toMutableList()
 return forms.map{form->
  val entry=(if(form.title.isBlank())form.copy(title=labels[form.category]?:"Other")else form).takeIf{it.valid}?.toEntry()
  val repeat=entry?.let{findEntryDuplicate(it,known)}
  // The answer belongs to this pair of payments. Changing the amount or date asks again.
  val key=repeat?.let{listOf(form.localId,it.existing.id,entry.amount,entry.date,entry.direction).joinToString("|")}.orEmpty()
  DraftRow(form,entry,repeat,key,key in separate).also{if(it.included&&entry!=null)known.add(entry)}
 }
}
/** Mirrors when the view model starts reading by itself, so the page never says "Reading" for nothing. */
private fun readable(text:String)=text.trim().let{t->t.length>=3&&t.any(Char::isLetter)&&(t.split(Regex("\\s+")).size>=2||moneyEvidence(t,true).isNotEmpty())}
private fun missingHint(text:String)=when{readable(text)->"";text.any(Char::isDigit)&&text.none(Char::isLetter)->"Say what it was for, like “250 coffee”.";else->"Add an amount, like “250 coffee”."}
private fun lowerDay(day:String)=dayLabel(day).let{if(it=="Today"||it=="Yesterday")it.lowercase()else it}

@Composable internal fun AddPage(ui:UiState,vm:ChitViewModel,onClose:()->Unit,onByHand:()->Unit,onSaved:(List<Entry>)->Unit,onEntry:(Entry)->Unit){
 val text by vm.draft.collectAsStateWithLifecycle();val analyzing by vm.analyzing.collectAsStateWithLifecycle();val message by vm.draftMessage.collectAsStateWithLifecycle()
 val previews by vm.previews.collectAsStateWithLifecycle();val answer by vm.answer.collectAsStateWithLifecycle();val saving by vm.saving.collectAsStateWithLifecycle()
 val categoryError by vm.categoryError.collectAsStateWithLifecycle()
 var field by rememberSaveable(stateSaver=TextFieldValue.Saver){mutableStateOf(vm.draft.value.let{TextFieldValue(it,TextRange(it.length))})}
 var forms by rememberSaveable(stateSaver=addFormsSaver){mutableStateOf(emptyList<AddEntryForm>())}
 var removed by rememberSaveable{mutableStateOf(emptyList<String>())};var separate by rememberSaveable{mutableStateOf(emptyList<String>())}
 var picking by rememberSaveable{mutableStateOf<String?>(null)};var dating by rememberSaveable{mutableStateOf<String?>(null)}
 var leaveBy by rememberSaveable{mutableStateOf("")};var opened by rememberSaveable{mutableStateOf(false)}
 var merged by remember{mutableStateOf<List<Entry>?>(null)};var arrived by remember{mutableStateOf(emptyList<Entry>())}
 // The page is still drawn while it fades out, after the draft has been cleared. Hold the last look until it is gone.
 var leaving by remember{mutableStateOf(false)};val held=remember{arrayOfNulls<SentenceState>(1)}
 val now=held[0]?.takeIf{leaving}?:SentenceState(text,analyzing,message,previews,answer)
 SideEffect{if(!leaving)held[0]=now}
 val focus=remember{FocusRequester()};val focusManager=LocalFocusManager.current;val keyboard=LocalSoftwareKeyboardController.current

 LaunchedEffect(Unit){if(!opened){opened=true;withFrameNanos{};if(!leaving){runCatching{focus.requestFocus()};keyboard?.show()}}}
 // Reopened before the fade finished: this same page becomes the new, empty one.
 LaunchedEffect(leaving){if(leaving){delay(600);forms=emptyList();removed=emptyList();separate=emptyList();arrived=emptyList();merged=null;field=TextFieldValue(vm.draft.value);leaving=false}}
 LaunchedEffect(text){if(!leaving&&vm.draft.value!=field.text)field=TextFieldValue(vm.draft.value,TextRange(vm.draft.value.length))}
 LaunchedEffect(text.isBlank(),previews,message,answer){
  if(leaving)return@LaunchedEffect
  when{
   vm.draft.value.isBlank()->{forms=emptyList();removed=emptyList();separate=emptyList();arrived=emptyList()}
   answer!=null->forms=emptyList()
   previews.isNotEmpty()->{
    val next=mergeAddEntrySuggestions(forms,previews,removed)
    // Everything read was removed earlier, but the sentence still says it: bring it back rather than show a blank draft.
    forms=if(next.any{it.suggestionKey.isNotBlank()||it.touched.isNotEmpty()})next else{removed=emptyList();mergeAddEntrySuggestions(emptyList(),previews)}
    merged=previews
   }
   message.isNotBlank()->forms=forms.filter{it.touched.isNotEmpty()}
  }
 }
 // An answer is a sum. If an entry changes underneath it, ask again instead of showing an old total.
 val answeredWith=remember(answer){ui.entries}
 LaunchedEffect(ui.entries,saving){if(!leaving&&!saving&&answer!=null&&ui.entries!=answeredWith)vm.submit()}

 val labels=ui.categoryLabels
 val fresh=remember(forms,ui.entries,arrived,separate,labels){draftRows(forms,ui.entries+arrived.filter{a->ui.entries.none{it.id==a.id}},separate,labels)}
 // Saving adds these to the entries a moment before the page closes. Without this they would flash as repeats.
 val settledRows=remember{arrayOfNulls<List<DraftRow>>(1)};val rows=settledRows[0]?.takeIf{saving||leaving}?:fresh
 SideEffect{if(!saving&&!leaving)settledRows[0]=fresh}
 val chosen=rows.filter{it.included}
 // Drafts only match the sentence once it has been read again.
 val settled=!now.analyzing&&forms.isNotEmpty()&&((now.previews.isNotEmpty()&&merged===now.previews)||(now.message.isNotBlank()&&forms.all{it.touched.isNotEmpty()}))
 val ready=settled&&rows.all{it.entry!=null}&&chosen.isNotEmpty()
 fun edit(id:String,name:String,value:String){forms=forms.map{if(it.localId==id)it.edit(name,value)else it}}
 fun leave(how:String){leaving=true;focusManager.clearFocus();if(how=="hand")onByHand()else onClose()}
 fun tryLeave(how:String){if(saving||leaving)return;if(now.answer==null&&now.text.isNotBlank()&&forms.any{it.touched.isNotEmpty()})leaveBy=how else leave(how)}
 fun save(){
  if(!ready||saving||leaving||vm.draft.value!=now.text)return
  vm.saveDrafts(chosen.mapNotNull{it.entry},chosen.indices.filter{chosen[it].separate}.toSet(),
   onRepeat={found->arrived=found.map{it.second.existing}.filter{it.id>0}},
   onSaved={leaving=true;focusManager.clearFocus();onSaved(it)})
 }
 BackHandler(!leaving){tryLeave("close")}

 // Wait for a pause before saying something is missing, not after every letter.
 var idle by remember{mutableStateOf(false)};LaunchedEffect(text){idle=false;delay(1200);idle=true}
 val hint=now.message.ifBlank{if(idle)missingHint(now.text)else ""}
 val showDrafts=now.text.isNotBlank()&&now.answer==null&&forms.isNotEmpty()
 val reading=!settled&&now.message.isBlank()&&readable(now.text)
 FullPage("Add or ask",{tryLeave("close")},close=true,footer=if(!showDrafts)null else {{
  PrimaryButton(when{saving->"Saving…";reading->"Reading…";rows.any{it.entry==null}->"Check the amount";chosen.isEmpty()->"Nothing new to save";chosen.size==1->"Save ${inr(chosen.single().entry!!.amount)}";else->"Save ${chosen.size} entries"},
   if(reading)Modifier.semantics{liveRegion=LiveRegionMode.Polite}else Modifier,enabled=ready,busy=saving||reading){save()}
 }}){
  SentenceField(if(leaving)TextFieldValue(now.text)else field,Modifier.focusRequester(focus),enabled=!saving&&!leaving,onDone={
   when{
    // A repeat still needs an answer, so put the keyboard away and let it be seen.
    ready&&rows.all{it.included}->save()
    settled->focusManager.clearFocus()
    else->vm.submit()
   }
  }){next->if(!saving&&!leaving){val changed=next.text!=field.text;field=next;if(changed)vm.onDraftChanged(next.text)}}
  when{
   now.text.isBlank()->{
    QuietLine("Try one of these")
    Examples.forEach{example->
     Column(Modifier.fillMaxWidth().clickable{field=TextFieldValue(example,TextRange(example.length));vm.onDraftChanged(example);vm.submit()}){
      Box(Modifier.fillMaxWidth().heightIn(min=52.dp).padding(vertical=10.dp),contentAlignment=Alignment.CenterStart){Text(example,style=MaterialTheme.typography.bodyLarge)}
      HorizontalDivider(color=LocalPaper.current.line)
     }
    }
    HandButton{tryLeave("hand")}
   }
   now.answer!=null->Answer(now.answer,ui.entries,onEntry)
   else->{
    if(hint.isNotBlank())QuietLine(hint,announce=true) else if(forms.isEmpty()&&readable(now.text))QuietLine("Reading…",announce=true)
    rows.forEachIndexed{i,row->key(row.form.localId){
     if(i>0)HorizontalDivider(color=LocalPaper.current.line)
     Draft(row,labels,enabled=!saving&&!leaving,onEdit={name,value->edit(row.form.localId,name,value)},
      onCategory={focusManager.clearFocus();vm.clearCategoryError();picking=row.form.localId},onDate={focusManager.clearFocus();dating=row.form.localId},
      onSeparate={separate=if(row.separate)separate-row.repeatKey else separate+row.repeatKey},
      onRemove=if(rows.size<2)null else {{if(row.form.suggestionKey.isNotBlank())removed=removed+row.form.suggestionKey;forms=forms.filter{it.localId!=row.form.localId}}})
    }}
    if(hint.isNotBlank())HandButton{tryLeave("hand")}
   }
  }
 }

 if(leaving)return
 forms.firstOrNull{it.localId==picking}?.let{form->
  val suggested=remember(form,ui.entries,labels){suggestCategories(Entry(amount=amountPaise(form.amount)?:1L,title=form.title,category=form.category,direction=form.direction,date=form.date,source=form.source,details=form.details),ui.entries,labels)}
  CategorySheet(form.category,suggested,onDismiss={picking=null;vm.clearCategoryError()},onNew={name->vm.addCategory(name){id->edit(form.localId,"category",id);picking=null}},newError=categoryError){edit(form.localId,"category",it);picking=null}
 }
 forms.firstOrNull{it.localId==dating}?.let{form->DateDialog(form.date,onDismiss={dating=null}){edit(form.localId,"date",it);dating=null}}
 if(leaveBy.isNotEmpty())AlertDialog({leaveBy=""},title={Text("Discard this?",style=MaterialTheme.typography.titleLarge)},text={Text("What you changed here won’t be saved.",style=MaterialTheme.typography.bodyMedium)},
  confirmButton={QuietButton("Discard",danger=true){val how=leaveBy;leaveBy="";leave(how)}},dismissButton={QuietButton("Keep editing"){leaveBy=""}})
}

@Composable private fun QuietLine(text:String,announce:Boolean=false)=
 Text(text,Modifier.padding(top=16.dp,bottom=8.dp).then(if(announce)Modifier.semantics{liveRegion=LiveRegionMode.Polite}else Modifier),color=LocalPaper.current.quiet,style=MaterialTheme.typography.bodyMedium)
@Composable private fun HandButton(onClick:()->Unit)=QuietButton("Fill in by hand",Modifier.fillMaxWidth().padding(top=8.dp),onClick=onClick)

/** Several lines can be pasted, while the keyboard's action key stays Done. */
@Composable private fun SentenceField(value:TextFieldValue,modifier:Modifier,enabled:Boolean,onDone:()->Unit,onChange:(TextFieldValue)->Unit){
 val p=LocalPaper.current;val source=remember{MutableInteractionSource()};val focused by source.collectIsFocusedAsState()
 // A pasted message would otherwise push its drafts far off the screen.
 val long=value.text.length>90;val style=MaterialTheme.typography.headlineMedium.copy(fontSize=if(long)20.sp else 30.sp,lineHeight=if(long)26.sp else 36.sp,color=p.ink)
 val rule=if(focused)p.accent else p.line
 BasicTextField(value,onChange,modifier.fillMaxWidth().semantics{contentDescription="What did you spend?"}.drawBehind{
  drawLine(rule,Offset(0f,size.height),Offset(size.width,size.height),3.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(),6.dp.toPx())))
 },readOnly=!enabled,textStyle=style,cursorBrush=SolidColor(p.accent),interactionSource=source,
  keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.None,imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={onDone()})){inner->
  Box(Modifier.fillMaxWidth().heightIn(min=84.dp).padding(vertical=12.dp)){
   if(value.text.isEmpty())Text("What did you spend?",Modifier.clearAndSetSemantics{},color=p.quiet,style=style.copy(fontWeight=FontWeight(400),color=p.quiet))
   inner()
  }
 }
}

@Composable private fun Answer(answer:LedgerAnswer,entries:List<Entry>,onEntry:(Entry)->Unit){
 val current=remember(answer,entries){val ids=answer.entries.map{it.id};val byId=entries.filter{it.id in ids}.associateBy{it.id};ids.mapNotNull(byId::get)}
 Column(Modifier.fillMaxWidth().padding(top=20.dp,bottom=12.dp).semantics(mergeDescendants=true){liveRegion=LiveRegionMode.Polite}){
  if(answer.value.isNotEmpty())BigAmount(answer.value,Modifier.fillMaxWidth())
  Text(answer.label,style=if(answer.value.isEmpty())MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
 }
 answer.groups.forEachIndexed{i,(name,amount)->PaperRow(name,Modifier.semantics(mergeDescendants=true){},divider=i<answer.groups.lastIndex){Text(wholeInr(amount),style=MaterialTheme.typography.titleSmall,maxLines=1)}}
 current.forEachIndexed{i,e->EntryRow(e,showDate=true,divider=i<current.lastIndex){onEntry(e)}}
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Draft(row:DraftRow,labels:Map<String,String>,enabled:Boolean,onEdit:(String,String)->Unit,onCategory:()->Unit,onDate:()->Unit,onSeparate:()->Unit,onRemove:(()->Unit)?){
 val p=LocalPaper.current;val form=row.form;val out=form.direction=="out";val category=labels[form.category]?:"Other"
 Column(Modifier.fillMaxWidth().padding(vertical=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  // Side by side while both fit. Long amounts and large text put the name on its own line.
  val remove:@Composable ()->Unit={if(onRemove!=null)SymbolButton(R.drawable.ic_symbol_close,"Remove ${form.title.ifBlank{"this entry"}}",enabled=enabled,onClick=onRemove)}
  if(form.amount.length>(if(onRemove==null)6 else 4)||LocalDensity.current.fontScale>1.3f){
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){AmountField(form.amount,enabled,Modifier.weight(1f,fill=false)){onEdit("amount",it)};remove()}
   NameField(form.title,enabled,Modifier.fillMaxWidth()){onEdit("title",it)}
  }else Row(horizontalArrangement=Arrangement.spacedBy(16.dp),verticalAlignment=Alignment.Bottom){
   AmountField(form.amount,enabled,Modifier){onEdit("amount",it)};NameField(form.title,enabled,Modifier.weight(1f)){onEdit("title",it)};remove()
  }
  if(amountPaise(form.amount)==null)ErrorLine("Enter an amount above zero, with up to 2 decimals.")
  FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   PaperChip(category,trailing=R.drawable.ic_symbol_expand,enabled=enabled,modifier=Modifier.semantics{contentDescription="Category, $category"},onClick=onCategory)
   PaperChip(dayLabel(form.date),enabled=enabled,modifier=Modifier.semantics{contentDescription="Date, ${dayLabel(form.date)}"},onClick=onDate)
   PaperChip(if(out)"Money out" else "Money in",enabled=enabled,modifier=Modifier.semantics{contentDescription=if(out)"Money out. Change to money in" else "Money in. Change to money out"}){onEdit("direction",if(out)"in" else "out")}
  }
  val today=LocalDate.now().toString()
  // A plain "250 coffee" means today, and the date chip already says so.
  val warning=if(form.date==today&&form.warning.startsWith("No date"))"" else form.warning
  if(warning.isNotBlank())Note{Text(warning,style=MaterialTheme.typography.bodyMedium)}
  if(form.date>today)Note{Text("This date is still to come. It counts from that day.",style=MaterialTheme.typography.bodyMedium)}
  row.repeat?.let{repeat->val e=repeat.existing
   Note(Modifier.semantics{liveRegion=LiveRegionMode.Polite}){
    val where=when{e.id==0L->"Same as another one here";e.status=="review"->"Already waiting in Check";e.status=="excluded"->"Already recorded, not counted";else->"Already recorded"}
    Text(if(row.separate&&!repeat.blocking)"Saving this as a separate payment." else "$where: ${e.title.ifBlank{"Untitled"}}, ${inr(e.paid)}, ${lowerDay(e.date)}.",style=MaterialTheme.typography.bodyMedium)
    if(repeat.blocking)Text("It has the same reference number, so it can’t be added again.",Modifier.padding(top=4.dp),color=p.quiet,style=MaterialTheme.typography.bodySmall)
    else QuietButton(if(row.separate)"It’s the same one" else "This is a separate payment",Modifier.offset(x=(-12).dp),enabled=enabled,onClick=onSeparate)
   }
  }
 }
}

@Composable private fun Modifier.underline(source:MutableInteractionSource,resting:Color):Modifier{
 val focused by source.collectIsFocusedAsState();val color=if(focused)LocalPaper.current.accent else resting
 return drawBehind{val w=(if(focused)2.dp else 1.dp).toPx();drawLine(color,Offset(0f,size.height-w/2),Offset(size.width,size.height-w/2),w)}
}
/** Sized in dp like the other big numbers, and smaller for long amounts so every digit shows. */
@Composable private fun AmountField(value:String,enabled:Boolean,modifier:Modifier,onChange:(String)->Unit){
 val p=LocalPaper.current;val source=remember{MutableInteractionSource()}
 val size=with(LocalDensity.current){(when{value.length<=7->52.dp;value.length<=10->40.dp;else->30.dp}).toSp()};val style=NumeralStyle.copy(color=p.accent,fontSize=size)
 Row(modifier.heightIn(min=56.dp).underline(source,Color.Transparent),verticalAlignment=Alignment.CenterVertically){
  Text("₹",Modifier.clearAndSetSemantics{},style=style)
  BasicTextField(value,{next->onChange(next.filter{it.isDigit()||it=='.'||it==','}.take(16))},Modifier.width(IntrinsicSize.Max).widthIn(min=32.dp).semantics{contentDescription="Amount in rupees"},readOnly=!enabled,singleLine=true,textStyle=style,cursorBrush=SolidColor(p.accent),interactionSource=source,
   keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal,imeAction=ImeAction.Done))
 }
}
@Composable private fun NameField(value:String,enabled:Boolean,modifier:Modifier,onChange:(String)->Unit){
 val p=LocalPaper.current;val source=remember{MutableInteractionSource()};val style=MaterialTheme.typography.titleMedium.copy(color=p.ink)
 BasicTextField(value,{onChange(it.replace('\n',' ').take(100))},modifier.underline(source,p.line).semantics{contentDescription="Paid to or from"},readOnly=!enabled,textStyle=style,cursorBrush=SolidColor(p.accent),interactionSource=source,
  keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Words,imeAction=ImeAction.Done)){inner->
  Box(Modifier.heightIn(min=56.dp).padding(vertical=8.dp),contentAlignment=Alignment.CenterStart){if(value.isEmpty())Text("Name",Modifier.clearAndSetSemantics{},color=p.quiet,style=style.copy(color=p.quiet,fontWeight=FontWeight(400)));inner()}
 }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun DateDialog(date:String,onDismiss:()->Unit,onPick:(String)->Unit){
 val dayMillis=86_400_000L // The picker works in UTC days.
 val state=rememberDatePickerState((runCatching{LocalDate.parse(date)}.getOrNull()?:LocalDate.now()).toEpochDay()*dayMillis)
 DatePickerDialog(onDismiss,confirmButton={QuietButton("Choose",enabled=state.selectedDateMillis!=null){state.selectedDateMillis?.let{onPick(LocalDate.ofEpochDay(Math.floorDiv(it,dayMillis)).toString())}}},dismissButton={QuietButton("Cancel",onClick=onDismiss)}){
  DatePicker(state,Modifier.verticalScroll(rememberScrollState()))
 }
}
