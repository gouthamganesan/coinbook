package dev.goutham.chit

import kotlinx.coroutines.*

/** Debounces edits and only delivers results for the current, foreground draft. */
internal class DraftAnalyzer<T>(
 private val scope: CoroutineScope,
 private val analyze: suspend (String) -> T,
 private val onResult: (String, T) -> Unit,
 private val onError: (Exception) -> Unit,
 private val onAnalyzing: (Boolean) -> Unit,
 private val eligible: (String) -> Boolean,
 private val pauseMillis: Long = 1000,
) {
 private var job: Job? = null
 private var revision = 0L
 private var text = ""
 private var active = false
 private var settled: String? = null

 fun update(value: String) {
  if (value == text) return
  invalidate()
  text = value
  settled = null
  schedule(pauseMillis)
 }

 fun setActive(value: Boolean) {
  if (value == active) return
  active = value
  if (value) schedule(pauseMillis) else invalidate()
 }

 fun submit(value: String) {
  if (value.isBlank()) return
  invalidate()
  text = value
  settled = null
  schedule(0, force = true)
 }

 fun dismiss() { invalidate(); settled = text }

 private fun invalidate() {
  revision++
  job?.cancel()
  job = null
  onAnalyzing(false)
 }

 private fun schedule(wait: Long, force: Boolean = false) {
  if (!active || settled == text || text.isBlank() || (!force && !eligible(text))) return
  val version = revision
  val snapshot = text
  job = scope.launch {
   try {
    delay(wait)
    if (version != revision || !active) return@launch
    onAnalyzing(true)
    val result = analyze(snapshot)
    // Also guard against an underlying inference API that completes after cancellation.
    if (version == revision && active) {
     settled = snapshot
     onResult(snapshot, result)
    }
   } catch (error: TimeoutCancellationException) {
    if (version == revision && active) { settled = snapshot; onError(error) }
   } catch (error: CancellationException) {
    throw error
   } catch (error: Exception) {
    if (version == revision && active) { settled = snapshot; onError(error) }
   } finally {
    if (version == revision) onAnalyzing(false)
   }
  }
 }
}
