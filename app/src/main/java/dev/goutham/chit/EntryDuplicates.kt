package dev.goutham.chit

import java.time.LocalTime
import java.util.Locale

enum class EntryDuplicateKind { SAME_SOURCE, SAME_REFERENCE, LIKELY }
data class EntryDuplicate(val kind:EntryDuplicateKind,val existing:Entry) {
 val blocking:Boolean get()=kind!=EntryDuplicateKind.LIKELY
 val message:String get()=if(blocking)"This transaction is already recorded." else "An entry with this amount and date may already be recorded. Check it before adding another."
}
class EntryDuplicateException(val candidate:Entry,val duplicate:EntryDuplicate,val conflicts:List<Pair<Entry,EntryDuplicate>> = listOf(candidate to duplicate)):IllegalArgumentException(duplicate.message)

/** Require a useful reference, not a short card suffix, masked account or generic label. */
internal fun normalizedEntryReference(raw:String):String? {
 val clean=raw.trim().replace(Regex("(?i)^(?:(?:upi|utr|rrn|ref(?:erence)?|transaction|txn)(?:\\s*(?:id|no|number|ref))?[\\s:#.=-]*)+"),"").uppercase(Locale.ROOT).filter{it.isLetterOrDigit()}
 return clean.takeIf{it.length in 8..40&&it.count(Char::isDigit)>=2&&it.toSet().size>1&&!Regex("X{3,}|[*•]").containsMatchIn(raw.uppercase(Locale.ROOT))}
}
internal fun entryReference(entry:Entry):String? = normalizedEntryReference(entry.transactionRef) ?: reference(entry.source)?.let(::normalizedEntryReference) ?: Regex("(?i)\\b(?:UTR|RRN|UPI(?:\\s+Ref)?|Ref(?:erence)?(?:\\s*(?:No|ID))?|Txn(?:\\s*(?:No|ID))?)[\\s:#.=]+([A-Z0-9][A-Z0-9-]{7,45})").findAll(entry.source).mapNotNull{normalizedEntryReference(it.groupValues[1])}.firstOrNull()
private fun knownEntryTime(entry:Entry):LocalTime?=entry.transactionTime?.let{runCatching{LocalTime.parse(it)}.getOrNull()}
private fun merchantTokens(title:String):Set<String> = title.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+")," ").split(' ').filter{it.length>=3&&it !in setOf("paid","payment","purchase","from","for","the","via","upi","card","cash","pvt","ltd","limited","private","transaction")}.toSet()
private fun merchantOverlap(a:String,b:String):Boolean {
 val left=merchantTokens(a);val right=merchantTokens(b);if(left.isEmpty()||right.isEmpty())return false
 if(left==right)return true
 val shared=left intersect right
 return shared.size>=2 || (minOf(left.size,right.size)==1&&shared.any{it.length>=5})
}
/** A bank message names the original merchant, which split parts may have renamed. */
private fun merchantTitles(entry:Entry)=listOfNotNull(entry.title,entry.splitTitle)
/** Strong identity wins over inconsistent dates/times; likely matching never silently merges records. */
fun entryDuplicate(candidate:Entry,existing:Entry):EntryDuplicate? {
 if(candidate.id>0&&candidate.id==existing.id)return null
 if(candidate.splitId!=null&&candidate.splitId==existing.splitId)return null
 if(!candidate.sourceId.isNullOrBlank()&&candidate.sourceId==existing.sourceId)return EntryDuplicate(EntryDuplicateKind.SAME_SOURCE,existing)
 if(candidate.paid!=existing.paid||candidate.direction!=existing.direction)return null
 val a=entryReference(candidate);val b=entryReference(existing)
 if(a!=null&&b!=null)return if(a==b)EntryDuplicate(EntryDuplicateKind.SAME_REFERENCE,existing)else null
 // Excluded entries express the user's decision and do not contribute to a double-count risk.
 if(candidate.status=="excluded"||existing.status=="excluded"||candidate.date!=existing.date)return null
 val at=knownEntryTime(candidate);val bt=knownEntryTime(existing)
 if(at!=null&&bt!=null&&at!=bt)return null
 fun bankSource(e:Entry)=e.sourceId?.let{it.startsWith("sms:")||it.startsWith("import:")}==true
 // Older typed/legacy rows may carry an ID even though they are not a current bank source.
 val manualAgainstBank=bankSource(candidate)!=bankSource(existing)
 return if(manualAgainstBank||merchantTitles(candidate).any{a->merchantTitles(existing).any{b->merchantOverlap(a,b)}})EntryDuplicate(EntryDuplicateKind.LIKELY,existing)else null
}
/** Sure enough to leave out without asking: a shop's own message or a typed entry, and the bank's message for the same payment. */
internal fun isCertainDuplicate(a:Entry,b:Entry)=(bankSender(a.sender)!=null)!=(bankSender(b.sender)!=null)&&merchantTitles(a).any{x->merchantTitles(b).any{y->merchantOverlap(x,y)}}
private val duplicateOf=Regex("^Duplicate of an existing entry \\(ID (\\d+)\\)\\.")
internal fun Entry.asDuplicateOf(id:Long)=copy(status="excluded",note="Duplicate of an existing entry (ID $id). "+note)
/** The entry this one repeats, while it is still left out for that reason. */
internal fun originalOf(e:Entry,entries:List<Entry>):Entry?=e.takeIf{it.status=="excluded"}?.let{duplicateOf.find(it.note)}?.groupValues?.get(1)?.toLongOrNull()?.let{id->entries.firstOrNull{it.id==id}}
fun findEntryDuplicate(candidate:Entry,existing:List<Entry>):EntryDuplicate?=existing.mapNotNull{entryDuplicate(candidate,it)}.minByOrNull{it.kind.ordinal}
