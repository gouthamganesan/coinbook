package dev.goutham.chit

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate

// Icons ------------------------------------------------------------------------------------------
/** Keys are stored, so they stay the same even if a drawing changes. */
internal class CategoryIcon(val key:String,val label:String,@param:DrawableRes val art:Int)
internal val CategoryIcons=listOf(
 CategoryIcon("eat","Cutlery",R.drawable.ic_symbol_eat),CategoryIcon("coffee","Cup",R.drawable.ic_symbol_coffee),CategoryIcon("drink","Drink",R.drawable.ic_symbol_drink),CategoryIcon("cake","Cake",R.drawable.ic_symbol_cake),CategoryIcon("groc","Basket",R.drawable.ic_symbol_groc),CategoryIcon("shop","Shopping bag",R.drawable.ic_symbol_shop),
 CategoryIcon("ride","Taxi",R.drawable.ic_symbol_ride),CategoryIcon("bike","Motorbike",R.drawable.ic_symbol_bike),CategoryIcon("train","Train",R.drawable.ic_symbol_train),CategoryIcon("flight","Plane",R.drawable.ic_symbol_flight),CategoryIcon("fuel","Fuel pump",R.drawable.ic_symbol_fuel),CategoryIcon("park","Parking",R.drawable.ic_symbol_park),
 CategoryIcon("rent","House",R.drawable.ic_symbol_rent),CategoryIcon("hotel","Bed",R.drawable.ic_symbol_hotel),CategoryIcon("bill","Electricity",R.drawable.ic_symbol_bill),CategoryIcon("water","Water",R.drawable.ic_symbol_water),CategoryIcon("wifi","Wi-Fi",R.drawable.ic_symbol_wifi),CategoryIcon("phone","Phone",R.drawable.ic_symbol_phone),
 CategoryIcon("repair","Repairs",R.drawable.ic_symbol_repair),CategoryIcon("cleaning","Cleaning",R.drawable.ic_symbol_cleaning),CategoryIcon("laptop","Laptop",R.drawable.ic_symbol_laptop),CategoryIcon("subscription","Subscription",R.drawable.ic_symbol_subscription),CategoryIcon("fun","Film",R.drawable.ic_symbol_fun),CategoryIcon("music","Music",R.drawable.ic_symbol_music),
 CategoryIcon("dice","Dice",R.drawable.ic_symbol_dice),CategoryIcon("game","Game controller",R.drawable.ic_symbol_game),CategoryIcon("party","Party",R.drawable.ic_symbol_party),CategoryIcon("gift","Gift",R.drawable.ic_symbol_gift),CategoryIcon("art","Paintbrush",R.drawable.ic_symbol_art),CategoryIcon("book","Book",R.drawable.ic_symbol_book),
 CategoryIcon("school","Graduation cap",R.drawable.ic_symbol_school),CategoryIcon("work","Briefcase",R.drawable.ic_symbol_work),CategoryIcon("health","Health",R.drawable.ic_symbol_health),CategoryIcon("fitness","Dumbbell",R.drawable.ic_symbol_fitness),CategoryIcon("beauty","Lotus",R.drawable.ic_symbol_beauty),CategoryIcon("haircut","Scissors",R.drawable.ic_symbol_haircut),
 CategoryIcon("clothes","Hanger",R.drawable.ic_symbol_clothes),CategoryIcon("people","People",R.drawable.ic_symbol_people),CategoryIcon("child","Child",R.drawable.ic_symbol_child),CategoryIcon("pet","Paw",R.drawable.ic_symbol_pet),CategoryIcon("heart","Heart",R.drawable.ic_symbol_heart),CategoryIcon("savings","Piggy bank",R.drawable.ic_symbol_savings),
 CategoryIcon("card","Card",R.drawable.ic_symbol_card),CategoryIcon("salary","Banknotes",R.drawable.ic_symbol_salary),CategoryIcon("income","Wallet",R.drawable.ic_symbol_income),CategoryIcon("refund","Return arrow",R.drawable.ic_symbol_refund),CategoryIcon("other","Shapes",R.drawable.ic_symbol_category),
)
private val iconArt=CategoryIcons.associate{it.key to it.art}
/** The owner's choice, or the icon a category came with. */
internal val LocalCategoryIcons=staticCompositionLocalOf<Map<String,String>>{emptyMap()}
@Composable internal fun categoryIcon(id:String):Int=iconArt[LocalCategoryIcons.current[id]?:id]?:R.drawable.ic_symbol_category

