package dev.goutham.chit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private fun rangeLabel(range:InsightRange):String=if(range.start==range.end)range.start.format(DateTimeFormatter.ofPattern("d MMM yyyy")) else "${range.start.format(DateTimeFormatter.ofPattern("d MMM"))} – ${range.end.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun InsightsScreen(ui:UiState,modifier:Modifier=Modifier,bottomContentPadding:androidx.compose.ui.unit.Dp=0.dp,onEntryClick:(Entry)->Unit={}) {
 var periodName by rememberSaveable{mutableStateOf(InsightPeriod.MONTH.name)}
 var anchorText by rememberSaveable{mutableStateOf(LocalDate.now().toString())}
 var picker by rememberSaveable{mutableStateOf(false)}
 var selectedCategory by rememberSaveable{mutableStateOf<String?>(null)}
 val period=InsightPeriod.valueOf(periodName);val anchor=LocalDate.parse(anchorText);val today=LocalDate.now()
 val data=remember(ui.entries,ui.categoryLabels,period,anchor,today){spendingInsights(ui.entries,ui.categoryLabels,period,anchor,today)}
 var selectedBucket by remember(data.range,period){mutableIntStateOf(data.trend.indices.maxByOrNull{data.trend[it].amount}?:0)}
 val color=MaterialTheme.colorScheme
 LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(start=20.dp,end=20.dp,top=16.dp,bottom=16.dp+bottomContentPadding),verticalArrangement=Arrangement.spacedBy(24.dp)) {
  item { Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
   SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){InsightPeriod.entries.forEachIndexed{i,p->SegmentedButton(selected=period==p,onClick={periodName=p.name;selectedCategory=null},shape=SegmentedButtonDefaults.itemShape(i,4)){Text(p.label)}}}
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
    IconButton(onClick={anchorText=shiftInsightAnchor(period,anchor,-1).toString();selectedCategory=null}){Icon(painterResource(R.drawable.ic_symbol_back),"Previous ${period.label.lowercase()}")}
    TextButton(onClick={picker=true},modifier=Modifier.weight(1f)){Icon(painterResource(R.drawable.ic_symbol_calendar),null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text(rangeLabel(insightRange(period,anchor)))}
    IconButton(onClick={anchorText=minOf(shiftInsightAnchor(period,anchor,1),today).toString();selectedCategory=null},enabled=insightRange(period,shiftInsightAnchor(period,anchor,1)).start<=today){Icon(painterResource(R.drawable.ic_symbol_chevron),"Next ${period.label.lowercase()}")}
   }
   if(!insightRange(period,anchor).contains(today))TextButton(onClick={anchorText=today.toString();selectedCategory=null}){Text("Back to this ${period.label.lowercase()}")}
  }}
  item { Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
   Text("Spending",style=MaterialTheme.typography.headlineSmall)
   Text(inr(data.expenses),style=MaterialTheme.typography.displayMedium)
   Text(if(data.range.end<insightRange(period,anchor).end)"Through ${data.range.end.format(DateTimeFormatter.ofPattern("d MMM"))}, including today" else rangeLabel(data.range),style=MaterialTheme.typography.bodyMedium,color=color.onSurfaceVariant)
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(24.dp)){
    Column(Modifier.weight(1f)){Text("Received",style=MaterialTheme.typography.labelLarge,color=color.onSurfaceVariant);Text(inr(data.income),style=MaterialTheme.typography.titleLarge)}
    Column(Modifier.weight(1f)){Text("Net flow",style=MaterialTheme.typography.labelLarge,color=color.onSurfaceVariant);Text((if(data.income-data.expenses>0)"+" else "")+inr(data.income-data.expenses),style=MaterialTheme.typography.titleLarge)}
   }
   Text("Confirmed entries only${if(data.pendingCount>0)" · ${data.pendingCount} awaiting review" else ""}",style=MaterialTheme.typography.bodySmall,color=color.onSurfaceVariant)
  }}
  if(data.entries.isEmpty())item { Surface(color=color.surfaceContainerLow,shape=RoundedCornerShape(24.dp)){Column(Modifier.fillMaxWidth().padding(24.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text("No confirmed entries here",style=MaterialTheme.typography.titleLarge);Text(if(data.pendingCount>0)"Review entries in your ledger to include them here, or choose another date." else "Choose another date, or tap + to add an expense.",color=color.onSurfaceVariant)}} }
  else {
   item { Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
    Text(if(period==InsightPeriod.YEAR)"Spending by month" else "Spending by day",style=MaterialTheme.typography.titleLarge)
    val highest=data.trend.maxOfOrNull{it.amount}?:0L
    val chartSummary=data.trend.joinToString("; "){"${it.start}: ${inr(it.amount)}"}
    Canvas(Modifier.fillMaxWidth().height(128.dp).pointerInput(data.trend){detectTapGestures{point->if(data.trend.isNotEmpty())selectedBucket=(point.x/size.width*data.trend.size).toInt().coerceIn(0,data.trend.lastIndex)}}.semantics{contentDescription="Expense chart. $chartSummary"}){
     val width=size.width/data.trend.size.coerceAtLeast(1)
     data.trend.forEachIndexed{i,b->val x=width*(i+.5f);val h=if(highest==0L)0f else (b.amount.toDouble()/highest*size.height*.92).toFloat();if(h>0)drawLine(if(i==selectedBucket)color.primary else color.secondary,Offset(x,size.height),Offset(x,size.height-h),strokeWidth=(width*.5f).coerceAtMost(28.dp.toPx()),cap=StrokeCap.Round)}
    }
    data.trend.getOrNull(selectedBucket)?.let{bucket->Text("${bucket.start.format(DateTimeFormatter.ofPattern(if(period==InsightPeriod.YEAR)"MMMM yyyy" else "EEE, d MMM"))} · ${inr(bucket.amount)}",style=MaterialTheme.typography.titleMedium)}
    if(data.trend.isNotEmpty())Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(data.trend.first().start.format(DateTimeFormatter.ofPattern(if(period==InsightPeriod.YEAR)"MMM" else "d MMM")),style=MaterialTheme.typography.bodySmall,color=color.onSurfaceVariant);Text(data.trend.last().start.format(DateTimeFormatter.ofPattern(if(period==InsightPeriod.YEAR)"MMM" else "d MMM")),style=MaterialTheme.typography.bodySmall,color=color.onSurfaceVariant)}
    val c=data.comparison
    if(c==null)Text("A like-for-like comparison appears after the first complete day. Today is still in progress.",style=MaterialTheme.typography.bodySmall,color=color.onSurfaceVariant)
    if(c!=null){Surface(color=color.secondaryContainer,shape=RoundedCornerShape(20.dp)){Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
     val percent=c.percentChange
     Text(when{c.previousExpense==0L->"${inr(c.currentExpense)} this period · ${inr(c.previousExpense)} previously";c.currentExpense==c.previousExpense->"Same spending as the previous period";else->"${String.format(Locale.getDefault(),"%.1f",abs(percent!!))}% ${if(percent>0)"more" else "less"} than the previous period"},style=MaterialTheme.typography.titleMedium)
     Text("${rangeLabel(c.current)} vs ${rangeLabel(c.previous)} · ${c.current.days} completed ${if(c.current.days==1L)"day" else "days"} each",style=MaterialTheme.typography.bodySmall)
     Text("Based on recorded entries; missing transactions can change this comparison.",style=MaterialTheme.typography.bodySmall)
    }}}
   }}
   item { Column(verticalArrangement=Arrangement.spacedBy(16.dp)){
    Text("By category",style=MaterialTheme.typography.titleLarge)
    if(data.categories.isEmpty())Text("No expenses in this period. Received money is shown above.",color=color.onSurfaceVariant)
    data.categories.forEach{s->Column(Modifier.fillMaxWidth().clickable{selectedCategory=if(selectedCategory==s.key)null else s.key}.padding(vertical=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){Text(s.label,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);Text(inr(s.amount),style=MaterialTheme.typography.titleMedium)}
     LinearProgressIndicator(progress={if(data.expenses==0L)0f else (s.amount.toDouble()/data.expenses).toFloat()},modifier=Modifier.fillMaxWidth().height(8.dp),color=color.primary,trackColor=color.primaryContainer)
     Text("${s.count} ${if(s.count==1)"expense" else "expenses"} · ${String.format(Locale.getDefault(),"%.0f",s.amount.toDouble()/data.expenses.coerceAtLeast(1)*100)}% of spending${if(selectedCategory==s.key)" · Selected" else ""}",style=MaterialTheme.typography.bodySmall,color=color.onSurfaceVariant)
    }}
   }}
   if(data.merchants.isNotEmpty())item { Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
    Text("Top payees",style=MaterialTheme.typography.titleLarge)
    data.merchants.take(5).forEach{s->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){Column(Modifier.weight(1f)){Text(s.label,style=MaterialTheme.typography.bodyLarge);Text("${s.count} ${if(s.count==1)"expense" else "expenses"}",style=MaterialTheme.typography.bodySmall,color=color.onSurfaceVariant)};Text(inr(s.amount),style=MaterialTheme.typography.titleMedium)}}
   }}
   item { Row(verticalAlignment=Alignment.CenterVertically){Text(selectedCategory?.let{"${ui.categoryLabels[it]?:"Category"} expenses"}?:"Entries",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));if(selectedCategory!=null)TextButton(onClick={selectedCategory=null}){Text("Show all")}} }
   val rows=data.entries.filter{selectedCategory==null||(it.category==selectedCategory&&it.direction=="out")}.sortedByDescending{it.date}
   items(rows){e->Row(Modifier.fillMaxWidth().clickable{onEntryClick(e)}.heightIn(min=64.dp).padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){Column(Modifier.weight(1f)){Text(e.title,style=MaterialTheme.typography.bodyLarge);Text("${LocalDate.parse(e.date).format(DateTimeFormatter.ofPattern("d MMM"))} · ${ui.categoryLabels[e.category]?:"Other"}",style=MaterialTheme.typography.bodySmall,color=color.onSurfaceVariant)};Text((if(e.direction=="in")"+" else "")+inr(e.amount),style=MaterialTheme.typography.titleMedium)}}

  }
 }
 if(picker){val state=rememberDatePickerState(initialSelectedDateMillis=anchor.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),selectableDates=object:SelectableDates{override fun isSelectableDate(utcTimeMillis:Long)=Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()<=today})
  DatePickerDialog(onDismissRequest={picker=false},confirmButton={TextButton(onClick={state.selectedDateMillis?.let{anchorText=Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString();selectedCategory=null};picker=false},enabled=state.selectedDateMillis!=null){Text("Show period")}},dismissButton={TextButton(onClick={picker=false}){Text("Cancel")}}){DatePicker(state=state)}
 }
}
