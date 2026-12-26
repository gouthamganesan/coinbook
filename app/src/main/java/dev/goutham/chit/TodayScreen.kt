package dev.goutham.chit

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.flow.drop

@Composable internal fun TodayScreen(ui:UiState,day:LocalDate,reading:String?,onDay:(LocalDate)->Unit,onEntry:(Entry)->Unit,onCheck:()->Unit,onSettings:()->Unit,onMessages:()->Unit){
 val today=LocalDate.now();val start=day.minusDays(day.dayOfWeek.value-1L);val nextWeek=start.plusDays(7)
 // Large text leaves no room for a long month name between three buttons, so it is shortened, not broken.
 val month=if(LocalDensity.current.fontScale>1.4f)"d MMM" else "d MMMM"
 // On its side, a phone has no height to spare for the week strip; swiping still changes the day.
 val short=LocalConfiguration.current.screenHeightDp<480
 val pager=rememberPagerState(pageOf(day)){pageOf(today)+1}
 // The last page both sides agree on, so a swipe is never answered with a scroll of its own.
 var agreed by remember{mutableIntStateOf(pager.currentPage)};var settled by remember{mutableStateOf(false)}
 LaunchedEffect(day){val to=pageOf(day);if(to!=agreed){agreed=to;if(settled)pager.animateScrollToPage(to)else pager.scrollToPage(to)};settled=true}
 val report by rememberUpdatedState(onDay)
 LaunchedEffect(pager){snapshotFlow{pager.targetPage}.drop(1).collect{if(it!=agreed){agreed=it;report(dayOf(it))}}}
 Column(Modifier.fillMaxSize()){
  Board(datePattern(day,if(day.year==today.year)month else "$month yyyy"),
   leading={SymbolButton(R.drawable.ic_symbol_previous,"Previous week"){onDay(start.minusDays(1))}},
   actions={SymbolButton(R.drawable.ic_symbol_chevron,"Next week",enabled=nextWeek<=today){onDay(nextWeek)};SymbolButton(R.drawable.ic_symbol_settings,"Settings",onClick=onSettings)}){if(!short)WeekStrip({pager.currentPage+pager.currentPageOffsetFraction},today,onDay)}
  // Days are pages: the next one follows the finger, then settles or springs back.
  HorizontalPager(pager,Modifier.weight(1f).fillMaxWidth()){DayPage(ui,dayOf(it),today,reading,onDay,onEntry,onCheck,onMessages)}
 }
}

/** One page for every day up to today. */
private val FirstDay=LocalDate.of(2000,1,1)
internal fun pageOf(day:LocalDate)=ChronoUnit.DAYS.between(FirstDay,day).toInt().coerceAtLeast(0)
internal fun dayOf(page:Int):LocalDate=FirstDay.plusDays(page.toLong())
private fun mondayOf(page:Int)=page-(dayOf(page).dayOfWeek.value-1)

@Composable private fun DayPage(ui:UiState,day:LocalDate,today:LocalDate,reading:String?,onDay:(LocalDate)->Unit,onEntry:(Entry)->Unit,onCheck:()->Unit,onMessages:()->Unit){
 val now=day==today
 val rows=remember(ui.entries,day){val key=day.toString();sortEntriesByChronology(ui.entries.filter{it.date==key&&it.status!="excluded"})}
 val list=rememberSaveable(day.toString(),saver=LazyListState.Saver){LazyListState()}
 LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(start=EdgePadding,end=EdgePadding,top=20.dp,bottom=24.dp)){
  item(key="head"){if(now)TodayHead(ui,today)else DayHead(rows,day){onDay(today)}}
  if(now)item(key="check"){CheckCall(ui,onCheck)}
  if(reading!=null)item(key="reading"){StatusRow(reading,R.drawable.ic_symbol_messages,Modifier.padding(top=8.dp),onMessages)}
  item(key="title"){SectionTitle(if(now)"Payments" else "That day")}
  if(rows.isEmpty())item(key="empty"){EmptyNote(R.drawable.art_day,if(now)"Nothing yet. Type your first one below." else "Nothing recorded.")}
  else items(rows,key={it.id}){e->EntryRow(e,divider=e!==rows.last()){onEntry(e)}}
 }
}