// Categories -------------------------------------------------------------------------------------
/** The list with [id] moved to [to]. */
internal fun moved(order:List<String>,id:String,to:Int):List<String> =(order-id).toMutableList().apply{add(to.coerceIn(0,size),id)}

@Composable internal fun CategoriesPage(ui:UiState,vm:ChitViewModel,onClose:()->Unit){
 val p=LocalPaper.current;val touch=LocalHapticFeedback.current;val list=rememberLazyListState()
 val stored=ui.categoryLabels.keys.toList();var order by remember(stored){mutableStateOf(stored)}
 var held by remember{mutableStateOf<String?>(null)};var shift by remember{mutableFloatStateOf(0f)}
 var editing by rememberSaveable{mutableStateOf<String?>(null)}
 fun row(id:String)=list.layoutInfo.visibleItemsInfo.firstOrNull{it.key==id}
 /** Steps past every neighbour whose middle the held row has crossed, so the row stays under the finger. */
 fun settle(){val id=held?:return
  while(true){val i=order.indexOf(id);val down=shift>0;val next=order.getOrNull(if(down)i+1 else i-1)?:return;val size=(row(next)?:return).size
   if(kotlin.math.abs(shift)<size/2f)return
   // Keeps the list where it is when the row at its top edge is the one that moves.
   if(list.firstVisibleItemIndex<=maxOf(i,if(down)i+1 else i-1)&&(row(id)?.index==list.firstVisibleItemIndex||row(next)?.index==list.firstVisibleItemIndex))list.requestScrollToItem(list.firstVisibleItemIndex,list.firstVisibleItemScrollOffset)
   order=moved(order,id,if(down)i+1 else i-1);shift+=if(down)-size else size;touch.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)}}
 fun store(){if(order!=stored)vm.setting(CATEGORY_ORDER,order.joinToString(","))}
 // Holding a row near the top or bottom edge brings the rest of the list along.
 LaunchedEffect(held){if(held!=null)while(true){withFrameNanos{};val info=list.layoutInfo;val at=held?.let(::row)?:continue
  val top=at.offset+shift;val edge=at.size.toFloat();val past=when{top<info.viewportStartOffset+edge/2->top-info.viewportStartOffset-edge/2;top+edge>info.viewportEndOffset-edge/2->top+edge-info.viewportEndOffset+edge/2;else->0f}
  if(past!=0f){shift+=list.scrollBy(past.coerceIn(-edge,edge)*.12f);settle()}}}
 Surface(Modifier.fillMaxSize(),color=p.sheet,contentColor=p.ink){Column(Modifier.fillMaxSize()){
  Board("Categories",leading={SymbolButton(R.drawable.ic_symbol_back,"Back",onClick=onClose)},actions={SymbolButton(R.drawable.ic_symbol_add,"New category"){editing=""}})
  Text("Tap one to change it. Drag the handle to reorder.",Modifier.padding(horizontal=EdgePadding).padding(top=16.dp,bottom=4.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)
  LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,contentPadding=PaddingValues(bottom=24.dp+WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())){
   itemsIndexed(order,key={_,id->id}){i,id->val label=ui.categoryLabels[id].orEmpty();val up=held==id
    Surface(Modifier.then(if(up)Modifier.zIndex(1f).graphicsLayer{translationY=shift} else Modifier.animateItem()),color=p.sheet,contentColor=p.ink,shadowElevation=if(up)6.dp else 0.dp){
     PaperRow(label,Modifier.padding(horizontal=EdgePadding).semantics{customActions=listOfNotNull(
       if(i>0)CustomAccessibilityAction("Move up"){vm.setting(CATEGORY_ORDER,moved(order,id,i-1).joinToString(","));true} else null,
       if(i<order.lastIndex)CustomAccessibilityAction("Move down"){vm.setting(CATEGORY_ORDER,moved(order,id,i+1).joinToString(","));true} else null)},
      icon=categoryIcon(id),onClick={editing=id}){
      Box(Modifier.offset(x=12.dp).size(48.dp).clearAndSetSemantics{}.pointerInput(id){detectDragGestures(
       onDragStart={held=id;shift=0f;touch.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)},onDragEnd={held=null;shift=0f;store()},onDragCancel={held=null;shift=0f;store()}){change,by->change.consume();shift+=by.y;settle()}},contentAlignment=Alignment.Center){Symbol(R.drawable.ic_symbol_drag,tint=p.quiet)}
     }
    }
   }
  }
 }}
 editing?.let{id->key(id){CategoryEditor(id,ui,vm){editing=null}}}
}

