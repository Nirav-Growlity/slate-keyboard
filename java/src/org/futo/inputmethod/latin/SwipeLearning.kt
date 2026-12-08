package org.futo.inputmethod.latin

import android.content.Context
import android.content.SharedPreferences
import android.preference.PreferenceManager
import android.util.Log
import org.futo.inputmethod.latin.settings.Settings
import org.futo.inputmethod.latin.uix.isDirectBootUnlocked
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Slate: learns from what happens after a swipe, and measures swipe accuracy on the user's own swipes.
 *
 * After each finished swipe the decoder's top candidates are remembered. When the word is settled
 * (committed as shown, replaced by picking another suggestion, or deleted and re-swiped/re-typed),
 * the outcome is recorded:
 *  - corrections: "the decoder said A, I meant B" (globally and after the same previous word). Next
 *    time A is on top and B is among the candidates, B is moved to the top. Correcting it back
 *    cancels it out (counts are compared both ways).
 *  - accuracy: a rolling window of outcomes, with and without the learned re-ranking.
 *  - an optional local trace log (normalised swipe points + candidates + final word) for replay tests.
 * Nothing leaves the phone. Fields that ask for no learning (incognito etc.) are ignored.
 */
object SwipeLearning {
    const val PREF_ENABLED = "pref_slate_learn_swipe"
    /** Off by default: keep a local log of swipes (points + words) for tuning swipe typing. */
    const val PREF_TRACE = "pref_slate_swipe_log"
    private const val PREFS = "slate_swipe_learning"
    private const val MAX_PAIRS = 4000
    private const val MAX_COUNT = 10
    private const val WINDOW = 300
    private const val PENDING_MAX_AGE_MS = 120_000L
    private const val TRACE_MAX = 2000
    private const val TAG = "SwipeLearning"

    /** Outcome codes in the rolling window. */
    private const val BOTH_RIGHT = 'A'   // decoder's top was right, and shown top was right
    private const val FIXED = 'F'        // learning moved the right word to the top
    private const val BROKEN = 'B'       // learning moved a wrong word to the top
    private const val IN_LIST = 'W'      // wrong on top, right word was among the candidates
    private const val MISSING = 'X'      // right word wasn't among the candidates

    private val writer = Executors.newSingleThreadExecutor()
    private var prefs: SharedPreferences? = null
    private var appFiles: File? = null
    @Volatile private var enabled = true
    @Volatile private var traceOn = false
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    // "a\tb" (global) or "prev\u0001a\tb" (after a previous word) -> times the user went from a to b
    private val pairs = LinkedHashMap<String, Int>(256, 0.75f, true)
    private var window = StringBuilder()
    private var total = 0
    private var unsaved = 0

    private class Pending(
        val raw: List<String>, val shown: List<String>, val prev: String,
        val trace: (() -> String)?, val time: Long, val scope: String
    ) { var deleted = false }

    @Volatile private var pending: Pending? = null
    @Volatile private var deletedPrev: Pending? = null