/** [position] is the pager's, in days. The white tab moves with the finger, and the whole week does between a Sunday and a Monday. */
@Composable private fun WeekStrip(position:()->Float,today:LocalDate,onDay:(LocalDate)->Unit){
 val at by remember{derivedStateOf{floor(position()+.001f).toInt()}}
 val next by remember{derivedStateOf{if(position()-at>.001f&&mondayOf(at+1)!=mondayOf(at))mondayOf(at+1)else null}}
 val shift={if(next==null)0f else position()-at}
 Box{
  Week(mondayOf(at),position,today,onDay,Modifier.graphicsLayer{translationX=-shift()*size.width})
  next?.let{Week(it,position,today,onDay,Modifier.graphicsLayer{translationX=(1-shift())*size.width})}
 }
}
@Composable private fun Week(monday:Int,position:()->Float,today:LocalDate,onDay:(LocalDate)->Unit,modifier:Modifier){
 val p=LocalPaper.current
 // Reaches 8dp into the board's side padding on both sides, so each day is at least 48dp wide.
 CapTextScale{Row(modifier.layout{m,c->val extra=16.dp.roundToPx();val placed=m.measure(c.offset(horizontal=extra));layout(placed.width-extra,placed.height){placed.place(-extra/2,0)}}.fillMaxWidth()
  .drawBehind{val w=size.width/7;val r=12.dp.toPx();drawPath(Path().apply{addRoundRect(RoundRect(Rect(Offset((position()-monday).coerceIn(0f,6f)*w,0f),Size(w,size.height)),topLeft=CornerRadius(r),topRight=CornerRadius(r)))},p.sheet)}){
  repeat(7){i->key(monday+i){val d=dayOf(monday+i);val open=d<=today
   val near by remember{derivedStateOf{(1-abs(position()-(monday+i))).coerceIn(0f,1f)}};val on=near>.5f
   Column(Modifier.weight(1f).clip(RoundedCornerShape(topStart=12.dp,topEnd=12.dp))
    .selectable(on,enabled=open,role=Role.Tab){onDay(d)}.semantics{contentDescription=datePattern(d,"EEEE, d MMMM")+if(d==today)", today" else ""}
    .heightIn(min=68.dp).alpha(if(open)1f else .45f).padding(top=8.dp,bottom=10.dp),horizontalAlignment=Alignment.CenterHorizontally){
    Text(datePattern(d,"EEE"),Modifier.clearAndSetSemantics{},color=lerp(p.onBoardQuiet,p.quiet,near),style=MaterialTheme.typography.bodySmall,maxLines=1,softWrap=false)
    Text("${d.dayOfMonth}",Modifier.clearAndSetSemantics{},color=lerp(p.onBoard,p.ink,near),style=NumeralStyle.copy(fontSize=26.sp,lineHeight=30.sp,fontWeight=FontWeight(if(on)800 else 600)),maxLines=1,softWrap=false)
   }
  }}
 }}
}

@Composable private fun TodayHead(ui:UiState,today:LocalDate){
 val p=LocalPaper.current;val h=remember(ui.entries,ui.budget,today){dayHeadline(dayMoney(ui.entries,ui.budget,today),datePattern(today,"MMMM"))}
 Headline(h.amount,h.label,p.accent){Text(h.more,Modifier.padding(top=2.dp),color=if(h.over)p.red else p.quiet,style=MaterialTheme.typography.bodyMedium)}
}
@Composable private fun DayHead(rows:List<Entry>,day:LocalDate,onToday:()->Unit){
 val spent=remember(rows){rows.filter{it.status=="posted"&&it.direction=="out"}.sumOf{it.amount}}
 Column{
  Headline(wholeInr(spent),"spent on ${datePattern(day,"EEEE")}",LocalPaper.current.accent)
  QuietButton("Back to today",Modifier.offset(x=(-12).dp),onClick=onToday)
 }
}
@Composable private fun Headline(amount:String,label:String,color:Color,more:@Composable ()->Unit={})=Column(Modifier.fillMaxWidth().semantics(mergeDescendants=true){}){
 BigAmount(amount,color=color,size=if(amount.length>7)80.dp else 104.dp)
 Text(label,Modifier.padding(top=4.dp),style=MaterialTheme.typography.titleMedium)
 more()
}

@Composable private fun CheckCall(ui:UiState,onCheck:()->Unit){
 val p=LocalPaper.current;val waiting=remember(ui.entries){ui.entries.filter{it.status=="review"}};if(ui.toCheck==0)return
 val out=remember(waiting){waiting.filter{it.direction=="out"}.sumOf{it.amount}}
 Surface(onClick=onCheck,modifier=Modifier.padding(top=20.dp).fillMaxWidth().semantics{role=Role.Button},shape=RoundedCornerShape(14.dp),color=p.tint,contentColor=p.ink){
  Row(Modifier.heightIn(min=56.dp).padding(start=16.dp,end=12.dp,top=10.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
   Column(Modifier.weight(1f)){
    Text("${ui.toCheck} to check",style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight(600))
    Text(if(out>0)"${wholeInr(out)} not counted yet" else "Not counted yet",color=p.quiet,style=MaterialTheme.typography.bodySmall)
   }
   Symbol(R.drawable.ic_symbol_chevron)
  }
 }
}

/** A quiet line that leads somewhere, for news that does not need acting on now. */
@Composable internal fun StatusRow(text:String,@DrawableRes icon:Int,modifier:Modifier=Modifier,onClick:()->Unit){
 val p=LocalPaper.current
 Row(modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onClick).heightIn(min=48.dp).padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
  Symbol(icon,Modifier.size(20.dp),tint=p.quiet)
  Text(text,Modifier.weight(1f),color=p.quiet,style=MaterialTheme.typography.bodyMedium)
  Symbol(R.drawable.ic_symbol_chevron,Modifier.size(20.dp),tint=p.quiet)
 }
}

/** Seven columns cannot hold doubled text on a narrow phone, so calendars stop growing at 130%. */
@Composable internal fun CapTextScale(max:Float=1.3f,content:@Composable ()->Unit){
 val d=LocalDensity.current
 if(d.fontScale<=max)content()else CompositionLocalProvider(LocalDensity provides Density(d.density,max),content=content)
}
