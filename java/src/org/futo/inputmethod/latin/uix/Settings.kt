package org.futo.inputmethod.latin.uix

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import android.preference.PreferenceManager
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okio.buffer
import okio.sink
import okio.source
import org.futo.inputmethod.latin.ActiveSubtype
import org.futo.inputmethod.latin.Subtypes
import org.futo.inputmethod.latin.SubtypesSetting
import org.futo.inputmethod.latin.uix.theme.presets.ClassicMaterialDark
import org.futo.inputmethod.v2keyboard.LayoutManager
import java.io.File

// Used before first unlock (direct boot)
private object DefaultDataStore : DataStore<Preferences> {
    private var activePreferences = preferencesOf(
        ActiveSubtype.key to "en_US:",
        SubtypesSetting.key to setOf("en_US:"),
        THEME_KEY.key to ClassicMaterialDark.key,
        KeyHintsSetting.key to true
    )

    var subtypesInitialized = false

    suspend fun updateSubtypes(subtypes: Set<String>) {
        val newPreferences = activePreferences.toMutablePreferences()
        newPreferences[SubtypesSetting.key] = subtypes

        activePreferences = newPreferences
        sharedData.emit(activePreferences)
    }

    val sharedData = MutableSharedFlow<Preferences>(1)

    override val data: Flow<Preferences>
        get() {
            return unlockedDataStore?.data ?: sharedData
        }

    init {
        sharedData.tryEmit(activePreferences)
    }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        return unlockedDataStore?.updateData(transform) ?: run {
            val newActiveSubtype = transform(activePreferences)[ActiveSubtype.key]
            if(newActiveSubtype != null && newActiveSubtype != activePreferences[ActiveSubtype.key]) {
                val newPreferences = activePreferences.toMutablePreferences()
                newPreferences[ActiveSubtype.key] = newActiveSubtype
                activePreferences = newPreferences
                sharedData.emit(newPreferences)
            }

            return activePreferences
        }
    }
}

// Set and used after first unlock (direct boot)
@Volatile
private var unlockedDataStore: DataStore<Preferences>? = null

fun Context.getPreferencesDataStoreFile(): File =
    applicationContext.preferencesDataStoreFile("settings")

fun Context.getBackupPreferencesDataStoreFile(): File =
    applicationContext.preferencesDataStoreFile("settings_backup")

fun Context.getBackupPreferencesDataStoreFileSwap(): File =
    applicationContext.preferencesDataStoreFile("settings_backup_swap")

fun writeDatastoreBackup(context: Context, unlockedStore: DataStore<Preferences>) {
    val outFile = context.getBackupPreferencesDataStoreFileSwap()

    @OptIn(DelicateCoroutinesApi::class)
    GlobalScope.launch {
        val prefs = unlockedStore.data.take(1).first()
        outFile.parentFile?.mkdirs()
        outFile.sink().buffer().use { out ->
            PreferencesSerializer.writeTo(prefs, out)
        }

        val result = try {
            retrieveDatastoreBackup(context, outFile)
        } catch(_: Exception) {
            null
        }

        if(result == null || result.asMap().keys.size != prefs.asMap().keys.size) {
            Log.e("SettingsBackup", "Could not back up settings!")
            return@launch
        }

        val primaryFile = context.getBackupPreferencesDataStoreFile()
        if(primaryFile.exists()) primaryFile.delete()
        outFile.renameTo(primaryFile)
    }
}

suspend fun retrieveDatastoreBackup(context: Context, file: File = context.getBackupPreferencesDataStoreFile()): Preferences? {
    if(!file.exists()) return null

    val prefs = file.source().buffer().use { f ->
        PreferencesSerializer.readFrom(f)
    }

    if(!file.name.contains("_swap")) Log.e("SettingsBackup", "Preferences restored: ${prefs.asMap().keys.size} items")

    return prefs
}


// Signal Keyboard: DataStore runs an edit's transform on the *caller's* dispatcher, one edit at a time.
// An edit started on the main thread (e.g. the update-check bookkeeping in SettingsActivity.onCreate, or
// LAST_VERSION after every update) therefore waits for the main thread, and a runBlocking write on the main
// thread queued behind it waits forever: the keyboard and the settings app froze on the FUTO logo. Running
// every edit on Dispatchers.IO means no write ever needs the main thread.
private class OffMainThreadDataStore(private val inner: DataStore<Preferences>) : DataStore<Preferences> {
    override val data: Flow<Preferences> get() = inner.data
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        withContext(Dispatchers.IO) { inner.updateData(transform) }
}

