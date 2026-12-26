package dev.goutham.chit
// Replaced by the reader branch.
internal fun plainReading(text:String,labels:Map<String,String>,payees:List<String>,today:java.time.LocalDate=java.time.LocalDate.now()):org.json.JSONObject?=null
internal fun suggestCategories(entry:Entry,history:List<Entry>,labels:Map<String,String>,limit:Int=4):List<String> =listOf(entry.category)
