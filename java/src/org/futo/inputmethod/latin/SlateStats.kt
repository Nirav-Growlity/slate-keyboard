package org.futo.inputmethod.latin

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.futo.inputmethod.latin.settings.Settings
import org.futo.inputmethod.latin.uix.isDirectBootUnlocked
import java.util.Calendar

/**
 * Slate: typing stats. Only numbers per day (words, swipes, corrections, taps...), kept on this
 * phone; never what was typed. Held in memory and saved when the keyboard closes.
 */
object SlateStats {
    private const val PREFS = "slate_stats"
    private const val KEEP_DAYS = 400

    /** One day's counts. */
    data class Day(
        val words: Int = 0,      // all words entered
        val swiped: Int = 0,     // of those, swiped
        val corrected: Int = 0,  // changed by autocorrect
        val undone: Int = 0,     // corrections undone (backspace or the undo chip)
        val picked: Int = 0,     // suggestions tapped
        val saved: Int = 0,      // letters not typed thanks to suggestions and shortcuts
        val shortcuts: Int = 0,  // text shortcuts expanded
        val emoji: Int = 0,      // emoji entered
    ) {
        fun encode() = "$words,$swiped,$corrected,$undone,$picked,$saved,$shortcuts,$emoji"
        operator fun plus(o: Day) = Day(words + o.words, swiped + o.swiped, corrected + o.corrected,
            undone + o.undone, picked + o.picked, saved + o.saved, shortcuts + o.shortcuts, emoji + o.emoji)

        companion object {
            fun decode(s: String?): Day {
                val v = s?.split(',')?.map { it.toIntOrNull() ?: 0 } ?: return Day()
                fun g(i: Int) = v.getOrElse(i) { 0 }
                return Day(g(0), g(1), g(2), g(3), g(4), g(5), g(6), g(7))
            }
        }
    }

    private var prefs: SharedPreferences? = null
    private val days = HashMap<Int, Day>()
    private var dirty = 0
    private val _version = MutableStateFlow(0)
    /** Changes when the numbers change (for the stats page). */
    val version: StateFlow<Int> get() = _version

    @JvmStatic
    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        if (!app.isDirectBootUnlocked) return
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        days.clear()
        p.all.forEach { (k, v) ->
            if (k.startsWith("d")) k.substring(1).toIntOrNull()?.let { days[it] = Day.decode(v as? String) }
        }
    }

    /** Re-reads saved stats (after a backup is restored). */
    @Synchronized
    fun reload(context: Context) { prefs = null; init(context) }

    fun today(): Int = dayKey(Calendar.getInstance())

    fun dayKey(c: Calendar) = c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)

    private fun counting(): Boolean {
        if (prefs == null) return false
        val s = try { Settings.getInstance().current } catch (e: Exception) { null } ?: return false
        return s.isPersonalizationEnabled && !s.mInputAttributes.mNoLearning && !s.mInputAttributes.mIsPasswordField
    }

    @Synchronized
    private fun add(d: Day) {
        if (!counting()) return
        val k = today()
        days[k] = (days[k] ?: Day()) + d
        if (++dirty >= 60) flush()
        _version.value++
    }

    private fun isWord(w: String?) = w != null && w.any { it.isLetter() }

    @JvmStatic fun onWordTyped(word: String?, swiped: Boolean) { if (isWord(word)) add(Day(words = 1, swiped = if (swiped) 1 else 0)) }
    @JvmStatic fun onAutocorrected(swiped: Boolean) { if (!swiped) add(Day(corrected = 1)) }
    @JvmStatic fun onUndone() = add(Day(undone = 1))
    @JvmStatic fun onPicked(word: String?, typedLength: Int) {
        if (word.isNullOrEmpty()) return
        add(Day(picked = 1, saved = (word.length - typedLength).coerceAtLeast(0)))
    }
    @JvmStatic fun onShortcut(keyLength: Int, textLength: Int) =
        add(Day(words = 1, shortcuts = 1, saved = (textLength - keyLength).coerceAtLeast(0)))
    @JvmStatic fun onEmoji() = add(Day(emoji = 1))

    /** Saves unsaved counts (called when the keyboard closes). */
    @JvmStatic
    @Synchronized
    fun flush() {
        val p = prefs ?: return
        if (dirty == 0) return
        dirty = 0
        val edit = p.edit()
        val oldest = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -KEEP_DAYS) }.let { dayKey(it) }
        days.keys.filter { it < oldest }.forEach { days.remove(it); edit.remove("d$it") }
        days[today()]?.let { edit.putString("d${today()}", it.encode()) }
        // Earlier days only change around midnight; write them all to be safe (few hundred entries)
        days.forEach { (k, v) -> edit.putString("d$k", v.encode()) }
        edit.apply()
    }

    @Synchronized
    fun snapshot(): Map<Int, Day> = HashMap(days)

    @Synchronized
    fun reset(context: Context) {
        init(context)
        days.clear()
        dirty = 0
        prefs?.edit()?.clear()?.apply()
        _version.value++
    }
}