// Signal Keyboard: creation waits for the lock instead of skipping it. With writes on background threads, a
// write racing the first creation would otherwise get DefaultDataStore, which drops everything but the subtype.
private val dataStoreCreationLock = Any()

fun forceUnlockDatastore(context: Context): DataStore<Preferences>? {
    val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    if(!userManager.isUserUnlocked) return null // still in direct boot

    return unlockedDataStore ?: synchronized(dataStoreCreationLock) {
        unlockedDataStore ?: run {
            val newDataStore = OffMainThreadDataStore(PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler {
                    Log.e(
                        "SettingsBackup",
                        "The settings file is corrupted! Attempting to restore..."
                    )
                    runBlocking {
                        retrieveDatastoreBackup(context)
                    } ?: run {
                        Log.e(
                            "SettingsBackup",
                            "File is corrupted, and could not restore backup. Resetting to default"
                        )
                        preferencesOf()
                    }
                },
                migrations = listOf(),
                scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            ) {
                context.getPreferencesDataStoreFile()
            })

            writeDatastoreBackup(context, newDataStore)
            unlockedDataStore = newDataStore

            // Send new values to the DefaultDataStore for any listeners
            @OptIn(DelicateCoroutinesApi::class)
            GlobalScope.launch {
                newDataStore.data.collect { value ->
                    DefaultDataStore.sharedData.emit(value)
                }
            }

            newDataStore
        }
    }
}

private fun lockedDatastoreWithSubtypes(context: Context): DataStore<Preferences> {
    if (!DefaultDataStore.subtypesInitialized) {
        DefaultDataStore.subtypesInitialized = true

        LayoutManager.init(context)

        @OptIn(DelicateCoroutinesApi::class)
        GlobalScope.launch {
            DefaultDataStore.updateSubtypes(Subtypes.getDirectBootInitialLayouts(context))
        }
    }

    return DefaultDataStore
}

// Initializes unlockedDataStore, or uses DefaultDataStore if device is still locked (direct boot)
val Context.dataStore: DataStore<Preferences>
    get() {
        return unlockedDataStore ?: forceUnlockDatastore(this) ?: lockedDatastoreWithSubtypes(this)
    }


object PreferenceUtils {
    fun getDefaultSharedPreferences(context: Context): SharedPreferences {
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        return if (userManager.isUserUnlocked) {
            PreferenceManager.getDefaultSharedPreferences(context)
        } else {
            PreferenceManager.getDefaultSharedPreferences(context.createDeviceProtectedStorageContext())
        }
    }
}

val Context.isDirectBootUnlocked: Boolean
    get() {
        val userManager = getSystemService(Context.USER_SERVICE) as UserManager
        return userManager.isUserUnlocked
    }

class DataStoreHelper {
    @OptIn(DelicateCoroutinesApi::class)
    companion object {
        private var initialized: Boolean = false
        private var currentPreferences: Preferences = preferencesOf()

        @JvmStatic
        fun init(context: Context) {
            if(initialized) return
            initialized = true

            runBlocking {
                context.dataStore.data.first().let {
                    currentPreferences = it
                }
            }

            GlobalScope.launch {
                context.dataStore.data.collect {
                    currentPreferences = it
                }
            }
        }

        // Signal Keyboard: lets setSettingBlocking() make a value readable at once (see there)
        fun<T> setCachedSetting(key: Preferences.Key<T>, value: T) {
            currentPreferences = currentPreferences.toMutablePreferences().apply { this[key] = value }
        }

        @JvmStatic
        fun<T> getSettingOrNull(key: Preferences.Key<T>): T? = currentPreferences[key]

        @JvmStatic
        fun<T> getSetting(key: Preferences.Key<T>, default: T): T = getSettingOrNull(key) ?: default

        @JvmStatic
        fun<T> getSettingOrNull(setting: SettingsKey<T>): T? = getSettingOrNull(setting.key)

        @JvmStatic
        fun<T> getSetting(setting: SettingsKey<T>): T = getSettingOrNull(setting.key) ?: setting.default
    }
}


fun <T> Context.getSetting(key: Preferences.Key<T>, default: T): T {
    /*val valueFlow: Flow<T> =
        this.dataStore.data.map { preferences -> preferences[key] ?: default }.take(1)

    return valueFlow.first()*/

    return DataStoreHelper.getSetting(key, default)
}

