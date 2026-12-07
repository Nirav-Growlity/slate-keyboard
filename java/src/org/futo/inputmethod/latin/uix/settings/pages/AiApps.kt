package org.futo.inputmethod.latin.uix.settings.pages

// Signal Keyboard (personal modification of FUTO Keyboard):
// the transformer language model only runs in apps the user allows (default: Signal).

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import org.futo.inputmethod.latin.uix.SettingsKey
import org.futo.inputmethod.latin.uix.getSetting
import org.futo.inputmethod.latin.uix.settings.ScreenTitle
import org.futo.inputmethod.latin.uix.settings.ScrollableList
import org.futo.inputmethod.latin.uix.settings.SettingToggleRaw
import org.futo.inputmethod.latin.uix.settings.Tip
import org.futo.inputmethod.latin.uix.settings.useDataStore

object AiAppAllowlist {
    const val SIGNAL = "org.thoughtcrime.securesms"

    /** Keep the model in memory this long after leaving an allowed app, then free it. */
    const val UNLOAD_DELAY_MS = 3 * 60 * 1000L

    val KEY = SettingsKey(
        key = stringSetPreferencesKey("lmAllowedApps"),
        default = setOf(SIGNAL)
    )

    fun isAllowed(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrEmpty()) return false
        return context.getSetting(KEY).contains(packageName)
    }
}

internal data class AppEntry(val label: String, val packageName: String)

internal fun launcherApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

@Composable
fun AiAppsScreen(navController: NavHostController = rememberNavController()) {
    val context = LocalContext.current
    val (allowed, setAllowed) = useDataStore(AiAppAllowlist.KEY)
    val apps = remember { launcherApps(context) }
    val (on, off) = apps.partition { allowed.contains(it.packageName) }

    ScrollableList {
        ScreenTitle("AI suggestions in these apps", showBack = true, navController)
        Tip("Your personal language model only runs while you type in the apps switched on here. " +
            "Everywhere else the keyboard works normally, without the model, so no extra battery or memory is used.")

        (on + off).forEach { app ->
            SettingToggleRaw(
                title = app.label,
                subtitle = app.packageName,
                enabled = allowed.contains(app.packageName),
                setValue = { enable ->
                    setAllowed(if (enable) allowed + app.packageName else allowed - app.packageName)
                },
                compact = true
            )
        }
    }
}
