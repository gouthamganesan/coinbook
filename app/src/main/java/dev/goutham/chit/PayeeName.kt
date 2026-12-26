package dev.goutham.chit

private val hollowTitles=setOf("","transaction","uncertain transaction","bank transaction","credit alert!")
private val amountTitle=Regex("(?i)\\b(?:rs\\.?|inr)\\s*[0-9]|₹\\s*[0-9]|\\ba/c\\b")
private val toLine=Regex("(?im)(?:^|~)\\s*to\\s*[: ]\\s*([^\\n~]+?)\\s*(?=$|~)")
private val notAName=Regex("(?i)\\b(?:a/c|acct|account|vpa)\\b|x{3,}|@|[0-9]{5,}|\\bblock\\b")
/** The payee a bank states on its own "To NAME" line, or null when the message has no such line. */
internal fun payeeInMessage(source:String):String?=toLine.findAll(source).map{it.groupValues[1].trim().trimEnd('.',',')}.firstOrNull{it.length in 2..60&&it.any(Char::isLetter)&&!notAName.containsMatchIn(it)}
/** Repairs names like "Sent Rs.250.00" for bank messages. A title that already says something is never replaced. */
internal fun Entry.withPayee():Entry{
 if(sourceId?.startsWith("sms:")!=true)return this
 val hollow=title.trim().lowercase() in hollowTitles||amountTitle.containsMatchIn(title)
 return if(hollow)payeeInMessage(source)?.let{copy(title=it)}?:this else this
}
