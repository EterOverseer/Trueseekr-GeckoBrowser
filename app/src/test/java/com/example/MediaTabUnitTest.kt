package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.browser.MediaTabManager
import com.example.browser.TabWorkspaceState
import com.example.browser.UrlUtils
import com.example.data.db.TabEntity
import com.example.data.db.TabGroupEntity
import com.example.ui.components.isWithinMediaDropZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTabUnitTest {

    private fun tab(
        id: Long,
        url: String = "https://example.com/$id",
        title: String = "Tab $id",
        position: Int = id.toInt(),
        groupId: Long? = null,
    ) = TabEntity(
        id = id,
        url = url,
        title = title,
        position = position,
        groupId = groupId,
    )

    private fun group(id: Long, title: String = "Group $id") = TabGroupEntity(
        id = id,
        title = title,
        isExpanded = true,
    )

    private fun ytTab(id: Long, position: Int = id.toInt(), groupId: Long? = null) = tab(
        id = id,
        url = "https://m.youtube.com/watch?v=vid$id",
        title = "Video $id",
        position = position,
        groupId = groupId,
    )

    @Test
    fun isYouTubeUrl_acceptsOfficialHostsAndRejectsLookalikes() {
        assertTrue(UrlUtils.isYouTubeUrl("https://www.youtube.com/watch?v=abc"))
        assertTrue(UrlUtils.isYouTubeUrl("https://youtube.com/watch?v=abc"))
        assertTrue(UrlUtils.isYouTubeUrl("https://m.youtube.com/watch?v=abc"))
        assertTrue(UrlUtils.isYouTubeUrl("https://music.youtube.com/watch?v=abc"))
        assertTrue(UrlUtils.isYouTubeUrl("https://youtu.be/abc123"))
        assertTrue(UrlUtils.isYouTubeUrl("http://youtu.be/abc123?t=30"))

        assertFalse(UrlUtils.isYouTubeUrl(null))
        assertFalse(UrlUtils.isYouTubeUrl(""))
        assertFalse(UrlUtils.isYouTubeUrl("about:blank"))
        assertFalse(UrlUtils.isYouTubeUrl("https://example.com/watch?v=abc"))
        assertFalse(UrlUtils.isYouTubeUrl("https://notyoutube.com/watch?v=abc"))
        assertFalse(UrlUtils.isYouTubeUrl("https://youtube.com.evil.example/watch?v=abc"))
        assertFalse(UrlUtils.isYouTubeUrl("https://youtu.be.evil.example/abc"))
        assertFalse(UrlUtils.isYouTubeUrl("https://google.com/search?q=youtube.com"))
    }

    @Test
    fun visibleWorkspace_excludesMediaTabAndPrunesEmptyGroups() {
        val g1 = group(10, "Solo Group")
        val g2 = group(20, "Shared Group")
        val t1 = ytTab(1, position = 0, groupId = g1.id)
        val t2 = tab(2, position = 1, groupId = g2.id)
        val t3 = tab(3, position = 2, groupId = g2.id)

        val visible = MediaTabManager.visibleWorkspace(
            workspace = TabWorkspaceState(tabs = listOf(t1, t2, t3), groups = listOf(g1, g2)),
            mediaTabId = t1.id,
        )

        assertEquals(listOf(2L, 3L), visible.tabs.map { it.id })
        assertEquals(listOf(20L), visible.groups.map { it.id })
    }

    @Test
    fun resolveMoveToMediaPlayer_acceptsAnyWebTabAndRejectsStartOrBlank() {
        val webTab = tab(1, url = "https://example.com/article", position = 0)
        val accepted = MediaTabManager.resolveMoveToMediaPlayer(
            workspace = TabWorkspaceState(listOf(webTab), emptyList()),
            currentActiveTabId = 1L,
            currentMediaTabId = null,
            targetTabId = 1L,
            startPageFactory = { tab(99, url = UrlUtils.HOME_URL, position = 0) },
        )
        assertNotNull(accepted)
        assertEquals(1L, accepted!!.activeMediaTabId)

        val homeTab = tab(2, url = UrlUtils.HOME_URL, position = 0)
        assertNull(
            MediaTabManager.resolveMoveToMediaPlayer(
                workspace = TabWorkspaceState(listOf(homeTab), emptyList()),
                currentActiveTabId = 2L,
                currentMediaTabId = null,
                targetTabId = 2L,
                startPageFactory = { tab(99, url = UrlUtils.HOME_URL, position = 0) },
            ),
        )

        val blankTab = tab(3, url = "about:blank", position = 0)
        assertNull(
            MediaTabManager.resolveMoveToMediaPlayer(
                workspace = TabWorkspaceState(listOf(blankTab), emptyList()),
                currentActiveTabId = 3L,
                currentMediaTabId = null,
                targetTabId = 3L,
                startPageFactory = { tab(99, url = UrlUtils.HOME_URL, position = 0) },
            ),
        )
    }

    @Test
    fun resolveMoveToMediaPlayer_activeTabActivatesRightElseLeftNeighbour() {
        val t1 = tab(1, position = 0)
        val t2 = ytTab(2, position = 1)
        val t3 = tab(3, position = 2)

        val moveMiddle = MediaTabManager.resolveMoveToMediaPlayer(
            workspace = TabWorkspaceState(listOf(t1, t2, t3), emptyList()),
            currentActiveTabId = 2L,
            currentMediaTabId = null,
            targetTabId = 2L,
            startPageFactory = { tab(99, url = UrlUtils.HOME_URL, position = 0) },
        )
        assertNotNull(moveMiddle)
        assertEquals(3L, moveMiddle!!.nextActiveTabId)
        assertEquals(2L, moveMiddle.activeMediaTabId)
        assertNull(moveMiddle.createdStartTab)

        val lastYt = ytTab(3, position = 2)
        val moveLast = MediaTabManager.resolveMoveToMediaPlayer(
            workspace = TabWorkspaceState(listOf(t1, lastYt), emptyList()),
            currentActiveTabId = 3L,
            currentMediaTabId = null,
            targetTabId = 3L,
            startPageFactory = { tab(99, url = UrlUtils.HOME_URL, position = 0) },
        )
        assertNotNull(moveLast)
        assertEquals(1L, moveLast!!.nextActiveTabId)
        assertEquals(3L, moveLast.activeMediaTabId)
    }

    @Test
    fun resolveMoveToMediaPlayer_onlyVisibleTabOpensStartPageAndUngroupsMediaTab() {
        val g1 = group(5)
        val only = ytTab(1, position = 0, groupId = g1.id)
        val result = MediaTabManager.resolveMoveToMediaPlayer(
            workspace = TabWorkspaceState(listOf(only), listOf(g1)),
            currentActiveTabId = 1L,
            currentMediaTabId = null,
            targetTabId = 1L,
            startPageFactory = { tab(100, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )

        assertNotNull(result)
        assertEquals(100L, result!!.nextActiveTabId)
        assertEquals(100L, result.createdStartTab?.id)
        assertEquals(1L, result.activeMediaTabId)
        val mediaRow = result.updatedWorkspace.tabs.first { it.id == 1L }
        assertNull(mediaRow.groupId)
        assertTrue(result.updatedWorkspace.groups.isEmpty())

        val visibleAfter = MediaTabManager.visibleWorkspace(result.updatedWorkspace, result.activeMediaTabId)
        assertEquals(listOf(100L), visibleAfter.tabs.map { it.id })
    }

    @Test
    fun resolveMoveToMediaPlayer_replacingMediaTabReturnsPreviousNextToActive() {
        val t1 = tab(1, position = 0)
        val t2 = ytTab(2, position = 1)
        val t3 = tab(3, position = 2)
        val oldMedia = ytTab(4, position = 3)

        val result = MediaTabManager.resolveMoveToMediaPlayer(
            workspace = TabWorkspaceState(listOf(t1, t2, t3, oldMedia), emptyList()),
            currentActiveTabId = 1L,
            currentMediaTabId = 4L,
            targetTabId = 2L,
            startPageFactory = { tab(99, url = UrlUtils.HOME_URL, position = 0) },
        )

        assertNotNull(result)
        assertEquals(2L, result!!.activeMediaTabId)
        assertEquals(4L, result.replacedPreviousMediaTabId)
        assertEquals(1L, result.nextActiveTabId)

        val visible = MediaTabManager.visibleWorkspace(result.updatedWorkspace, result.activeMediaTabId)
        assertEquals(listOf(1L, 4L, 3L), visible.tabs.map { it.id })
        assertTrue(result.updatedWorkspace.tabs.any { it.id == 2L })
    }

    @Test
    fun resolveReturnFromMediaPlayer_placesMediaTabNextToCurrentActive() {
        val t1 = tab(1, position = 0)
        val t2 = tab(2, position = 1)
        val t3 = tab(3, position = 2)
        val media = ytTab(9, position = 3)

        val restored = MediaTabManager.resolveReturnFromMediaPlayer(
            workspace = TabWorkspaceState(listOf(t1, t2, t3, media), emptyList()),
            currentActiveTabId = 2L,
            mediaTabId = 9L,
        )

        assertEquals(listOf(1L, 2L, 9L, 3L), restored.tabs.map { it.id })
        assertNull(restored.tabs.first { it.id == 9L }.groupId)
    }

    @Test
    fun resolveCloseAllExcludingMedia_preservesMediaTabAndCreatesStartPage() {
        val t1 = tab(1, position = 0)
        val t2 = tab(2, position = 1)
        val media = ytTab(3, position = 2)

        val (nextWorkspace, closedIds, nextActiveId) = MediaTabManager.resolveCloseAllExcludingMedia(
            workspace = TabWorkspaceState(listOf(t1, t2, media), emptyList()),
            mediaTabId = 3L,
            startPageFactory = { tab(500, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )

        assertEquals(listOf(1L, 2L), closedIds)
        assertEquals(500L, nextActiveId)
        assertEquals(listOf(500L, 3L), nextWorkspace.tabs.map { it.id })

        val visible = MediaTabManager.visibleWorkspace(nextWorkspace, mediaTabId = 3L)
        assertEquals(listOf(500L), visible.tabs.map { it.id })
    }

    @Test
    fun resolveStartupRestore_validatesPersistedMediaTabAndEnsuresVisibleActive() {
        val onlyMedia = ytTab(7, position = 0)
        val restoredOnly = MediaTabManager.resolveStartupRestore(
            workspace = TabWorkspaceState(listOf(onlyMedia), emptyList()),
            savedActiveTabId = 7L,
            savedMediaTabId = 7L,
            startPageFactory = { tab(200, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )
        assertEquals(7L, restoredOnly.resolvedMediaTabId)
        assertEquals(200L, restoredOnly.resolvedActiveTabId)
        assertEquals(200L, restoredOnly.createdStartTab?.id)

        val webTab = tab(8, url = "https://example.com/music", position = 0)
        val restoredWeb = MediaTabManager.resolveStartupRestore(
            workspace = TabWorkspaceState(listOf(webTab), emptyList()),
            savedActiveTabId = 8L,
            savedMediaTabId = 8L,
            startPageFactory = { tab(201, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )
        assertEquals(8L, restoredWeb.resolvedMediaTabId)
        assertEquals(201L, restoredWeb.resolvedActiveTabId)

        val homeTab = tab(9, url = UrlUtils.HOME_URL, position = 0)
        val restoredInvalidUrl = MediaTabManager.resolveStartupRestore(
            workspace = TabWorkspaceState(listOf(homeTab), emptyList()),
            savedActiveTabId = 9L,
            savedMediaTabId = 9L,
            startPageFactory = { tab(203, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )
        assertNull(restoredInvalidUrl.resolvedMediaTabId)
        assertEquals(9L, restoredInvalidUrl.resolvedActiveTabId)

        val restoredMissing = MediaTabManager.resolveStartupRestore(
            workspace = TabWorkspaceState(listOf(webTab), emptyList()),
            savedActiveTabId = 8L,
            savedMediaTabId = 999L,
            startPageFactory = { tab(202, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )
        assertNull(restoredMissing.resolvedMediaTabId)
        assertEquals(8L, restoredMissing.resolvedActiveTabId)
    }

    @Test
    fun isWithinMediaDropZone_checksCircularMagnetRadius() {
        val bounds = Rect(left = 100f, top = 200f, right = 180f, bottom = 260f)
        assertTrue(isWithinMediaDropZone(Offset(140f, 230f), bounds, magnetRadiusPx = 95f))
        assertTrue(isWithinMediaDropZone(Offset(235f, 230f), bounds, magnetRadiusPx = 95f))
        assertFalse(isWithinMediaDropZone(Offset(240f, 230f), bounds, magnetRadiusPx = 95f))
        assertFalse(isWithinMediaDropZone(Offset(140f, 230f), Rect.Zero, magnetRadiusPx = 95f))
    }
}
