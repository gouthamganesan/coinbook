package dev.goutham.chit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

@Composable internal fun MonthScreen(ui:UiState,onEntry:(Entry)->Unit,onCheck:()->Unit){
 val p=LocalPaper.current;val today=LocalDate.now();val current=YearMonth.from(today)
 // Blank means "this month", so the page moves on by itself when the month turns.
 var chosen by rememberSaveable{mutableStateOf("")};val month=chosen.takeIf{it.isNotBlank()}?.let(YearMonth::parse)?.takeIf{it<current}?:current
 var grouping by rememberSaveable{mutableStateOf("cat")};var open by rememberSaveable(month.toString(),grouping){mutableStateOf<String?>(null)}
 var picked by rememberSaveable(month.toString()){mutableStateOf("")};val day=picked.takeIf{it.isNotBlank()}?.let(LocalDate::parse)
 val rows=remember(ui.entries,picked){if(picked.isBlank())emptyList() else sortEntriesByChronology(ui.entries.filter{it.date==picked&&it.status!="excluded"})}
 val show:(YearMonth)->Unit={chosen=if(it>=current)"" else it.toString()}
 val oldest=remember(ui.entries){ui.entries.mapNotNull{e->runCatching{YearMonth.from(LocalDate.parse(e.date))}.getOrNull()}.minOrNull()}?:current
 val m=remember(ui.entries,ui.categoryLabels,month,today){monthMoney(ui.entries,ui.categoryLabels,month,today)}
 val groups=(if(grouping=="cat")m.categories else m.payees).take(10);val top=groups.firstOrNull()?.amount?.coerceAtLeast(1)?:1
 val list=rememberSaveable(month.toString(),saver=LazyListState.Saver){LazyListState()};val side=Modifier.padding(horizontal=EdgePadding)
 // Brings the calendar to the top, so the day's entries have room under it and the next day is still in reach.
 LaunchedEffect(picked){if(picked.isNotBlank()&&list.firstVisibleItemIndex==0)list.animateScrollToItem(1)}
 Column(Modifier.fillMaxSize()){
  Board(datePattern(month.atDay(1),"MMMM yyyy"),
   leading={SymbolButton(R.drawable.ic_symbol_previous,"Previous month",enabled=month>oldest){show(month.minusMonths(1))}},
   actions={SymbolButton(R.drawable.ic_symbol_chevron,"Next month",enabled=month<current){show(month.plusMonths(1))}})
  LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,contentPadding=PaddingValues(bottom=24.dp)){
   // The amount scrolls away under the month name, which leaves room for the calendar on short screens.
   item(key="total"){Column(Modifier.fillMaxWidth().background(p.board).then(side).padding(bottom=20.dp).semantics(mergeDescendants=true){}){
    BigAmount(wholeInr(m.spent),color=p.onBoard,size=if(wholeInr(m.spent).length>7)80.dp else 88.dp)
    Text("spent"+if(m.received>0)", ${wholeInr(m.received)} received" else "",Modifier.padding(top=4.dp),color=p.onBoard,style=MaterialTheme.typography.titleMedium)
   }}
   item(key="calendar"){Calendar(m,today,day){picked=if(it==day)"" else it.toString()}}
   if(day!=null){
    item(key="day"){DayTitle(day,m.perDay[day]?:0L,side){picked=""}}
    if(rows.isEmpty())item(key="day:none"){Text("Nothing recorded.",side.padding(bottom=12.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)}
    else items(rows,key={"day:${it.id}"}){e->Box(side){EntryRow(e,divider=e!==rows.last()){onEntry(e)}}}
   }
   item(key="compare"){Text(buildAnnotatedString{comparison(m,month==current)?.let{withStyle(SpanStyle(color=p.ink,fontWeight=FontWeight(600))){append(it)};append(" ")};append("Stronger shade means more spent.")},side.padding(top=12.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)}
   if(m.waiting>0)item(key="waiting"){StatusRow(if(m.waiting==1)"1 in this month isn’t counted yet" else "${m.waiting} in this month aren’t counted yet",R.drawable.ic_symbol_inbox,side.padding(top=8.dp),onCheck)}
   if(groups.isEmpty())item(key="empty"){EmptyNote(R.drawable.art_month,"Nothing spent this month.",side)}
   else{
    item(key="by"){Choice(listOf("cat" to "Categories","who" to "Payees"),grouping,side.padding(top=24.dp,bottom=8.dp)){grouping=it}}
    groups.forEach{g->val on=open==g.key
     item(key="group:${g.key}"){GroupBar(g,g.amount.toFloat()/top,on,side){open=if(on)null else g.key}}
     if(on)items(g.entries,key={"entry:${it.id}"}){e->Box(side.padding(start=16.dp)){EntryRow(e,showDate=true,divider=e!==g.entries.last()){onEntry(e)}}}
    }
   }
  }
 }
}

private fun comparison(m:MonthMoney,current:Boolean):String?{
 val before=m.previousSpent?:return null;val difference=wholeInr(abs(m.comparedSpent-before))
 val point=(if(current)"by this point in " else "in ")+datePattern(m.month.minusMonths(1).atDay(1),"MMMM")
 return if(difference==wholeInr(0))"The same as $point." else "$difference ${if(m.comparedSpent<before)"less" else "more"} than $point."
}

@Composable private fun DayTitle(day:LocalDate,spent:Long,modifier:Modifier,onClose:()->Unit){
 Row(modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.CenterVertically){
  Column(Modifier.weight(1f).semantics(mergeDescendants=true){heading();liveRegion=LiveRegionMode.Polite}){
   Text(datePattern(day,"EEEE, d MMMM"),style=MaterialTheme.typography.titleMedium)
   Text("${wholeInr(spent)} spent",color=LocalPaper.current.quiet,style=MaterialTheme.typography.bodyMedium)
  }
  Box(Modifier.offset(x=12.dp)){SymbolButton(R.drawable.ic_symbol_close,"Close this day",onClick=onClose)}
 }
}

/** The calendar is the chart: each day is shaded against the month's highest day. */
@Composable private fun Calendar(m:MonthMoney,today:LocalDate,picked:LocalDate?,onDay:(LocalDate)->Unit){
 val p=LocalPaper.current;val first=m.month.atDay(1);val blanks=first.dayOfWeek.value-1;val days=m.month.lengthOfMonth();val most=m.perDay.values.maxOrNull()?.coerceAtLeast(1)?:1
 // 12dp sides give seven 48dp columns on a 360dp phone.
 CapTextScale{Column(Modifier.fillMaxWidth().padding(horizontal=12.dp).padding(top=20.dp)){
  Row(Modifier.fillMaxWidth().clearAndSetSemantics{}){repeat(7){i->Text(datePattern(first.plusDays((i-blanks).toLong()),"EEE"),Modifier.weight(1f).padding(bottom=4.dp),color=p.quiet,style=MaterialTheme.typography.bodySmall,textAlign=TextAlign.Center,maxLines=1,softWrap=false)}}
  repeat((blanks+days+6)/7){week->Row(Modifier.fillMaxWidth()){repeat(7){i->val n=week*7+i-blanks+1
   if(n !in 1..days)Spacer(Modifier.weight(1f))
   else{
    val day=m.month.atDay(n);val spent=m.perDay[day]?:0L;val past=day<=today;val now=day==today;val on=day==picked
    val shade=when{!past->Color.Transparent to p.quiet;spent<=0->p.tint to p.ink;else->p.heat[((spent*3+most-1)/most).toInt().coerceIn(1,3)-1]}
    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled=past,role=Role.Button){onDay(day)}
     .semantics{contentDescription=datePattern(day,"d MMMM")+(if(past)", ${wholeInr(spent)} spent" else "")+if(now)", today" else "";selected=on}
     .then(if(on)Modifier.border(2.dp,p.ink,RoundedCornerShape(12.dp))else Modifier).padding(if(on)4.dp else 2.dp).clip(RoundedCornerShape(if(on)8.dp else 10.dp)).background(shade.first),contentAlignment=Alignment.Center){
     Text("$n",Modifier.clearAndSetSemantics{},color=shade.second,style=NumeralStyle.copy(fontSize=18.sp,fontWeight=FontWeight(600)),maxLines=1,softWrap=false)
     // A dot marks today; the ring marks the day being shown.
     if(now)Box(Modifier.align(Alignment.BottomCenter).padding(bottom=4.dp).size(5.dp).background(shade.second,CircleShape))
    }
   }
  }}}
 }}
}

@Composable private fun GroupBar(g:MonthGroup,share:Float,open:Boolean,modifier:Modifier,onClick:()->Unit){
 val p=LocalPaper.current
 Column(Modifier.fillMaxWidth().clickable(onClickLabel=if(open)"Hide payments" else "Show payments",role=Role.Button,onClick=onClick).semantics{stateDescription=if(open)"Expanded" else "Collapsed"}.then(modifier).heightIn(min=56.dp).padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
  Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
   Text(g.label,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
   Text(wholeInr(g.amount),style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight(600))
  }
  Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(p.tint)){Box(Modifier.fillMaxWidth(share.coerceIn(0f,1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(p.accent))}
 }
}
