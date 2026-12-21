// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.dialogs

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.LocaleUtils.localizedDisplayName
import helium314.keyboard.latin.dictionary.LeanTypeDictionaries
import helium314.keyboard.latin.dictionary.MainDictChoice
import helium314.keyboard.latin.utils.DictionaryInfoUtils
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.preferences.PluginUpdateHelper
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Name of a dictionary source in the list of downloads, not translated. */
@Composable
fun DictionarySourceName(name: String) {
    Text(name, Modifier.padding(top = 8.dp, start = 4.dp), color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge)
}

/** Download row for the LeanType dictionary of [locale]. Returns false if there is nothing to show. */
@Composable
fun LeanTypeDictionarySection(locale: Locale, refreshTrigger: Int, onRefresh: () -> Unit): Boolean {
    val ctx = LocalContext.current
    // the offline flavor can't read the manifest, it sends the browser to the release page
    val isOffline = BuildConfig.FLAVOR == "offline"
    var language by remember { mutableStateOf(if (isOffline) null else LeanTypeDictionaries.cached(ctx, locale)) }
    // H6: opening this screen shows the cached list only. The manifest
    // fetch waits for the Check for updates tap, unless the auto-check
    // opt-in is on. `checked` remembers a fetch already happened, so a
    // locale with no dictionary hides its row after checking, as before.
    var loading by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun checkForUpdates() {
        if (isOffline || loading) return
        loading = true
        scope.launch {
            language = withContext(Dispatchers.IO) { LeanTypeDictionaries.fetch(ctx.applicationContext, locale) }
            loading = false
            checked = true
        }
    }
    LaunchedEffect(locale) {
        if (!isOffline && PluginUpdateHelper.autoCheckEnabled(ctx)) checkForUpdates()
    }
    val published = language
    if (published == null && !isOffline && checked && !loading) return false

    val dir = remember { DictionaryInfoUtils.getCacheDirectoryForLocale(locale, ctx)?.let { File(it) } } ?: return false
    val installed = remember(refreshTrigger) {
        if (!File(dir, MainDictChoice.LEANTYPE).exists()) null
        else ctx.prefs().getString(LeanTypeDictionaries.versionKey(dir.name), "")
    }
    val installedVersion = installed?.substringBefore(':')?.toIntOrNull()
    val hasUpdate = published != null && installedVersion != null && published.version > installedVersion
    var choosing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }

    fun install(tier: String) {
        val chosen = published ?: return
        progress = 0f
        // an update of a dictionary that is not in use should not switch to it
        val use = !hasUpdate || MainDictChoice.selected(dir.listFiles().orEmpty(), ctx.prefs())?.name == MainDictChoice.LEANTYPE
        scope.launch {
            val success = withContext(Dispatchers.IO) {
                LeanTypeDictionaries.install(ctx.applicationContext, locale, chosen, tier, use) { progress = it }
            }
            progress = null
            if (success) {
                onRefresh()
            } else {
                Toast.makeText(ctx, R.string.download_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    DictionarySourceName("LeanType")
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                locale.localizedDisplayName(LocalResources.current) + if (published?.isBeta == true) " (beta)" else "",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                stringResource(when {
                    loading -> R.string.voice_badge_loading
                    progress != null -> R.string.downloading
                    hasUpdate -> R.string.dictionary_update_available
                    installed != null -> R.string.installed
                    published == null && !isOffline -> R.string.update_check_manual_hint
                    else -> R.string.dictionary_available_in_repo
                }),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) }
        }
        if (progress == null && !loading && published == null && !isOffline)
            androidx.compose.material3.OutlinedButton(
                modifier = Modifier.height(32.dp),
                onClick = { checkForUpdates() }
            ) {
                Text(stringResource(R.string.updates_check_title), style = MaterialTheme.typography.labelMedium)
            }
        else if (progress == null && !loading)
            Button(
                modifier = Modifier.height(32.dp),
                onClick = {
                    if (isOffline) {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, LeanTypeDictionaries.RELEASES_URL.toUri())
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        Toast.makeText(ctx, R.string.downloading_in_browser_import, Toast.LENGTH_LONG).show()
                    } else if (hasUpdate) {
                        install(installed!!.substringAfter(':'))
                    } else {
                        choosing = true
                    }
                }
            ) {
                Text(stringResource(if (hasUpdate) R.string.upgrade else R.string.download),
                    style = MaterialTheme.typography.labelMedium)
            }
    }
    if (!isOffline && published != null && !checked)
        androidx.compose.material3.TextButton(onClick = { checkForUpdates() }, enabled = !loading) {
            Text(stringResource(if (loading) R.string.updates_checking else R.string.updates_check_title),
                style = MaterialTheme.typography.labelMedium)
        }
    if (choosing && published != null)
        ThreeButtonAlertDialog(
            onDismissRequest = { choosing = false },
            onConfirmed = {},
            confirmButtonText = null,
            title = { Text(stringResource(R.string.download_dictionary_for_language, locale.localizedDisplayName(LocalResources.current))) },
            content = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("lite" to published.lite, "full" to published.full).forEach { (tier, download) ->
                        Button(onClick = { choosing = false; install(tier) }, modifier = Modifier.weight(1f)) {
                            val name = if (tier == "full") "Full" else "Lite"
                            Text("$name (${"%.1f".format(download.bytes / 1_000_000f)} MB)", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        )
    return true
}
