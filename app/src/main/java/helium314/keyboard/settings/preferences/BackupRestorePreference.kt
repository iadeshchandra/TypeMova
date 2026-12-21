// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import android.content.Intent
import android.net.Uri
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.result.ActivityResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.MutableState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Checkbox
import app.typemova.keyboard.backup.BackupCrypto
import app.typemova.keyboard.phonetic.LearnedWordsFileStore
import helium314.keyboard.dictionarypack.DictionaryPackConstants
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.emoji.SupportedEmojis
import helium314.keyboard.latin.AppUpgrade
import helium314.keyboard.latin.PlaintextKeyMigration
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.FileUtils
import helium314.keyboard.latin.database.Database
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.DeviceProtectedUtils
import helium314.keyboard.latin.utils.ExecutorUtils
import helium314.keyboard.latin.utils.LayoutUtilsCustom
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.ProofreadService
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.PersonalDictionaryTransfer
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.dialogs.InfoDialog
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import helium314.keyboard.settings.filePicker
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.FileInputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import helium314.keyboard.settings.FeedbackManager

@Composable
fun BackupRestorePreference(setting: Setting) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    var showApiKeyWarningDialog by rememberSaveable { mutableStateOf(false) }
    // Security audit 2026-12-21 H3: encryption is the recommended default;
    // turning it off goes through an explicit unencrypted-backup warning.
    var encryptBackup by rememberSaveable { mutableStateOf(true) }
    var showUnencryptedWarningDialog by rememberSaveable { mutableStateOf(false) }
    var showCreatePassphraseDialog by rememberSaveable { mutableStateOf(false) }
    var showRestorePassphraseDialog by rememberSaveable { mutableStateOf(false) }
    var showWrongPassphraseDialog by rememberSaveable { mutableStateOf(false) }
    // The passphrase itself is NEVER saveable/persisted: plain remember,
    // wiped after use. It must not survive process death or be written
    // to saved-instance state, preferences, or logs.
    val pendingPassphrase = remember { mutableStateOf<CharArray?>(null) }
    val pendingRestoreUri = remember { mutableStateOf<Uri?>(null) }
    fun clearPendingPassphrase() {
        pendingPassphrase.value?.fill('\u0000')
        pendingPassphrase.value = null
    }
    val ctx = LocalContext.current
    var error: String? by rememberSaveable { mutableStateOf(null) }
    var selectedCategories by remember {
        mutableStateOf(
            setOf(
                BackupCategory.LAYOUTS,
                BackupCategory.THEME_APPEARANCE,
                BackupCategory.DICTIONARIES,
                BackupCategory.PERSONAL_DICTIONARY,
                BackupCategory.TEXT_EXPANDER,
                BackupCategory.TYPING_HISTORY,
                BackupCategory.CLIPBOARD,
                BackupCategory.GENERAL_SETTINGS
            )
        )
    }
    val backupLauncher = backupLauncher(selectedCategories, pendingPassphrase) { error = it }
    val restoreLauncher = restoreLauncher(
        selectedCategories,
        onNeedPassphrase = { uri ->
            pendingRestoreUri.value = uri
            showRestorePassphraseDialog = true
        },
        onWrongPassphrase = { showWrongPassphraseDialog = true }
    ) { error = it }
    fun launchBackupFilePicker(encrypted: Boolean) {
        val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Calendar.getInstance().time)
        val baseName = ctx.getString(R.string.english_ime_name).replace(" ", "_") +
            "_backup_$currentDate"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(
                Intent.EXTRA_TITLE,
                if (encrypted) "$baseName.${BackupCrypto.FILE_EXTENSION}" else "$baseName.zip"
            )
            .setType(if (encrypted) BackupCrypto.MIME_TYPE else "application/zip")
        backupLauncher.launch(intent)
    }
    Preference(name = setting.title, onClick = { clearPendingPassphrase(); showDialog = true })
    if (showDialog) {
        ConfirmationDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.backup_restore_title)) },
            content = {
                Column {
                    Text(
                        text = stringResource(R.string.backup_select_items),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    val categories = listOf(
                        BackupCategory.LAYOUTS to R.string.backup_category_layouts,
                        BackupCategory.THEME_APPEARANCE to R.string.backup_category_theme,
                        BackupCategory.DICTIONARIES to R.string.backup_category_dictionaries,
                        BackupCategory.PERSONAL_DICTIONARY to R.string.backup_category_personal_dictionary,
                        BackupCategory.TEXT_EXPANDER to R.string.backup_category_text_expander,
                        BackupCategory.TYPING_HISTORY to R.string.backup_category_typing_history,
                        BackupCategory.CLIPBOARD to R.string.backup_category_clipboard,
                        BackupCategory.API_KEYS to R.string.backup_category_api_keys,
                        BackupCategory.GENERAL_SETTINGS to R.string.backup_category_general
                    )
                    categories.forEach { (category, stringResId) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .toggleable(
                                    value = selectedCategories.contains(category),
                                    onValueChange = { checked ->
                                        if (category == BackupCategory.API_KEYS && checked) {
                                            showApiKeyWarningDialog = true
                                        } else {
                                            selectedCategories = if (checked) {
                                                selectedCategories + category
                                            } else {
                                                selectedCategories - category
                                            }
                                        }
                                    }
                                )
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = selectedCategories.contains(category),
                                onCheckedChange = null
                            )
                            Text(
                                text = stringResource(stringResId),
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .toggleable(
                                value = encryptBackup,
                                onValueChange = { encryptBackup = it }
                            )
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(checked = encryptBackup, onCheckedChange = null)
                        Text(
                            text = stringResource(R.string.backup_encrypt_option),
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    Text(
                        text = stringResource(
                            if (encryptBackup) R.string.backup_encrypt_note
                            else R.string.backup_unencrypted_note
                        ),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Text(text = stringResource(R.string.backup_restore_message))
                }
            },
            confirmButtonText = stringResource(R.string.button_backup),
            neutralButtonText = stringResource(R.string.button_restore),
            onNeutral = {
                if (selectedCategories.isEmpty()) {
                    Toast.makeText(ctx, "Please select at least one category", Toast.LENGTH_SHORT).show()
                    return@ConfirmationDialog
                }
                showDialog = false
                // Plain .zip backups and encrypted .tmbackup files; the
                // restore flow sniffs the file header to tell them apart.
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*")
                    .putExtra(
                        Intent.EXTRA_MIME_TYPES,
                        arrayOf("application/zip", BackupCrypto.MIME_TYPE)
                    )
                restoreLauncher.launch(intent)
            },
            onConfirmed = {
                if (selectedCategories.isEmpty()) {
                    Toast.makeText(ctx, "Please select at least one category", Toast.LENGTH_SHORT).show()
                    return@ConfirmationDialog
                }
                if (encryptBackup) {
                    showCreatePassphraseDialog = true
                } else {
                    // Never silently write a readable backup (audit H3).
                    showUnencryptedWarningDialog = true
                }
            }
        )
    }
    if (showApiKeyWarningDialog) {
        ConfirmationDialog(
            onDismissRequest = { showApiKeyWarningDialog = false },
            title = { Text(stringResource(R.string.backup_api_keys_warning_title)) },
            content = {
                Text(text = stringResource(R.string.backup_api_keys_warning_message))
            },
            confirmButtonText = stringResource(R.string.backup_api_keys_warning_confirm),
            onConfirmed = {
                showApiKeyWarningDialog = false
                selectedCategories = selectedCategories + BackupCategory.API_KEYS
            }
        )
    }
    if (showUnencryptedWarningDialog) {
        ConfirmationDialog(
            onDismissRequest = { showUnencryptedWarningDialog = false },
            title = { Text(stringResource(R.string.backup_warning_title)) },
            content = {
                Column {
                    Text(text = stringResource(R.string.backup_warning_message))
                    if (selectedCategories.contains(BackupCategory.API_KEYS)) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = stringResource(R.string.backup_warning_keys_message))
                    }
                }
            },
            confirmButtonText = stringResource(R.string.backup_warning_save_anyway),
            cancelButtonText = stringResource(android.R.string.cancel),
            onConfirmed = {
                showUnencryptedWarningDialog = false
                showDialog = false
                clearPendingPassphrase()
                launchBackupFilePicker(encrypted = false)
            }
        )
    }
    if (showCreatePassphraseDialog) {
        PassphraseDialog(
            title = stringResource(R.string.backup_passphrase_title),
            message = stringResource(R.string.backup_passphrase_message),
            confirmButtonText = stringResource(R.string.backup_passphrase_create),
            requireConfirmation = true,
            onDismissRequest = { showCreatePassphraseDialog = false },
            onConfirmed = { passphrase ->
                showCreatePassphraseDialog = false
                showDialog = false
                clearPendingPassphrase()
                pendingPassphrase.value = passphrase
                launchBackupFilePicker(encrypted = true)
            }
        )
    }
    if (showRestorePassphraseDialog) {
        PassphraseDialog(
            title = stringResource(R.string.backup_restore_passphrase_title),
            message = stringResource(R.string.backup_restore_passphrase_message),
            confirmButtonText = stringResource(R.string.backup_restore_passphrase_button),
            requireConfirmation = false,
            onDismissRequest = {
                showRestorePassphraseDialog = false
                pendingRestoreUri.value = null
            },
            onConfirmed = { passphrase ->
                showRestorePassphraseDialog = false
                val uri = pendingRestoreUri.value
                pendingRestoreUri.value = null
                if (uri != null) {
                    startRestore(
                        ctx, uri, passphrase, selectedCategories,
                        onError = { error = it },
                        onWrongPassphrase = { showWrongPassphraseDialog = true }
                    )
                } else {
                    passphrase.fill('\u0000')
                }
            }
        )
    }
    if (showWrongPassphraseDialog) {
        InfoDialog(
            stringResource(R.string.backup_wrong_passphrase),
            stringResource(R.string.backup_restore_passphrase_title)
        ) { showWrongPassphraseDialog = false }
    }
    val currentError = error
    if (currentError != null) {
        InfoDialog(
            if (currentError.startsWith("b"))
                stringResource(R.string.backup_error, currentError.drop(1))
            else stringResource(R.string.restore_error, currentError.drop(1))
        ) { error = null }
    }
}

