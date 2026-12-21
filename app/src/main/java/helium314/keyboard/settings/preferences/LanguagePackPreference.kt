// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.LanguagePacks
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.settings.FeedbackManager
import helium314.keyboard.settings.dialogs.PreferenceDialog
import helium314.keyboard.settings.filePicker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Download, import or remove the translation pack for the current app language (Android 11+). */
@Composable
fun LanguagePackPreference() {
    val ctx = LocalContext.current
    if (!remember { LanguagePacks.isNeeded(ctx) }) return
    val scope = rememberCoroutineScope()
    var showDialog by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) } // null: not downloading
    val installed = remember { LanguagePacks.installedPack(ctx) != null }
    val language = remember { LanguagePacks.displayName(ctx) }
    val hasInternet = remember {
        ctx.packageManager.checkPermission("android.permission.INTERNET", ctx.packageName) == PackageManager.PERMISSION_GRANTED
    }

    // H4: a staged pack waiting on the trust warning. Nothing installs
    // until the user confirms there; cancelling deletes the staged file.
    var staged by remember { mutableStateOf<Pair<LanguagePacks.Inspection, File>?>(null) }

    fun finish(result: LanguagePacks.Result) {
        progress = null
        showDialog = false
        staged = null
        when (result) {
            LanguagePacks.Result.OK -> ctx.getActivity()?.recreate() // show the new strings
            LanguagePacks.Result.INVALID -> FeedbackManager.message(ctx, R.string.language_pack_invalid)
            LanguagePacks.Result.WRONG_BUILD -> FeedbackManager.message(ctx, R.string.language_pack_wrong_build)
            LanguagePacks.Result.DOWNLOAD_FAILED -> FeedbackManager.message(ctx, R.string.language_pack_download_failed)
            LanguagePacks.Result.TOO_LARGE -> FeedbackManager.message(ctx, R.string.language_pack_too_large)
        }
    }

    fun onStaged(inspection: LanguagePacks.Inspection, file: File?) {
        progress = null
        if (file == null) finish(inspection.result) else staged = inspection to file
    }

    val launcher = filePicker { uri ->
        scope.launch {
            val (inspection, file) = withContext(Dispatchers.IO) { LanguagePacks.stageImport(ctx, uri) }
            onStaged(inspection, file)
        }
    }

    Preference(
        name = stringResource(R.string.language_pack_title),
        description = stringResource(if (installed) R.string.language_pack_installed else R.string.language_pack_missing, language),
        icon = R.drawable.ic_settings_languages,
        onClick = { showDialog = true }
    )
    if (!showDialog) return
    PreferenceDialog(
        onDismissRequest = { if (progress == null) showDialog = false },
        title = stringResource(R.string.language_pack_dialog_title, language),
        showCloseButton = progress == null,
        buttons = {
            Column(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val currentProgress = progress
                if (currentProgress != null) {
                    LinearProgressIndicator(progress = { currentProgress }, modifier = Modifier.fillMaxWidth())
                    return@Column
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = {
                        if (!hasInternet) { // offline flavor: get the file in the browser, then import it
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LanguagePacks.RELEASES_URL)))
                            return@Button
                        }
                        progress = 0f
                        scope.launch {
                            val (inspection, file) = withContext(Dispatchers.IO) {
                                LanguagePacks.stageDownload(ctx) { p -> scope.launch { progress = p } }
                            }
                            onStaged(inspection, file)
                        }
                    }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.download)) }
                    OutlinedButton(onClick = {
                        launcher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"))
                    }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.button_import)) }
                    if (installed) {
                        Button(onClick = {
                            LanguagePacks.remove(ctx)
                            finish(LanguagePacks.Result.OK)
                        }, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) { Text(stringResource(R.string.delete)) }
                    }
                }
            }
        }
    ) {
        Text(stringResource(R.string.language_pack_dialog_message, language), style = MaterialTheme.typography.bodyMedium)
    }
    staged?.let { (inspection, file) ->
        LanguagePackTrustDialog(
            inspection = inspection,
            onConfirm = {
                scope.launch {
                    val result = withContext(Dispatchers.IO) { LanguagePacks.confirmInstall(ctx, file) }
                    finish(result)
                }
            },
            onCancel = {
                LanguagePacks.discardStaged(file)
                staged = null
            }
        )
    }
}

