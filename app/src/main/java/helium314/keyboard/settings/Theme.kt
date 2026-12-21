// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.settings.Settings

// TypeMova identity (docs/DESIGN-LAW.md): emerald #34D399 on deep navy #020617.
// Settings wear the brand in both modes instead of wallpaper-dynamic colours,
// so the app is recognisable at a glance; the keyboard theme itself stays
// fully user-chosen. Native scripts render in the system font for the script.
private val Emerald = Color(0xFF34D399)
private val EmeraldDeep = Color(0xFF047857)
private val DeepNavy = Color(0xFF020617)
private val NavyCard = Color(0xFF0B1530)
private val Ink = Color(0xFFE8EEF7)
private val Muted = Color(0xFF9FB0C9)

@Composable
fun Theme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val material3 = Typography()
    val colorScheme = if (dark) darkColorScheme(
        primary = Emerald,
        onPrimary = Color(0xFF022C22),
        background = DeepNavy,
        onBackground = Ink,
        surface = NavyCard,
        onSurface = Ink,
        onSurfaceVariant = Muted,
        secondary = Emerald,
    ) else lightColorScheme(
        primary = EmeraldDeep,
        onPrimary = Color.White,
        background = Color(0xFFF7FAF8),
        onBackground = Color(0xFF0B1F17),
        surface = Color.White,
        onSurface = Color(0xFF0B1F17),
        onSurfaceVariant = Color(0xFF44564D),
        secondary = EmeraldDeep,
    )
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(
            titleLarge = material3.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
            titleMedium = material3.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
            titleSmall = material3.titleSmall.copy(fontWeight = FontWeight.Bold)
        ),
        content = content
    )
}

/** Corner shape of the keyboard's keys, for fields that should match them. */
@Composable
fun keyCornerShape() = RoundedCornerShape((Settings.getValues().mKeyBorderRadius.takeIf { it >= 0f } ?: 8f).dp)
