package dev.goutham.chit

import android.animation.ValueAnimator
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val TEAR=420

/** [focus] is a source ID to show first, e.g. from a notification. */
@Composable internal fun CheckScreen(ui:UiState,vm:ChitViewModel,focus:String?,onToday:()->Unit,onSplit:(Entry,String)->Unit,onAdd:(String)->Unit){
 val p=LocalPaper.current;val saving by vm.saving.collectAsStateWithLifecycle()
 val queue=remember(ui.entries,ui.unread){sortEntriesByChronology(ui.entries.filter{it.status=="review"}+ui.unread.map(::unreadEntry))}
 // The slip in hand stays put when new messages arrive, and an undone one comes straight back.
 var shownId by rememberSaveable{mutableStateOf<Long?>(null)};var leftId by rememberSaveable{mutableStateOf<Long?>(null)}
 var any by rememberSaveable{mutableStateOf(false)}
 val focused=if(focus==null)null else queue.firstOrNull{it.sourceId==focus}
 val current=queue.firstOrNull{it.id==leftId}?:queue.firstOrNull{it.id==shownId}?:focused?:queue.firstOrNull()
 LaunchedEffect(current?.id){
  val before=shownId
  if(before!=null&&before!=current?.id&&queue.none{it.id==before}){leftId=before;any=true}else if(current?.id==leftId)leftId=null
  shownId=current?.id
 }
 // Runs after the effect above, so a notification wins over the slip that was here before.
 LaunchedEffect(focus){if(focused!=null){shownId=focused.id;leftId=null}}

 val scroll=rememberScrollState();LaunchedEffect(current?.id){scroll.scrollTo(0)}
 val slips=updateTransition(current,label="Slips");val layer=remember{intArrayOf(0)}
 val moving=slips.isRunning&&slips.currentState?.id!=slips.targetState?.id
 // The whole screen scrolls, so a torn slip can fly up over the board instead of being cut off at its edge.
 Box(Modifier.fillMaxSize()){
  Column(Modifier.fillMaxSize().verticalScroll(scroll)){
   Board(if(current==null)"Check" else "${queue.size} to check")
   slips.AnimatedContent(Modifier.fillMaxWidth().drawBehind{drawRect(p.board,size=Size(size.width,minOf(size.height,120.dp.toPx())))},contentKey={it?.id},transitionSpec={
    val torn=ValueAnimator.areAnimatorsEnabled()&&initialState?.let{old->queue.none{it.id==old.id}}==true
    ContentTransform(EnterTransition.None,if(torn)fadeOut(tween(60,TEAR-60))else ExitTransition.None,targetContentZIndex=(--layer[0]).toFloat(),sizeTransform=null)
   }){shown->
    val gone=shown!=null&&queue.none{it.id==shown.id}
    val pull by transition.animateFloat({if(ValueAnimator.areAnimatorsEnabled())tween(TEAR,easing=CubicBezierEasing(.3f,0f,.2f,1f))else snap()},label="Tear"){if(it==EnterExitState.PostExit&&gone)1f else 0f}
    // A leaving slip is only a picture: silent for TalkBack, and its buttons are dead.
    val leaving=transition.targetState==EnterExitState.PostExit
    val ready={!leaving&&!moving&&!saving}
    Column(Modifier.fillMaxWidth().then(if(leaving)Modifier.clearAndSetSemantics{} else Modifier).graphicsLayer{
     // It gives a little first, then rips up and away.
     if(pull<.25f){val t=pull/.25f;translationY=18.dp.toPx()*t;rotationZ=1.5f*t}
     else{val t=(pull-.25f)/.75f;translationX=-30.dp.toPx()*t;translationY=lerp(18.dp.toPx(),-1.15f*size.height,t);rotationZ=lerp(1.5f,-9f,t)}
    }.padding(start=EdgePadding,end=EdgePadding,bottom=24.dp)){
     Slip{if(shown==null)AllChecked(ui,any,onToday)else if(shown.status==UNREAD)UnreadSlip(shown,onAdd={if(ready())onAdd(shown.sourceId.orEmpty())},onDismiss={if(ready())vm.dismissMessage(shown.sourceId.orEmpty())})else CheckSlip(shown,ui,vm,ready,onSplit)}
    }
   }
  }
  Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(p.board))
 }
}

