// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.setup

import android.view.inputmethod.InputMethodSubtype
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.SubtypeLocaleUtils
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.prefs

/**
 * The 13 phonetic packs, first on the wizard's language page: one switch
 * each, wired to the same SubtypeSettings add/remove the Language screen
 * uses, matched to subtypes by their PhoneticPack extra value — never by
 * locale, which would also match native-layout subtypes of the same
 * language. The inherited all-subtypes picker stays below this section
 * for native layouts and every other language.
 */
@Composable
fun SetupLanguagePicker(
    selectedPackIds: List<String>,
    onTogglePack: (packId: String, on: Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val phoneticSubtypes = remember {
        SubtypeSettings.getAllAvailableSubtypes()
            .mapNotNull { subtype ->
                SubtypeLocaleUtils.getPhoneticPackExtraValue(subtype)?.let { it to subtype }
            }
            .toMap()
    }
    // Re-read enabled subtypes after every toggle; the counter is the trigger.
    val enabledSubtypes = remember(refresh) { SubtypeSettings.getEnabledSubtypes(false) }
    val enabledPackIds = remember(enabledSubtypes) {
        enabledSubtypes.mapNotNull { SubtypeLocaleUtils.getPhoneticPackExtraValue(it) }.toSet()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            stringResource(R.string.typemova_setup_phonetic_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.typemova_setup_phonetic_summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        SetupLanguages.all.forEach { language ->
            val subtype = phoneticSubtypes[language.packId]
            PhoneticLanguageRow(
                language = language,
                // The persisted selection and the live subtype state should
                // agree; trust the live state when the subtype exists.
                checked = if (subtype != null) language.packId in enabledPackIds
                else language.packId in selectedPackIds,
                enabled = subtype != null,
                onCheckedChange = { on ->
                    if (subtype != null) {
                        toggleSubtype(ctx, subtype, on, enabledSubtypes.size)
                        refresh++
                    }
                    onTogglePack(language.packId, on)
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.typemova_setup_native_layouts_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PhoneticLanguageRow(
    language: SetupLanguage,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "${language.nativeName} · ${language.englishName}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    R.string.typemova_setup_phonetic_example,
                    language.exampleRoman,
                    language.exampleNative,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

private fun toggleSubtype(
    ctx: android.content.Context,
    subtype: InputMethodSubtype,
    on: Boolean,
    enabledSubtypeCount: Int,
) {
    if (on) {
        SubtypeSettings.addEnabledSubtype(ctx.prefs(), subtype)
    } else if (enabledSubtypeCount > 1) {
        // Never leave the keyboard with zero enabled subtypes; the last one
        // stays on until the user enables something else.
        SubtypeSettings.removeEnabledSubtype(ctx, subtype)
    }
}
