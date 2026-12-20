// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Batch B: bulk move-to-folder planning. Mirrored in batch_b_mirror.py. */
class ClipBulkMoveTest {

    private val folders = setOf(10L, 20L)
    private val current = mapOf<Long, Long?>(
        1L to null, 2L to 10L, 3L to 20L, 4L to null
    )

    @Test fun `moves only clips not already in target`() {
        val plan = ClipBulkMove.plan(listOf(1L, 2L, 3L), 10L, folders, current)
        assertTrue(plan.targetValid)
        assertEquals(listOf(1L, 3L), plan.toMove)
        assertEquals(listOf(2L), plan.alreadyInTarget)
        assertEquals(emptyList(), plan.unknownIds)
    }

    @Test fun `unfile target`() {
        val plan = ClipBulkMove.plan(listOf(1L, 2L, 3L), null, folders, current)
        assertTrue(plan.targetValid)
        assertEquals(listOf(2L, 3L), plan.toMove)
        assertEquals(listOf(1L), plan.alreadyInTarget)
    }

    @Test fun `unknown target folder moves nothing`() {
        val plan = ClipBulkMove.plan(listOf(1L, 2L), 99L, folders, current)
        assertFalse(plan.targetValid)
        assertEquals(emptyList(), plan.toMove)
        assertEquals(emptyList(), plan.alreadyInTarget)
    }

    @Test fun `unknown clips skipped, duplicates deduped, order kept`() {
        val plan = ClipBulkMove.plan(listOf(3L, 77L, 1L, 3L, 77L), 10L, folders, current)
        assertEquals(listOf(3L, 1L), plan.toMove)
        assertEquals(listOf(77L), plan.unknownIds)
    }

    @Test fun `empty selection plans nothing`() {
        val plan = ClipBulkMove.plan(emptyList(), 10L, folders, current)
        assertTrue(plan.targetValid)
        assertEquals(emptyList(), plan.toMove)
    }

    @Test fun `all already there moves nothing but is valid`() {
        val plan = ClipBulkMove.plan(listOf(2L), 10L, folders, current)
        assertTrue(plan.targetValid)
        assertEquals(emptyList(), plan.toMove)
        assertEquals(listOf(2L), plan.alreadyInTarget)
    }
}
