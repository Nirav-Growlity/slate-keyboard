package org.futo.inputmethod.latin

import android.content.Context
import android.content.SharedPreferences
import android.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.futo.inputmethod.latin.personalization.PersonalizationHelper
import org.futo.inputmethod.latin.uix.isDirectBootUnlocked
import org.futo.inputmethod.latin.uix.settings.pages.AiAppAllowlist

/**
 * Slate: app profiles. Each group of apps learns its own words, so what you type in one place
 * doesn't show up as suggestions somewhere else.
 *
 *  - Personal: the apps where the AI model runs (Settings → AI suggestions in these apps, by
 *    default Signal). Keeps the learning the keyboard already had, and the trained model.
 *  - Profiles the person creates, each with its own apps.
 *  - Everything else: any other app, or when the app isn't known.
 *
 * The learned words live in FUTO's user history dictionary, which already supports one file per
 * "account"; the profile is used as that account (Personal has none, so its file is unchanged).
 * Swipe corrections (SwipeLearning) are kept per profile too.
 */
object SlateProfiles {
    const val PREF_ENABLED = "pref_slate_app_profiles"
    const val PERSONAL = "personal"
    const val GENERAL = "general"
    private const val PREFS = "slate_profiles"
    private const val KEY = "profiles"

    data class Profile(val id: String, val name: String, val apps: Set<String>)

    private var prefs: SharedPreferences? = null
    @Volatile private var enabled = true
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private val _list = MutableStateFlow<List<Profile>>(emptyList())

    /** Profiles the person created (not Personal or Everything else). */
    val list: StateFlow<List<Profile>> get() = _list

    /** Profile of the app being typed in, updated on every input start. */
    @JvmStatic
    @Volatile
    var currentId: String = PERSONAL
        private set

    @JvmStatic
    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        if (!app.isDirectBootUnlocked) return
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _list.value = p.getString(KEY, "")!!.split('\n').mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 2 || parts[0].isEmpty()) null
            else Profile(parts[0], parts[1], parts.getOrNull(2)?.split(',')?.filter { it.isNotEmpty() }?.toSet() ?: emptySet())
        }
        @Suppress("DEPRECATION")
        val defaults = PreferenceManager.getDefaultSharedPreferences(app)
        enabled = defaults.getBoolean(PREF_ENABLED, true)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            if (key == PREF_ENABLED) enabled = sp.getBoolean(PREF_ENABLED, true)
        }
        prefListener = listener // SharedPreferences only keeps a weak reference
        defaults.registerOnSharedPreferenceChangeListener(listener)
    }

    /** Re-reads the saved profiles (after a backup is restored). */
    @Synchronized
    fun reload(context: Context) { prefs = null; init(context) }

    /** Which profile an app belongs to. With profiles off, everything is Personal (one shared history, as before). */
    @JvmStatic
    fun profileFor(context: Context, packageName: String?): String {
        init(context)
        if (!enabled) return PERSONAL
        if (AiAppAllowlist.isAllowed(context, packageName)) return PERSONAL
        if (packageName.isNullOrEmpty()) return GENERAL
        return _list.value.firstOrNull { packageName in it.apps }?.id
            // Replies typed in a notification come from System UI (the reply box isn't the app's
            // own), and those are almost always chat replies. (Its password fields never learn.)
            ?: if (packageName == "com.android.systemui") PERSONAL else GENERAL
    }

    /** The user history "account" for a profile (null = the original, unsuffixed file). */
    @JvmStatic
    fun accountFor(id: String): String? = if (id == PERSONAL) null else "slate-$id"

    /** Called when typing starts in an app; returns the history account to use. */
    @JvmStatic
    fun onStartInput(context: Context, packageName: String?): String? {
        // The keyboard's own fields (emoji search, clipboard search...) and unknown fields keep the
        // app's profile: switching would close and reopen the learned-words file for nothing
        if (packageName.isNullOrEmpty() || packageName == context.packageName) return accountFor(currentId)
        val id = profileFor(context, packageName)
        currentId = id
        return accountFor(id)
    }

    fun find(id: String?): Profile? = _list.value.firstOrNull { it.id == id }

    @Synchronized
    fun add(context: Context, name: String): Profile {
        init(context)
        val clean = name.replace(Regex("[\\t\\n\\r]"), " ").trim().ifEmpty { "New profile" }.take(40)
        val profile = Profile("p" + System.currentTimeMillis().toString(36), clean, emptySet())
        publish(_list.value + profile)
        return profile
    }

    /** Puts an app in a profile (taking it out of any other profile), or takes it out. */
    @Synchronized
    fun setApp(context: Context, id: String, packageName: String, inProfile: Boolean) {
        init(context)
        publish(_list.value.map { p ->
            when {
                p.id == id -> p.copy(apps = if (inProfile) p.apps + packageName else p.apps - packageName)
                inProfile -> p.copy(apps = p.apps - packageName)
                else -> p
            }
        })
    }

    @Synchronized
    fun rename(context: Context, id: String, name: String) {
        init(context)
        val clean = name.replace(Regex("[\\t\\n\\r]"), " ").trim().take(40)
        if (clean.isEmpty()) return
        publish(_list.value.map { if (it.id == id) it.copy(name = clean) else it })
    }

    @Synchronized
    fun delete(context: Context, id: String) {
        init(context)
        publish(_list.value.filter { it.id != id })
        forget(context, id)
    }

    /** Forgets the words a profile learned (and its swipe corrections). */
    fun forget(context: Context, id: String) {
        val account = accountFor(id) ?: return // Personal is cleared elsewhere, never by accident
        PersonalizationHelper.removeUserHistoryDictionaries(context.applicationContext, account)
        SwipeLearning.forgetProfile(context, id)
        SlateEmojiHabits.forgetProfile(context, id)
    }

    private fun publish(next: List<Profile>) {
        _list.value = next
        val data = next.joinToString("\n") { "${it.id}\t${it.name}\t${it.apps.joinToString(",")}" }
        prefs?.edit()?.putString(KEY, data)?.apply()
    }
}
