package org.futo.inputmethod.latin.uix.settings.pages

// Slate: app profiles — each group of apps learns its own words (org.futo.inputmethod.latin.SlateProfiles)

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import org.futo.inputmethod.latin.SlateProfiles
import org.futo.inputmethod.latin.uix.settings.NavigationItem
import org.futo.inputmethod.latin.uix.settings.NavigationItemStyle
import org.futo.inputmethod.latin.uix.settings.ScreenTitle
import org.futo.inputmethod.latin.uix.settings.ScrollableList
import org.futo.inputmethod.latin.uix.settings.SettingToggleRaw
import org.futo.inputmethod.latin.uix.settings.Tip
import org.futo.inputmethod.latin.uix.settings.slateTextFieldColors
import org.futo.inputmethod.latin.uix.settings.useDataStore
import org.futo.inputmethod.latin.uix.settings.useSharedPrefsBool

const val SLATE_PROFILES_NAV_PATH = "slateProfiles"
const val SLATE_PROFILE_NAV_PATH = "slateProfile"

private fun appNames(labels: Map<String, String>, apps: Collection<String>): String =
    apps.map { labels[it] ?: (if (it == AiAppAllowlist.SIGNAL) "Signal" else it) }.sorted().joinToString(", ")

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AppProfilesScreen(navController: NavHostController = rememberNavController()) {
    val context = LocalContext.current
    remember { SlateProfiles.init(context) }
    val profiles by SlateProfiles.list.collectAsState()
    val enabled = useSharedPrefsBool(SlateProfiles.PREF_ENABLED, true)
    val (aiApps, _) = useDataStore(AiAppAllowlist.KEY)
    val labels = remember { launcherApps(context).associate { it.packageName to it.label } }
    var newName by remember { mutableStateOf("") }
    var confirmForget by remember { mutableStateOf(false) }

    ScrollableList {
        ScreenTitle("App profiles", showBack = true, navController)
        Tip("Each profile learns its own words, so what you type in Signal doesn't show up as " +
            "suggestions in other apps. Words you add to your personal dictionary are shared by all profiles.")

        SettingToggleRaw(
            title = "Separate learning per profile",
            subtitle = if (enabled.value) "On" else "Off: every app learns from and suggests the same words",
            enabled = enabled.value,
            setValue = { enabled.setValue(it) }
        )

        if (enabled.value) {
            NavigationItem(
                title = "Personal",
                subtitle = "Apps: " + appNames(labels, aiApps).ifEmpty { "none" } +
                    ". Uses your AI model and keeps the words learned so far. Tap to change apps.",
                style = NavigationItemStyle.Misc,
                navigate = { navController.navigate("aiApps") }
            )

            profiles.forEach { p ->
                NavigationItem(
                    title = p.name,
                    subtitle = if (p.apps.isEmpty()) "No apps yet. Tap to add some."
                        else "Apps: " + appNames(labels, p.apps),
                    style = NavigationItemStyle.Misc,
                    navigate = { navController.navigate("$SLATE_PROFILE_NAV_PATH/${p.id}") }
                )
            }

            NavigationItem(
                title = "Everything else",
                subtitle = "All other apps share this one. Tap to forget the words it learned.",
                style = NavigationItemStyle.MiscNoArrow,
                navigate = { confirmForget = true }
            )

            Row(modifier = Modifier.padding(16.dp, 8.dp, 8.dp, 4.dp)) {
                OutlinedTextField(
                    value = newName, onValueChange = { newName = it }, modifier = Modifier.weight(1.0f),
                    label = { Text("New profile name (e.g. Work)") }, singleLine = true,
                    shape = RoundedCornerShape(14.dp), colors = slateTextFieldColors()
                )
                IconButton(onClick = {
                    val p = SlateProfiles.add(context, newName)
                    newName = ""
                    navController.navigate("$SLATE_PROFILE_NAV_PATH/${p.id}")
                }, modifier = Modifier.align(Alignment.CenterVertically)) {
                    Icon(Icons.Default.Add, contentDescription = "Add profile")
                }
            }
        }
    }

    if (confirmForget) ConfirmDialog(
        title = "Forget words?",
        text = "Words learned in apps outside your profiles will be forgotten. Other profiles aren't affected.",
        confirm = "Forget",
        onConfirm = {
            SlateProfiles.forget(context, SlateProfiles.GENERAL)
            Toast.makeText(context, "Forgotten", Toast.LENGTH_SHORT).show()
        },
        onDismiss = { confirmForget = false }
    )
}

@Composable
fun AppProfileScreen(navController: NavHostController, id: String) {
    val context = LocalContext.current
    remember { SlateProfiles.init(context) }
    val profiles by SlateProfiles.list.collectAsState()
    val profile = profiles.firstOrNull { it.id == id }
    val (aiApps, _) = useDataStore(AiAppAllowlist.KEY)
    val apps = remember { launcherApps(context) }
    var name by remember(id) { mutableStateOf(profile?.name ?: "") }
    var confirmForget by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (profile == null) {
        ScrollableList { ScreenTitle("Profile deleted", showBack = true, navController) }
        return
    }

    ScrollableList {
        ScreenTitle(profile.name, showBack = true, navController)

        OutlinedTextField(
            value = name, onValueChange = { name = it; SlateProfiles.rename(context, id, it) },
            modifier = Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 4.dp),
            label = { Text("Name") }, singleLine = true,
            shape = RoundedCornerShape(14.dp), colors = slateTextFieldColors()
        )

        Tip("Switch on the apps that should share this profile's words. An app can only be in one profile.")

        val (mine, rest) = apps.partition { it.packageName in profile.apps }
        (mine + rest).forEach { app ->
            val inPersonal = aiApps.contains(app.packageName)
            val other = profiles.firstOrNull { it.id != id && app.packageName in it.apps }
            SettingToggleRaw(
                title = app.label,
                subtitle = when {
                    inPersonal -> "In Personal (the AI apps)"
                    other != null -> "Now in ${other.name}"
                    else -> null
                },
                enabled = app.packageName in profile.apps,
                disabled = inPersonal,
                setValue = { on -> SlateProfiles.setApp(context, id, app.packageName, on) },
                compact = true
            )
        }

        NavigationItem(
            title = "Forget words this profile learned",
            style = NavigationItemStyle.MiscNoArrow,
            navigate = { confirmForget = true }
        )
        NavigationItem(
            title = "Delete profile",
            subtitle = "Its apps go back to Everything else",
            style = NavigationItemStyle.MiscNoArrow,
            navigate = { confirmDelete = true }
        )
    }

    if (confirmForget) ConfirmDialog(
        title = "Forget words?",
        text = "Words learned in ${profile.name} will be forgotten. Other profiles aren't affected.",
        confirm = "Forget",
        onConfirm = {
            SlateProfiles.forget(context, id)
            Toast.makeText(context, "Forgotten", Toast.LENGTH_SHORT).show()
        },
        onDismiss = { confirmForget = false }
    )
    if (confirmDelete) ConfirmDialog(
        title = "Delete ${profile.name}?",
        text = "The profile and the words it learned will be deleted.",
        confirm = "Delete",
        onConfirm = {
            SlateProfiles.delete(context, id)
            navController.navigateUp()
        },
        onDismiss = { confirmDelete = false }
    )
}
