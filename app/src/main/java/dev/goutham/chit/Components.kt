package dev.goutham.chit

import androidx.annotation.DrawableRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val EdgePadding=16.dp

// Words and numbers ------------------------------------------------------------------------------
/** Headline amounts are whole rupees; lists keep the paise. */
internal fun wholeInr(paise:Long):String=inr(Math.round(paise/100.0)*100)
internal fun amountInput(paise:Long)=paise.toBigDecimal().movePointLeft(2).stripTrailingZeros().toPlainString()
internal fun datePattern(day:LocalDate,pattern:String):String=day.format(DateTimeFormatter.ofPattern(pattern,Locale.ENGLISH))
internal fun dayLabel(day:String,today:LocalDate=LocalDate.now()):String=runCatching{LocalDate.parse(day)}.getOrNull()?.let{when(it){today->"Today";today.minusDays(1)->"Yesterday";else->datePattern(it,if(it.year==today.year)"EEE, d MMM" else "d MMM yyyy")}}?:day
internal fun clockLabel(time:String):String?=runCatching{LocalTime.parse(time).format(DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH)).lowercase(Locale.ENGLISH)}.getOrNull()

@DrawableRes internal fun categoryIcon(id:String):Int=when(id){"coffee"->R.drawable.ic_symbol_coffee;"eat"->R.drawable.ic_symbol_eat;"groc"->R.drawable.ic_symbol_groc;"ride"->R.drawable.ic_symbol_ride;"fuel"->R.drawable.ic_symbol_fuel;"park"->R.drawable.ic_symbol_park;"rent"->R.drawable.ic_symbol_rent;"bill"->R.drawable.ic_symbol_bill;"fun"->R.drawable.ic_symbol_fun;"shop"->R.drawable.ic_symbol_shop;"health"->R.drawable.ic_symbol_health;"people"->R.drawable.ic_symbol_people;"salary"->R.drawable.ic_symbol_salary;"refund"->R.drawable.ic_symbol_refund;"income"->R.drawable.ic_symbol_income;else->R.drawable.ic_symbol_category}

// Atoms ------------------------------------------------------------------------------------------
/** Pass a label only when the icon stands alone; icons beside text stay silent for TalkBack. */
@Composable internal fun Symbol(@DrawableRes icon:Int,modifier:Modifier=Modifier,label:String?=null,tint:Color=LocalContentColor.current)=
 Icon(painterResource(icon),label,modifier.size(24.dp),tint)

@Composable internal fun SymbolButton(@DrawableRes icon:Int,label:String,enabled:Boolean=true,onClick:()->Unit)=
 IconButton(onClick,Modifier.size(48.dp).alpha(if(enabled)1f else .35f),enabled=enabled,colors=IconButtonDefaults.iconButtonColors(contentColor=LocalContentColor.current,disabledContentColor=LocalContentColor.current)){Symbol(icon,label=label)}

/** Shrinks to fit rather than wrapping or clipping. Sized in dp because it is already huge at any font scale. */
@Composable internal fun BigAmount(text:String,modifier:Modifier=Modifier,color:Color=LocalPaper.current.green,size:Dp=104.dp){
 val max=with(LocalDensity.current){size.toSp()};val min=with(LocalDensity.current){28.dp.toSp()}
 BasicText(text,modifier,style=NumeralStyle.copy(color=color,lineHeight=.95.em),maxLines=1,softWrap=false,autoSize=TextAutoSize.StepBased(minFontSize=min,maxFontSize=max,stepSize=with(LocalDensity.current){1.dp.toSp()}))
}

