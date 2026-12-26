package dev.goutham.chit

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.content.Intent
import android.provider.Settings
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.*
import kotlinx.coroutines.*
import org.json.JSONObject

class MainActivity:ComponentActivity(){
 private val vm by lazy{ViewModelProvider(this)[ChitViewModel::class.java]}
 private var migrationWeb:WebView?=null
 private val permissions=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){
  if(checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED)vm.scan() else vm.say("SMS permission is off. Typing still works.")
 }
 private val notificationPermission=registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted->
  vm.say(if(granted)"Alerts are on" else "Alerts are off. Messages are still read when you open the app.")
 }
 private fun enableMessageAlerts(){
  if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) && vm.store.readSetting("notifications_requested")=="yes"){
   startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
  }else if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
   vm.store.setting("notifications_requested","yes")
   notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
  }else{
   startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
  }
 }
 private val export=registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){uri->if(uri!=null)lifecycleScope.launch(Dispatchers.IO){try{contentResolver.openOutputStream(uri)?.use{it.write(vm.store.csv().toByteArray())};vm.say("CSV saved")}catch(_:Exception){vm.say("Could not save CSV. Please retry.")}}}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);enableEdgeToEdge();handleReviewIntent(intent)
  setContent{CoinbookApp(vm,PhoneActions(::scan,{export.launch("coinbook-ledger.csv")},::enableMessageAlerts))}
  migrate()
  lifecycleScope.launch{repeatOnLifecycle(Lifecycle.State.RESUMED){
   launch{vm.engine.check();if(vm.store.readSetting("scan_requested")=="yes"&&checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED)vm.scan()}
   launch{while(isActive){if(vm.store.readSetting("migrated")=="yes"&&!vm.busy.value)vm.engine.drain();delay(1500)}}
  }}
 }
 private fun scan(){if(checkSelfPermission(Manifest.permission.READ_SMS)!=PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.RECEIVE_SMS)!=PackageManager.PERMISSION_GRANTED)permissions.launch(arrayOf(Manifest.permission.READ_SMS,Manifest.permission.RECEIVE_SMS)) else vm.scan()}
 @Suppress("SetJavaScriptEnabled")
 private fun migrate(){if(vm.store.readSetting("migrated")=="yes")return
  val web=WebView(this);migrationWeb=web;web.settings.apply{javaScriptEnabled=true;domStorageEnabled=true;allowFileAccess=false;allowContentAccess=false;blockNetworkLoads=true}
  web.webViewClient=object:WebViewClient(){
   override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=true
   override fun shouldInterceptRequest(view:WebView,request:WebResourceRequest)=WebResourceResponse("text/html","UTF-8","<html><body></body></html>".byteInputStream())
   override fun onPageFinished(view:WebView,url:String){view.evaluateJavascript("JSON.stringify({ledger:localStorage.getItem('chit-ledger'),theme:localStorage.getItem('chit-theme'),wall:localStorage.getItem('chit-wall')})"){encoded->
    lifecycleScope.launch{try{val decoded=org.json.JSONTokener(encoded).nextValue() as String;withContext(Dispatchers.IO){vm.store.migrate(decoded)};vm.say("Your ledger and preferences are ready");if(checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED)vm.scan()}catch(_:Exception){vm.say("Previous ledger could not be imported. It remains saved; reopen the app to retry.")}finally{web.destroy();migrationWeb=null}}
   }}
  };web.loadUrl("https://appassets.androidplatform.net/index.html")
 }
 private fun handleReviewIntent(incoming:Intent?){
  incoming?.getStringExtra("review_sms")?.takeIf{it.startsWith("sms:")}?.let{sourceId->
   vm.requestReview(sourceId)
   incoming.removeExtra("review_sms")
  }
 }
 override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);handleReviewIntent(intent)}
 override fun onResume(){super.onResume();SmsNotifications.clear(this);vm.setDraftActive(true)}
 override fun onPause(){vm.cancelInference();super.onPause()}
 override fun onDestroy(){migrationWeb?.destroy();migrationWeb=null;super.onDestroy()}
}
