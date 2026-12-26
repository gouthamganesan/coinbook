package dev.goutham.chit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first

/** Splits a payment, or changes an existing split. [firstCategory] is a category already picked in Check. */
@Composable internal fun SplitSheet(entry:Entry,ui:UiState,vm:ChitViewModel,firstCategory:String?,onDismiss:()->Unit){
 val p=LocalPaper.current;val labels=LocalCategoryLabels.current;val saving by vm.saving.collectAsStateWithLifecycle();val categoryError by vm.categoryError.collectAsStateWithLifecycle()
 val total=entry.paid;val parts=remember(ui.entries,entry){entry.splitId?.let{id->ui.entries.filter{it.splitId==id}.sortedBy{it.id}}?.takeIf{it.isNotEmpty()}?:listOf(entry)}
 val one=parts.first();val two=parts.getOrNull(1);val fresh=entry.splitId==null
 // What the sheet opened with, so typed changes are never dropped without asking.
 val start=rememberSaveable{arrayListOf(amountInput(one.amount),one.title,if(fresh)firstCategory?:one.category else one.category,two?.let{amountInput(it.amount)}.orEmpty(),(two?:one).title,two?.category.orEmpty())}
 var a1 by rememberSaveable{mutableStateOf(start[0])};var n1 by rememberSaveable{mutableStateOf(start[1])};var k1 by rememberSaveable{mutableStateOf(start[2])}
 var a2 by rememberSaveable{mutableStateOf(start[3])};var n2 by rememberSaveable{mutableStateOf(start[4])};var k2 by rememberSaveable{mutableStateOf(start[5])}
 var error by rememberSaveable{mutableStateOf<String?>(null)};var choosing by rememberSaveable{mutableStateOf(0)};var asking by rememberSaveable{mutableStateOf(false)}
 var repeat by remember{mutableStateOf<SaveRepeat?>(null)};val news=remember{BringIntoViewRequester()}
 LaunchedEffect(error,repeat){if(error!=null||repeat!=null){withFrameNanos{};news.bringIntoView()}}
 val dirty=listOf(a1,n1,k1,a2,n2,k2)!=start.toList()
 val likely=rememberLikely(entry,ui).orEmpty().filter{it!="other"}

 PaperSheet("Split ${inr(total)}",onDismiss,canClose={if(dirty&&!saving)asking=true;!dirty}){close->
  /** One amount was typed, so the other is whatever remains, to the paisa. */
  fun typed(text:String,setOther:(String)->Unit){
   val v=typedPaise(text);repeat=null
   setOther(if(v!=null&&v<total)amountInput(total-v)else "")
   error=if(v!=null&&v>=total)"Each part must be less than ${inr(total)}." else null
  }
  fun save(allowRepeat:Boolean=false){
   val x=typedPaise(a1);val y=typedPaise(a2)
   error=when{x==null||y==null||x+y!=total->"Enter two amounts that add up to ${inr(total)}.";k2.isEmpty()->"Choose a category for the second part.";else->null}
   if(error!=null||x==null||y==null)return
   repeat=null
   fun part(v:Long,name:String,category:String)=SplitPart(v,name.trim().ifBlank{labels[category]?:"Other"},category)
   vm.split(entry,part(x,n1,k1),part(y,n2,k2),allowRepeat,onRepeat={repeat=SaveRepeat(it.duplicate){save(true)}}){close(onDismiss)}
  }
  val second=remember{FocusRequester()};val window=LocalWindowInfo.current;var focused by rememberSaveable{mutableStateOf(false)}
  // The keyboard only opens once the sheet's own window has focus.
  LaunchedEffect(Unit){if(fresh&&!focused){snapshotFlow{window.isWindowFocused}.first{it};second.requestFocus();focused=true}}

  Text("Change one amount and the other follows.",Modifier.padding(bottom=12.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)
  Part("First part",a1,n1,labels[k1]?:"Other",onAmount={a1=it;typed(it){v->a2=v}},onName={n1=it}){choosing=1}
  Part("Second part",a2,n2,if(k2.isEmpty())"Choose category" else labels[k2]?:"Other",focus=second,onAmount={a2=it;typed(it){v->a1=v}},onName={n2=it}){choosing=2}
  HorizontalDivider(color=p.line)
  QuietButton("Half each",Modifier.fillMaxWidth().padding(top=8.dp)){if(total>1){val half=total/2;a1=amountInput(total-half);a2=amountInput(half);error=null;repeat=null}}
  Column(Modifier.bringIntoViewRequester(news)){ErrorLine(error);repeat?.let{RepeatNote(it,Modifier.padding(vertical=8.dp),!saving)}}
  PrimaryButton("Save both parts",Modifier.padding(top=8.dp),busy=saving){if(!fresh&&!dirty)close(onDismiss)else save()}

  if(choosing!=0){val first=choosing==1
   val set:(String)->Unit={if(first)k1=it else{k2=it;if(error?.startsWith("Choose")==true)error=null};choosing=0}
   // The second part is there because it is something else, so the first part's category is not a likely answer.
   CategorySheet(if(first)k1 else k2,if(first)likely else likely.filter{it!=k1},onDismiss={choosing=0;vm.clearCategoryError()},onNew={name->vm.addCategory(name,set)},newError=categoryError,onPick=set)
  }
  if(asking)DiscardDialog({asking=false}){asking=false;close(onDismiss)}
 }
}

@Composable private fun Part(which:String,amount:String,name:String,category:String,focus:FocusRequester=remember{FocusRequester()},onAmount:(String)->Unit,onName:(String)->Unit,onCategory:()->Unit){
 val p=LocalPaper.current
 Column(Modifier.fillMaxWidth().padding(bottom=16.dp)){
  HorizontalDivider(color=p.line)
  Text(which,Modifier.padding(top=12.dp,bottom=4.dp),color=p.quiet,style=MaterialTheme.typography.bodySmall)
  // Large text gets a line each instead of being squeezed side by side.
  if(LocalDensity.current.fontScale>1.3f){AmountField(which,amount,focus,Modifier.fillMaxWidth(),onAmount);NameField(which,name,Modifier.fillMaxWidth().padding(top=8.dp),onName)}
  else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(16.dp),verticalAlignment=Alignment.Bottom){AmountField(which,amount,focus,Modifier.weight(1f),onAmount);NameField(which,name,Modifier.weight(1f),onName)}
  PaperChip(category,trailing=R.drawable.ic_symbol_expand,modifier=Modifier.padding(top=12.dp).semantics{contentDescription="Category, ${which.lowercase()}, $category"},onClick=onCategory)
 }
}

