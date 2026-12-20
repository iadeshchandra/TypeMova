// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.typemova.keyboard.phonetic.PhoneticInputManager
import helium314.keyboard.latin.R

/**
 * "Try your first word": a roman-letter field with a live preview from the
 * real phonetic engine (PhoneticInputManager — the exact transform
 * InputLogic applies while typing, WYSIWYG commit included). Candidate
 * alternates for the current word are shown under the preview, exactly as
 * the suggestion strip will offer them.
 *
 * Honest mechanics: if the user types here with TypeMova's phonetic subtype
 * already active, the keyboard itself converts and the field receives
 * native script — that is the feature working, and the preview simply
 * echoes it. The example chip always demonstrates the conversion, because
 * it inserts the roman spelling directly.
 */
@Composable
fun SetupDemo(
    selectedPackIds: List<String>,
    demoPackId: String,
    onSelectDemoPack: (String) -> Unit,
    onDemoTyped: (Boolean) -> Unit,
) {
    val language = SetupLanguages.byId(demoPackId) ?: SetupLanguages.default()
    val manager = remember(language.packId) { PhoneticInputManager.forPackId(language.packId) }
    var roman by rememberSaveable(language.packId) { mutableStateOf("") }

    val preview = remember(roman, manager) {
        if (manager == null) roman else roman.split(" ").joinToString(" ") { word ->
            if (word.isEmpty()) word else manager.preview(word)
        }
    }
    val currentWord = roman.substringAfterLast(" ")
    val alternates = remember(currentWord, manager) {
        if (manager == null || currentWord.isEmpty()) emptyList()
        else manager.alternates(currentWord).map { it.text }
    }

    // Chips for the packs the user picked; all 13 if they picked none
    // (native-layout-only users still get to see the phonetic magic).
    val chipLanguages = selectedPackIds.mapNotNull { SetupLanguages.byId(it) }
        .ifEmpty { SetupLanguages.all }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chipLanguages.forEach { chip ->
                val selected = chip.packId == language.packId
                Text(
                    text = chip.nativeName,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape,
                        )
                        .clickable { onSelectDemoPack(chip.packId) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = roman,
            onValueChange = {
                roman = it
                onDemoTyped(it.isNotBlank())
            },
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text(
                    stringResource(
                        R.string.typemova_setup_demo_field_label,
                        language.englishName,
                    )
                )
            },
            placeholder = { Text(language.exampleRoman) },
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                R.string.typemova_setup_demo_try_example,
                language.exampleRoman,
                language.exampleNative,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clickable {
                    roman = language.exampleRoman
                    onDemoTyped(true)
                }
                .padding(vertical = 4.dp),
        )
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
                .padding(16.dp)
        ) {
            Text(
                stringResource(R.string.typemova_setup_demo_preview_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            CompositionLocalProvider(
                LocalLayoutDirection provides
                    if (language.rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Text(
                    text = preview.ifEmpty { language.exampleNative },
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (preview.isEmpty()) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = if (language.rightToLeft) TextAlign.End else TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (alternates.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.typemova_setup_demo_alternates,
                        alternates.joinToString("  ·  "),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.typemova_setup_demo_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
