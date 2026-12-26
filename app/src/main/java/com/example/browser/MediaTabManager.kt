package com.example.browser

import com.example.data.db.TabEntity

data class MediaTabMoveResult(
    val updatedWorkspace: TabWorkspaceState,
    val nextActiveTabId: Long,
    val activeMediaTabId: Long,
    val replacedPreviousMediaTabId: Long?,
    val createdStartTab: TabEntity?,
)

data class MediaTabRestoreResult(
    val updatedWorkspace: TabWorkspaceState,
    val resolvedMediaTabId: Long?,
    val resolvedActiveTabId: Long,
    val createdStartTab: TabEntity?,
)

/**
 * Pure workspace rules for the single hidden media tab living inside the Media Player.
 * Keeps Room schema unchanged: the media tab row stays in the tabs table while hidden from
 * the tab strip, tab organizer, tab count, grouping, and bulk close actions.
 */
object MediaTabManager {

    /** Any http/https web page (excluding start page and blank tabs) may be moved into Media Player. */
    fun isMovableWebUrl(url: String?): Boolean =
        UrlUtils.isHttpOrHttps(url) && !UrlUtils.isHomeUrl(url)

    /** Returns only non-media tabs and groups containing at least one visible tab. */
    fun visibleWorkspace(
        workspace: TabWorkspaceState,
        mediaTabId: Long?,
    ): TabWorkspaceState {
        if (mediaTabId == null || mediaTabId <= 0L) {
            return TabGroupManager.normalize(workspace.tabs, workspace.groups)
        }
        val visibleTabs = workspace.tabs.filterNot { it.id == mediaTabId }
        return TabGroupManager.normalize(visibleTabs, workspace.groups)
    }

    /**
     * Moves any web page tab into the Media Player without deleting it from [workspace].
     * - Rejects start page and blank/non-web URLs by returning null.
     * - Only one media tab can exist: if [currentMediaTabId] differs, it is returned next to
     *   the active visible tab (ungrouped) via [MediaTabMoveResult.replacedPreviousMediaTabId].
     * - If the moved tab was active, picks the right neighbour, else left neighbour; if it was
     *   the only visible tab, opens a new start page via [startPageFactory].
     */
    fun resolveMoveToMediaPlayer(
        workspace: TabWorkspaceState,
        currentActiveTabId: Long,
        currentMediaTabId: Long?,
        targetTabId: Long,
        startPageFactory: () -> TabEntity,
    ): MediaTabMoveResult? {
        val targetTab = workspace.tabs.firstOrNull { it.id == targetTabId } ?: return null
        if (!isMovableWebUrl(targetTab.url)) return null

        val replacedId = currentMediaTabId?.takeIf { it > 0L && it != targetTabId && workspace.tabs.any { t -> t.id == it } }
        val sortedAll = workspace.tabs.sortedWith(compareBy<TabEntity> { it.position }.thenBy { it.id })
        val visibleBeforeMove = sortedAll.filter { it.id != currentMediaTabId }

        val targetVisibleIdx = visibleBeforeMove.indexOfFirst { it.id == targetTabId }
        val visibleAfterRemoval = visibleBeforeMove.filterNot { it.id == targetTabId }.toMutableList()

        // Determine next active visible tab before repositioning any replaced tab
        var createdStartTab: TabEntity? = null
        val neighbourActiveId = when {
            currentActiveTabId != targetTabId && visibleAfterRemoval.any { it.id == currentActiveTabId } -> {
                currentActiveTabId
            }
            visibleAfterRemoval.isNotEmpty() -> {
                val rightIdx = targetVisibleIdx.coerceAtLeast(0)
                if (rightIdx < visibleAfterRemoval.size) {
                    visibleAfterRemoval[rightIdx].id
                } else {
                    visibleAfterRemoval.last().id
                }
            }
            else -> {
                // If replacing another media tab, the replaced tab returns to the strip;
                // otherwise open a fresh start page so the browser always has a visible tab.
                if (replacedId != null) {
                    replacedId
                } else {
                    val startTab = startPageFactory()
                    createdStartTab = startTab
                    visibleAfterRemoval.add(startTab)
                    startTab.id
                }
            }
        }

        // Return replaced previous media tab right next to the current active tab
        if (replacedId != null) {
            val prevMediaTab = sortedAll.firstOrNull { it.id == replacedId }
            if (prevMediaTab != null) {
                val anchorIdx = visibleAfterRemoval.indexOfFirst { it.id == neighbourActiveId }
                val insertAt = if (anchorIdx >= 0) anchorIdx + 1 else visibleAfterRemoval.size
                visibleAfterRemoval.add(insertAt, prevMediaTab.copy(groupId = null))
            }
        }

        // Normalize visible tabs & groups, then keep the new media tab ungrouped at the end
        val reindexedVisible = visibleAfterRemoval.mapIndexed { idx, tab -> tab.copy(position = idx) }
        val normalizedVisible = TabGroupManager.normalize(reindexedVisible, workspace.groups)
        val ungroupedMediaTab = targetTab.copy(
            groupId = null,
            position = normalizedVisible.tabs.size,
        )
        val finalTabs = normalizedVisible.tabs + ungroupedMediaTab

        return MediaTabMoveResult(
            updatedWorkspace = TabWorkspaceState(
                tabs = finalTabs,
                groups = normalizedVisible.groups,
            ),
            nextActiveTabId = neighbourActiveId,
            activeMediaTabId = targetTabId,
            replacedPreviousMediaTabId = replacedId,
            createdStartTab = createdStartTab,
        )
    }

