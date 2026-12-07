package org.futo.inputmethod.latin.uix.settings.pages

// Slate: settings for on-device learning (org.futo.inputmethod.latin.xlm.SlateTraining)

import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.futo.inputmethod.latin.uix.USE_TRANSFORMER_FINETUNING
import org.futo.inputmethod.latin.uix.settings.NavigationItem
import org.futo.inputmethod.latin.uix.settings.NavigationItemStyle
import org.futo.inputmethod.latin.uix.settings.ScreenTitle
import org.futo.inputmethod.latin.uix.settings.ScrollableList
import org.futo.inputmethod.latin.uix.settings.SettingItem
import org.futo.inputmethod.latin.uix.settings.SettingToggleDataStore
import org.futo.inputmethod.latin.uix.settings.Tip
import org.futo.inputmethod.latin.uix.settings.useDataStoreValue
import org.futo.inputmethod.latin.xlm.LanguageModelFacilitatorRequest
import org.futo.inputmethod.latin.xlm.SlateTraining
import org.futo.inputmethod.latin.xlm.TrainingWorkerStatus

const val SLATE_LEARNING_NAV_PATH = "slateLearning"

@Composable
fun SlateLearningScreen(navController: NavHostController = rememberNavController()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val enabled = useDataStoreValue(USE_TRANSFORMER_FINETUNING)
    var status by remember { mutableStateOf(SlateTraining.Status()) }
    var logged by remember { mutableIntStateOf(0) }
    var hasBackup by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(refresh, enabled) {
        while (true) {
            withContext(Dispatchers.IO) {
                status = SlateTraining.readStatus(context)
                logged = SlateTraining.loadLog(context).size
                hasBackup = SlateTraining.backupFile(context).exists()
            }
            delay(3000) // a run can finish while this page is open
        }
    }

    ScrollableList {
        ScreenTitle("Learning from your typing", showBack = true, navController)
        Tip(
            "Your personal language model keeps learning from what you type in the apps on the " +
            "AI list (Text Prediction → AI suggestions in these apps). About once a day, while the " +
            "phone is charging and idle, it trains a new version, checks it on words it didn't " +
            "train on, and only uses it if it guesses your words at least as well. Nothing leaves " +
            "the phone. Passwords and incognito fields are never recorded."
        )

        SettingToggleDataStore(
            title = "Learn from my typing",
            setting = USE_TRANSFORMER_FINETUNING,
            subtitle = "Records the words you type in AI apps and trains your model on them"
        )

        if (enabled) {
            val last = if (status.lastRun > 0) {
                DateUtils.getRelativeTimeSpanString(status.lastRun, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
            } else null
            val state = when {
                status.running -> "Training now…"
                last == null -> "Hasn't trained yet"
                else -> when (status.result) {
                    "improved" -> "Updated $last"
                    "kept" -> "Checked $last, kept the current model"
                    "restored" -> "Restored $last"
                    "stopped" -> "Stopped early $last"
                    "error" -> "Didn't work $last"
                    else -> "Last checked $last"
                }
            }
            SettingItem(
                title = state,
                subtitle = listOfNotNull(
                    status.detail.takeIf { it.isNotBlank() && !status.running },
                    "$logged words recorded" + if (status.improvements > 0) " · improved ${status.improvements}×" else ""
                ).joinToString("\n")
            ) { }

            NavigationItem(
                title = "Train now",
                subtitle = "Starts in a few seconds and takes a few minutes. Best while charging.",
                style = NavigationItemStyle.MiscNoArrow,
                navigate = {
                    SlateTraining.trainNow(context)
                    Toast.makeText(context, "Training will start shortly", Toast.LENGTH_SHORT).show()
                    refresh++
                }
            )

            if (hasBackup) {
                NavigationItem(
                    title = "Restore previous model",
                    subtitle = "Undo the last training if typing got worse",
                    style = NavigationItemStyle.MiscNoArrow,
                    navigate = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { SlateTraining.restorePrevious(context) }
                            Toast.makeText(context, if (ok) "Previous model restored" else "Couldn't restore right now", Toast.LENGTH_SHORT).show()
                            refresh++
                        }
                    }
                )
            }

            NavigationItem(
                title = "Delete recorded words",
                subtitle = "Clears what's waiting to be learned (your model stays as it is)",
                style = NavigationItemStyle.MiscNoArrow,
                navigate = {
                    scope.launch {
                        TrainingWorkerStatus.lmRequest.emit(LanguageModelFacilitatorRequest.ClearTrainingLog)
                        withContext(Dispatchers.IO) { SlateTraining.deleteLog(context) }
                        Toast.makeText(context, "Recorded words deleted", Toast.LENGTH_SHORT).show()
                        refresh++
                    }
                }
            )
        }
    }
}
