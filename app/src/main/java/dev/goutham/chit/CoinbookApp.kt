package dev.goutham.chit

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

/** Things only the activity can do. */
internal class PhoneActions(val scan:()->Unit,val export:()->Unit,val alerts:()->Unit)

private const val NOTICE_MILLIS=3_000L
private enum class Tab(val label:String,val icon:Int){TODAY("Today",R.drawable.ic_symbol_today),CHECK("Check",R.drawable.ic_symbol_inbox),MONTH("Month",R.drawable.ic_symbol_calendar)}

@Composable internal fun CoinbookApp(vm:ChitViewModel,phone:PhoneActions){
 val ui by vm.ui.collectAsStateWithLifecycle();val notice by vm.notice.collectAsStateWithLifecycle();val request by vm.reviewRequest.collectAsStateWithLifecycle()
 val processing by vm.engine.processing.collectAsStateWithLifecycle()
 var tab by rememberSaveable{mutableStateOf(Tab.TODAY)};var dayText by rememberSaveable{mutableStateOf("")}
 val today=LocalDate.now();val day=dayText.takeIf{it.isNotBlank()}?.let(LocalDate::parse)?.takeIf{it<=today}?:today
 var page by rememberSaveable{mutableStateOf("")};var focus by rememberSaveable{mutableStateOf<String?>(null)}
 // 0 is a new entry. Sheets hold IDs, so they always show the current row.
 var editing by rememberSaveable{mutableStateOf<Long?>(null)};var splitting by rememberSaveable{mutableStateOf<Long?>(null)};var splitCategory by rememberSaveable{mutableStateOf<String?>(null)}
 var adding by rememberSaveable{mutableStateOf<String?>(null)}
 val access=LocalAccessibilityManager.current;val snack=remember{SnackbarHostState()};val states=rememberSaveableStateHolder()
 val showDay:(LocalDate)->Unit={dayText=if(it==today)"" else it.toString();tab=Tab.TODAY}

 LaunchedEffect(page){vm.setDraftPageActive(page=="add")}
 LaunchedEffect(notice){notice?.let{n->
  // Three seconds, or longer when an accessibility setting asks for more time.
  val stay=access?.calculateRecommendedTimeoutMillis(NOTICE_MILLIS,containsText=true,containsControls=n.undo!=null)?:NOTICE_MILLIS
  val result=withTimeoutOrNull(stay){snack.showSnackbar(n.text,if(n.undo!=null)"Undo" else null,duration=SnackbarDuration.Indefinite)}
  if(result==SnackbarResult.ActionPerformed)n.undo?.let(vm::undo)
  if(vm.notice.value===n)vm.notice.value=null
 }}
 LaunchedEffect(request,ui.unread){if(request!=null&&ui.unread.any{it.id==request}){page="";editing=null;splitting=null;focus=request;tab=Tab.CHECK;vm.consumeReviewRequest()}}
 LaunchedEffect(request,ui.entries){ui.entries.firstOrNull{it.sourceId==request&&request!=null}?.let{e->
  page="";editing=null;splitting=null
  if(e.status=="review"){focus=e.sourceId;tab=Tab.CHECK}else if(e.status=="excluded")editing=e.id else{runCatching{LocalDate.parse(e.date)}.getOrNull()?.takeIf{it<=today}?.let(showDay);vm.say("${inr(e.amount)} is already counted")}
  vm.consumeReviewRequest()
 }}

 PaperTheme(ui.theme,ui.accent,ui.categoryLabels,ui.categoryIcons){
  val p=LocalPaper.current
  BackHandler(page.isEmpty()&&(tab!=Tab.TODAY||day!=today)){if(tab!=Tab.TODAY)tab=Tab.TODAY else dayText=""}
  Box(Modifier.fillMaxSize().background(p.sheet)){
   Column(Modifier.fillMaxSize()){
    Box(Modifier.weight(1f)){AnimatedContent(tab,transitionSpec={fadeIn(tween(160)) togetherWith fadeOut(tween(90)) using null},label="Tabs"){shown->states.SaveableStateProvider(shown.name){
     if(!ui.loaded)Box(Modifier.fillMaxSize()){Board("")}
     else when(shown){
      Tab.TODAY->TodayScreen(ui,day,reading=readingLine(ui,processing),onDay=showDay,onEntry={if(it.status=="review"){focus=it.sourceId;tab=Tab.CHECK}else editing=it.id},onCheck={focus=null;tab=Tab.CHECK},onSettings={page="settings"},onMessages={page="messages"})
      Tab.CHECK->CheckScreen(ui,vm,focus,onToday={showDay(today)},onSplit={e,c->splitCategory=c;splitting=e.id},onAdd={adding=it})
      Tab.MONTH->MonthScreen(ui,onEntry={if(it.status=="review"){focus=it.sourceId;tab=Tab.CHECK}else editing=it.id},onCheck={focus=null;tab=Tab.CHECK})
     }
    }}}
    Column(Modifier.background(p.tint)){
     HorizontalDivider(thickness=1.dp,color=p.line)
     if(tab!=Tab.CHECK)Composer(if(tab==Tab.MONTH)"Ask about your spending" else "What did you spend?",if(tab==Tab.MONTH)R.drawable.ic_symbol_spark else R.drawable.ic_symbol_add){vm.cancelDraft();page="add"}
     Tabs(tab,ui.toCheck){focus=null;tab=it}
    }
   }
   // The deeper page is always on top and the other stays solid under it, so the tabs never show through between two pages.
   AnimatedContent(page,transitionSpec={
    val rise=tween<androidx.compose.ui.unit.IntOffset>(240);val deeper=pageDepth(targetState)>=pageDepth(initialState)
    if(deeper)ContentTransform(fadeIn(tween(160))+slideInVertically(rise){it/24},ExitTransition.KeepUntilTransitionsFinished,pageDepth(targetState)+.5f,null)
    else ContentTransform(EnterTransition.None,fadeOut(tween(140)),pageDepth(targetState).toFloat(),null)
   },label="Pages"){shown->when(shown){
    ""->Unit
    "add"->AddPage(ui,vm,onClose={vm.cancelDraft();page=""},onByHand={vm.cancelDraft();page="";editing=0L},onSaved={rows->page="";rows.firstOrNull()?.let{r->LocalDate.parse(r.date).let{showDay(if(it>today)today else it)}}},onEntry={editing=it.id})
    else->SettingsPages(shown,ui,vm,phone,onOpen={page=it},onClose={page=if(shown=="settings")"" else "settings"},onEntry={editing=it.id})
   }}
   // Just above whatever is at the bottom: a page's button, the tabs alone in Check, or the add button and tabs.
   val clear=when{page.isNotEmpty()->72.dp;tab==Tab.CHECK->84.dp;else->152.dp}
   SnackbarHost(snack,Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(bottom=clear)){data->
    Snackbar(data,Modifier.padding(horizontal=12.dp),shape=RoundedCornerShape(12.dp),containerColor=p.snack,contentColor=p.onSnack,actionColor=p.snackAction)
   }
  }
  adding?.let{id->val message=ui.unread.firstOrNull{it.id==id}
   if(message==null)LaunchedEffect(id){adding=null}else key(id){EntrySheet(remember(id){unreadEntry(message).copy(id=0,status="posted")},ui,vm,onDismiss={adding=null},onSplit={},onOpen={editing=it.id})}}
  editing?.let{id->val entry=if(id==0L)remember(day){Entry(amount=0,title="",date=day.toString())}else ui.entries.firstOrNull{it.id==id}
   if(entry==null){if(ui.loaded)LaunchedEffect(id){editing=null}}else key(id){EntrySheet(entry,ui,vm,onDismiss={editing=null},onSplit={editing=null;splitCategory=null;splitting=it.id},onOpen={editing=it.id})}}
  splitting?.let{id->val entry=ui.entries.firstOrNull{it.id==id}
   if(entry==null){if(ui.loaded)LaunchedEffect(id){splitting=null}}else key(id){SplitSheet(entry,ui,vm,firstCategory=splitCategory,onDismiss={splitting=null})}}
 }
}