@Composable internal fun PrimaryButton(text:String,modifier:Modifier=Modifier,enabled:Boolean=true,busy:Boolean=false,onClick:()->Unit){
 val p=LocalPaper.current
 Button(onClick,modifier.fillMaxWidth().heightIn(min=56.dp),enabled=enabled&&!busy,shape=RoundedCornerShape(28.dp),contentPadding=PaddingValues(horizontal=20.dp,vertical=12.dp),
  colors=ButtonDefaults.buttonColors(containerColor=p.green,contentColor=p.onGreen,disabledContainerColor=p.line,disabledContentColor=p.quiet)){
  if(busy){CircularProgressIndicator(Modifier.size(20.dp),color=p.quiet,strokeWidth=2.dp);Spacer(Modifier.width(12.dp))}
  Text(text,style=MaterialTheme.typography.titleSmall,textAlign=TextAlign.Center)
 }
}
@Composable internal fun QuietButton(text:String,modifier:Modifier=Modifier,danger:Boolean=false,enabled:Boolean=true,onClick:()->Unit)=
 TextButton(onClick,modifier.heightIn(min=48.dp),enabled=enabled,colors=ButtonDefaults.textButtonColors(contentColor=if(danger)LocalPaper.current.red else LocalPaper.current.green)){Text(text,style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center)}

@Composable internal fun PaperChip(text:String,selected:Boolean=false,trailing:Int?=null,enabled:Boolean=true,modifier:Modifier=Modifier,onClick:()->Unit){
 val p=LocalPaper.current
 Surface(onClick=onClick,enabled=enabled,modifier=modifier.heightIn(min=48.dp).semantics{this.selected=selected},shape=RoundedCornerShape(12.dp),color=if(selected)p.green else p.sheet,contentColor=if(selected)p.onGreen else p.ink,border=BorderStroke(1.dp,if(selected)p.green else p.line)){
  Row(Modifier.padding(start=16.dp,end=if(trailing==null)16.dp else 10.dp),verticalAlignment=Alignment.CenterVertically){Text(text,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight(500));if(trailing!=null){Spacer(Modifier.width(4.dp));Symbol(trailing,Modifier.size(20.dp))}}
 }
}

/** Two or three mutually exclusive choices. */
@Composable internal fun Choice(options:List<Pair<String,String>>,selected:String,modifier:Modifier=Modifier,onSelect:(String)->Unit){
 val p=LocalPaper.current
 Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(24.dp)).border(1.dp,p.line,RoundedCornerShape(24.dp))){
  options.forEach{(key,label)->val on=key==selected
   Box(Modifier.weight(1f).fillMaxHeight().heightIn(min=48.dp).background(if(on)p.green else Color.Transparent).selectable(on,role=Role.RadioButton){onSelect(key)}.padding(horizontal=8.dp,vertical=8.dp),contentAlignment=Alignment.Center){
    Text(label,color=if(on)p.onGreen else p.ink,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight(if(on)600 else 500),textAlign=TextAlign.Center)}}
 }
}

@Composable internal fun Note(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit)=
 Surface(modifier.fillMaxWidth(),shape=RoundedCornerShape(12.dp),color=LocalPaper.current.tint,contentColor=LocalPaper.current.ink){Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),content=content)}

@Composable internal fun ErrorLine(text:String?){if(!text.isNullOrBlank())Text(text,Modifier.padding(vertical=8.dp).semantics{liveRegion=LiveRegionMode.Polite},color=LocalPaper.current.red,style=MaterialTheme.typography.bodyMedium)}

@Composable internal fun SectionTitle(text:String,modifier:Modifier=Modifier)=Text(text,modifier.padding(top=28.dp,bottom=4.dp).semantics{heading()},style=MaterialTheme.typography.titleSmall)

/** Single-ink artwork tinted to the theme. Decoration only, so it is silent for TalkBack. */
@Composable internal fun InkArt(@DrawableRes art:Int,modifier:Modifier=Modifier,size:Dp=148.dp)=
 Image(painterResource(art),null,modifier.size(size),colorFilter=ColorFilter.tint(LocalPaper.current.green))

