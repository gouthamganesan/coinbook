package dev.goutham.chit

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlin.math.abs

@Composable internal fun TodayScreen(ui:UiState,day:LocalDate,reading:String?,onDay:(LocalDate)->Unit,onEntry:(Entry)->Unit,onCheck:()->Unit,onSettings:()->Unit,onMessages:()->Unit){
 val today=LocalDate.now();val start=day.minusDays(day.dayOfWeek.value-1L);val nextWeek=start.plusDays(7)
 // Large text leaves no room for a long month name between three buttons, so it is shortened, not broken.
 val month=if(LocalDensity.current.fontScale>1.4f)"d MMM" else "d MMMM"
 // On its side, a phone has no height to spare for the week strip; swiping still changes the day.
 val short=LocalConfiguration.current.screenHeightDp<480
 Column(Modifier.fillMaxSize()){
  Board(datePattern(day,if(day.year==today.year)month else "$month yyyy"),
   leading={SymbolButton(R.drawable.ic_symbol_previous,"Previous week"){onDay(start.minusDays(1))}},
   actions={SymbolButton(R.drawable.ic_symbol_chevron,"Next week",enabled=nextWeek<=today){onDay(nextWeek)};SymbolButton(R.drawable.ic_symbol_settings,"Settings",onClick=onSettings)}){if(!short)AnimatedContent(start,transitionSpec={slideTo(targetState>initialState)},label="Week"){WeekStrip(it,day,today,onDay)}}
  // The swipe sits outside the moving page, so a second swipe works before the first has settled.
  AnimatedContent(day,Modifier.weight(1f).fillMaxWidth().clipToBounds().swipeDays(day,today,onDay),transitionSpec={slideTo(targetState>initialState)},label="Day"){DayPage(ui,it,today,reading,onDay,onEntry,onCheck,onMessages)}
 }
}

/** Days sit side by side in time: a later one comes in from the right, an earlier one from the left. */
private fun slideTo(later:Boolean):ContentTransform{
 val move=tween<IntOffset>(280,easing=FastOutSlowInEasing);val side=if(later)1 else -1
 return ContentTransform(slideInHorizontally(move){it*side},slideOutHorizontally(move){-it*side},sizeTransform=null)
}

@Composable private fun DayPage(ui:UiState,day:LocalDate,today:LocalDate,reading:String?,onDay:(LocalDate)->Unit,onEntry:(Entry)->Unit,onCheck:()->Unit,onMessages:()->Unit){
 val now=day==today
 val rows=remember(ui.entries,day){val key=day.toString();sortEntriesByChronology(ui.entries.filter{it.date==key&&it.status!="excluded"})}
 val list=rememberSaveable(day.toString(),saver=LazyListState.Saver){LazyListState()}
 LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(start=EdgePadding,end=EdgePadding,top=20.dp,bottom=24.dp)){
  item(key="head"){if(now)TodayHead(ui,today)else DayHead(rows,day){onDay(today)}}
  if(now)item(key="check"){CheckCall(ui.entries,onCheck)}
  if(reading!=null)item(key="reading"){StatusRow(reading,R.drawable.ic_symbol_messages,Modifier.padding(top=8.dp),onMessages)}
  item(key="title"){SectionTitle(if(now)"Spent today" else "That day")}
  if(rows.isEmpty())item(key="empty"){EmptyNote(R.drawable.art_day,if(now)"Nothing yet. Type your first one below." else "Nothing recorded.")}
  else items(rows,key={it.id}){e->EntryRow(e,divider=e!==rows.last()){onEntry(e)}}
 }
}

/** A sideways swipe turns one day, like a page. Vertical drags still scroll the list. */
@Composable private fun Modifier.swipeDays(day:LocalDate,today:LocalDate,onDay:(LocalDate)->Unit):Modifier{
 val turn by rememberUpdatedState{back:Boolean->val to=if(back)day.minusDays(1)else day.plusDays(1);if(to<=today)onDay(to)}
 return pointerInput(Unit){
  var moved=0f
  detectHorizontalDragGestures(onDragStart={moved=0f},onDragCancel={moved=0f},onDragEnd={if(abs(moved)>56.dp.toPx())turn(moved>0)}){change,by->change.consume();moved+=by}
 }
}

@Composable private fun WeekStrip(start:LocalDate,day:LocalDate,today:LocalDate,onDay:(LocalDate)->Unit){
 val p=LocalPaper.current
 // Reaches 8dp into the board's side padding on both sides, so each day is at least 48dp wide.
 CapTextScale{Row(Modifier.layout{m,c->val extra=16.dp.roundToPx();val placed=m.measure(c.offset(horizontal=extra));layout(placed.width-extra,placed.height){placed.place(-extra/2,0)}}.fillMaxWidth()){
  repeat(7){i->val d=start.plusDays(i.toLong());val on=d==day;val open=d<=today
   Column(Modifier.weight(1f).clip(RoundedCornerShape(topStart=12.dp,topEnd=12.dp)).background(if(on)p.sheet else Color.Transparent)
    .selectable(on,enabled=open,role=Role.Tab){onDay(d)}.semantics{contentDescription=datePattern(d,"EEEE, d MMMM")+if(d==today)", today" else ""}
    .heightIn(min=68.dp).alpha(if(open)1f else .45f).padding(top=8.dp,bottom=10.dp),horizontalAlignment=Alignment.CenterHorizontally){
    Text(datePattern(d,"EEE"),Modifier.clearAndSetSemantics{},color=if(on)p.quiet else p.onBoardQuiet,style=MaterialTheme.typography.bodySmall,maxLines=1,softWrap=false)
    Text("${d.dayOfMonth}",Modifier.clearAndSetSemantics{},color=if(on)p.ink else p.onBoard,style=NumeralStyle.copy(fontSize=26.sp,lineHeight=30.sp,fontWeight=FontWeight(if(on)800 else 600)),maxLines=1,softWrap=false)
   }
  }
 }}
}

@Composable private fun TodayHead(ui:UiState,today:LocalDate){
 val p=LocalPaper.current;val h=remember(ui.entries,ui.budget,today){dayHeadline(dayMoney(ui.entries,ui.budget,today),datePattern(today,"MMMM"))}
 Headline(h.amount,h.label,if(h.over)p.red else p.accent){Text(h.more,Modifier.padding(top=2.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)}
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

@Composable private fun CheckCall(entries:List<Entry>,onCheck:()->Unit){
 val p=LocalPaper.current;val waiting=remember(entries){entries.filter{it.status=="review"}};if(waiting.isEmpty())return
 val out=remember(waiting){waiting.filter{it.direction=="out"}.sumOf{it.amount}}
 Surface(onClick=onCheck,modifier=Modifier.padding(top=20.dp).fillMaxWidth().semantics{role=Role.Button},shape=RoundedCornerShape(14.dp),color=p.tint,contentColor=p.ink){
  Row(Modifier.heightIn(min=56.dp).padding(start=16.dp,end=12.dp,top=10.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
   Column(Modifier.weight(1f)){
    Text("${waiting.size} to check",style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight(600))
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