/**
 * Masked passphrase entry. State is plain [remember], never saveable, so
 * the passphrase cannot land in saved-instance state. The confirmed value
 * is handed over as a [CharArray] the caller wipes after use.
 */
@Composable
private fun PassphraseDialog(
    title: String,
    message: String,
    confirmButtonText: String,
    requireConfirmation: Boolean,
    onDismissRequest: () -> Unit,
    onConfirmed: (CharArray) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val tooShort = requireConfirmation &&
        passphrase.length < BackupCrypto.MIN_PASSPHRASE_LENGTH
    val mismatch = requireConfirmation && confirmation.isNotEmpty() &&
        passphrase != confirmation
    ThreeButtonAlertDialog(
        // Queue 5 (audit M6): FLAG_SECURE on the passphrase window, so
        // screenshots and recents thumbnails cannot capture it.
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = onDismissRequest,
        onConfirmed = { onConfirmed(passphrase.toCharArray()) },
        checkOk = {
            passphrase.isNotEmpty() && !tooShort &&
                (!requireConfirmation || passphrase == confirmation)
        },
        confirmButtonText = confirmButtonText,
        cancelButtonText = stringResource(android.R.string.cancel),
        title = { Text(title) },
        content = {
            Column {
                Text(text = message)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text(stringResource(R.string.backup_passphrase_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                if (requireConfirmation) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it },
                        label = {
                            Text(stringResource(R.string.backup_passphrase_confirm_label))
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (passphrase.isNotEmpty() && tooShort) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = stringResource(R.string.backup_passphrase_too_short))
                } else if (mismatch) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = stringResource(R.string.backup_passphrase_mismatch))
                }
            }
        }
    )
}