/** Paper with a row of torn holes along the top, where it hangs from the board. */
private object SlipShape:Shape{
 override fun createOutline(size:Size,layoutDirection:LayoutDirection,density:Density):Outline=with(density){
  val r=3.dp.toPx();val corner=16.dp.toPx();val n=(size.width/11.dp.toPx()).toInt().coerceAtLeast(1);val step=size.width/n
  Outline.Generic(Path().apply{
   moveTo(0f,0f)
   repeat(n){i->val x=step*(i+.5f);lineTo(x-r,0f);arcTo(Rect(x-r,-r,x+r,r),180f,-180f,false)}
   lineTo(size.width,0f);lineTo(size.width,size.height-corner)
   arcTo(Rect(size.width-2*corner,size.height-2*corner,size.width,size.height),0f,90f,false)
   lineTo(corner,size.height);arcTo(Rect(0f,size.height-2*corner,2*corner,size.height),90f,90f,false);close()
  })
 }
}
@Composable private fun Slip(content:@Composable ColumnScope.()->Unit)=
 Surface(Modifier.fillMaxWidth(),shape=SlipShape,color=LocalPaper.current.sheet,contentColor=LocalPaper.current.ink,shadowElevation=8.dp){Column(Modifier.padding(horizontal=20.dp).padding(top=24.dp,bottom=12.dp),content=content)}

@Composable private fun Question(text:String)=Text(text,Modifier.padding(bottom=12.dp).semantics{heading();liveRegion=LiveRegionMode.Polite},style=MaterialTheme.typography.headlineSmall)

