package org.futo.inputmethod.latin

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.futo.inputmethod.latin.uix.isDirectBootUnlocked
import java.util.Locale

/**
 * Slate: words the person has shown they meant, so autocorrect leaves them alone from then on
 * (like Gboard after you undo a correction).
 *
 * A word is kept when the person undoes its autocorrection with backspace, or taps the word as
 * they typed it in the suggestion bar while a correction was about to happen. Stored lowercase in
 * plain SharedPreferences (not DataStore, which must not be written from the main thread at
 * startup). Settings → Text prediction → "Words Slate won't correct" lists and removes them.
 */
object KeptWords {
    private const val PREFS = "slate_kept_words"
    private const val KEY = "words"
    private const val MAX = 2000

    @Volatile
    private var words: Set<String> = emptySet()
    private var prefs: SharedPreferences? = null
    private val _list = MutableStateFlow<List<String>>(emptyList())

    /** Kept words, most recent first. */
    val list: StateFlow<List<String>> get() = _list

    @JvmStatic
    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        if (!context.isDirectBootUnlocked) return // not readable before the first unlock; retried later
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val loaded = LinkedHashSet<String>()
        p.getString(KEY, "")!!.split('\n').forEach { if (it.isNotBlank()) loaded.add(it) }
        publish(loaded)
    }

    /** Re-reads the saved list (after a backup is restored). */
    @JvmStatic
    @Synchronized
    fun reload(context: Context) { prefs = null; init(context) }

    private fun normalize(word: CharSequence): String = word.toString().trim().lowercase(Locale.ROOT)

    @JvmStatic
    fun contains(word: CharSequence?): Boolean {
        if (word.isNullOrEmpty()) return false
        val w = words
        return w.isNotEmpty() && w.contains(normalize(word))
    }

    @JvmStatic
    @Synchronized
    fun add(context: Context, word: CharSequence?) {
        if (word.isNullOrBlank()) return
        val w = normalize(word)
        if (w.isEmpty() || w.length > 48 || w.any { it.isWhitespace() }) return
        init(context)
        val next = LinkedHashSet<String>()
        next.add(w)
        for (old in words) if (old != w && next.size < MAX) next.add(old)
        publish(next)
    }

    @JvmStatic
    @Synchronized
    fun remove(context: Context, word: String) {
        init(context)
        publish(LinkedHashSet(words).apply { remove(normalize(word)) })
    }

    @JvmStatic
    @Synchronized
    fun clear(context: Context) {
        init(context)
        publish(LinkedHashSet())
    }

    private fun publish(next: LinkedHashSet<String>) {
        words = next
        _list.value = next.toList()
        prefs?.edit()?.putString(KEY, next.joinToString("\n"))?.apply()
    }
}