@Composable
private fun backupLauncher(
    selectedCategories: Set<BackupCategory>,
    pendingPassphrase: MutableState<CharArray?>,
    onError: (String) -> Unit
): ManagedActivityResultLauncher<Intent, ActivityResult> {
    val ctx = LocalContext.current
    return filePicker { uri ->
        // Take ownership of the passphrase; wiped in the finally below.
        // Null means the user explicitly chose an unencrypted backup.
        val passphrase = pendingPassphrase.value
        pendingPassphrase.value = null
        val filesDir = ctx.filesDir ?: run {
            passphrase?.fill('\u0000')
            return@filePicker
        }
        val filesPath = filesDir.path + File.separator
        val files = mutableListOf<File>()
        filesDir.walk().forEach { file ->
            val path = file.path.replace(filesPath, "")
            if (file.isFile && backupFilePatterns.any { path.matches(it) }) {
                val cat = getCategoryForFilePath(path)
                if (cat == null || selectedCategories.contains(cat)) {
                    files.add(file)
                }
            }
        }
        val protectedFilesDir = DeviceProtectedUtils.getFilesDir(ctx)
        val protectedFiles = mutableListOf<File>()
        if (protectedFilesDir.canonicalPath != filesDir.canonicalPath) {
            val protectedFilesPath = protectedFilesDir.path + File.separator
            protectedFilesDir.walk().forEach { file ->
                val path = file.path.replace(protectedFilesPath, "")
                if (file.isFile && backupFilePatterns.any { path.matches(it) }) {
                    val cat = getCategoryForFilePath(path)
                    if (cat == null || selectedCategories.contains(cat)) {
                        protectedFiles.add(file)
                    }
                }
            }
        }
        ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
            try {
                ctx.getActivity()?.contentResolver?.openOutputStream(uri)?.use { os ->
                    // Encrypted: header + AES-256-GCM stream under the ZIP.
                    // Closing the ZIP closes the cipher stream, which
                    // writes the GCM tag. Plain: ZIP exactly as before.
                    val sink = if (passphrase != null) {
                        BackupCrypto.encryptingStream(os, passphrase)
                    } else os
                    val zipStream = ZipOutputStream(sink)
                    files.forEach {
                        FileInputStream(it).buffered().use { fileStream ->
                            zipStream.putNextEntry(ZipEntry(it.path.replace(filesPath, "")))
                            fileStream.copyTo(zipStream, 1024)
                            zipStream.closeEntry()
                        }
                    }
                    protectedFiles.forEach {
                        FileInputStream(it).buffered().use { fileStream ->
                            zipStream.putNextEntry(ZipEntry(it.path.replace(protectedFilesDir.path, "unprotected")))
                            fileStream.copyTo(zipStream, 1024)
                            zipStream.closeEntry()
                        }
                    }
                    if (selectedCategories.contains(BackupCategory.CLIPBOARD)) {
                        val dbFile = ctx.getDatabasePath(Database.NAME)
                        if (dbFile.exists()) {
                            FileInputStream(dbFile).buffered().use { fileStream ->
                                zipStream.putNextEntry(ZipEntry(Database.NAME))
                                fileStream.copyTo(zipStream, 1024)
                                zipStream.closeEntry()
                            }
                        }
                    }
                    if (selectedCategories.contains(BackupCategory.PERSONAL_DICTIONARY)) {
                        // the personal dictionary is in the system user dictionary, not in the files of the app
                        val words = PersonalDictionaryTransfer.readAll(ctx)
                        if (words.isNotEmpty()) {
                            zipStream.putNextEntry(ZipEntry(PersonalDictionaryTransfer.BACKUP_ENTRY_NAME))
                            val writer = zipStream.writer(Charsets.UTF_8) // not closed, this would close the zip
                            PersonalDictionaryTransfer.write(words.asSequence(), writer)
                            writer.flush()
                            zipStream.closeEntry()
                        }
                    }
                    if (selectedCategories.contains(BackupCategory.API_KEYS)) {
                        val secureSettings = ProofreadService(ctx).getSecureSettings()
                        if (secureSettings.isNotEmpty()) {
                            zipStream.putNextEntry(ZipEntry(API_KEYS_FILE_NAME))
                            settingsToJsonStream(secureSettings, zipStream)
                            zipStream.closeEntry()
                        }
                    }
                    val filteredPrefs = ctx.prefs().all.filter {
                        isInBackup(it.key, selectedCategories)
                    }
                    zipStream.putNextEntry(ZipEntry(PREFS_FILE_NAME))
                    settingsToJsonStream(filteredPrefs, zipStream)
                    zipStream.closeEntry()

                    val filteredProtectedPrefs = ctx.protectedPrefs().all.filter {
                        isInBackup(it.key, selectedCategories)
                    }
                    zipStream.putNextEntry(ZipEntry(PROTECTED_PREFS_FILE_NAME))
                    settingsToJsonStream(filteredProtectedPrefs, zipStream)
                    zipStream.closeEntry()

                    for ((entryName, prefsForBackup) in auxiliaryPrefsToBackUp(ctx)) {
                        val cat = getCategoryForFilePath(entryName)
                        if (cat == null || selectedCategories.contains(cat)) {
                            val filteredAuxPrefs = prefsForBackup.all.filter {
                                isInBackup(it.key, selectedCategories)
                            }
                            zipStream.putNextEntry(ZipEntry(entryName))
                            settingsToJsonStream(filteredAuxPrefs, zipStream)
                            zipStream.closeEntry()
                        }
                    }
                    zipStream.close()
                }
            } catch (t: Throwable) {
                Handler(Looper.getMainLooper()).post {
                    onError("b" + t.message)
                }
                Log.w("AdvancedScreen", "error during backup", t)
            } finally {
                passphrase?.fill('\u0000')
            }
        }
    }
}

