package dev.goutham.chit

import org.junit.Assert.*
import org.junit.Test

class PayeeNameTest {
 private val sent="Sent Rs.250.00\nFrom HDFC Bank A/C *0000\nTo RAMESH P\nOn 25/12/26\nRef 400000000000\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7000000000\n"
 private fun e(title:String,source:String=sent,id:String?="sms:a")=Entry(amount=25000,title=title,sourceId=id,source=source)
 @Test fun amountTitlesTakeThePayeeLine(){
  for(t in listOf("Sent Rs.250.00","Uncertain transaction","From HDFC Bank A/C *0000\n","₹250"))assertEquals(t,"RAMESH P",e(t).withPayee().title)
 }
 @Test fun realNamesAndTypedEntriesAreLeftAlone(){
  for(t in listOf("Zepto","Apollo Pharmacy","IMPS"))assertEquals(t,e(t).withPayee().title)
  assertEquals("Sent Rs.250.00",e("Sent Rs.250.00",id=null).withPayee().title)
 }
 @Test fun accountsAndHelplinesAreNotNames(){
  assertNull(payeeInMessage("INR 50 sent from Bank A/c XX1111 on 01-12-26\nTo A/c xxxxxxxxxx2222\nRef-1\nNot you?Call 18000000000/SMS BLOCK UPI to 7000000000"))
  assertNull(payeeInMessage("Rs.50 credited from VPA someone@okbank"))
  assertEquals("Vibrant Shop",payeeInMessage("Money Deposited~INR 1,000.00~To Vibrant Shop~Txn No: AB1~On 01-12-2026"))
 }
}
