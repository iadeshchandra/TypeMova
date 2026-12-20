// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

/**
 * Bulk move-to-folder planning (Batch B finishing). Pure Kotlin: the panel
 * supplies the selected clip ids, the target folder and a snapshot of where
 * clips currently live; the DAO executes the resulting [Plan] in one update.
 *
 * Fail-closed, like the rest of the folder core: a target folder that does
 * not exist moves nothing (never silently unfiles the selection), unknown
 * clip ids are skipped rather than invented, and clips already in the
 * target are reported separately so the UI count stays honest.
 */
object ClipBulkMove {

    data class Plan(
        /** Clip ids that actually change folder, selection order, deduped. */
        val toMove: List<Long>,
        /** Selected clips already in the target folder (no write needed). */
        val alreadyInTarget: List<Long>,
        /** Selected ids with no known clip (stale selection), skipped. */
        val unknownIds: List<Long>,
        /** False when [targetFolderId] names a folder that does not exist. */
        val targetValid: Boolean
    )

    /**
     * [targetFolderId] null means unfile. [knownFolderIds] = existing folder
     * ids. [currentFolderById] = clip id -> its current folder id (null =
     * unfiled); ids absent from the map are unknown clips.
     */
    fun plan(
        selectedIds: Collection<Long>,
        targetFolderId: Long?,
        knownFolderIds: Set<Long>,
        currentFolderById: Map<Long, Long?>
    ): Plan {
        val targetValid = targetFolderId == null || targetFolderId in knownFolderIds
        val toMove = mutableListOf<Long>()
        val already = mutableListOf<Long>()
        val unknown = mutableListOf<Long>()
        for (id in selectedIds.distinct()) {
            when {
                id !in currentFolderById -> unknown += id
                !targetValid -> Unit // fail closed: report, move nothing
                currentFolderById[id] == targetFolderId -> already += id
                else -> toMove += id
            }
        }
        return Plan(toMove, already, unknown, targetValid)
    }
}