@Composable
private fun restoreLauncher(
    selectedCategories: Set<BackupCategory>,
    onNeedPassphrase: (Uri) -> Unit,
    onWrongPassphrase: () -> Unit,
    onError: (String) -> Unit
): ManagedActivityResultLauncher<Intent, ActivityResult> {
    val ctx = LocalContext.current
    return filePicker { uri ->
        ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
            try {
                // Sniff the header: encrypted backups ask for the
                // passphrase first, plain ZIP backups restore as before.
                val prefix = ByteArray(7)
                var read = 0
                ctx.getActivity()?.contentResolver?.openInputStream(uri)?.use { input ->
                    while (read < prefix.size) {
                        val n = input.read(prefix, read, prefix.size - read)
                        if (n < 0) break
                        read += n
                    }
                }
                if (BackupCrypto.isEncrypted(prefix.copyOf(read))) {
                    Handler(Looper.getMainLooper()).post { onNeedPassphrase(uri) }
                } else {
                    startRestore(ctx, uri, null, selectedCategories, onError, onWrongPassphrase)
                }
            } catch (t: Throwable) {
                Handler(Looper.getMainLooper()).post { onError("r" + t.message) }
                Log.w("AdvancedScreen", "error opening backup", t)
            }
        }
    }
}

/**
 * Restores [uri]. With a [passphrase], the file is decrypted as a stream
 * (twice: the first pass drains and authenticates the whole file via the
 * GCM tag before anything is deleted, so a wrong passphrase changes
 * nothing; no decrypted temp file ever touches storage). The passphrase
 * is wiped when this returns from its background work.
 */
