// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.motion

import org.junit.Assert.assertEquals
import org.junit.Test

class MotionPolicyTest {

    private fun duration(
        base: Long,
        app: Float = 1f,
        transition: Float = 1f,
        animator: Float = 1f,
        lowRam: Boolean = false
    ) = MotionPolicy.duration(base, app, transition, animator, lowRam)

    @Test fun premiumDurationsInRange() {
        assertEquals(140L, duration(MotionPolicy.STRIP_MS))
        assertEquals(160L, duration(MotionPolicy.PANEL_MS))
        assertEquals(180L, duration(MotionPolicy.SETTINGS_MS))
        assertEquals(35L, duration(MotionPolicy.KEY_PREVIEW_EXIT_MS))
    }

    @Test fun instantStaysInstant() {
        assertEquals(0L, duration(0L))
        assertEquals(0L, duration(0L, app = 2f))
    }

    @Test fun reducedMotionOff() {
        assertEquals(0L, duration(140L, app = 0f))
        assertEquals(0L, duration(140L, transition = 0f))
        assertEquals(0L, duration(140L, animator = 0f))
        assertEquals(
            MotionPolicy.Tier.OFF,
            MotionPolicy.tier(1f, 0f, 1f, lowRamDevice = false)
        )
    }

    @Test fun lowRamCapped() {
        assertEquals(90L, duration(MotionPolicy.PANEL_MS, lowRam = true))
        assertEquals(90L, duration(MotionPolicy.STRIP_MS, lowRam = true))
        assertEquals(35L, duration(MotionPolicy.KEY_PREVIEW_EXIT_MS, lowRam = true))
        assertEquals(
            MotionPolicy.Tier.LOW_RAM,
            MotionPolicy.tier(1f, 1f, 1f, lowRamDevice = true)
        )
    }

    @Test fun scalesMultiplyButNeverLaggy() {
        assertEquals(70L, duration(140L, app = 0.5f))
        assertEquals(70L, duration(140L, transition = 0.5f))
        // Even a 3x app scale cannot exceed the premium ceiling.
        assertEquals(180L, duration(160L, app = 3f))
        assertEquals(90L, duration(160L, app = 3f, lowRam = true))
    }
}
