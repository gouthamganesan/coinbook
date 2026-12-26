package dev.goutham.chit

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

// This gate is deliberately local. Nano runs only when the activity is resumed.
internal fun incomingFinanceCandidate(body:String):Boolean =
 isFinancialSms(body) && moneyEvidence(body).any{!balanceEvidence(body,it)}

internal object SmsNotifications {
 private const val CHANNEL="finance_messages"
 // One replacing notification groups pending incoming candidates without alert spam.
 private const val PENDING_ID=4101
 fun show(context:Context,sourceId:String){
  if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
  val manager=context.getSystemService(NotificationManager::class.java)
  if(!manager.areNotificationsEnabled())return
  manager.createNotificationChannel(NotificationChannel(CHANNEL,"Finance message review",NotificationManager.IMPORTANCE_DEFAULT).apply{
   description="Private reminders to open Chit and analyze new finance messages"
   lockscreenVisibility=Notification.VISIBILITY_PRIVATE
  })
  val open=Intent(context,MainActivity::class.java).apply{
   flags=Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
   putExtra("review_sms",sourceId)
  }
  val pending=PendingIntent.getActivity(context,0,open,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  val generic=Notification.Builder(context,CHANNEL)
   .setSmallIcon(R.drawable.chit_icon_monochrome)
   .setContentTitle("Chit")
   .setContentText("Open Chit to review a new finance message.")
   .setContentIntent(pending).setAutoCancel(true)
   .setVisibility(Notification.VISIBILITY_PRIVATE)
   .setOnlyAlertOnce(true)
  // No sender, SMS content, amount, account number or merchant is exposed.
  manager.notify(PENDING_ID,generic.build())
 }
 fun clear(context:Context){context.getSystemService(NotificationManager::class.java).cancel(PENDING_ID)}
}