/** Name and icon of one category; a blank [id] makes a new one. Categories that came with the app keep their names. */
@Composable private fun CategoryEditor(id:String,ui:UiState,vm:ChitViewModel,onClose:()->Unit){
 val error by vm.categoryError.collectAsStateWithLifecycle();val saving by vm.saving.collectAsStateWithLifecycle();val fresh=id.isEmpty();val named=fresh||id.startsWith("custom:")
 var name by rememberSaveable{mutableStateOf(ui.categoryLabels[id].orEmpty())};var icon by rememberSaveable{mutableStateOf(ui.categoryIcons[id]?:id.takeIf{k->CategoryIcons.any{it.key==k}}?:"other")}
 LaunchedEffect(Unit){vm.clearCategoryError()}
 PaperSheet(if(fresh)"New category" else if(named)"Change category" else name,{vm.clearCategoryError();onClose()},scrolls=false){close->
  if(named){
   OutlinedTextField(name,{name=it;vm.clearCategoryError()},Modifier.fillMaxWidth(),label={Text("Category name")},isError=error.isNotEmpty(),singleLine=true,keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences,imeAction=ImeAction.Done))
   ErrorLine(error)
  }
  IconGrid(icon,Modifier.weight(1f,fill=false).padding(top=if(named)12.dp else 0.dp)){icon=it}
  PrimaryButton(if(fresh)"Add category" else "Save",Modifier.padding(top=16.dp),enabled=!saving&&(!named||name.isNotBlank())){vm.saveCategory(id,name.takeIf{named},icon){close{onClose()}}}
 }
}
@Composable private fun IconGrid(chosen:String,modifier:Modifier,onPick:(String)->Unit){
 val p=LocalPaper.current;val rows=CategoryIcons.chunked(6);val list=rememberLazyListState((rows.indexOfFirst{r->r.any{it.key==chosen}}-2).coerceAtLeast(0))
 LazyColumn(modifier.fillMaxWidth().selectableGroup(),state=list){itemsIndexed(rows){_,row->Row(Modifier.fillMaxWidth()){row.forEach{c->val on=c.key==chosen
  Box(Modifier.weight(1f).height(56.dp).padding(3.dp).clip(RoundedCornerShape(14.dp)).background(if(on)p.accent else p.tint).selectable(on,role=Role.RadioButton){onPick(c.key)}.semantics{contentDescription=c.label},contentAlignment=Alignment.Center){Symbol(c.art,tint=if(on)p.onAccent else p.ink)}
 };repeat(6-row.size){Spacer(Modifier.weight(1f))}}}}
}

// Budgets ----------------------------------------------------------------------------------------
private val moneyInOnly=setOf("salary","refund","income")
/** What a limit leaves this month, in the words shown under it. */
internal fun limitLine(spent:Long,limit:Long):String=if(spent>limit)"${wholeInr(spent-limit)} over ${wholeInr(limit)}" else "${wholeInr(limit-spent)} left of ${wholeInr(limit)}"