private fun startRestore(
    ctx: Context,
    uri: Uri,
    passphrase: CharArray?,
    selectedCategories: Set<BackupCategory>,
    onError: (String) -> Unit,
    onWrongPassphrase: () -> Unit
) {
        val restoredDb = ctx.getDatabasePath(Database.NAME + "_restored")
        fun openBackupStream(): InputStream? {
            val raw = ctx.getActivity()?.contentResolver?.openInputStream(uri) ?: return null
            return if (passphrase != null) BackupCrypto.decryptingStream(raw, passphrase)
            else raw
        }
        // ZipInputStream stops at the ZIP central directory and closes its
        // input, which would leave the GCM tag unverified. Shield the
        // decrypted stream from that close and drain it to the end, which
        // forces tag verification (and surfaces a wrong passphrase even
        // when the decrypted garbage is not a ZIP at all).
        fun nonClosing(stream: InputStream): InputStream =
            object : FilterInputStream(stream) {
                override fun close() { /* drained and closed by the caller */ }
            }
        fun drain(stream: InputStream) {
            val buffer = ByteArray(8192)
            while (stream.read(buffer) >= 0) { /* verify GCM tag at EOF */ }
        }
        ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
            try {
                // read the whole file before anything is deleted, and only replace what it contains
                val contained = openBackupStream()?.use { stream ->
                    try {
                        categoriesInBackup(nonClosing(stream))
                    } finally {
                        if (passphrase != null) drain(stream)
                    }
                } ?: return@execute
                val replaced = selectedCategories.intersect(contained)
                restoredDb.delete() // from an earlier restore that failed
                openBackupStream()?.use { inputStream ->
                    ZipInputStream(nonClosing(inputStream)).use { zip ->
                        var entry: ZipEntry? = zip.nextEntry
                        val filesDir = ctx.filesDir ?: return@execute
                        val deviceProtectedFilesDir = DeviceProtectedUtils.getFilesDir(ctx)
                        var preferenceLines: List<String>? = null
                        var protectedPreferenceLines: List<String>? = null

                        // Targeted deletion based on selected categories
                        if (replaced.contains(BackupCategory.LAYOUTS)) {
                            File(filesDir, "layouts").deleteRecursively()
                        }
                        if (replaced.contains(BackupCategory.DICTIONARIES)) {
                            File(filesDir, "dicts").deleteRecursively()
                            File(filesDir, "blacklists").deleteRecursively()
                            File(deviceProtectedFilesDir, "blacklists").deleteRecursively()
                        }
                        if (replaced.contains(BackupCategory.TEXT_EXPANDER)) {
                            File(filesDir, "text_expander_images").deleteRecursively()
                            File(deviceProtectedFilesDir, "text_expander_images").deleteRecursively()
                            helium314.keyboard.latin.utils.TextExpanderImageUtils.clearCache()
                        }
                        if (replaced.contains(BackupCategory.TYPING_HISTORY)) {
                            filesDir.listFiles()?.forEach {
                                if (it.name.startsWith("UserHistoryDictionary")) it.delete()
                            }
                            // learned phonetic words are typing history too
                            File(filesDir, LearnedWordsFileStore.FILE_NAME).delete()
                        }
                        if (replaced.contains(BackupCategory.API_KEYS)) {
                            ProofreadService(ctx).clearSecureSettings()
                        }
                        if (replaced.contains(BackupCategory.THEME_APPEARANCE)) {
                            File(filesDir, "custom_font").delete()
                            File(filesDir, "custom_emoji_font").delete()
                            deviceProtectedFilesDir.listFiles()?.forEach {
                                if (it.name.startsWith("custom_background_image")) it.delete()
                            }
                        }
                        if (replaced.contains(BackupCategory.CLIPBOARD)) {
                            ClipboardDao.closeInstance()
                            Database.closeInstance()
                            ctx.deleteDatabase(Database.NAME)
                            // TypeMova Phase 3: clip images are replaced with the history, like expander images
                            File(filesDir, "clipboard_images").deleteRecursively()
                            File(deviceProtectedFilesDir, "clipboard_images").deleteRecursively()
                        }

                        LayoutUtilsCustom.onLayoutFileChanged()
                        Settings.getInstance().stopListener()
                        while (entry != null) {
                            if (entry.name.startsWith("unprotected${File.separator}")) {
                                val adjustedName = entry.name.substringAfter("unprotected${File.separator}")
                                if (backupFilePatterns.any { adjustedName.matches(it) }) {
                                    val cat = getCategoryForFilePath(adjustedName)
                                    if (cat == null || selectedCategories.contains(cat)) {
                                        if (!restoreEntryToDir(zip, deviceProtectedFilesDir, adjustedName)) {
                                            Log.w("AdvancedScreen", "skipping unsafe backup entry $adjustedName")
                                        }
                                    }
                                }
                            } else if (backupFilePatterns.any { entry.name.matches(it) }) {
                                val cat = getCategoryForFilePath(entry.name)
                                if (cat == null || selectedCategories.contains(cat)) {
                                    if (!restoreEntryToDir(zip, filesDir, entry.name)) {
                                        Log.w("AdvancedScreen", "skipping unsafe backup entry ${entry.name}")
                                    }
                                }
                            } else if (entry.name == Database.NAME) {
                                if (selectedCategories.contains(BackupCategory.CLIPBOARD)) {
                                    FileUtils.copyStreamToNewFile(zip, restoredDb)
                                }
                            } else if (entry.name == API_KEYS_FILE_NAME) {
                                if (selectedCategories.contains(BackupCategory.API_KEYS)) {
                                    val apiKeyLines = String(zip.readBytes()).split("\n")
                                    val restoredMap = readJsonLinesToMap(apiKeyLines)
                                    ProofreadService(ctx).restoreSecureSettings(restoredMap)
                                }
                            } else if (entry.name == PersonalDictionaryTransfer.BACKUP_ENTRY_NAME) {
                                if (selectedCategories.contains(BackupCategory.PERSONAL_DICTIONARY)) {
                                    // adds the words that are not in the user dictionary yet, existing words are kept
                                    val words = PersonalDictionaryTransfer.parse(zip.reader(Charsets.UTF_8).buffered())
                                    PersonalDictionaryTransfer.insert(ctx, words, skipExisting = true)
                                }
                            } else if (entry.name == PREFS_FILE_NAME) {
                                preferenceLines = String(zip.readBytes()).split("\n")
                            } else if (entry.name == PROTECTED_PREFS_FILE_NAME) {
                                protectedPreferenceLines = String(zip.readBytes()).split("\n")
                            } else {
                                val auxPrefs = auxiliaryPrefsToBackUp(ctx)[entry.name]
                                if (auxPrefs != null) {
                                    val cat = getCategoryForFilePath(entry.name)
                                    if (cat == null || selectedCategories.contains(cat)) {
                                        val prefLines = String(zip.readBytes()).split("\n")
                                        check(readJsonLinesToSettings(prefLines, auxPrefs, selectedCategories)) {
                                            "Could not restore preferences from ${entry.name}"
                                        }
                                    }
                                }
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                        if (passphrase != null) drain(inputStream)
                        restoreMainPreferences(
                            ctx, preferenceLines, protectedPreferenceLines, selectedCategories
                        )
                    }
                }
                if (replaced.contains(BackupCategory.CLIPBOARD)) {
                    Database.copyFromDb(restoredDb, ctx)
                }
                Handler(Looper.getMainLooper()).post {
                    // the file may have been replaced: drop the in-memory copy
                    // so the next learn-save cannot clobber the restored data
                    LearnedWordsFileStore.get(ctx).reloadFromDisk()
                    FeedbackManager.message(ctx, R.string.backup_restored)
                    // A restore may have removed the migration flag (old backup);
                    // re-run so any plaintext key residue is wiped again.
                    PlaintextKeyMigration.run(ctx)
                    AppUpgrade.checkVersionUpgrade(ctx)
                    AppUpgrade.transferOldPinnedClips(ctx)
                    Settings.getInstance().startListener()
                    SubtypeSettings.reloadEnabledSubtypes(ctx)
                    val newDictBroadcast = Intent(DictionaryPackConstants.NEW_DICTIONARY_INTENT_ACTION)
                    ctx.getActivity()?.sendBroadcast(newDictBroadcast)
                    LayoutUtilsCustom.onLayoutFileChanged()
                    LayoutUtilsCustom.removeMissingLayouts(ctx)
                    (ctx.getActivity() as? SettingsActivity)?.prefChanged()
                    SupportedEmojis.load(ctx)
                    KeyboardSwitcher.getInstance().setThemeNeedsReload()
                }
            } catch (t: Throwable) {
                if (passphrase != null && BackupCrypto.isAuthFailure(t)) {
                    // Wrong passphrase (or changed/damaged file). The
                    // authenticating first pass runs before any deletion,
                    // so nothing was restored or removed.
                    Handler(Looper.getMainLooper()).post {
                        Settings.getInstance().startListener()
                        onWrongPassphrase()
                    }
                } else {
                    Handler(Looper.getMainLooper()).post {
                        Settings.getInstance().startListener() // stopped while restoring
                        onError("r" + t.message)
                    }
                    Log.w("AdvancedScreen", "error during restore", t)
                }
            } finally {
                passphrase?.fill('\u0000')
            }
        }
}

internal fun restoreMainPreferences(
    context: Context,
    preferenceLines: List<String>?,
    protectedPreferenceLines: List<String>?,
    selectedCategories: Set<BackupCategory>
) {
    val prefs = context.prefs()
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || context.isDeviceProtectedStorage) {
        if (preferenceLines == null && protectedPreferenceLines == null) return
        // Both accessors use the same store. Clear once, retaining main-preference priority
        // over legacy protected values regardless of ZIP entry order.
        val combined = protectedPreferenceLines.orEmpty() + preferenceLines.orEmpty()
        check(readJsonLinesToSettings(combined, prefs, selectedCategories)) {
            "Could not restore preferences"
        }
        return
    }
    if (preferenceLines != null) {
        check(readJsonLinesToSettings(preferenceLines, prefs, selectedCategories)) {
            "Could not restore preferences"
        }
    }
    if (protectedPreferenceLines != null) {
        check(readJsonLinesToSettings(protectedPreferenceLines, context.protectedPrefs(), selectedCategories)) {
            "Could not restore protected preferences"
        }
    }
}