    /**
     * Restores the media tab back into the visible tab strip right next to [currentActiveTabId].
     */
    fun resolveReturnFromMediaPlayer(
        workspace: TabWorkspaceState,
        currentActiveTabId: Long,
        mediaTabId: Long,
    ): TabWorkspaceState {
        val sortedAll = workspace.tabs.sortedWith(compareBy<TabEntity> { it.position }.thenBy { it.id })
        val mediaTab = sortedAll.firstOrNull { it.id == mediaTabId }
            ?: return TabGroupManager.normalize(sortedAll, workspace.groups)

        val visible = sortedAll.filterNot { it.id == mediaTabId }.toMutableList()
        val anchorIdx = visible.indexOfFirst { it.id == currentActiveTabId }
        val insertAt = if (anchorIdx >= 0) anchorIdx + 1 else visible.size
        visible.add(insertAt, mediaTab.copy(groupId = null))
        val reindexedVisible = visible.mapIndexed { idx, tab -> tab.copy(position = idx) }
        return TabGroupManager.normalize(reindexedVisible, workspace.groups)
    }

    /**
     * Closes all non-media tabs while preserving [mediaTabId] untouched.
     * Opens a new start page if no visible tabs remain.
     */
    fun resolveCloseAllExcludingMedia(
        workspace: TabWorkspaceState,
        mediaTabId: Long?,
        startPageFactory: () -> TabEntity,
    ): Triple<TabWorkspaceState, List<Long>, Long> {
        val preservedMediaTab = mediaTabId?.takeIf { it > 0L }?.let { id ->
            workspace.tabs.firstOrNull { it.id == id }?.copy(groupId = null)
        }
        val closedIds = workspace.tabs
            .filterNot { preservedMediaTab != null && it.id == preservedMediaTab.id }
            .map { it.id }

        val startTab = startPageFactory().copy(position = 0, groupId = null)
        val nextTabs = if (preservedMediaTab != null) {
            listOf(startTab, preservedMediaTab.copy(position = 1))
        } else {
            listOf(startTab)
        }
        return Triple(
            TabWorkspaceState(tabs = nextTabs, groups = emptyList()),
            closedIds,
            startTab.id,
        )
    }

    /**
     * Restores persisted [savedMediaTabId] on app startup:
     * - Keeps it as media tab only if the tab still exists and is a movable web URL.
     * - Ensures [resolvedActiveTabId] always points to a visible non-media tab (creates a start
     *   page if the restored media tab was the only tab in the DB).
     */
    fun resolveStartupRestore(
        workspace: TabWorkspaceState,
        savedActiveTabId: Long,
        savedMediaTabId: Long,
        startPageFactory: () -> TabEntity,
    ): MediaTabRestoreResult {
        val validMediaTab = savedMediaTabId.takeIf { it > 0L }?.let { id ->
            workspace.tabs.firstOrNull { it.id == id && isMovableWebUrl(it.url) }
        }
        val visible = visibleWorkspace(workspace, validMediaTab?.id)
        if (visible.tabs.isEmpty()) {
            val startTab = startPageFactory().copy(position = 0, groupId = null)
            val tabs = if (validMediaTab != null) {
                listOf(startTab, validMediaTab.copy(position = 1, groupId = null))
            } else {
                listOf(startTab)
            }
            return MediaTabRestoreResult(
                updatedWorkspace = TabWorkspaceState(tabs = tabs, groups = emptyList()),
                resolvedMediaTabId = validMediaTab?.id,
                resolvedActiveTabId = startTab.id,
                createdStartTab = startTab,
            )
        }
        val resolvedActiveId = if (visible.tabs.any { it.id == savedActiveTabId }) {
            savedActiveTabId
        } else {
            visible.tabs.first().id
        }
        return MediaTabRestoreResult(
            updatedWorkspace = workspace,
            resolvedMediaTabId = validMediaTab?.id,
            resolvedActiveTabId = resolvedActiveId,
            createdStartTab = null,
        )
    }
}
