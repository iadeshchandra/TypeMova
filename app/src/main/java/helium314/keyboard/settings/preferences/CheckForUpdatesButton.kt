// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R

/**
 * Explicit-tap network gate (H6): version/catalog fetches that used to run
 * when a settings screen opened now wait for this tap, unless the user
 * turned on auto-check in Updates settings. The hint says so in plain
 * words, so "no fetch happened" never looks like a broken screen.
 */
@Composable
fun CheckForUpdatesButton(
    checking: Boolean,
    onClick: () -> Unit,
    labelRes: Int = R.string.updates_check_title,
    showHint: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = onClick,
            enabled = !checking,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(if (checking) R.string.updates_checking else labelRes))
        }
        if (showHint) {
            Text(
                stringResource(R.string.update_check_manual_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}
