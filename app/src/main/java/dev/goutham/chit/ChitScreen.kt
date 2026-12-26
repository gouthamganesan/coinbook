package dev.goutham.chit

import android.app.Activity
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.*

private val LocalCategoryLabels=staticCompositionLocalOf<Map<String,String>>{categories}

@Composable private fun ChitTheme(theme:String,palette:String,categoryLabels:Map<String,String>,content:@Composable () -> Unit){
 val dark=theme=="dark"||(theme=="system"&&isSystemInDarkTheme());val obsidian=palette=="obsidian"
 val view=LocalView.current
 SideEffect{(view.context as? Activity)?.let{activity->WindowCompat.getInsetsController(activity.window,view).apply{isAppearanceLightStatusBars=!dark;isAppearanceLightNavigationBars=!dark}}}
 val scheme=if(palette=="wallpaper"){if(dark)dynamicDarkColorScheme(LocalContext.current)else dynamicLightColorScheme(LocalContext.current)}else if(dark)darkColorScheme(primary=if(obsidian)Color(0xffd7d3d4) else Color(0xffffb0ce),onPrimary=Color(0xff4f1633),primaryContainer=if(obsidian)Color(0xff414143)else Color(0xff71304f),onPrimaryContainer=if(obsidian)Color(0xffe9e4eb)else Color(0xffffd9e6),secondaryContainer=if(obsidian)Color(0xff454148)else Color(0xff503640),background=if(obsidian)Color(0xff181619)else Color(0xff191317),surface=if(obsidian)Color(0xff181619)else Color(0xff191317),surfaceContainer=if(obsidian)Color(0xff242126)else Color(0xff261e23),surfaceContainerHigh=if(obsidian)Color(0xff302d32)else Color(0xff32292e),onSurface=if(obsidian)Color(0xffe9e4eb)else Color(0xfff1e0e7),onSurfaceVariant=if(obsidian)Color(0xffc9c3cc)else Color(0xffd4bfc9))
 else lightColorScheme(primary=if(obsidian)Color(0xff59575b)else Color(0xff984266),onPrimary=Color.White,primaryContainer=if(obsidian)Color(0xffe5e1e5)else Color(0xffffd8e6),onPrimaryContainer=if(obsidian)Color(0xff27252a)else Color(0xff5e1d3c),background=if(obsidian)Color(0xfffaf8fa)else Color(0xfffff8fa),surface=if(obsidian)Color(0xfffaf8fa)else Color(0xfffff8fa),surfaceContainer=if(obsidian)Color(0xffeeebee)else Color(0xfff6e9ee),surfaceContainerHigh=if(obsidian)Color(0xffe7e3e8)else Color(0xffefdee6),secondaryContainer=if(obsidian)Color(0xffe5e0e8)else Color(0xfff5dce7),onSurface=Color(0xff282127),onSurfaceVariant=Color(0xff68575f))
 val family=remember { FontFamily(Font(R.font.chit_sans,FontWeight.Normal),Font(R.font.chit_sans,FontWeight.Medium),Font(R.font.chit_sans,FontWeight.SemiBold),Font(R.font.chit_sans,FontWeight.Bold)) }
 val type=Typography().let { t -> t.copy(displayLarge=t.displayLarge.copy(fontFamily=family),displayMedium=t.displayMedium.copy(fontFamily=family),displaySmall=t.displaySmall.copy(fontFamily=family),headlineLarge=t.headlineLarge.copy(fontFamily=family),headlineMedium=t.headlineMedium.copy(fontFamily=family),headlineSmall=t.headlineSmall.copy(fontFamily=family),titleLarge=t.titleLarge.copy(fontFamily=family),titleMedium=t.titleMedium.copy(fontFamily=family),titleSmall=t.titleSmall.copy(fontFamily=family),bodyLarge=t.bodyLarge.copy(fontFamily=family),bodyMedium=t.bodyMedium.copy(fontFamily=family),bodySmall=t.bodySmall.copy(fontFamily=family),labelLarge=t.labelLarge.copy(fontFamily=family),labelMedium=t.labelMedium.copy(fontFamily=family),labelSmall=t.labelSmall.copy(fontFamily=family)) }
 MaterialTheme(colorScheme=scheme,typography=type,shapes=Shapes(extraSmall=RoundedCornerShape(8.dp),small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(20.dp),large=RoundedCornerShape(28.dp),extraLarge=RoundedCornerShape(36.dp))){CompositionLocalProvider(LocalCategoryLabels provides categoryLabels,content=content)}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ChitScreen(vm:ChitViewModel,onScan:()->Unit,onExport:()->Unit,onNotificationPermission:()->Unit={}){
 val ui by vm.ui.collectAsStateWithLifecycle();val busy by vm.busy.collectAsStateWithLifecycle();val nano by vm.engine.status.collectAsStateWithLifecycle();val processing by vm.engine.processing.collectAsStateWithLifecycle();val preview by vm.previews.collectAsStateWithLifecycle();val answer by vm.answer.collectAsStateWithLifecycle();val notice by vm.notice.collectAsStateWithLifecycle()
 val input by vm.draft.collectAsStateWithLifecycle();val draftMessage by vm.draftMessage.collectAsStateWithLifecycle();val analyzing by vm.analyzing.collectAsStateWithLifecycle();val saving by vm.saving.collectAsStateWithLifecycle();val categoryError by vm.categoryError.collectAsStateWithLifecycle();val reviewRequest by vm.reviewRequest.collectAsStateWithLifecycle()
 var page by rememberSaveable{mutableStateOf("home")};var addSession by rememberSaveable{mutableIntStateOf(0)};val pageStates=rememberSaveableStateHolder();var addOrigin by rememberSaveable{mutableStateOf("home")};var importOrigin by rememberSaveable{mutableStateOf("home")};var editing by remember{mutableStateOf<Entry?>(null)};var previewIndex by remember{mutableStateOf<Int?>(null)};var budgetDialog by remember{mutableStateOf(false)}
 val snack=remember{SnackbarHostState()};val scope=rememberCoroutineScope();val keyboard=LocalSoftwareKeyboardController.current
 val back:()->Unit={page=when(page){"insights"->"home";"import"->addOrigin;"settings"->"home";"excluded"->"privacy";else->"settings"}}
 LaunchedEffect(page){vm.setDraftPageActive(page=="add")}
 LaunchedEffect(notice){if(notice.isNotBlank()){snack.showSnackbar(notice);vm.notice.value=""}}
 LaunchedEffect(reviewRequest,ui.entries,editing,page){val request=reviewRequest;if(request!=null&&editing==null&&page!="add"&&page!="import"){ui.entries.firstOrNull{it.sourceId==request}?.let{entry->page="home";previewIndex=null;editing=entry;vm.consumeReviewRequest()}}}
 BackHandler(page!="home"&&page!="add"&&page!="import",onBack=back)
 ChitTheme(ui.theme,ui.palette,ui.categoryLabels){
  ChitPageTransition(if(page=="add")"add:$addSession"else page){route->
   val screen=route.substringBefore(':')
   pageStates.SaveableStateProvider(route){
  Scaffold(containerColor=MaterialTheme.colorScheme.background,snackbarHost={if(LocalMotionPageActive.current)SnackbarHost(snack)},topBar={
   if(screen !in listOf("home","add","import","insights"))TopAppBar(title={Text(when(screen){"categories"->"Categories";"messages"->"Messages";"appearance"->"Appearance";"budget"->"Monthly budget";"privacy"->"Privacy & export";"excluded"->"Excluded entries";"intelligence"->"On-device intelligence";else->"Settings"})},navigationIcon={IconButton(onClick=back){ChitIcon("back",if(screen=="settings")"Back to home" else "Back")}},colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))
  },bottomBar={
   if(screen=="home"||screen=="insights")ChitNavigation(page=screen,onHome={page="home"},onInsights={page="insights"},onAdd={addOrigin=page;addSession++;vm.cancelDraft();page="add"},onImport={importOrigin=page;page="import"})
  }){padding->
   val layoutDirection=LocalLayoutDirection.current
   val floatingNavigation=screen=="home"||screen=="insights"
   val contentInsets=if(floatingNavigation)PaddingValues(start=padding.calculateStartPadding(layoutDirection),top=padding.calculateTopPadding(),end=padding.calculateEndPadding(layoutDirection))else padding
   if(screen=="add"){
    AddEntryScreen(draft=input,suggestions=preview,analyzing=analyzing,saving=saving,message=draftMessage,answer=answer,categoryLabels=ui.categoryLabels,categoryError=categoryError,
     onDraftChanged=vm::onDraftChanged,onAnalyze={vm.submit(input)},onSave={entries->keyboard?.hide();vm.saveDraftEntries(entries){pageStates.removeState(route);page=addOrigin}},
     onCancel={keyboard?.hide();vm.cancelDraft();pageStates.removeState(route);page=addOrigin},onAddCategory=vm::addCategory,onClearCategoryError=vm::clearCategoryError,onDismissAnswer={vm.answer.value=""},onImport={importOrigin="add";page="import"},modifier=Modifier.padding(padding).consumeWindowInsets(padding))
   }else if(screen=="import")StatementImportScreen(vm=vm,onClose={page=importOrigin},onEdit={editing=it;previewIndex=null},modifier=Modifier.padding(padding).consumeWindowInsets(padding))
   else if(screen=="insights")InsightsScreen(ui,Modifier.padding(contentInsets),bottomContentPadding=padding.calculateBottomPadding(),onEntryClick={editing=it;previewIndex=null})
   else if(screen=="home"){
    val month=LocalDate.now().withDayOfMonth(1).toString();val monthEntries=ui.entries.filter{it.status=="posted"&&it.date>=month&&it.date<=LocalDate.now().toString()};val spent=monthEntries.filter{it.direction=="out"}.sumOf{it.amount};val income=monthEntries.filter{it.direction=="in"}.sumOf{it.amount}
    LazyColumn(Modifier.fillMaxSize().padding(contentInsets),contentPadding=PaddingValues(start=20.dp,end=20.dp,top=12.dp,bottom=padding.calculateBottomPadding()+24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
     item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
      FilledTonalButton(onClick={budgetDialog=true},shape=RoundedCornerShape(28.dp),colors=ButtonDefaults.filledTonalButtonColors(containerColor=MaterialTheme.colorScheme.surfaceContainer,contentColor=MaterialTheme.colorScheme.onSurface)){Text("This month",style=MaterialTheme.typography.titleMedium);Spacer(Modifier.width(8.dp));ChitIcon("expand","Monthly budget")}
      FilledTonalIconButton(onClick={page="settings"},shape=CircleShape,modifier=Modifier.size(48.dp),colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){ChitIcon("settings","Settings")}
     }}
     item{BudgetOverview(ui.budget,spent,income){budgetDialog=true}}
     if(ui.pending>0||processing||ui.errors>0)item{Surface(modifier=Modifier.fillMaxWidth().clickable{page="messages"},shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainer){Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){ChitIcon("messages","Messages");Column(Modifier.weight(1f)){Text(if(processing)"Finding expenses in your messages…" else if(ui.errors>0)"Some messages need another try" else if(ui.paused)"Message import paused" else "${ui.pending} messages waiting",style=MaterialTheme.typography.titleSmall);Text("Tap to manage import",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};ChitIcon("chevron","Open messages")}}}
     val entries=sortEntriesByChronology(ui.entries.filter{it.status=="posted"||it.status=="review"})
     if(entries.isEmpty())item{EmptyState("Room for your first expense","Tap + to add an expense, or import expenses from your messages.","Import messages",onScan)}
     entries.groupBy{it.date}.forEach{(day,items)->
      item(key="day:$day"){Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(dayLabel(day),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(if(items.none{it.status=="posted"})"Not counted yet"else inr(items.filter{it.status=="posted"&&it.direction=="out"}.sumOf{it.amount})+(if(items.any{it.status=="review"})" confirmed"else""),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)};Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){Column{items.forEachIndexed{i,e->EntryRow(e,showDate=false){previewIndex=null;editing=e};if(i<items.lastIndex)HorizontalDivider(Modifier.padding(start=76.dp,end=16.dp),color=MaterialTheme.colorScheme.surface)}}}}}
     }
    }
   }else key(screen){SettingsContent(screen,ui,nano,busy,processing,Modifier.padding(padding),saving=saving,categoryError=categoryError,onAddCategory=vm::addCategory,onRenameCategory=vm::renameCategory,onClearCategoryError=vm::clearCategoryError,onNavigate={page=it},onSetting=vm::setting,onScan=onScan,onPause=vm::pause,onRetry=vm::retry,onExport=onExport,onNotificationPermission=onNotificationPermission,onIntelligence={scope.launch{if(nano.contains("Download",true))vm.engine.download()else vm.engine.check()}},onAdd={addOrigin="settings";addSession++;vm.cancelDraft();page="add"},onEdit={previewIndex=null;editing=it})}
  }
   }
  }
  editing?.let{e->Editor(e,saving=saving,categoryError=categoryError,onAddCategory=vm::addCategory,onClearCategoryError=vm::clearCategoryError,onDismiss={editing=null},onSave={updated,close->val i=previewIndex;if(i!=null){if(vm.previews.value.getOrNull(i)==e)vm.previews.value=vm.previews.value.toMutableList().apply{set(i,updated)}else vm.notice.value="This preview changed. Open it again to edit.";close()}else if(page=="import"&&updated.id==0L){vm.imports.updateEntry(e,updated);close()}else vm.save(updated){close()}},onDelete=if(e.id>0){{close->vm.delete(e){close()}}}else null)}
  if(budgetDialog)BudgetDialog(ui.budget,onDismiss={budgetDialog=false},onSave={vm.setting("budget",it.toString());budgetDialog=false})
  DuplicateSaveDialog(vm)
 }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SettingsContent(page:String,ui:UiState,nano:String,busy:Boolean,processing:Boolean,modifier:Modifier,saving:Boolean,categoryError:String,onAddCategory:(String,(String)->Unit)->Unit,onRenameCategory:(String,String,()->Unit)->Unit,onClearCategoryError:()->Unit,onNavigate:(String)->Unit,onSetting:(String,String)->Unit,onScan:()->Unit,onPause:()->Unit,onRetry:()->Unit,onExport:()->Unit,onNotificationPermission:()->Unit,onIntelligence:()->Unit,onAdd:()->Unit,onEdit:(Entry)->Unit){
 Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(top=8.dp,bottom=32.dp),verticalArrangement=Arrangement.spacedBy(24.dp)){
  when(page){
   "settings"->{
    PreferenceGroup("Preferences"){
     PreferenceRow("Monthly budget",inr(ui.budget),"budget"){onNavigate("budget")}
     PreferenceDivider()
     PreferenceRow("Appearance","${ui.theme.replaceFirstChar{it.uppercase()}} · ${ui.palette.replaceFirstChar{it.uppercase()}}","palette"){onNavigate("appearance")}
     PreferenceDivider()
     PreferenceRow("Categories","${ui.categoryLabels.size} categories","category"){onNavigate("categories")}
    }
    PreferenceGroup("Your data"){
     PreferenceRow("Messages",if(!ui.smsPermission)"Permission needed" else if(!ui.sms)"Incoming import off" else if(ui.pending>0)"${ui.pending} waiting to import" else "Import expenses from SMS","messages"){onNavigate("messages")}
     PreferenceDivider()
     PreferenceRow("Privacy & export","Your ledger stays on this phone","privacy"){onNavigate("privacy")}
    }
    PreferenceGroup("Tools"){
     PreferenceRow("Add an entry manually","Choose the amount, date and category","add",onClick=onAdd)
     PreferenceDivider()
     PreferenceRow("On-device intelligence",if(nano.contains("ready",true))"Ready" else "View status","spark"){onNavigate("intelligence")}
    }
   }
   "messages"->{
    Text("Find expenses in your bank and payment messages. You can check uncertain entries on your home screen before they affect your budget.",style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
    PreferenceGroup("Incoming messages"){
     Row(Modifier.fillMaxWidth().padding(20.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){Column(Modifier.weight(1f)){Text("Import new messages",style=MaterialTheme.typography.titleMedium);Text(if(!ui.smsPermission)"Allow SMS access to turn this on" else "New messages wait here until Chit is open",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};Switch(checked=ui.sms&&ui.smsPermission,onCheckedChange={onSetting("sms",if(it)"yes"else"no");if(it)onScan()})}
    }
    PreferenceGroup("Message alerts"){PreferenceRow("Message alert settings","Get a reminder when a payment message is waiting","notifications",onClick=onNotificationPermission)}
    PreferenceGroup("Message history"){
     Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
      Text(if(processing)"Importing messages…"else if(ui.paused&&ui.pending>0)"Import paused"else if(ui.pending>0)"${ui.pending} messages waiting"else if(ui.totalMessages==0)"Ready to import"else "Up to date",style=MaterialTheme.typography.titleLarge)
      Text(if(ui.totalMessages==0)"Read the messages already on your phone. Repeating an import won’t add the same message twice."else "${ui.totalMessages} received messages read",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
      if(ui.totalMessages>0){DetailLine("Recognized transactions","${ui.done}");DetailLine("Other messages","${ui.ignored}");DetailLine("Waiting","${ui.pending}");if(ui.errors>0)DetailLine("Need another try","${ui.errors}")}
      Button(onClick=onScan,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(ui.smsPermission)"Read all SMS"else"Allow SMS access")}
      if(ui.pending>0||processing)OutlinedButton(onClick=onPause,modifier=Modifier.fillMaxWidth()){Text(if(ui.paused)"Resume import"else"Pause import")}
      if(ui.errors>0){Text("Some messages couldn’t be read. Your existing entries are safe.",style=MaterialTheme.typography.bodySmall);TextButton(onClick=onRetry){Text("Retry ${ui.errors} messages")}}
     }
    }
    Text("Finance SMS is analyzed while Chit is open. Background alerts bring you back to review. You can leave at any time and continue later. Verification codes are skipped and their contents aren’t saved.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
   }
   "categories"->{
    var nameDialog by remember{mutableStateOf(false)};var editingCategory by remember{mutableStateOf<String?>(null)}
    Text("Create categories that fit the way you spend. Renaming a category updates its label on your existing entries.",style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
    Button(onClick={editingCategory=null;onClearCategoryError();nameDialog=true},modifier=Modifier.fillMaxWidth()){ChitIcon("add","Add");Spacer(Modifier.width(8.dp));Text("Create category")}
    val customs=ui.categoryLabels.filterKeys{it.startsWith("custom:")}
    if(customs.isNotEmpty())PreferenceGroup("Your categories"){customs.entries.forEachIndexed{i,(id,label)->PreferenceRow(label,"Rename category","category"){editingCategory=id;onClearCategoryError();nameDialog=true};if(i<customs.size-1)PreferenceDivider()}}
    PreferenceGroup("Built-in categories"){ui.categoryLabels.filterKeys{!it.startsWith("custom:")}.entries.forEachIndexed{i,(id,label)->Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){ChitIcon(id,label);Text(label,style=MaterialTheme.typography.bodyLarge)};if(i<categories.size-1)PreferenceDivider()}}
    if(nameDialog)CategoryNameDialog(initial=editingCategory?.let{ui.categoryLabels[it]}.orEmpty(),editingId=editingCategory,error=categoryError,saving=saving,onClearError=onClearCategoryError,onDismiss={nameDialog=false},onSubmit={name->val id=editingCategory;if(id==null)onAddCategory(name){nameDialog=false}else onRenameCategory(id,name){nameDialog=false}})
   }
   "appearance"->{
    Text("Choose how Chit looks on this phone.",style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
    PreferenceGroup("Theme"){Column(Modifier.padding(16.dp)){SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){listOf("system","light","dark").forEachIndexed{i,t->SegmentedButton(selected=ui.theme==t,onClick={onSetting("theme",t)},shape=SegmentedButtonDefaults.itemShape(i,3)){Text(t.replaceFirstChar{it.uppercase()})}}}}}
    PreferenceGroup("Color palette"){
     listOf("wallpaper" to "Your Android wallpaper colors","peony" to "Soft pink and warm surfaces","obsidian" to "Quiet neutrals and charcoal").forEachIndexed{i,(p,description)->
      Row(Modifier.fillMaxWidth().selectable(selected=ui.palette==p,onClick={onSetting("palette",p)},role=androidx.compose.ui.semantics.Role.RadioButton).padding(horizontal=20.dp,vertical=16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
       Surface(color=when(p){"peony"->Color(0xffd58aaa);"obsidian"->Color(0xff77727d);else->dynamicLightColorScheme(LocalContext.current).primary},shape=CircleShape,modifier=Modifier.size(36.dp)){}
       Column(Modifier.weight(1f)){Text(p.replaceFirstChar{it.uppercase()},style=MaterialTheme.typography.titleMedium);Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};RadioButton(selected=ui.palette==p,onClick=null)
      };if(i<2)PreferenceDivider()
     }
    }
   }
   "budget"->{
    var value by remember(ui.budget){mutableStateOf(paiseInput(ui.budget))};val valid=amountPaise(value)
    Text("Set a monthly spending limit. Confirmed expenses count toward it; income and entries waiting for your confirmation stay separate.",style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(value,{value=it},label={Text("Monthly budget")},prefix={Text("₹ ")},supportingText={Text(if(value.isNotBlank()&&valid==null)"Enter an amount greater than zero, with up to 2 decimal places."else "Resets at the start of each month")},isError=value.isNotBlank()&&valid==null,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,modifier=Modifier.fillMaxWidth())
    Button(onClick={valid?.let{onSetting("budget",it.toString());onNavigate("settings")}},enabled=valid!=null,modifier=Modifier.fillMaxWidth()){Text("Save budget")}
   }
   "privacy"->{
    PreferenceGroup("On this phone"){
     Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Your money is personal",style=MaterialTheme.typography.titleLarge);Text("Your ledger, entries and message analysis stay on this device. Chit doesn’t send them to a server.",style=MaterialTheme.typography.bodyMedium);Text("Original payment messages remain available with their entries so you can check the details. Verification-code contents aren’t saved.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
    PreferenceGroup("Manage your ledger"){
     PreferenceRow("Export ledger as CSV","Save a copy using Android’s file picker","download",onClick=onExport)
     PreferenceDivider()
     PreferenceRow("Excluded entries","${ui.entries.count{it.status=="excluded"}} entries · not counted in your budget","hide"){onNavigate("excluded")}
    }
    Text("Your export contains financial details. Choose where you save or share it.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
   }
   "excluded"->{
    Text("Excluded entries stay out of your budget. Open an entry to restore it or change its details.",style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
    val excluded=ui.entries.filter{it.status=="excluded"}
    if(excluded.isEmpty())Text("No excluded entries",style=MaterialTheme.typography.titleMedium)else Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){Column{excluded.forEachIndexed{i,e->EntryRow(e){onEdit(e)};if(i<excluded.lastIndex)PreferenceDivider()}}}
   }
   "intelligence"->{
    PreferenceGroup("Gemini Nano"){
     Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text(if(nano.contains("ready",true))"Ready on this device"else nano,style=MaterialTheme.typography.titleLarge);Text("Chit uses your phone’s on-device model to understand what you type and identify payment messages. Amounts and totals come from your records.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);OutlinedButton(onClick=onIntelligence,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(nano.contains("Download",true))"Download model"else"Check availability")}}
    }
    Text("Analysis runs while Chit is open. A model download may use your internet connection through Android’s AI service.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
 }
}
@Composable private fun PreferenceGroup(title:String,content:@Composable ColumnScope.()->Unit){Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text(title,Modifier.padding(start=16.dp),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary);Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){Column(Modifier.fillMaxWidth(),content=content)}}}
@Composable private fun PreferenceRow(title:String,subtitle:String,icon:String,onClick:()->Unit){Row(Modifier.fillMaxWidth().clickable(onClick=onClick).heightIn(min=80.dp).padding(horizontal=20.dp,vertical=16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){ChitIcon(icon,title);Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(title,style=MaterialTheme.typography.titleMedium);Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};ChitIcon("chevron","Open $title")}}
@Composable private fun PreferenceDivider(){HorizontalDivider(Modifier.padding(start=60.dp,end=20.dp),color=MaterialTheme.colorScheme.surface)}
@Composable private fun DetailLine(label:String,value:String){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(label,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value,style=MaterialTheme.typography.bodyMedium)}}
@Composable private fun CategoryNameDialog(initial:String,editingId:String?,error:String,saving:Boolean,onClearError:()->Unit,onDismiss:()->Unit,onSubmit:(String)->Unit){
 var name by remember(initial){mutableStateOf(initial)}
 val normalized=name.trim().replace(Regex("\\s+")," ");val labels=LocalCategoryLabels.current
 val localError=when{normalized.length>40->"Use 40 characters or fewer";normalized.any{it.isISOControl()}->"Use letters, numbers or punctuation";normalized.isNotEmpty()&&labels.any{(id,label)->id!=editingId&&label.equals(normalized,true)}->"A category with that name already exists";else->""}
 val message=localError.ifBlank{error};val valid=normalized.isNotEmpty()&&localError.isEmpty()
 AlertDialog(onDismissRequest={if(!saving)onDismiss()},title={Text(if(editingId==null)"Create category"else"Rename category")},text={OutlinedTextField(value=name,onValueChange={name=it;onClearError()},label={Text("Category name")},placeholder={Text("For example, Board games")},singleLine=true,isError=message.isNotBlank(),supportingText={Text(message.ifBlank{"Up to 40 characters"})},enabled=!saving,modifier=Modifier.fillMaxWidth())},confirmButton={TextButton(onClick={onSubmit(normalized)},enabled=valid&&!saving){Text(if(saving)"Saving…"else if(editingId==null)"Create"else"Save name")}},dismissButton={TextButton(onClick=onDismiss,enabled=!saving){Text("Cancel")}})
}

private fun paiseInput(value:Long)=value.toBigDecimal().movePointLeft(2).stripTrailingZeros().toPlainString()
@Composable private fun BudgetDialog(budget:Long,onDismiss:()->Unit,onSave:(Long)->Unit){var value by remember{mutableStateOf(paiseInput(budget))};val valid=amountPaise(value);AlertDialog(onDismissRequest=onDismiss,title={Text("Monthly budget")},text={OutlinedTextField(value,{value=it},label={Text("Amount")},prefix={Text("₹ ")},supportingText=if(value.isNotBlank()&&valid==null){{Text("Enter a valid amount greater than zero")}}else null,isError=value.isNotBlank()&&valid==null,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)},confirmButton={TextButton(onClick={valid?.let(onSave)},enabled=valid!=null){Text("Save budget")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})}

@Composable private fun BudgetOverview(budget:Long,spent:Long,income:Long,onClick:()->Unit){
 val colors=MaterialTheme.colorScheme;val remaining=budget-spent
 val progress by animateFloatAsState((spent.toFloat()/budget.coerceAtLeast(1)).coerceIn(0f,1f),label="Budget progress")
 Column(Modifier.fillMaxWidth().padding(top=10.dp,bottom=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Text(if(remaining>=0)"Left this month" else "Over this month",style=MaterialTheme.typography.titleMedium,color=colors.onSurfaceVariant)
  Text(inr(abs(remaining)),style=MaterialTheme.typography.displayLarge.copy(fontSize=58.sp,fontWeight=FontWeight.Normal,letterSpacing=(-2).sp),color=colors.onSurface,maxLines=1)
  Canvas(Modifier.fillMaxWidth().height(24.dp).semantics{contentDescription="${(progress*100).toInt()} percent of monthly budget spent"}){
   val path=Path();for(x in 0..size.width.toInt()){val y=size.height/2+sin(x/11f)*5; if(x==0)path.moveTo(x.toFloat(),y)else path.lineTo(x.toFloat(),y)}
   val end=size.width*progress
   drawLine(colors.primaryContainer,Offset(min(end+12f,size.width),size.height/2),Offset(size.width,size.height/2),strokeWidth=5f,cap=StrokeCap.Round)
   clipRect(right=end){drawPath(path,colors.primary,style=androidx.compose.ui.graphics.drawscope.Stroke(6f,cap=StrokeCap.Round))}
   drawCircle(colors.primary,3.5f,Offset(size.width,size.height/2))

  }
  val days=LocalDate.now().lengthOfMonth()-LocalDate.now().dayOfMonth+1
  Row(Modifier.fillMaxWidth().clickable(onClick=onClick).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Text("${inr(spent)} of ${inr(budget)} spent",Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant);Text("${inr(maxOf(0,remaining)/days)} a day",style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)}
  if(income>0)Text("${inr(income)} received this month",style=MaterialTheme.typography.bodySmall,color=colors.primary)

 }
}
@Composable private fun EntryRow(e:Entry,showDate:Boolean=true,onClick:()->Unit){
 Row(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(horizontal=14.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
  CategoryIcon(e.category)
  Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
   Text(e.title.ifBlank{"New entry"},style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
   Text((LocalCategoryLabels.current[e.category]?:"Other")+(if(showDate)" · ${dayLabel(e.date)}" else ""),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
   Text(entryTimeLabel(e),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
   if(e.status=="review")Text((when{e.note.contains("duplicate",true)->"Possible duplicate";e.category in listOf("other","people","")->"Choose a category";e.direction=="in"->"Review income";else->"Review expense"})+" · Not counted",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
  }
  Text((if(e.direction=="in")"+" else "")+inr(e.amount),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Medium,color=if(e.direction=="in")MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
 }
}
@Composable private fun CategoryIcon(category:String){
 val c=MaterialTheme.colorScheme
 val tone=when(category){"coffee","eat","groc","salary","refund"->c.primaryContainer;"ride","fuel","park","health"->c.tertiaryContainer;else->c.secondaryContainer}
 val ink=when(category){"coffee","eat","groc","salary","refund"->c.onPrimaryContainer;"ride","fuel","park","health"->c.onTertiaryContainer;else->c.onSecondaryContainer}
 val shape=when(category){"coffee","eat","fun","salary","refund"->ScallopShape(8);"groc","shop","health"->RoundedCornerShape(topStart=20.dp,topEnd=12.dp,bottomStart=12.dp,bottomEnd=20.dp);else->RoundedCornerShape(16.dp)}
 Surface(color=tone,contentColor=ink,shape=shape,modifier=Modifier.size(48.dp)){Box(contentAlignment=Alignment.Center){ChitIcon(category,LocalCategoryLabels.current[category]?:"Other")}}
}
private class ScallopShape(private val lobes:Int):Shape{
 override fun createOutline(size:Size,layoutDirection:LayoutDirection,density:Density):Outline{
  val path=Path();val cx=size.width/2;val cy=size.height/2;val radius=min(cx,cy)
  for(i in 0..180){val angle=2*PI*i/180;val r=radius*(.92+.08*cos(lobes*angle));val x=cx+(cos(angle)*r).toFloat();val y=cy+(sin(angle)*r).toFloat();if(i==0)path.moveTo(x,y)else path.lineTo(x,y)};path.close();return Outline.Generic(path)
 }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun PreviewDock(entries:List<Entry>,onEdit:(Int,Entry)->Unit,onUpdate:(Int,Entry)->Unit,onCancel:()->Unit){
 val colors=MaterialTheme.colorScheme
 Surface(modifier=Modifier.padding(horizontal=12.dp).fillMaxWidth().animateContentSize(),shape=RoundedCornerShape(topStart=32.dp,topEnd=32.dp,bottomStart=32.dp,bottomEnd=12.dp),color=colors.primaryContainer,contentColor=colors.onPrimaryContainer){
  Column(Modifier.heightIn(max=210.dp).verticalScroll(rememberScrollState()).padding(horizontal=18.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
   if(entries.size==1){val e=entries.single()
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
     Text(inr(e.amount),style=MaterialTheme.typography.displayMedium,fontWeight=FontWeight.Normal,modifier=Modifier.weight(1f),maxLines=1)
     SingleChoiceSegmentedButtonRow(Modifier.width(146.dp)){listOf("out" to "Spent","in" to "Got").forEachIndexed{i,(type,label)->SegmentedButton(selected=e.direction==type,onClick={onUpdate(0,e.copy(direction=type))},shape=SegmentedButtonDefaults.itemShape(i,2),icon={}){Text(label,style=MaterialTheme.typography.labelMedium)}}}
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
     Surface(color=colors.primary,contentColor=colors.onPrimary,shape=ScallopShape(4),modifier=Modifier.size(42.dp)){Box(contentAlignment=Alignment.Center){ChitIcon(e.category,LocalCategoryLabels.current[e.category]?:"Category")}}
     Text(e.title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f).clickable{onEdit(0,e)},maxLines=2,overflow=TextOverflow.Ellipsis)
     IconButton(onClick=onCancel){ChitIcon("close","Cancel preview")}
    }
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
     FilterChip(selected=false,onClick={onEdit(0,e)},label={Text(LocalCategoryLabels.current[e.category]?:"Other")},border=null,colors=FilterChipDefaults.filterChipColors(containerColor=colors.onPrimaryContainer.copy(alpha=.08f),labelColor=colors.onPrimaryContainer),shape=RoundedCornerShape(12.dp))
     FilterChip(selected=false,onClick={onEdit(0,e)},label={Text(dayLabel(e.date))},border=null,colors=FilterChipDefaults.filterChipColors(containerColor=colors.onPrimaryContainer.copy(alpha=.08f),labelColor=colors.onPrimaryContainer),shape=RoundedCornerShape(12.dp))
    }
   }else{
    Row(verticalAlignment=Alignment.CenterVertically){Text("Ready to add",style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f));IconButton(onClick=onCancel){ChitIcon("close","Cancel preview")}}
    Column{entries.forEachIndexed{i,e->Row(Modifier.fillMaxWidth().clickable{onEdit(i,e)}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){CategoryIcon(e.category);Column(Modifier.weight(1f)){Text(e.title,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis);Text("${LocalCategoryLabels.current[e.category]} · ${dayLabel(e.date)}",style=MaterialTheme.typography.bodySmall)};Text((if(e.direction=="in")"+" else "")+inr(e.amount),style=MaterialTheme.typography.titleLarge)}}}
   }
  }
 }
}
@Composable private fun AnswerDock(answer:String,onDismiss:()->Unit){Surface(modifier=Modifier.padding(horizontal=12.dp).fillMaxWidth(),shape=RoundedCornerShape(topStart=32.dp,topEnd=32.dp,bottomStart=32.dp,bottomEnd=12.dp),color=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer){Row(Modifier.heightIn(max=180.dp).padding(start=20.dp,end=8.dp,top=8.dp,bottom=8.dp),verticalAlignment=Alignment.Top){Text(answer,Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical=8.dp),style=MaterialTheme.typography.titleMedium);IconButton(onClick=onDismiss){ChitIcon("close","Dismiss answer")}}}}
@Composable private fun SettingsGroup(title:String,content:@Composable ColumnScope.()->Unit){
 Column(verticalArrangement=Arrangement.spacedBy(10.dp)){Text(title,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(start=16.dp,top=8.dp));Surface(shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)}}
}
@Composable private fun EmptyState(title:String,description:String,action:String,onClick:()->Unit){Column(Modifier.fillMaxWidth().padding(vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){Surface(shape=ScallopShape(8),color=MaterialTheme.colorScheme.primaryContainer,modifier=Modifier.size(72.dp)){Box(contentAlignment=Alignment.Center){ChitIcon("home","Your ledger")}};Text(title,style=MaterialTheme.typography.titleLarge);Text(description,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);FilledTonalButton(onClick){Text(action)}}}
private fun dayLabel(day:String):String=when(day){LocalDate.now().toString()->"Today";LocalDate.now().minusDays(1).toString()->"Yesterday";else->runCatching{LocalDate.parse(day).format(DateTimeFormatter.ofPattern("d MMM"))}.getOrDefault(day)}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Editor(entry:Entry,saving:Boolean,categoryError:String,onAddCategory:(String,(String)->Unit)->Unit,onClearCategoryError:()->Unit,onDismiss:()->Unit,onSave:(Entry,()->Unit)->Unit,onDelete:((()->Unit)->Unit)?){
 var title by remember(entry){mutableStateOf(entry.title)};var amount by remember(entry){mutableStateOf(if(entry.amount==0L)""else paiseInput(entry.amount))};var date by remember(entry){mutableStateOf(entry.date)};var cat by remember(entry){mutableStateOf(entry.category)};var direction by remember(entry){mutableStateOf(entry.direction)}
 var evidence by remember{mutableStateOf(false)};var delete by remember{mutableStateOf(false)};var exclude by remember{mutableStateOf(false)};var more by remember{mutableStateOf(false)};var categoryPicker by remember{mutableStateOf(false)};var createCategory by remember{mutableStateOf(false)};var datePicker by remember{mutableStateOf(false)};var editDetails by remember{mutableStateOf(entry.status!="review")};var discard by remember{mutableStateOf(false)}
 val labels=LocalCategoryLabels.current
 val review=entry.status=="review";val parsedAmount=amountPaise(amount);val valid=parsedAmount!=null&&title.isNotBlank()&&runCatching{LocalDate.parse(date)}.isSuccess
 var transactionTime by remember(entry){mutableStateOf(entry.transactionTime.orEmpty())};var paymentMethod by remember(entry){mutableStateOf(entry.paymentMethod)};var transactionRef by remember(entry){mutableStateOf(entry.transactionRef)};var details by remember(entry){mutableStateOf(entry.details)}
 val dirty=title!=entry.title||parsedAmount!=entry.amount||date!=entry.date||cat!=entry.category||direction!=entry.direction||transactionTime!=entry.transactionTime.orEmpty()||paymentMethod!=entry.paymentMethod||transactionRef!=entry.transactionRef||details!=entry.details
 val sheetScope=rememberCoroutineScope()
 var closing by remember{mutableStateOf(false)}
 val sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true,confirmValueChange={target->
  if(target==SheetValue.Hidden&&!closing&&(dirty||saving)){if(dirty&&!saving)discard=true;false}else true
 })
 val close:()->Unit={if(!closing){closing=true;sheetScope.launch{sheetState.hide();onDismiss()}}}
 val dismiss:()->Unit={if(!saving&&!closing){if(dirty)discard=true else close()}}
 val density=LocalDensity.current
 val windowHeight=with(density){androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp()}
 val safeTop=with(density){WindowInsets.safeDrawing.getTop(this).toDp()}
 val safeBottom=with(density){WindowInsets.safeDrawing.getBottom(this).toDp()}
 val dialogMaxHeight=(windowHeight-safeTop-safeBottom-32.dp).coerceAtLeast(120.dp)
 ModalBottomSheet(onDismissRequest=dismiss,sheetState=sheetState,dragHandle=null,contentWindowInsets={WindowInsets(0,0,0,0)}){
  // Keep the window's full constraints for anchoring; bound all chrome inside the sheet instead.
  BoxWithConstraints(Modifier.fillMaxWidth()){
   val sheetDensity=LocalDensity.current
   val dialogTop=with(sheetDensity){WindowInsets.statusBars.union(WindowInsets.displayCutout).getTop(this).toDp()}
   val availableHeight=(maxHeight-dialogTop-16.dp).coerceAtLeast(120.dp)
   Column(Modifier.fillMaxWidth().heightIn(max=availableHeight).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))){
    BottomSheetDefaults.DragHandle(modifier=Modifier.align(Alignment.CenterHorizontally).semantics{contentDescription="Drag handle"})
   Row(Modifier.fillMaxWidth().padding(start=24.dp,end=12.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically){Text(if(review)"What was this for?"else if(entry.status=="excluded")"Excluded entry"else if(entry.id>0)"Edit entry"else"Your entry",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f));if(entry.id>0)Box{IconButton(onClick={more=true},enabled=!saving){ChitIcon("more","More entry options")};DropdownMenu(expanded=more,onDismissRequest={more=false}){if(entry.status!="excluded")DropdownMenuItem(text={Text("Exclude from budget")},onClick={more=false;exclude=true},leadingIcon={ChitIcon("hide","Exclude")});if(onDelete!=null)DropdownMenuItem(text={Text("Delete entry",color=MaterialTheme.colorScheme.error)},onClick={more=false;delete=true},leadingIcon={ChitIcon("delete","Delete")})}};IconButton(onClick=dismiss,enabled=!saving){ChitIcon("close","Close entry")}}
   Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()).padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
    if(review){
     Column(verticalArrangement=Arrangement.spacedBy(4.dp)){Text(inr(parsedAmount?:entry.amount),style=MaterialTheme.typography.displaySmall);Text(title,style=MaterialTheme.typography.titleLarge);Text(readableDate(date),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);entry.occurredAt?.let{Text(receiptTime(entry,it),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
     Text("Not counted in your budget until you confirm.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
     val warning=when{entry.note.contains("duplicate",true)->"This payment may already be in your ledger. Compare it with the other entry before saving.";entry.note.contains("direction",true)||entry.note.contains("could not",true)->"Check the amount and whether you paid or received it before saving.";else->null}
     if(warning!=null)Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.tertiaryContainer){Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){ChitIcon("review","Check this payment");Text(warning,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onTertiaryContainer)}}
    }
    Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh,onClick={categoryPicker=true},enabled=!saving){Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){CategoryIcon(cat);Column(Modifier.weight(1f)){Text("Category",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(LocalCategoryLabels.current[cat]?:"Other",style=MaterialTheme.typography.titleMedium)};ChitIcon("expand","Choose category")}}
    if(review)TextButton(onClick={editDetails=!editDetails},enabled=!saving){Text(if(editDetails)"Hide payment details"else"Edit payment details")}
    if(editDetails){
     OutlinedTextField(title,{title=it},label={Text("Description")},isError=title.isBlank(),supportingText=if(title.isBlank()){{Text("Give this entry a name")}}else null,modifier=Modifier.fillMaxWidth(),singleLine=true,enabled=!saving)
     OutlinedTextField(amount,{amount=it},label={Text("Amount")},prefix={Text("₹ ")},isError=amount.isNotBlank()&&parsedAmount==null,supportingText=if(amount.isNotBlank()&&parsedAmount==null){{Text("Use an amount greater than zero, with up to 2 decimal places")}}else null,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth(),singleLine=true,enabled=!saving)
     SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){listOf("out" to "Expense","in" to "Income").forEachIndexed{i,(key,label)->SegmentedButton(selected=direction==key,onClick={direction=key},shape=SegmentedButtonDefaults.itemShape(i,2),enabled=!saving){Text(label)}}}
     Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainerLow,onClick={datePicker=true},enabled=!saving){Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){ChitIcon("calendar","Date");Column(Modifier.weight(1f)){Text("Date",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(readableDate(date),style=MaterialTheme.typography.bodyLarge)};ChitIcon("edit","Change date")}}
    }
    if(editDetails){
     var optionalExpanded by remember(entry){mutableStateOf(entry.transactionTime!=null||entry.paymentMethod.isNotBlank()||entry.transactionRef.isNotBlank()||entry.details.isNotBlank())}
     TextButton(onClick={optionalExpanded=!optionalExpanded}){Text(if(optionalExpanded)"Hide extra details"else"Add time, payment method or note")}
     if(optionalExpanded){
      OutlinedTextField(transactionTime,{transactionTime=it},label={Text("Transaction time")},placeholder={Text("HH:mm")},singleLine=true,modifier=Modifier.fillMaxWidth(),isError=transactionTime.isNotBlank()&&runCatching{java.time.LocalTime.parse(transactionTime)}.isFailure)
      OutlinedTextField(paymentMethod,{paymentMethod=it},label={Text("Payment method")},singleLine=true,modifier=Modifier.fillMaxWidth())
      OutlinedTextField(transactionRef,{transactionRef=it},label={Text("Reference")},singleLine=true,modifier=Modifier.fillMaxWidth())
      OutlinedTextField(details,{details=it},label={Text("Note")},modifier=Modifier.fillMaxWidth(),maxLines=3)
     }
    }
    if(entry.source.isNotBlank()){
     Row(Modifier.fillMaxWidth().clickable{evidence=!evidence}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){ChitIcon("messages","Original source");Text(if(evidence)"Hide original ${if(entry.sourceId?.startsWith("sms:")==true)"message"else"text"}"else"View original ${if(entry.sourceId?.startsWith("sms:")==true)"message"else"text"}",Modifier.weight(1f).padding(horizontal=12.dp),style=MaterialTheme.typography.labelLarge);ChitIcon("expand","Expand source")}
     if(evidence)Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){if(entry.sender.isNotBlank())Text(entry.sender,style=MaterialTheme.typography.labelLarge);entry.occurredAt?.let{stamp->Text((if(entry.sourceId?.startsWith("sms:")==true)"SMS received "else"Recorded ")+java.time.Instant.ofEpochMilli(stamp).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a")),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};SelectionContainerCompat(entry.source)}}
    }
    Spacer(Modifier.height(4.dp))
   }
   Surface(color=MaterialTheme.colorScheme.surface){Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=24.dp,vertical=12.dp)){
    Button(onClick={onSave(entry.copy(title=title.trim(),amount=parsedAmount!!,date=date,category=cat,direction=direction,status="posted",transactionTime=transactionTime.ifBlank{null},paymentMethod=paymentMethod.trim(),transactionRef=transactionRef.trim(),details=details.trim()),close)},enabled=valid&&(transactionTime.isBlank()||runCatching{java.time.LocalTime.parse(transactionTime)}.isSuccess)&&!saving&&!closing,modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)){if(saving){CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp);Spacer(Modifier.width(10.dp))};Text(if(entry.status=="excluded")"Restore ${if(direction=="in")"income"else"expense"}"else if(review)"Save ${if(direction=="in")"income"else"expense"}"else if(entry.id>0)"Save changes"else"Save entry")}
   }}
   }
  }
 }
 if(categoryPicker)AlertDialog(onDismissRequest={categoryPicker=false},title={Text("Choose category")},text={LazyColumn(Modifier.heightIn(max=minOf(440.dp,(dialogMaxHeight-160.dp).coerceAtLeast(80.dp)))){items(labels.toList()){(key,name)->Row(Modifier.fillMaxWidth().selectable(selected=cat==key,onClick={cat=key;categoryPicker=false},role=androidx.compose.ui.semantics.Role.RadioButton).padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){ChitIcon(key,name);Text(name,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge);RadioButton(selected=cat==key,onClick=null)}}}},confirmButton={TextButton(onClick={categoryPicker=false;onClearCategoryError();createCategory=true}){Text("Create category")}},dismissButton={TextButton(onClick={categoryPicker=false}){Text("Cancel")}})
 if(createCategory)CategoryNameDialog(initial="",editingId=null,error=categoryError,saving=saving,onClearError=onClearCategoryError,onDismiss={createCategory=false;categoryPicker=true},onSubmit={name->onAddCategory(name){id->cat=id;createCategory=false}})
 if(datePicker){val initial=runCatching{LocalDate.parse(date).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()}.getOrNull();val picker=rememberDatePickerState(initialSelectedDateMillis=initial);DatePickerDialog(onDismissRequest={datePicker=false},modifier=Modifier.heightIn(max=dialogMaxHeight),confirmButton={TextButton(onClick={picker.selectedDateMillis?.let{date=java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()};datePicker=false},enabled=picker.selectedDateMillis!=null){Text("Set date")}},dismissButton={TextButton(onClick={datePicker=false}){Text("Cancel")}}){DatePicker(state=picker)}}
 if(delete)AlertDialog(onDismissRequest={delete=false},title={Text("Delete this entry?")},text={Text("This can’t be undone. Importing messages again won’t bring this entry back.")},confirmButton={TextButton(onClick={delete=false;onDelete?.invoke(close)},enabled=!saving){Text("Delete",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={delete=false}){Text("Keep entry")}})
 if(exclude)AlertDialog(onDismissRequest={exclude=false},title={Text("Exclude from your budget?")},text={Text("This entry will move to Excluded entries in Settings. You can restore it at any time.")},confirmButton={TextButton(onClick={exclude=false;onSave(entry.copy(status="excluded"),close)},enabled=!saving){Text("Exclude")}},dismissButton={TextButton(onClick={exclude=false}){Text("Cancel")}})
 if(discard)AlertDialog(onDismissRequest={discard=false},title={Text("Discard your changes?")},text={Text("Your changes to this entry haven’t been saved.")},confirmButton={TextButton(onClick={discard=false;close()}){Text("Discard")}},dismissButton={TextButton(onClick={discard=false}){Text("Keep editing")}})
}
private fun receiptTime(entry:Entry,stamp:Long):String{val local=java.time.Instant.ofEpochMilli(stamp).atZone(java.time.ZoneId.systemDefault());val day=if(local.toLocalDate()==LocalDate.now())"today"else local.format(DateTimeFormatter.ofPattern("d MMM"));return (if(entry.sourceId?.startsWith("sms:")==true)"SMS received "else"Recorded ")+day+", "+local.format(DateTimeFormatter.ofPattern("h:mm a")).lowercase()}
private fun readableDate(day:String)=runCatching{LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy"))}.getOrDefault(day)

@Composable private fun SelectionContainerCompat(text:String){androidx.compose.foundation.text.selection.SelectionContainer{Text(text,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
@Composable private fun ChitIcon(kind:String,label:String){
 val drawable=when(kind){"category"->R.drawable.ic_symbol_category;"chevron"->R.drawable.ic_symbol_chevron;"messages"->R.drawable.ic_symbol_messages;"palette"->R.drawable.ic_symbol_palette;"privacy"->R.drawable.ic_symbol_privacy;"budget"->R.drawable.ic_symbol_budget;"download"->R.drawable.ic_symbol_download;"hide"->R.drawable.ic_symbol_hide;"notifications"->R.drawable.ic_symbol_notifications;"more"->R.drawable.ic_symbol_more;"delete"->R.drawable.ic_symbol_delete;"back"->R.drawable.ic_symbol_back;"person"->R.drawable.ic_symbol_person;"expand"->R.drawable.ic_symbol_expand;"home"->R.drawable.ic_symbol_home;"review"->R.drawable.ic_symbol_review;"settings"->R.drawable.ic_symbol_settings;"send"->R.drawable.ic_symbol_send;"spark"->R.drawable.ic_symbol_spark;"calendar"->R.drawable.ic_symbol_calendar;"add"->R.drawable.ic_symbol_add;"edit"->R.drawable.ic_symbol_edit;"close"->R.drawable.ic_symbol_close;"check"->R.drawable.ic_symbol_check;"coffee"->R.drawable.ic_symbol_coffee;"eat"->R.drawable.ic_symbol_eat;"groc"->R.drawable.ic_symbol_groc;"ride"->R.drawable.ic_symbol_ride;"fuel"->R.drawable.ic_symbol_fuel;"park"->R.drawable.ic_symbol_park;"rent"->R.drawable.ic_symbol_rent;"bill"->R.drawable.ic_symbol_bill;"fun"->R.drawable.ic_symbol_fun;"shop"->R.drawable.ic_symbol_shop;"health"->R.drawable.ic_symbol_health;"people"->R.drawable.ic_symbol_people;"salary"->R.drawable.ic_symbol_salary;"refund"->R.drawable.ic_symbol_refund;"income"->R.drawable.ic_symbol_income;else->R.drawable.ic_symbol_category}
 Icon(painter=androidx.compose.ui.res.painterResource(drawable),contentDescription=label,modifier=Modifier.size(24.dp))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun ChitNavigation(page:String,onHome:()->Unit,onInsights:()->Unit,onAdd:()->Unit,onImport:()->Unit){
 val colors=MaterialTheme.colorScheme
 val bar=colors.surfaceContainer
 val ink=colors.onSurfaceVariant
 val accent=colors.primaryContainer
 val onAccent=colors.onPrimaryContainer
 // Reserve the raised action's entire bounds, including its 48dp touch target.
 Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=12.dp).padding(top=8.dp,bottom=8.dp)){
  Box(Modifier.fillMaxWidth().height(108.dp)){
   Box(Modifier.fillMaxWidth().height(80.dp).align(Alignment.BottomCenter).clip(RoundedCornerShape(28.dp)).background(bar).pointerInput(Unit){detectTapGestures{}})
   Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter).height(80.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
    NavigationDestination("Home",page=="home",R.drawable.ic_symbol_home,onHome,Modifier.weight(1f),colors.primary,colors.onPrimary,ink)
    Spacer(Modifier.width(96.dp))
    NavigationDestination("Insights",page=="insights",R.drawable.ic_insights,onInsights,Modifier.weight(1f),colors.primary,colors.onPrimary,ink)
   }
   Box(Modifier.align(Alignment.TopCenter).size(64.dp).clip(AddDiamond).background(accent)
    .combinedClickable(onClick=onAdd,onLongClick=onImport,onLongClickLabel="Import statement",role=androidx.compose.ui.semantics.Role.Button)
    .semantics{contentDescription="Add entry. Hold to import a statement"},contentAlignment=Alignment.Center){
     Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_symbol_add),null,Modifier.size(28.dp),tint=onAccent)
   }
  }
 }
}
@Composable private fun NavigationDestination(label:String,selected:Boolean,icon:Int,onClick:()->Unit,modifier:Modifier,accent:Color,onAccent:Color,ink:Color){
 val fill by androidx.compose.animation.animateColorAsState(if(selected)accent else Color.Transparent,animationSpec=androidx.compose.animation.core.tween(160),label="Navigation selection")
 Column(modifier.heightIn(min=60.dp).clip(RoundedCornerShape(20.dp))
  .selectable(selected=selected,onClick=onClick,role=androidx.compose.ui.semantics.Role.Tab)
  .padding(horizontal=4.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp,Alignment.CenterVertically)){
  Box(Modifier.size(width=48.dp,height=30.dp).clip(RoundedCornerShape(12.dp)).background(fill),contentAlignment=Alignment.Center){
   Icon(androidx.compose.ui.res.painterResource(icon),null,Modifier.size(22.dp),tint=if(selected)onAccent else ink)
  }
  Text(label,style=MaterialTheme.typography.labelMedium,fontWeight=if(selected)FontWeight.SemiBold else FontWeight.Normal,color=if(selected)accent else ink,maxLines=1)
 }
}
private val AddDiamond=object:Shape{
 override fun createOutline(size:Size,layoutDirection:LayoutDirection,density:Density):Outline{
  val w=size.width;val h=size.height
  return Outline.Generic(Path().apply{
   moveTo(w*.40f,h*.04f);quadraticTo(w*.52f,-h*.04f,w*.63f,h*.06f)
   lineTo(w*.96f,h*.40f);quadraticTo(w*1.04f,h*.52f,w*.94f,h*.64f)
   lineTo(w*.60f,h*.96f);quadraticTo(w*.48f,h*1.04f,w*.36f,h*.94f)
   lineTo(w*.04f,h*.60f);quadraticTo(-w*.04f,h*.48f,w*.06f,h*.36f);close()
  })
 }
}
