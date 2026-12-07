package org.futo.inputmethod.latin.uix.settings.pages

// Slate: lists the words autocorrect leaves alone (org.futo.inputmethod.latin.KeptWords)

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import org.futo.inputmethod.latin.KeptWords
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.uix.settings.NavigationItem
import org.futo.inputmethod.latin.uix.settings.NavigationItemStyle
import org.futo.inputmethod.latin.uix.settings.ScreenTitle
import org.futo.inputmethod.latin.uix.settings.ScrollableList
import org.futo.inputmethod.latin.uix.settings.SettingItem
import org.futo.inputmethod.latin.uix.settings.Tip

const val KEPT_WORDS_NAV_PATH = "keptWords"

@Composable
fun KeptWordsScreen(navController: NavHostController = rememberNavController()) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { KeptWords.init(context) }
    val words by KeptWords.list.collectAsState()

    ScrollableList {
        ScreenTitle(stringResource(R.string.slate_kept_words_title), showBack = true, navController)
        Tip(stringResource(R.string.slate_kept_words_tip))

        if (words.isEmpty()) {
            SettingItem(stringResource(R.string.slate_kept_words_empty)) { }
        } else {
            words.forEach { word ->
                SettingItem(word, compact = true) {
                    IconButton(onClick = { KeptWords.remove(context, word) }) {
                        Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.slate_kept_words_remove, word))
                    }
                }
            }
            NavigationItem(
                title = stringResource(R.string.slate_kept_words_clear),
                style = NavigationItemStyle.MiscNoArrow,
                navigate = { KeptWords.clear(context) }
            )
        }
    }
}
