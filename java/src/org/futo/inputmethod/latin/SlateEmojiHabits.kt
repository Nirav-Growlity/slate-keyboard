package org.futo.inputmethod.latin

import android.content.Context
import android.content.SharedPreferences
import org.futo.inputmethod.latin.settings.Settings
import org.futo.inputmethod.latin.uix.isDirectBootUnlocked

/**
 * Slate: learns which emoji you put after which word ("night 😴", "jaan 😘"), separately for each
 * app profile, and suggests your usual one first (in place of the keyboard's generic guess).
 * Counts only, kept on the phone. Nothing is learned in incognito or where learning is off.
 */
object SlateEmojiHabits {
    private const val PREFS = "slate_emoji_habits"
    private const val MAX_WORDS = 600
    private const val MIN_COUNT = 2
    private const val SCOPE = '\u0002'

    private var prefs: SharedPreferences? = null
    // "<profile>\u0002word" -> emoji -> count (Personal has no prefix)
    private val habits = LinkedHashMap<String, LinkedHashMap<String, Int>>(64, 0.75f, true) // least recently used first

    @JvmStatic
    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        if (!app.isDirectBootUnlocked) return
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        habits.clear()
        p.all.forEach { (k, v) -> (v as? String)?.let { habits[k] = decode(it) } }
    }

    /** Re-reads the saved habits (after a backup is restored). */
    @Synchronized
    fun reload(context: Context) { prefs = null; init(context) }

    private fun decode(s: String): LinkedHashMap<String, Int> {
        val m = LinkedHashMap<String, Int>()
        s.split('\u0001').forEach { e ->
            val i = e.lastIndexOf(':')
            if (i > 0) e.substring(i + 1).toIntOrNull()?.let { m[e.substring(0, i)] = it }
        }
        return m
    }

    private fun encode(m: Map<String, Int>) = m.entries.joinToString("\u0001") { "${it.key}:${it.value}" }

    private fun scope(): String = SlateProfiles.currentId.let { if (it == SlateProfiles.PERSONAL) "" else "$it$SCOPE" }

    private fun key(word: String) = scope() + word.lowercase()

    @JvmStatic
    fun isEmoji(text: String): Boolean {
        if (text.isEmpty() || text.length > 16) return false
        var any = false
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val isPictograph = cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2300..0x23FF ||
                cp == 0x2764 || cp == 0x2B50 || cp == 0x2B55 || cp in 0x2190..0x21FF
            val isJoiner = cp == 0x200D || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF || cp == 0x20E3
            if (isPictograph) any = true else if (!isJoiner) return false
            i += Character.charCount(cp)
        }
        return any
    }

    /** The word right before the cursor, if the text ends in a word (and maybe spaces). */
    @JvmStatic
    fun lastWord(before: CharSequence?): String? {
        if (before == null) return null
        val s = before.toString().trimEnd(' ')
        if (s.isEmpty() || !Character.isLetter(s.codePointBefore(s.length))) return null
        var start = s.length
        while (start > 0) {
            val cp = s.codePointBefore(start)
            if (!Character.isLetter(cp) && cp != '\''.code) break
            start -= Character.charCount(cp)
        }
        return s.substring(start).takeIf { it.length in 1..32 }
    }

    private fun learningAllowed(): Boolean {
        val s = try { Settings.getInstance().current } catch (e: Exception) { null } ?: return false
        return s.isPersonalizationEnabled && !s.mInputAttributes.mNoLearning && !s.mInputAttributes.mIsPasswordField
    }

    /** An emoji was entered right after [word]. */
    @JvmStatic
    fun onEmoji(context: Context, emoji: String, word: String?) {
        if (word.isNullOrEmpty() || !isEmoji(emoji) || !learningAllowed()) return
        init(context)
        val p = prefs ?: return
        synchronized(this) {
            val k = key(word)
            val m = habits.getOrPut(k) { LinkedHashMap() }
            m[emoji] = (m[emoji] ?: 0) + 1
            if (m.size > 6) m.entries.minByOrNull { it.value }?.let { m.remove(it.key) }
            val edit = p.edit().putString(k, encode(m))
            if (habits.size > MAX_WORDS) {
                habits.keys.filter { it != k }.take(habits.size - MAX_WORDS).forEach {
                    habits.remove(it); edit.remove(it)
                }
            }
            edit.apply()
        }
    }

    /** Text was typed or pasted from a panel (e.g. the emoji keyboard); [before] = text before the cursor. */
    @JvmStatic
    fun onTextEntered(context: Context, text: String, before: CharSequence?) {
        if (!isEmoji(text)) return
        SlateStats.onEmoji()
        onEmoji(context, text, lastWord(before))
    }

    /** The emoji usually put after [word] in this profile, if it's a habit (used at least twice). */
    @JvmStatic
    fun lookup(word: String?): String? {
        if (word.isNullOrEmpty() || prefs == null) return null
        synchronized(this) {
            val m = habits[key(word)] ?: return null
            return m.entries.filter { it.value >= MIN_COUNT }.maxByOrNull { it.value }?.key
        }
    }

    @Synchronized
    fun forgetProfile(context: Context, id: String) {
        init(context)
        val p = prefs ?: return
        val prefix = if (id == SlateProfiles.PERSONAL) null else "$id$SCOPE"
        val edit = p.edit()
        habits.keys.filter { if (prefix == null) !it.contains(SCOPE) else it.startsWith(prefix) }.forEach {
            habits.remove(it); edit.remove(it)
        }
        edit.apply()
    }

    @Synchronized
    fun forgetAll(context: Context) {
        init(context)
        habits.clear()
        prefs?.edit()?.clear()?.apply()
    }

    fun count(): Int = synchronized(this) { habits.size }
}