/** Condensed numerals that get smaller as the amount gets longer, so every digit stays in view. */
@Composable private fun AmountField(which:String,value:String,focus:FocusRequester,modifier:Modifier,onChange:(String)->Unit){
 val p=LocalPaper.current;var active by remember{mutableStateOf(false)}
 BoxWithConstraints(modifier.heightIn(min=60.dp).drawBehind{if(active)drawRect(p.accent,Offset(0f,size.height-3.dp.toPx()),Size(size.width,3.dp.toPx()))},contentAlignment=Alignment.CenterStart){
  val size=(maxWidth/((value.length+1)*.52f)).coerceIn(18.dp,52.dp)
  val style=NumeralStyle.copy(color=p.accent,fontSize=with(LocalDensity.current){size.toSp()},lineHeight=1.1.em)
  Row(verticalAlignment=Alignment.CenterVertically){
   Text("₹",style=style)
   BasicTextField(value,{onChange(moneyChars(it))},Modifier.weight(1f).heightIn(min=60.dp).focusRequester(focus).onFocusChanged{active=it.isFocused}.semantics{contentDescription="Amount, ${which.lowercase()}"},textStyle=style,singleLine=true,cursorBrush=SolidColor(p.accent),
    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal,imeAction=ImeAction.Next)){field->Box(contentAlignment=Alignment.CenterStart){if(value.isEmpty())Text("0",style=style.copy(color=p.quiet.copy(alpha=.6f)));field()}}
  }
 }
}
@Composable private fun NameField(which:String,value:String,modifier:Modifier,onChange:(String)->Unit){
 val p=LocalPaper.current;var active by remember{mutableStateOf(false)}
 BasicTextField(value,onChange,modifier.heightIn(min=60.dp).drawBehind{val h=(if(active)3 else 1).dp.toPx();drawRect(if(active)p.accent else p.line,Offset(0f,size.height-h),Size(size.width,h))}.onFocusChanged{active=it.isFocused}.semantics{contentDescription="Name, ${which.lowercase()}"},
  textStyle=MaterialTheme.typography.titleMedium.copy(color=p.ink),cursorBrush=SolidColor(p.accent),keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences,imeAction=ImeAction.Done)){field->Box(Modifier.padding(vertical=8.dp),contentAlignment=Alignment.CenterStart){field()}}
}
