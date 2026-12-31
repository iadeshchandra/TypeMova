// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.motion

/**
 * TypeMova premium micro-transition policy. Pure Kotlin, no Android types,
 * so every rule is unit-testable and mirrored in Python.
 *
 * Laws:
 * 1. Speed first. Key press feedback is INSTANT: the key preview appears in
 *    the same frame as the touch, with no enter animation, ever. Nothing in
 *    this policy runs on the per-keystroke typing path; candidate content
 *    updates replace instantly and only strip/panel *visibility* changes
 *    animate.
 * 2. Premium means short and smooth, not long: 120-180 ms, alpha and
 *    translation only (GPU-cheap, no layout, no scale redraw of text).
 * 3. Reduced motion wins: app animation scale off, or either system scale
 *    (transition / animator) at 0, turns every duration to 0.
 * 4. Floor-proof: low-RAM devices (2 GB class) cap every duration at
 *    [LOW_RAM_CAP_MS]; heavy/full-screen motion never ships.
 */
object MotionPolicy {

    /** Candidate strip / toolbar / external suggestion enter. */
    const val STRIP_MS = 140L

    /** Emoji, clipboard, handwriting and other panel enter. */
    const val PANEL_MS = 160L

    /** Settings navigation and wizard step transitions. */
    const val SETTINGS_MS = 180L
    const val WIZARD_MS = 180L

    /** Key preview dismiss only; showing a preview is always instant. */
    const val KEY_PREVIEW_EXIT_MS = 35L

    /** Popup keys enter/exit stay snappy under the finger. */
    const val POPUP_ENTER_MS = 90L
    const val POPUP_EXIT_MS = 60L

    /** Hard ceiling: no micro-transition may exceed this at scale 1. */
    const val MAX_MS = 180L

    /** Low-RAM cap: shorter, still smooth, never heavy. */
    const val LOW_RAM_CAP_MS = 90L

    /** App pref at or below this means the user turned animation off. */
    const val OFF_THRESHOLD = 0.05f

    enum class Tier { FULL, LOW_RAM, OFF }

    fun tier(
        appScale: Float,
        systemTransitionScale: Float,
        systemAnimatorScale: Float,
        lowRamDevice: Boolean
    ): Tier {
        if (appScale <= OFF_THRESHOLD) return Tier.OFF
        if (systemTransitionScale <= 0f || systemAnimatorScale <= 0f) return Tier.OFF
        return if (lowRamDevice) Tier.LOW_RAM else Tier.FULL
    }

    /**
     * Resolved duration for [baseMillis]. System scale multiplies (a user
     * who slowed system animation to 0.5x gets half durations); the app
     * scale multiplies on top. Result is capped so a large app scale can
     * never make the keyboard feel laggy: at most [MAX_MS] on full devices
     * and [LOW_RAM_CAP_MS] on low-RAM devices, whatever the scales say.
     * A base of 0 (instant feedback) always stays 0.
     */
    fun duration(
        baseMillis: Long,
        appScale: Float,
        systemTransitionScale: Float,
        systemAnimatorScale: Float,
        lowRamDevice: Boolean
    ): Long {
        if (baseMillis <= 0L) return 0L
        val tier = tier(appScale, systemTransitionScale, systemAnimatorScale, lowRamDevice)
        if (tier == Tier.OFF) return 0L
        val systemScale = minOf(systemTransitionScale, systemAnimatorScale)
        val scaled = (baseMillis * appScale * systemScale).toLong()
        val cap = if (tier == Tier.LOW_RAM) LOW_RAM_CAP_MS else MAX_MS
        // Key-preview exit and popup exits are already below the cap and
        // must stay proportional, so only cap, never floor.
        return scaled.coerceIn(0L, cap)
    }
}
