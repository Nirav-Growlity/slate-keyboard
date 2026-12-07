package org.futo.inputmethod.latin

import android.content.Context
import android.content.SharedPreferences
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.preference.PreferenceManager
import android.provider.UserDictionary
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.futo.inputmethod.latin.uix.isDirectBootUnlocked
import java.util.concurrent.Executors

/**
 * Slate: text shortcuts. Type a shortcut ("omw"), press space, get the full text ("on my way").
 *
 * Shortcuts are stored where FUTO (and Android) already keep them: personal dictionary entries
 * with a "shortcut" field. So shortcuts made in the old personal dictionary screen show up here,
 * and backups already include them. FUTO only offered them as a suggestion to tap; Slate also
 * expands them when space or punctuation is typed (switchable), and backspace right after undoes it.
 */
object SlateShortcuts {
    const val PREF_EXPAND = "pref_slate_shortcut_expand"
    private const val TAG = "SlateShortcuts"
    const val MAX_KEY = 32
    const val MAX_TEXT = 1000

    data class Shortcut(val key: String, val text: String, val locale: String?)

    private val _list = MutableStateFlow<List<Shortcut>>(emptyList())
    val list: StateFlow<List<Shortcut>> get() = _list

    @Volatile private var byKey: Map<String, String> = emptyMap()
    @Volatile private var expandOnSpace = true
    private var appContext: Context? = null
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private val io = Executors.newSingleThreadExecutor()

    @JvmStatic
    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        if (!app.isDirectBootUnlocked) return
        appContext = app
        @Suppress("DEPRECATION")
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        expandOnSpace = prefs.getBoolean(PREF_EXPAND, true)
        val l = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            if (key == PREF_EXPAND) expandOnSpace = sp.getBoolean(PREF_EXPAND, true)
        }
        prefListener = l // SharedPreferences only keeps a weak reference
        prefs.registerOnSharedPreferenceChangeListener(l)
        try {
            app.contentResolver.registerContentObserver(UserDictionary.Words.CONTENT_URI, true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) = reload()
                })
        } catch (e: Exception) {
            Log.w(TAG, "can't watch the personal dictionary", e)
        }
        reload()
    }

    fun reload() {
        val app = appContext ?: return
        io.execute {
            val out = ArrayList<Shortcut>()
            try {
                app.contentResolver.query(UserDictionary.Words.CONTENT_URI,
                    arrayOf(UserDictionary.Words.WORD, UserDictionary.Words.SHORTCUT, UserDictionary.Words.LOCALE),
                    "${UserDictionary.Words.SHORTCUT} IS NOT NULL AND ${UserDictionary.Words.SHORTCUT} != ''",
                    null, null)?.use { c ->
                    while (c.moveToNext()) {
                        val text = c.getString(0) ?: continue
                        val key = c.getString(1) ?: continue
                        out.add(Shortcut(key, text, c.getString(2)))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "can't read shortcuts", e)
                return@execute
            }
            out.sortBy { it.key.lowercase() }
            val map = HashMap<String, String>()
            out.forEach { map.putIfAbsent(it.key.lowercase(), it.text) }
            byKey = map
            _list.value = out
        }
    }

    /**
     * The text a typed word expands to when space is pressed, or null. Keeps the typed case:
     * "Omw" gives "On my way", "OMW" gives "ON MY WAY".
     */
    @JvmStatic
    fun expand(typed: String?): String? {
        if (!expandOnSpace || typed.isNullOrEmpty()) return null
        val text = byKey[typed.lowercase()] ?: return null
        if (text.equals(typed, ignoreCase = true)) return null
        // Follow the typed case only for plain text that starts lowercase (never URLs, emails, "iPhone")
        val plain = text.isNotEmpty() && text[0].isLowerCase() &&
            text.none { it == '@' || it == '/' || it == ':' || it.isDigit() } &&
            text.drop(1).none { it.isUpperCase() }
        return when {
            !plain -> text
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } && typed.any { it.isLetter() } -> text.uppercase()
            typed[0].isUpperCase() -> text.substring(0, 1).uppercase() + text.substring(1)
            else -> text
        }
    }

    /** Null when the shortcut can be typed as one word, else why not. */
    fun keyProblem(key: String): String? = when {
        key.isEmpty() -> null
        key.any { it.isWhitespace() } -> "No spaces in a shortcut"
        key.length > MAX_KEY -> "Keep it under $MAX_KEY letters"
        !key.all { it.isLetter() || it == '\'' } -> "Use letters only (numbers and symbols end a word)"
        else -> null
    }

    fun find(key: String): Shortcut? = _list.value.firstOrNull { it.key.equals(key, ignoreCase = true) }

    /** Adds a shortcut, replacing [old] and any other shortcut with the same letters. */
    fun save(context: Context, old: Shortcut?, key: String, text: String) {
        init(context)
        val k = key.trim()
        val t = text.trim().take(MAX_TEXT)
        if (k.isEmpty() || t.isEmpty() || keyProblem(k) != null) return
        val app = context.applicationContext
        io.execute {
            try {
                old?.let { remove(app, it) }
                _list.value.filter { it.key.equals(k, ignoreCase = true) }.forEach { remove(app, it) }
                UserDictionary.Words.addWord(app, t, 250, k, null)
            } catch (e: Exception) {
                Log.w(TAG, "can't save shortcut", e)
            }
        }
        reload()
    }

    fun delete(context: Context, s: Shortcut) {
        init(context)
        val app = context.applicationContext
        io.execute { try { remove(app, s) } catch (e: Exception) { Log.w(TAG, "can't delete shortcut", e) } }
        reload()
    }

    private fun remove(context: Context, s: Shortcut) {
        context.contentResolver.delete(UserDictionary.Words.CONTENT_URI,
            "${UserDictionary.Words.WORD}=? AND ${UserDictionary.Words.SHORTCUT}=?", arrayOf(s.text, s.key))
    }
}