@Composable internal fun EmptyNote(@DrawableRes art:Int,text:String,modifier:Modifier=Modifier)=
 Column(modifier.fillMaxWidth().padding(vertical=20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){InkArt(art);Text(text,color=LocalPaper.current.quiet,style=MaterialTheme.typography.bodyMedium,textAlign=TextAlign.Center)}

// Rows -------------------------------------------------------------------------------------------
@Composable internal fun PaperRow(title:String,modifier:Modifier=Modifier,@DrawableRes icon:Int?=null,subtitle:String?=null,divider:Boolean=true,onClick:(()->Unit)?=null,trailing:@Composable RowScope.()->Unit={}){
 val p=LocalPaper.current
 Column(modifier.fillMaxWidth().then(if(onClick!=null)Modifier.clickable(onClick=onClick)else Modifier)){
  Row(Modifier.fillMaxWidth().heightIn(min=60.dp).padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
   if(icon!=null)Symbol(icon,tint=p.quiet)
   Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.bodyLarge);if(!subtitle.isNullOrBlank())Text(subtitle,color=p.quiet,style=MaterialTheme.typography.bodySmall)}
   trailing()
  }
  if(divider)HorizontalDivider(color=p.line)
 }
}
/** The second line says what matters: unchecked, part of a split, or category and time. */
internal fun entrySubtitle(e:Entry,labels:Map<String,String>,showDate:Boolean):String=when{
 e.status=="review"->"Not counted until you check it"
 else->listOfNotNull(labels[e.category]?:"Other",e.splitTotal?.let{"part of ${inr(it)}"},if(showDate)dayLabel(e.date).replaceFirstChar{it.lowercase()}.takeIf{it in listOf("today","yesterday")}?:dayLabel(e.date) else e.transactionTime?.let(::clockLabel)).joinToString(", ")
}
@Composable internal fun EntryRow(e:Entry,showDate:Boolean=false,divider:Boolean=true,onClick:()->Unit){
 val p=LocalPaper.current;val waiting=e.status!="posted"
 PaperRow(e.title.ifBlank{"Untitled"},icon=categoryIcon(e.category),subtitle=entrySubtitle(e,LocalCategoryLabels.current,showDate),divider=divider,onClick=onClick){
  Text((if(e.direction=="in")"+" else "")+inr(e.amount),color=when{waiting->p.quiet;e.direction=="in"->p.green;else->p.ink},style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight(if(waiting)400 else 600),maxLines=1)
 }
}