@Suppress("UNCHECKED_CAST") // it is checked... but whatever (except string set, because can't check for that))
private fun settingsToJsonStream(settings: Map<*, Any?>, out: OutputStream) {
    val booleans = settings.filter { it.key is String && it.value is Boolean } as Map<String, Boolean>
    val ints = settings.filter { it.key is String && it.value is Int } as Map<String, Int>
    val longs = settings.filter { it.key is String && it.value is Long } as Map<String, Long>
    val floats = settings.filter { it.key is String && it.value is Float } as Map<String, Float>
    val strings = settings.filter { it.key is String && it.value is String } as Map<String, String>
    val stringSets = settings.filter { it.key is String && it.value is Set<*> } as Map<String, Set<String>>
    // now write
    out.write("boolean settings\n".toByteArray())
    out.write(Json.encodeToString(booleans).toByteArray())
    out.write("\nint settings\n".toByteArray())
    out.write(Json.encodeToString(ints).toByteArray())
    out.write("\nlong settings\n".toByteArray())
    out.write(Json.encodeToString(longs).toByteArray())
    out.write("\nfloat settings\n".toByteArray())
    out.write(Json.encodeToString(floats).toByteArray())
    out.write("\nstring settings\n".toByteArray())
    out.write(Json.encodeToString(strings).toByteArray())
    out.write("\nstring set settings\n".toByteArray())
    out.write(Json.encodeToString(stringSets).toByteArray())
}

/**
 * The checksum of a gesture typing library lets the keyboard load native code from its files. The library
 * itself is not in backups, so its checksum must not come from one either.
 */
private val neverRestoredKeys = setOf(
    Settings.PREF_LIBRARY_CHECKSUM,
    // Queue 5 (audit M8): the legacy plaintext dismissed-clip marker is
    // never exported or restored; only its hash travels, under CLIPBOARD.
    "last_dismissed_clipboard_text"
)

/**
 * Whether the preference [key] is written to backups and replaced by a restore of [categories].
 * Plaintext key copies (audit H1/H2) are never exported or restored, even when the
 * API_KEYS category is selected: cloud-AI keys travel only via the encrypted store's
 * api_keys.json entry, and GIF keys live only in the GIF plugin. This keeps an old
 * backup from re-importing the plaintext copies PlaintextKeyMigration wiped.
 * Category assignment itself (getCategoryForPrefKey) is unchanged.
 */
private fun isInBackup(key: String, categories: Set<BackupCategory>) =
    key !in neverRestoredKeys &&
        !PlaintextKeyMigration.isPlaintextKeyPref(key) &&
        getCategoryForPrefKey(key) in categories

private fun readJsonLinesToSettings(list: List<String>, prefs: SharedPreferences, selectedCategories: Set<BackupCategory>): Boolean {
    val i = list.iterator()
    val e = prefs.edit()
    try {
        prefs.all.keys.filter { isInBackup(it, selectedCategories) }.forEach { e.remove(it) }
        while (i.hasNext()) {
            when (i.next()) {
                "boolean settings" -> Json.decodeFromString<Map<String, Boolean>>(i.next())
                    .filter { isInBackup(it.key, selectedCategories) }
                    .forEach { e.putBoolean(it.key, it.value) }
                "int settings" -> Json.decodeFromString<Map<String, Int>>(i.next())
                    .filter { isInBackup(it.key, selectedCategories) }
                    .forEach { e.putInt(it.key, it.value) }
                "long settings" -> Json.decodeFromString<Map<String, Long>>(i.next())
                    .filter { isInBackup(it.key, selectedCategories) }
                    .forEach { e.putLong(it.key, it.value) }
                "float settings" -> Json.decodeFromString<Map<String, Float>>(i.next())
                    .filter { isInBackup(it.key, selectedCategories) }
                    .forEach { e.putFloat(it.key, it.value) }
                "string settings" -> Json.decodeFromString<Map<String, String>>(i.next())
                    .filter { isInBackup(it.key, selectedCategories) }
                    .forEach { e.putString(it.key, it.value) }
                "string set settings" -> Json.decodeFromString<Map<String, Set<String>>>(i.next())
                    .filter { isInBackup(it.key, selectedCategories) }
                    .forEach { e.putStringSet(it.key, it.value) }
            }
        }
        return e.commit()
    } catch (e: Exception) {
        return false
    }
}