@Composable private fun ColumnScope.AllChecked(ui:UiState,any:Boolean,onToday:()->Unit){
 val p=LocalPaper.current;val h=remember(ui.entries,ui.budget){dayHeadline(dayMoney(ui.entries,ui.budget),datePattern(java.time.LocalDate.now(),"MMMM"))}
 Question(if(any)"All checked" else "Nothing to check")
 InkArt(R.drawable.art_checked,Modifier.align(Alignment.CenterHorizontally).padding(bottom=8.dp))
 BigAmount(h.amount,color=p.accent,size=76.dp)
 Text(h.label,Modifier.padding(top=4.dp),style=MaterialTheme.typography.titleMedium)
 Text(h.more,Modifier.padding(top=2.dp),color=if(h.over)p.red else p.quiet,style=MaterialTheme.typography.bodyMedium)
 Text("New bank messages that need you will show up here.",Modifier.padding(top=2.dp,bottom=20.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)
 PrimaryButton("Back to today",Modifier.padding(bottom=8.dp),onClick=onToday)
}

internal const val UNREAD="unread"
/** Lets an unread message queue with the payments. It is never stored: its ID is negative and only holds its place. */
internal fun unreadEntry(s:Sms)=Entry(id=s.id.hashCode()-(1L shl 33),amount=moneyEvidence(s.body).firstOrNull{!balanceEvidence(s.body,it)}?.paise?:0,title="",direction=if(Regex("(?i)\\b(?:credited|received|refund\\w*)\\b").containsMatchIn(s.body)&&!Regex("(?i)\\b(?:debited|spent|sent|paid)\\b").containsMatchIn(s.body))"in" else "out",
 date=deterministicDate(s.body,java.time.Instant.ofEpochMilli(s.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate()),status=UNREAD,sourceId=s.id,source=s.body,sender=s.sender,occurredAt=s.timestamp)
@Composable private fun UnreadSlip(entry:Entry,onAdd:()->Unit,onDismiss:()->Unit){
 Question("Is this a payment?")
 Text("Coinbook couldn’t work this message out.",color=LocalPaper.current.quiet,style=MaterialTheme.typography.bodyMedium)
 OriginalWords(entry,Modifier.padding(top=16.dp,bottom=20.dp))
 PrimaryButton("Add it myself",onClick=onAdd)
 QuietButton("Not a payment",Modifier.fillMaxWidth().padding(top=8.dp),onClick=onDismiss)
}

/** The reader keeps an unreadable message with a guessed direction, and says so in the note. */
private fun directionUnclear(e:Entry)=e.note.contains("could not determine",true)
private val placeholderTitles=setOf("","transaction","uncertain transaction","bank transaction")

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun CheckSlip(entry:Entry,ui:UiState,vm:ChitViewModel,ready:()->Boolean,onSplit:(Entry,String)->Unit){
 val p=LocalPaper.current;val labels=LocalCategoryLabels.current;val categoryError by vm.categoryError.collectAsStateWithLifecycle()
 val unclear=directionUnclear(entry);val nameless=entry.title.trim().lowercase() in placeholderTitles
 var way by rememberSaveable(entry.id){mutableStateOf(if(unclear)"" else entry.direction)}
 var pick by rememberSaveable(entry.id){mutableStateOf<String?>(null)};var choosing by rememberSaveable(entry.id){mutableStateOf(false)}
 var separate by rememberSaveable(entry.id){mutableStateOf(false)}
 val asked=entry.copy(direction=way.ifEmpty{entry.direction})
 val worked=rememberLikely(asked,ui);val likely=worked.orEmpty()
 val category=pick?:likely.firstOrNull()?.takeIf{it!="other"}
 val found=remember(asked,ui.entries){if(way.isEmpty())null else findEntryDuplicate(asked.copy(status="posted"),ui.entries)}
 // A repeat can also land between looking and saving.
 var late by remember(entry,ui.entries){mutableStateOf<EntryDuplicate?>(null)}
 val repeat=late?:found?.takeUnless{separate&&!it.blocking}
 // Blank paper for the instant before the choices are known, instead of words that change while being read.
 val shown=worked!=null;val ok={shown&&ready()}
 fun count(id:String,allowRepeat:Boolean){if(ok())vm.save(asked.copy(status="posted",category=id),"${inr(entry.amount)} counted as ${labels[id]?:"Other"}",allowRepeat,onRepeat={late=it.duplicate;separate=false})}

 Column(Modifier.fillMaxWidth().alpha(if(shown)1f else 0f)){
 Question(when{
  repeat!=null->"Is this the same payment?"
  unclear->"Did this money go out or come in?"
  way=="in"->"What was this money for?"
  entry.category=="people"||personLikelihood(entry.title)==2||likely.firstOrNull()=="people"->"You sent money to a person. What was it for?"
  nameless->"What was this payment for?"
  else->"What kind of shop was this?"
 })
 BigAmount(inr(entry.amount),size=76.dp)
 if(repeat==null){
  if(!nameless)Text(entry.title,Modifier.padding(top=4.dp),style=MaterialTheme.typography.titleMedium)
  Text("${dayLabel(entry.date)}, ${entryTimeLabel(entry).replaceFirstChar{it.lowercase()}}",Modifier.padding(top=2.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)
 }
 if(unclear)Choice(listOf("out" to "Money out","in" to "Money in"),way,Modifier.padding(top=16.dp)){if(it!=way&&ok()){way=it;pick=null;separate=false}}
 if(repeat!=null){
  Row(Modifier.fillMaxWidth().padding(top=16.dp,bottom=20.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)){
   PaymentSide(repeat.existing,recordedBy(repeat.existing),Modifier.weight(1f));PaymentSide(entry.copy(status="posted"),recordedBy(entry),Modifier.weight(1f))
  }
  PrimaryButton("Same payment"){if(ok()){if(asked==entry)vm.samePayment(entry,repeat.existing)else vm.save(asked.copy(status="excluded"),"Counted once")}}
  // With no likely category yet, the chips come next instead of filing it under Other unasked.
  if(!repeat.blocking)QuietButton("Two payments, count both",Modifier.fillMaxWidth().padding(top=8.dp)){if(ok()){if(category!=null)count(category,true)else{late=null;separate=true}}}
  OriginalWords(entry,Modifier.padding(vertical=16.dp))
 }else{
  OriginalWords(entry,Modifier.padding(top=16.dp))
  FlowRow(Modifier.fillMaxWidth().padding(vertical=16.dp).semantics{contentDescription="Category"},horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   (likely+listOfNotNull(pick)).distinct().forEach{id->PaperChip(labels[id]?:"Other",selected=id==category){pick=id}}
   PaperChip("More",trailing=R.drawable.ic_symbol_expand){if(ok())choosing=true}
  }
  PrimaryButton(when{way.isEmpty()->"Choose money out or money in";category==null->"Choose a category";else->"Count as ${labels[category]?:"Other"}"},enabled=way.isNotEmpty()&&category!=null){category?.let{count(it,separate)}}
  // A split keeps the stored direction, so it waits until that is known to be right.
  if(way==entry.direction&&entry.amount>1)QuietButton("Split into two",Modifier.fillMaxWidth().padding(top=8.dp)){if(ok())onSplit(entry,category?:entry.category)}
  QuietButton("Don’t count this",Modifier.fillMaxWidth()){if(ok())vm.save(entry.copy(status="excluded"),"Left out of your budget")}
 }
 }
 if(choosing)CategorySheet(category,likely.filter{it!="other"},onDismiss={choosing=false;vm.clearCategoryError()},onNew={name->vm.addCategory(name){pick=it;choosing=false}},newError=categoryError){pick=it;choosing=false}
}

@Composable private fun PaymentSide(e:Entry,by:String,modifier:Modifier){
 val p=LocalPaper.current;val state=when(e.status){"excluded"->"Not counted";"review"->"Also waiting to be checked";else->null}
 Column(modifier.drawBehind{drawRect(p.ink,size=Size(size.width,2.dp.toPx()))}.padding(top=10.dp).semantics(mergeDescendants=true){}){
  Text(by,color=p.quiet,style=MaterialTheme.typography.bodySmall)
  Text((e.splitTitle?:e.title).ifBlank{"Untitled"},style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight(600))
  Text("${dayLabel(e.date)}, ${entryTimeLabel(e).replaceFirstChar{it.lowercase()}}",color=p.quiet,style=MaterialTheme.typography.bodySmall)
  if(state!=null)Text(state,color=p.quiet,style=MaterialTheme.typography.bodySmall)
 }
}
/** Who put this entry here, in the owner's words. */
internal fun recordedBy(e:Entry):String=when{e.sourceId.isNullOrBlank()->"You typed";e.sourceId.startsWith("sms:")->"Bank message";else->"Already recorded"}

/** The message or sentence an entry came from, with its amount picked out. Nothing when there is none. */
@Composable internal fun OriginalWords(e:Entry,modifier:Modifier=Modifier){
 if(e.source.isBlank())return
 val text=remember(e.source,e.paid){buildAnnotatedString{append(e.source.trimEnd())
  moneyEvidence(e.source,typed=e.sourceId.isNullOrBlank()).firstOrNull{it.paise==e.paid}?.let{addStyle(SpanStyle(fontWeight=FontWeight(700),textDecoration=TextDecoration.Underline),it.offset,it.offset+it.text.length)}}}
 Note(modifier){
  Text(when{e.sourceId.isNullOrBlank()->"You typed";e.sender.isNotBlank()->"Message from ${e.sender}";else->"Original message"},color=LocalPaper.current.quiet,style=MaterialTheme.typography.bodySmall)
  Text(text,Modifier.padding(top=2.dp),style=MaterialTheme.typography.bodyMedium)
 }
}

/**
 * Likely categories for this very payment, best first; null for the moment it takes to work them out.
 * They follow the payment's own details and not later ledger changes, so chips never move under a finger.
 */
@Composable internal fun rememberLikely(entry:Entry,ui:UiState,settle:Long=0):List<String>?{
 val latest by rememberUpdatedState(ui);val now by rememberUpdatedState(entry)
 return produceState<List<String>?>(null,entry.id,entry.title,entry.amount,entry.direction,entry.date){
  if(settle>0)delay(settle)
  val state=latest;val e=now
  value=withContext(Dispatchers.Default){suggestCategories(e,state.entries.filter{it.status=="posted"},state.categoryLabels)}
 }.value
}