/** The tabs, then a page over them, then a page opened from Settings. */
private fun pageDepth(page:String)=when(page){""->0;"add","settings"->1;else->2}

private fun readingLine(ui:UiState,processing:Boolean):String?=when{
 processing&&ui.pending>0->"Reading ${ui.pending} bank ${if(ui.pending==1)"message" else "messages"}"
 ui.pending>0&&ui.paused->"Reading is paused, ${ui.pending} waiting"
 ui.pending>0->"${ui.pending} bank ${if(ui.pending==1)"message" else "messages"} waiting to be read"
 else->null
}

@Composable private fun Composer(text:String,@DrawableRes icon:Int,onClick:()->Unit){val p=LocalPaper.current
 // Looks like the empty field it opens, and shares one panel with the tabs instead of floating over the page.
 Surface(onClick=onClick,modifier=Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,top=12.dp).heightIn(min=56.dp).semantics{role=Role.Button},shape=RoundedCornerShape(28.dp),color=p.sheet,contentColor=p.quiet,border=BorderStroke(1.dp,p.line)){
  Row(Modifier.padding(start=20.dp,end=8.dp,top=8.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
   Text(text,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight(400))
   Box(Modifier.size(40.dp).clip(CircleShape).background(p.accent),contentAlignment=Alignment.Center){Symbol(icon,tint=p.onAccent)}
  }
 }
}
@Composable private fun Tabs(selected:Tab,waiting:Int,onSelect:(Tab)->Unit){val p=LocalPaper.current
 Row(Modifier.fillMaxWidth().background(p.tint).navigationBarsPadding().padding(8.dp)){Tab.entries.forEach{t->val on=t==selected;val n=if(t==Tab.CHECK)waiting else 0
  Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).selectable(on,role=Role.Tab){onSelect(t)}.semantics(mergeDescendants=true){if(n>0)contentDescription="Check, $n waiting"}.heightIn(min=60.dp).padding(top=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
   Box{
    Box(Modifier.size(60.dp,32.dp).clip(RoundedCornerShape(16.dp)).background(if(on)p.accent else p.tint),contentAlignment=Alignment.Center){Symbol(t.icon,tint=if(on)p.onAccent else p.quiet)}
    if(n>0)Box(Modifier.align(Alignment.TopStart).offset(x=34.dp,y=(-3).dp)){CountBadge(n)}
   }
   Text(t.label,Modifier.padding(top=2.dp),color=if(on)p.ink else p.quiet,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight(if(on)600 else 400))
  }
 }}
}