@Composable internal fun BudgetPage(ui:UiState,vm:ChitViewModel,onClose:()->Unit){
 val p=LocalPaper.current;var editing by rememberSaveable{mutableStateOf<String?>(null)}
 val month=remember{LocalDate.now().toString().take(7)}
 val spent=remember(ui.entries){ui.entries.filter{it.status=="posted"&&it.direction=="out"&&it.date.startsWith(month)}.groupBy{it.category}.mapValues{(_,v)->v.sumOf{it.amount}}}
 val ids=ui.categoryLabels.keys.filter{it !in moneyInOnly};val (limited,free)=ids.partition{it in ui.categoryBudgets}
 FullPage("Budget",onClose){
  LimitRow("Everything",R.drawable.ic_symbol_budget,spent.values.sum(),ui.budget){editing="all"}
  if(limited.isNotEmpty()){
   SectionTitle("Category budgets")
   limited.forEach{id->key(id){LimitRow(ui.categoryLabels.getValue(id),categoryIcon(id),spent[id]?:0,ui.categoryBudgets.getValue(id)){editing=id}}}
   val sum=limited.sumOf{ui.categoryBudgets.getValue(it)}
   if(sum>ui.budget)Text("Together these are ${wholeInr(sum-ui.budget)} more than your overall budget.",Modifier.padding(top=12.dp),color=p.quiet,style=MaterialTheme.typography.bodyMedium)
  }
  SectionTitle(if(limited.isEmpty())"Category budgets" else "No budget yet")
  free.forEach{id->key(id){PaperRow(ui.categoryLabels.getValue(id),icon=categoryIcon(id),onClick={editing=id}){Text(if((spent[id]?:0)>0)"${wholeInr(spent[id]?:0)} spent" else "Set",color=p.quiet,style=MaterialTheme.typography.bodyMedium)}}}
 }
 editing?.let{id->key(id){LimitSheet(if(id=="all")"Overall budget" else ui.categoryLabels[id].orEmpty(),if(id=="all")ui.budget else ui.categoryBudgets[id],id!="all",{editing=null}){paise->
  if(id=="all"){vm.setting("budget",paise.toString());vm.say("Overall budget is ${inr(paise?:0)}")}
  else{vm.setting(CATEGORY_BUDGET+id,paise?.toString().orEmpty());vm.say(if(paise==null)"${ui.categoryLabels[id]} has no budget now" else "${ui.categoryLabels[id]} budget is ${inr(paise)}")}
 }}}
}
@Composable private fun LimitRow(name:String,@DrawableRes icon:Int,spent:Long,limit:Long,onClick:()->Unit){
 val p=LocalPaper.current;val over=spent>limit
 PaperRow(name,icon=icon,onClick=onClick,below={
  LimitBar(spent,limit,Modifier.padding(top=6.dp,bottom=4.dp))
  Text(limitLine(spent,limit),color=if(over)p.red else p.quiet,style=MaterialTheme.typography.bodySmall)
 }){Text(wholeInr(spent),style=MaterialTheme.typography.titleSmall,maxLines=1)}
}
@Composable internal fun LimitBar(spent:Long,limit:Long,modifier:Modifier=Modifier){
 val p=LocalPaper.current
 Box(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(p.tint)){Box(Modifier.fillMaxWidth((spent.toFloat()/limit.coerceAtLeast(1)).coerceIn(0f,1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if(spent>limit)p.red else p.accent))}
}
@Composable private fun LimitSheet(title:String,now:Long?,removable:Boolean,onClose:()->Unit,onSave:(Long?)->Unit){
 var amount by rememberSaveable{mutableStateOf(now?.let(::amountInput).orEmpty())};var error by rememberSaveable{mutableStateOf("")}
 PaperSheet(title,onClose){close->
  fun save(){val paise=amountPaise(amount);if(paise==null)error="Enter an amount above zero, with up to 2 decimals." else close{onSave(paise);onClose()}}
  OutlinedTextField(amount,{amount=it;error=""},Modifier.fillMaxWidth(),label={Text("Amount for each month")},prefix={Text("₹")},isError=error.isNotEmpty(),singleLine=true,
   keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal,imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={save()}))
  ErrorLine(error)
  PrimaryButton("Save budget",Modifier.padding(top=16.dp)){save()}
  if(removable&&now!=null)QuietButton("Remove this budget",Modifier.fillMaxWidth().padding(top=8.dp)){close{onSave(null);onClose()}}
 }
}
