// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

/**
 * Queue 6 (audit M3): the exported layout-switch broadcast receiver is
 * opt-in, default OFF. Any app could otherwise switch the user's
 * language/layout or open panels. Clipboard mode is never available via
 * broadcast, even when automation is on: opening the clipboard panel on
 * another app's say-so can surface copied secrets on screen.
 */
object AutomationPolicy {

    private val CLIPBOARD_MODES = setOf("clipboard", "clip")

    fun isClipboardMode(mode: String?): Boolean =
        mode?.trim()?.lowercase() in CLIPBOARD_MODES

    /** Whole-receiver gate, checked on every broadcast (live toggle). */
    fun receiverEnabled(optedIn: Boolean): Boolean = optedIn

    /** Per-mode gate: clipboard never, everything else only when opted in. */
    fun modeAllowed(optedIn: Boolean, mode: String?): Boolean =
        optedIn && !isClipboardMode(mode)
}