/**
 * H4 trust warning, shown before any pack installs (import or download).
 * The text is hard-coded EN/BN/HI, never a string resource: a pack
 * overlays resources, so a resource-based warning could itself be
 * reworded by a pack that is already installed. Other app languages
 * get the English text (named limit in docs/security/LANGUAGE-PACK-TRUST.md).
 */
@Composable
private fun LanguagePackTrustDialog(
    inspection: LanguagePacks.Inspection,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val ctx = LocalContext.current
    val lang = ctx.resources.configuration.locales[0].language
    val protected = inspection.protectedOverrides
    val (title, message, confirm, cancel) = when (lang) {
        "bn" -> listOf(
            "এই অনুবাদ ফাইলটিকে বিশ্বাস করবেন?",
            (if (inspection.officiallySigned)
                "এই ফাইলটিতে অফিসিয়াল TypeMova স্বাক্ষর আছে। তবুও জেনে রাখুন: " else
                "এই ফাইলটিতে কোনো অফিসিয়াল স্বাক্ষর নেই — যে কেউ এটি বানাতে পারে। ") +
                "একটি অনুবাদ প্যাক অ্যাপের প্রায় সব লেখা বদলে দিতে পারে, যার মধ্যে সম্মতির বার্তা, " +
                "API-কী দেওয়ার নির্দেশনা এবং মুছে ফেলার সতর্কবার্তাও আছে" +
                (if (protected > 0) " — এই ফাইলটি এমন ${protected}টি নিরাপত্তা-সংবেদনশীল লেখা বদলায়" else "") +
                "। শুধুমাত্র তখনই ইনস্টল করুন যখন আপনি জানেন ফাইলটি কোথা থেকে এসেছে এবং উৎসটিকে বিশ্বাস করেন।",
            "আমি বিশ্বাস করি — ইনস্টল করুন",
            "বাতিল করুন"
        )
        "hi" -> listOf(
            "क्या इस अनुवाद फ़ाइल पर भरोसा करें?",
            (if (inspection.officiallySigned)
                "इस फ़ाइल पर आधिकारिक TypeMova हस्ताक्षर है। फिर भी जान लें: " else
                "इस फ़ाइल पर कोई आधिकारिक हस्ताक्षर नहीं है — इसे कोई भी बना सकता है। ") +
                "एक अनुवाद पैक ऐप का लगभग सारा पाठ बदल सकता है, जिसमें सहमति संदेश, " +
                "API-कुंजी डालने के निर्देश और हटाने की चेतावनियाँ भी शामिल हैं" +
                (if (protected > 0) " — यह फ़ाइल ऐसे $protected सुरक्षा-संवेदनशील पाठ बदलती है" else "") +
                "। केवल तभी इंस्टॉल करें जब आप जानते हों कि फ़ाइल कहाँ से आई है और आप उस स्रोत पर भरोसा करते हों।",
            "मुझे भरोसा है — इंस्टॉल करें",
            "रद्द करें"
        )
        else -> listOf(
            "Trust this translation file?",
            (if (inspection.officiallySigned)
                "This file carries an official TypeMova signature. Still, know this: " else
                "This file has no official signature — anyone could have made it. ") +
                "A translation pack can reword almost every text in the app, including " +
                "consent messages, API-key instructions and delete warnings" +
                (if (protected > 0) " — this file replaces $protected such security-sensitive texts" else "") +
                ". Only install it if you know where the file came from and trust that source.",
            "I trust it — install",
            "Cancel"
        )
    }
    PreferenceDialog(
        onDismissRequest = onCancel,
        title = title,
        showCloseButton = true,
        buttons = {
            Column(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onConfirm, modifier = Modifier.fillMaxWidth()) { Text(confirm) }
                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(cancel) }
            }
        }
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}