private fun readJsonLinesToMap(list: List<String>): Map<String, Any> {
    val result = mutableMapOf<String, Any>()
    val i = list.iterator()
    while (i.hasNext()) {
        when (i.next()) {
            "boolean settings" -> if (i.hasNext()) result.putAll(Json.decodeFromString<Map<String, Boolean>>(i.next()))
            "int settings" -> if (i.hasNext()) result.putAll(Json.decodeFromString<Map<String, Int>>(i.next()))
            "long settings" -> if (i.hasNext()) result.putAll(Json.decodeFromString<Map<String, Long>>(i.next()))
            "float settings" -> if (i.hasNext()) result.putAll(Json.decodeFromString<Map<String, Float>>(i.next()))
            "string settings" -> if (i.hasNext()) result.putAll(Json.decodeFromString<Map<String, String>>(i.next()))
            "string set settings" -> if (i.hasNext()) result.putAll(Json.decodeFromString<Map<String, Set<String>>>(i.next()))
        }
    }
    return result
}

/**
 * Auxiliary SharedPreferences files (other than the main prefs and protectedPrefs) that
 * should be included in backups. The key is the zip entry name to use, and the value
 * is the SharedPreferences instance to read from / write back into on restore.
 *
 * NOTE: EncryptedSharedPreferences (e.g. "gemini_prefs") credentials are exported to
 * api_keys.json when the API_KEYS category is explicitly selected by the user.
 */
private fun auxiliaryPrefsToBackUp(ctx: android.content.Context): Map<String, SharedPreferences> =
    mapOf(
        FLOATING_KEYBOARD_PREFS_FILE_NAME
            to DeviceProtectedUtils.getSharedPreferences(ctx, "floating_keyboard_prefs"),
    )

/** Whether [entryName] contains a `..` segment. Such a name can match a backup pattern and still resolve elsewhere. */
private fun hasTraversalSegment(entryName: String) =
    entryName.split(File.separatorChar, '/').any { it == ".." }

internal fun restoreEntryToDir(zip: ZipInputStream, baseDir: File, entryName: String): Boolean {
    // reject traversal: the entry name is attacker-controlled and its raw form is used for
    // pattern matching and categorization before reaching here, so e.g.
    // "custom_background_image/../cjk_plugin.apk" matches the background image pattern
    // and still canonicalizes to a file inside baseDir
    if (hasTraversalSegment(entryName)) return false
    val file = File(baseDir, entryName)
    val canonicalBase = baseDir.canonicalFile
    val canonicalTarget = file.canonicalFile
    if (canonicalTarget.path != canonicalBase.path
        && !canonicalTarget.path.startsWith(canonicalBase.path + File.separator)
    ) return false
    file.delete() // only after the check, the name comes from the backup file
    FileUtils.copyStreamToNewFile(zip, file)
    return true
}

private const val PREFS_FILE_NAME = "preferences.json"
private const val PROTECTED_PREFS_FILE_NAME = "protected_preferences.json"
private const val FLOATING_KEYBOARD_PREFS_FILE_NAME = "floating_keyboard_preferences.json"
private const val API_KEYS_FILE_NAME = "api_keys.json"

private val blacklistsRegex = "blacklists${File.separator}.*\\.txt".toRegex()
private val textExpanderImagesRegex = "text_expander_images${File.separator}img_.*".toRegex()
// TypeMova Phase 3: cached clip/screenshot images (img_<hash>.jpg in filesDir/clipboard_images)
private val clipboardImagesRegex = "clipboard_images${File.separator}img_.*".toRegex()
private val layoutsRegex = "layouts${File.separator}.*${LayoutUtilsCustom.CUSTOM_LAYOUT_PREFIX}+\\..{0,4}".toRegex()
// the next-word dictionary is a directory of .dict.header and .dict.body files
private val dictsRegex = "dicts${File.separator}.*${File.separator}.*\\.dict(\\.header|\\.body)?".toRegex()
private val historyDictRegex = "UserHistoryDictionary.*${File.separator}UserHistoryDictionary.*\\.(body|header)".toRegex()
// TypeMova: learned phonetic words (roman -> native), typing-history category
private val phoneticLearnedRegex = "phonetic_learned_words\\.json".toRegex()
// files only: a sub-folder there would sit where the picture itself has to be written
private val bgImgRegex = "custom_background_image[^${File.separator}]*".toRegex()
private val fontRegex = "custom_font".toRegex()
private val emojiFontRegex = "custom_emoji_font".toRegex()

internal val backupFilePatterns by lazy { listOf(
    blacklistsRegex,
    textExpanderImagesRegex,
    clipboardImagesRegex,
    layoutsRegex, // can't expect a period at the end, as this would break restoring older backups
    dictsRegex,
    historyDictRegex,
    phoneticLearnedRegex,
    bgImgRegex,
    fontRegex,
    emojiFontRegex,
) }

enum class BackupCategory {
    LAYOUTS,
    THEME_APPEARANCE,
    DICTIONARIES,
    PERSONAL_DICTIONARY,
    TEXT_EXPANDER,
    TYPING_HISTORY,
    CLIPBOARD,
    API_KEYS,
    GENERAL_SETTINGS
}