// Frames -----------------------------------------------------------------------------------------
/** Green header band. Handles the status bar itself, so callers must not add a top inset. */
@Composable internal fun Board(title:String,leading:(@Composable ()->Unit)?=null,actions:@Composable RowScope.()->Unit={},content:@Composable ColumnScope.()->Unit={}){
 val p=LocalPaper.current
 Surface(color=p.board,contentColor=p.onBoard){Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=EdgePadding).padding(top=8.dp)){
  Row(Modifier.fillMaxWidth().heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically){
   if(leading!=null)Box(Modifier.offset(x=(-12).dp)){leading()}
   Text(title,Modifier.weight(1f).semantics{heading()},style=MaterialTheme.typography.titleLarge)
   Row(Modifier.offset(x=12.dp),content=actions)
  }
  content()
 }}
}
/** Full-screen page above the tabs: green title bar with a back or close button, then a scrolling body. */
@Composable internal fun FullPage(title:String,onClose:()->Unit,close:Boolean=false,scroll:ScrollState=rememberScrollState(),footer:(@Composable ColumnScope.()->Unit)?=null,content:@Composable ColumnScope.()->Unit){
 Surface(Modifier.fillMaxSize(),color=LocalPaper.current.sheet,contentColor=LocalPaper.current.ink){Column(Modifier.fillMaxSize().imePadding()){
  Board(title,leading={SymbolButton(if(close)R.drawable.ic_symbol_close else R.drawable.ic_symbol_back,if(close)"Close" else "Back",onClick=onClose)})
  Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal=EdgePadding).padding(top=16.dp,bottom=24.dp).then(if(footer==null)Modifier.navigationBarsPadding()else Modifier),content=content)
  if(footer!=null)Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=EdgePadding,vertical=12.dp),content=footer)
 }}
}
/**
 * Every bottom sheet in the app. `canClose` returns false while work would be lost; call `close(then)`
 * from buttons so the sheet animates out before the caller removes it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun PaperSheet(title:String,onDismiss:()->Unit,canClose:()->Boolean={true},scrolls:Boolean=true,content:@Composable ColumnScope.(close:(()->Unit)->Unit)->Unit){
 val p=LocalPaper.current;val scope=rememberCoroutineScope();var leaving by remember{mutableStateOf(false)}
 val allowed by rememberUpdatedState(canClose)
 val state=rememberModalBottomSheetState(skipPartiallyExpanded=true,confirmValueChange={it!=SheetValue.Hidden||leaving||allowed()})
 val close:(()->Unit)->Unit={then->if(!leaving){leaving=true;scope.launch{state.hide();then()}}}
 ModalBottomSheet(onDismissRequest={if(leaving||allowed())onDismiss()},sheetState=state,containerColor=p.sheet,contentColor=p.ink,shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp),dragHandle={BottomSheetDefaults.DragHandle(color=p.line)}){
  // Leaves the board showing above, so a sheet never slides under the clock.
  Column(Modifier.fillMaxWidth().heightIn(max=(LocalConfiguration.current.screenHeightDp*.84f).dp).then(if(scrolls)Modifier.verticalScroll(rememberScrollState())else Modifier).padding(horizontal=20.dp).padding(bottom=20.dp)){
   Text(title,Modifier.padding(bottom=12.dp).semantics{heading()},style=MaterialTheme.typography.titleLarge)
   content(close)
  }
 }
}

/** The one category picker. Likely choices first, then everything, then "New category". */
@Composable internal fun CategorySheet(selected:String?,suggested:List<String>,onDismiss:()->Unit,onNew:((String)->Unit)?=null,newError:String="",onPick:(String)->Unit){
 val labels=LocalCategoryLabels.current;val p=LocalPaper.current;var naming by remember{mutableStateOf(false)};var name by remember{mutableStateOf("")}
 PaperSheet("Choose a category",onDismiss,scrolls=false){close->
  @Composable fun row(id:String)=PaperRow(labels[id]?:"Other",Modifier.semantics{this.selected=id==selected;role=Role.RadioButton},icon=categoryIcon(id),onClick={close{onPick(id)}}){if(id==selected)Symbol(R.drawable.ic_symbol_check,label="Selected",tint=p.green)}
  LazyColumn(Modifier.fillMaxWidth().weight(1f,fill=false)){
   val first=suggested.filter{it in labels}
   if(first.isNotEmpty()){item{Text("Most likely",color=p.quiet,style=MaterialTheme.typography.labelMedium)};items(first){row(it)};item{Text("All categories",Modifier.padding(top=20.dp),color=p.quiet,style=MaterialTheme.typography.labelMedium)}}
   items(labels.keys.filter{it !in first}){row(it)}
   if(onNew!=null)item{
    if(!naming)QuietButton("New category"){naming=true}
    else Column(Modifier.padding(top=12.dp)){OutlinedTextField(name,{name=it},Modifier.fillMaxWidth(),label={Text("Category name")},singleLine=true);ErrorLine(newError);PrimaryButton("Add category",Modifier.padding(top=12.dp),enabled=name.isNotBlank()){onNew(name)}}
   }
  }
 }
}

@Composable internal fun CountBadge(n:Int)=Box(Modifier.defaultMinSize(20.dp,20.dp).clip(CircleShape).background(LocalPaper.current.red).padding(horizontal=5.dp),contentAlignment=Alignment.Center){Text(if(n>99)"99+" else "$n",color=LocalPaper.current.onRed,style=MaterialTheme.typography.labelSmall)}