    @JvmStatic
    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        if (!app.isDirectBootUnlocked) return
        appFiles = app.filesDir
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        synchronized(this) {
            p.getString("pairs", null)?.split('\n')?.forEach { line ->
                val i = line.lastIndexOf('\t')
                if (i > 0) line.substring(i + 1).toIntOrNull()?.let { pairs[line.substring(0, i)] = it }
            }
            window = StringBuilder(p.getString("window", "") ?: "")
            total = p.getInt("total", 0)
        }
        @Suppress("DEPRECATION")
        val defaults = PreferenceManager.getDefaultSharedPreferences(app)
        enabled = defaults.getBoolean(PREF_ENABLED, true)
        traceOn = defaults.getBoolean(PREF_TRACE, false)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            if (key == PREF_ENABLED) enabled = sp.getBoolean(PREF_ENABLED, true)
            if (key == PREF_TRACE) {
                traceOn = sp.getBoolean(PREF_TRACE, false)
                if (!traceOn) writer.execute { traceFile()?.delete() }
            }
        }
        prefListener = listener // SharedPreferences only keeps a weak reference
        defaults.registerOnSharedPreferenceChangeListener(listener)
    }

    /** Re-reads saved corrections (after a backup is restored); unsaved ones are dropped. */
    @JvmStatic
    @Synchronized
    fun reload(context: Context) {
        prefListener?.let {
            @Suppress("DEPRECATION")
            PreferenceManager.getDefaultSharedPreferences(context.applicationContext).unregisterOnSharedPreferenceChangeListener(it)
        }
        prefs = null
        pairs.clear()
        unsaved = 0
        pending = null
        deletedPrev = null
        init(context)
    }

    private fun norm(w: String) = w.lowercase(Locale.ROOT)

    private fun count(key: String) = pairs[key] ?: 0

    /** Keys of other app profiles start with "<profile>\u0002" (Personal has no prefix). */
    private fun scope(): String =
        SlateProfiles.currentId.let { if (it == SlateProfiles.PERSONAL) "" else "$it\u0002" }

    /** How strongly the user prefers b over a (after prev, falling back to everywhere). */
    private fun net(scope: String, prev: String, a: String, b: String): Int {
        val ctx = count("$scope$prev\u0001$a\t$b") - count("$scope$prev\u0001$b\t$a")
        if (ctx != 0) return ctx
        return count("$scope$a\t$b") - count("$scope$b\t$a")
    }

    /**
     * Called on the suggestion thread with the decoder's final candidates (best first).
     * Returns the order to show them in.
     */
    @JvmStatic
    fun rerank(words: List<String>, prevWord: String?): List<Int> {
        val order = words.indices.toMutableList()
        if (!enabled || words.size < 2) return order
        val prev = norm(prevWord ?: "")
        val top = norm(words[0])
        var best = -1
        var bestNet = 0
        val scope = scope()
        synchronized(this) {
            for (i in 1 until words.size) {
                val n = net(scope, prev, top, norm(words[i]))
                if (n > bestNet) { bestNet = n; best = i }
            }
        }
        if (best > 0) { order.removeAt(best); order.add(0, best) }
        return order
    }

    /** The final result of a swipe is on screen: [raw] = decoder order, [shown] = after re-ranking. */
    @JvmStatic
    fun onFinalResults(raw: List<String>, shown: List<String>, prevWord: String?, trace: (() -> String)?) {
        if (!enabled || raw.isEmpty() || noLearningHere()) { pending = null; return }
        val old = pending
        deletedPrev = if (old != null && old.deleted) old else null
        pending = Pending(raw.map(::norm), shown.map(::norm), norm(prevWord ?: ""), if (traceOn) trace else null, System.currentTimeMillis(), scope())
    }

    /** Backspace removed the word that a swipe just produced. */
    @JvmStatic
    fun onSwipedWordDeleted() {
        pending?.deleted = true
    }

    /** Any word was committed to the text field. */
    @JvmStatic
    fun onWordCommitted(word: String?) {
        val p = pending ?: return
        if (word.isNullOrEmpty()) return
        val now = System.currentTimeMillis()
        if (now - p.time > PENDING_MAX_AGE_MS) { pending = null; deletedPrev = null; return }
        val w = norm(word)
        if (p.scope != scope()) { pending = null; deletedPrev = null; return } // typed in another app since
        if (!p.deleted && w !in p.shown) {
            // Something else got committed (the swiped word went another way); don't guess
            pending = null; deletedPrev = null; return
        }
        pending = null
        finish(p, w)
        deletedPrev?.let { if (now - it.time < PENDING_MAX_AGE_MS) finish(it, w) }
        deletedPrev = null
    }

    private fun noLearningHere(): Boolean =
        Settings.getInstance().current?.mInputAttributes?.mNoLearning ?: true

    private fun finish(p: Pending, finalWord: String) {
        val rawTop = p.raw[0]
        val shownTop = p.shown.firstOrNull() ?: rawTop
        val code = when {
            rawTop == finalWord && shownTop == finalWord -> BOTH_RIGHT
            shownTop == finalWord -> FIXED
            rawTop == finalWord -> BROKEN
            finalWord in p.raw -> IN_LIST
            else -> MISSING
        }
        synchronized(this) {
            window.append(code)
            if (window.length > WINDOW) window.delete(0, window.length - WINDOW)
            total++
            if (finalWord in p.raw) {
                val s = p.scope
                if (finalWord != shownTop) {
                    bump("$s$shownTop\t$finalWord")                     // rejected what was shown
                    if (p.prev.isNotEmpty()) bump("$s${p.prev}\u0001$shownTop\t$finalWord")
                } else if (shownTop != rawTop) {
                    bump("$s$rawTop\t$finalWord")                       // kept what learning chose
                    if (p.prev.isNotEmpty()) bump("$s${p.prev}\u0001$rawTop\t$finalWord")
                }
            }
            unsaved++
        }
        p.trace?.let { t -> appendTrace { t() + ",\"final\":\"" + esc(finalWord) + "\"}" } }
        if (unsaved >= 5) save()
    }

    private fun bump(key: String) {
        pairs[key] = minOf(MAX_COUNT, count(key) + 1)
        while (pairs.size > MAX_PAIRS) pairs.remove(pairs.keys.first()) // least recently used
    }

    private fun save() {
        val p = prefs ?: return
        val snapshot: List<Pair<String, Int>>; val win: String; val tot: Int
        synchronized(this) {
            // Only copy here (fast); the text is built on the writer thread, not while typing
            snapshot = pairs.entries.map { it.key to it.value }
            win = window.toString(); tot = total; unsaved = 0
        }
        writer.execute {
            val data = snapshot.joinToString("\n") { "${it.first}\t${it.second}" }
            p.edit().putString("pairs", data).putString("window", win).putInt("total", tot).apply()
        }
    }

    // ---- local trace log (for replaying swipes in tests) ------------------------------------

    private fun traceFile(): File? = appFiles?.let { File(File(it, "slate-swipe").apply { mkdirs() }, "traces.jsonl") }

    private fun appendTrace(line: () -> String) {
        writer.execute {
            try {
                val f = traceFile() ?: return@execute
                f.appendText(line() + "\n")
                if (f.length() > 4_000_000) {
                    val keep = f.readLines().takeLast(TRACE_MAX * 4 / 5)
                    f.writeText(keep.joinToString("\n", postfix = "\n"))
                }
            } catch (e: Exception) { Log.w(TAG, "Couldn't write swipe trace", e) }
        }
    }

    @JvmStatic
    fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")

    // ---- settings page ------------------------------------------------------------------------

    data class Accuracy(val swipes: Int, val shownRight: Int, val decoderRight: Int, val fixed: Int, val broken: Int, val total: Int)

    @JvmStatic
    fun accuracy(context: Context): Accuracy {
        init(context)
        synchronized(this) {
            val w = window.toString()
            return Accuracy(
                swipes = w.length,
                shownRight = w.count { it == BOTH_RIGHT || it == FIXED },
                decoderRight = w.count { it == BOTH_RIGHT || it == BROKEN },
                fixed = w.count { it == FIXED }, broken = w.count { it == BROKEN },
                total = total
            )
        }
    }

    /** Forgets the corrections learned in one app profile (not Personal). */
    @JvmStatic
    fun forgetProfile(context: Context, profileId: String) {
        if (profileId == SlateProfiles.PERSONAL) return
        init(context)
        val prefix = "$profileId\u0002"
        synchronized(this) { pairs.keys.removeAll { it.startsWith(prefix) } }
        save()
    }

    @JvmStatic
    fun reset(context: Context) {
        init(context)
        synchronized(this) { pairs.clear(); window = StringBuilder(); total = 0; unsaved = 0 }
        pending = null; deletedPrev = null
        writer.execute {
            prefs?.edit()?.clear()?.apply()
            traceFile()?.delete()
        }
    }
}