internal fun getCategoryForPrefKey(key: String): BackupCategory {
    // Secret-shaped keys must never fall through to the default-selected
    // GENERAL_SETTINGS category (security audit 2026-12-21, H2): GIF
    // credential mirrors and any api-key/token/secret pref belong to the
    // opt-in, warned API_KEYS category.
    val lower = key.lowercase()
    if (lower.startsWith("gif_cred_") || lower.contains("api_key") ||
        lower.contains("_token") || lower.contains("secret") ||
        lower.contains("password")
    ) return BackupCategory.API_KEYS
    // Dismissed-clip residue is clipboard content, not a general setting.
    // Queue 5 (audit M8): new installs store only a hash of the dismissed
    // clip; the legacy plaintext key stays categorised so old backups
    // still classify it as clipboard content, never a general setting.
    if (key == "last_dismissed_clipboard_text" ||
        key == "last_dismissed_clipboard_hash" ||
        key == "last_dismissed_screenshot_uri" ||
        key == "deleted_screenshot_uris"
    ) return BackupCategory.CLIPBOARD
    if (key.startsWith("layout_")) return BackupCategory.LAYOUTS
    
    val themeKeys = setOf(
        "theme_style", "icon_style", "theme_colors", "theme_colors_night",
        "theme_key_borders", "theme_auto_day_night", "custom_icon_names",
        "navbar_color", "font_scale", "secondary_font_scale", "emoji_font_scale", "narrow_key_gaps",
        "narrow_key_gaps_level", "emoji_key_fit", "emoji_skin_tone", "space_bar_text"
    )
    if (themeKeys.contains(key) 
        || key.startsWith("user_colors_") 
        || key.startsWith("user_all_colors_")
        || key.startsWith("user_more_colors_")
        || key.startsWith("keyboard_height_scale")
        || key.startsWith("bottom_padding_scale")
        || key.startsWith("side_padding_scale")
        || key.startsWith("split_spacer_scale")
    ) {
        return BackupCategory.THEME_APPEARANCE
    }
    
    val dictKeys = setOf(
        "use_personalized_dicts", "block_potentially_offensive", "next_word_prediction",
        "suggest_emojis", "inline_emoji_search", "show_emoji_descriptions",
        "auto_correction", "more_auto_correction", "auto_correct_threshold",
        "autocorrect_shortcuts", "backspace_reverts_autocorrect", "suggest_punctuation",
        "add_to_personal_dictionary", "add_to_personal_dict_threshold",
        "auto_correct_aggressiveness"
    )
    if (key.startsWith("pref_text_expander_")) return BackupCategory.TEXT_EXPANDER
    if (dictKeys.contains(key)) return BackupCategory.DICTIONARIES
    
    val clipboardKeys = setOf(
        "enable_clipboard_history", "suggest_screenshots", "compress_screenshots",
        "clipboard_history_retention_time", "clipboard_history_max_entries", "clipboard_history_pinned_first",
        "clipboard_fold_pinned", "clear_clipboard_icon", "clipboard_skip_sensitive", "clipboard_font_scale", "snippets_double_comma", "clipboard_otp_expiry_minutes"
    )
    if (clipboardKeys.contains(key)) return BackupCategory.CLIPBOARD
    
    return BackupCategory.GENERAL_SETTINGS
}

/**
 * The categories the backup in [input] has files for. Reads every entry completely, so a damaged file fails here.
 * Throws if there is nothing of a backup in it, e.g. because it's not a zip file.
 */
internal fun categoriesInBackup(input: InputStream): Set<BackupCategory> {
    val names = mutableListOf<String>()
    ZipInputStream(input).use { zip ->
        val buffer = ByteArray(8192)
        var entry = zip.nextEntry
        while (entry != null) {
            // a name with ".." matches a pattern but is never restored, so it must not pick a category either
            val name = entry.name.removePrefix("unprotected/")
            if (!hasTraversalSegment(name)) names.add(name)
            while (zip.read(buffer) >= 0) { /* checks the content */ }
            entry = zip.nextEntry
        }
    }
    require(names.any { name ->
        name == PREFS_FILE_NAME || name == PROTECTED_PREFS_FILE_NAME || name == API_KEYS_FILE_NAME || name == Database.NAME
            || name == PersonalDictionaryTransfer.BACKUP_ENTRY_NAME || name.endsWith("preferences.json")
            || backupFilePatterns.any { name.matches(it) }
    }) { "not a backup file" }
    // the floating keyboard preferences are in the theme category, but are no reason to delete theme files
    return names.filter { it != FLOATING_KEYBOARD_PREFS_FILE_NAME }.mapNotNullTo(mutableSetOf(), ::getCategoryForFilePath)
}

internal fun getCategoryForFilePath(path: String): BackupCategory? {
    if (path.startsWith("layouts${File.separator}") || path.contains("layouts/")) {
        return BackupCategory.LAYOUTS
    }
    if (path.startsWith("custom_background_image") || path == "custom_font" || path == "custom_emoji_font" || path == FLOATING_KEYBOARD_PREFS_FILE_NAME) {
        return BackupCategory.THEME_APPEARANCE
    }
    if (path.startsWith("dicts${File.separator}") || path.startsWith("dicts/")
        || path.startsWith("blacklists${File.separator}") || path.startsWith("blacklists/")
    ) {
        return BackupCategory.DICTIONARIES
    }
    if (path.startsWith("text_expander_images${File.separator}") || path.startsWith("text_expander_images/")) {
        return BackupCategory.TEXT_EXPANDER
    }
    if (path.startsWith("UserHistoryDictionary") || path == LearnedWordsFileStore.FILE_NAME) {
        return BackupCategory.TYPING_HISTORY
    }
    if (path == Database.NAME
        || path.startsWith("clipboard_images${File.separator}") || path.startsWith("clipboard_images/")
    ) {
        return BackupCategory.CLIPBOARD
    }
    if (path == API_KEYS_FILE_NAME) {
        return BackupCategory.API_KEYS
    }
    return null
}