fun <T> Context.getSettingFlow(key: Preferences.Key<T>, default: T): Flow<T> {
    return dataStore.data.map { preferences -> preferences[key] ?: default }.distinctUntilChanged()
}

suspend fun <T> Context.setSetting(key: Preferences.Key<T>, value: T) {
    this.dataStore.edit { preferences ->
        preferences[key] = value
    }
}


fun <T> Context.getSettingBlocking(key: Preferences.Key<T>, default: T): T {
    /*
    val context = this

    return runBlocking {
        context.getSetting(key, default)
    }*/

    return DataStoreHelper.getSetting(key, default)
}

fun <T> Context.getSettingBlocking(key: SettingsKey<T>): T {
    return getSettingBlocking(key.key, key.default)
}

// Signal Keyboard: blocking writes run on one background thread, in order, and the caller waits at most
// a moment. A plain runBlocking { dataStore.edit } on the main thread never returned on Android 17 (fresh
// install: Subtypes.addLanguage in LatinIME.onCreate) and in SettingsActivity.onCreate (Android 15), which
// froze the keyboard and the settings app on the FUTO logo. If the wait times out the write still finishes
// in the background, and the in-memory copy read by getSettingBlocking is updated right away.
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private val blockingWriteDispatcher = Dispatchers.IO.limitedParallelism(1)

@OptIn(DelicateCoroutinesApi::class)
fun <T> Context.setSettingBlocking(key: Preferences.Key<T>, value: T) {
    val context = this
    DataStoreHelper.setCachedSetting(key, value)
    val write = GlobalScope.launch(blockingWriteDispatcher) {
        try {
            context.setSetting(key, value)
        } catch (e: Exception) {
            Log.e("Settings", "Could not save setting ${key.name}", e)
        }
    }
    val onMainThread = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
    runBlocking {
        kotlinx.coroutines.withTimeoutOrNull(if (onMainThread) 1_000L else 10_000L) { write.join() }
    }
}

suspend fun <T> Context.getUnlockedSetting(key: SettingsKey<T>): T? {
    return unlockedDataStore?.let {
        val valueFlow: Flow<T> =
            it.data.map { preferences -> preferences[key.key] ?: key.default }.take(1)


        valueFlow.first()
    }
}

suspend fun Context.getUnlockedPreferences(): Preferences? {
    return unlockedDataStore?.data?.take(1)?.first()
}

fun <T> LifecycleOwner.deferSetSetting(context: Context, key: Preferences.Key<T>, value: T): Job {
    return lifecycleScope.launch {
        withContext(Dispatchers.Default) {
            context.setSetting(key, value)
        }
    }
}

data class SettingsKey<T>(
    val key: Preferences.Key<T>,
    val default: T
)

fun <T> Context.getSetting(key: SettingsKey<T>): T {
    return getSetting(key.key, key.default)
}

fun <T> Context.getSettingFlow(key: SettingsKey<T>): Flow<T> {
    return getSettingFlow(key.key, key.default)
}

suspend fun <T> Context.setSetting(key: SettingsKey<T>, value: T) {
    return setSetting(key.key, value)
}

fun <T> LifecycleOwner.deferSetSetting(context: Context, key: SettingsKey<T>, value: T): Job {
    return deferSetSetting(context, key.key, value)
}


val THEME_KEY = SettingsKey(
    key = stringPreferencesKey("activeThemeOption"),
    default = ""
)

val USE_SYSTEM_VOICE_INPUT = SettingsKey(
    key = booleanPreferencesKey("useSystemVoiceInput"),
    default = false
)

val SYSTEM_VOICE_INPUT_PACKAGE = SettingsKey(
    key = stringPreferencesKey("systemVoiceInputPackage"),
    default = ""
)

// Slate: on-device learning is back (SlateTraining), on by default
val USE_TRANSFORMER_FINETUNING = SettingsKey(
    key = booleanPreferencesKey("useTransformerFinetuning2"),
    default = true
)

val SUGGESTION_BLACKLIST = SettingsKey(
    key = stringSetPreferencesKey("suggestionBlacklist"),
    default = setOf()
)

val SHOW_EMOJI_SUGGESTIONS = SettingsKey(
    key = booleanPreferencesKey("suggestEmojis"),
    default = true
)

/** Slate: suggest only emojis this person has sent (3+ times) or usually puts after the word. */
val EMOJI_SUGGEST_ONLY_MINE = SettingsKey(
    key = booleanPreferencesKey("slate_emoji_only_mine"),
    default = true
)
