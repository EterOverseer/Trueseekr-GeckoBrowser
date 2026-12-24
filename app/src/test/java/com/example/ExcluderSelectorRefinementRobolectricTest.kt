package com.example

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.manga.CbzReformatUiState
import com.example.manga.DefaultDirectoryKind
import com.example.manga.LibraryDirectoryConfig
import com.example.manga.LibraryDirectoryEntry
import com.example.manga.LibraryDirectoryManager
import com.example.manga.MangaLibraryUiState
import com.example.manga.QuickConverterUiState
import com.example.manga.SeriesEditUiState
import com.example.ui.components.MangaLibraryScreen
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExcluderSelectorRefinementRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleDirectories(): List<LibraryDirectoryEntry> = listOf(
        LibraryDirectoryEntry(
            id = LibraryDirectoryConfig.DEFAULT_MANGA_LIBRARY_ID,
            displayName = LibraryDirectoryConfig.DEFAULT_MANGA_LIBRARY_NAME,
            treeUri = "content://com.android.externalstorage.documents/tree/primary%3AManga",
            isDefault = true,
            defaultKind = DefaultDirectoryKind.MANGA_LIBRARY,
            isLocked = true,
        ),
        LibraryDirectoryEntry(
            id = LibraryDirectoryConfig.DEFAULT_DESTINATION_ID,
            displayName = LibraryDirectoryConfig.DEFAULT_DESTINATION_NAME,
            treeUri = "content://com.android.externalstorage.documents/tree/primary%3ACBZOut",
            isDefault = true,
            defaultKind = DefaultDirectoryKind.DESTINATION,
            isLocked = true,
        ),
        LibraryDirectoryEntry(
            id = LibraryDirectoryConfig.DEFAULT_EXCLUDER_MANGA_ID,
            displayName = LibraryDirectoryConfig.DEFAULT_EXCLUDER_MANGA_NAME,
            treeUri = "content://com.android.externalstorage.documents/tree/primary%3AExcluder",
            isDefault = true,
            defaultKind = DefaultDirectoryKind.EXCLUDER_MANGA,
            isLocked = true,
        ),
    )

    @Test
    fun `excluder manga is hidden from folder dropdown even when present in state and falls back cleanly`() {
        var viewerClicks = 0
        val dirs = sampleDirectories()

        composeTestRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = false) {
                MangaLibraryScreen(
                    state = MangaLibraryUiState(
                        hasValidPermission = true,
                        directories = dirs,
                        // Simulate stale persisted selection pointing at Excluder Manga.
                        selectedDirectoryId = LibraryDirectoryConfig.DEFAULT_EXCLUDER_MANGA_ID,
                        seriesGroups = emptyList(),
                    ),
                    isGridView = false,
                    onToggleViewMode = {},
                    quickConverterState = QuickConverterUiState(),
                    seriesEditState = SeriesEditUiState(),
                    cbzReformatState = CbzReformatUiState(),
                    onClose = {},
                    onSearchQueryChange = {},
                    onChooseFolder = {},
                    onRefresh = {},
                    onImportZipClick = {},
                    onQuickConverterClick = {},
                    onCbzReformatClick = {},
                    onExcluderViewerClick = { viewerClicks++ },
                    onReopenSeriesEdit = {},
                    onEditSeries = {},
                    onOpenChapter = { _, _ -> },
                    onEditChapterInfo = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        // Selector falls back to the first normal browsable folder rather than showing Excluder Manga.
        composeTestRule.onNodeWithTag("library_directory_dropdown").assertIsDisplayed()
        composeTestRule.onNodeWithText(LibraryDirectoryConfig.DEFAULT_MANGA_LIBRARY_NAME).assertIsDisplayed()

        // Open the dropdown menu and verify Excluder Manga is not listed as an option.
        composeTestRule.onNodeWithTag("library_directory_dropdown").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("library_directory_option_${LibraryDirectoryConfig.DEFAULT_MANGA_LIBRARY_ID}")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("library_directory_option_${LibraryDirectoryConfig.DEFAULT_DESTINATION_ID}")
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("library_directory_option_${LibraryDirectoryConfig.DEFAULT_EXCLUDER_MANGA_ID}")
            .assertCountEquals(0)

        // Excluder Manga quick-access button remains available right beside Library search.
        composeTestRule.onNodeWithTag("library_excluder_viewer_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, viewerClicks)
    }

    @Test
    fun `excluder manga entry remains intact in LibraryDirectoryConfig and systemEntry while excluded from browsableEntries`() {
        val config = LibraryDirectoryConfig(entries = sampleDirectories(), initialized = true)
        val browsable = LibraryDirectoryManager.browsableEntries(config)
        val excluderSystem = LibraryDirectoryManager.systemEntry(config, DefaultDirectoryKind.EXCLUDER_MANGA)

        assertTrue(config.entries.any { it.defaultKind == DefaultDirectoryKind.EXCLUDER_MANGA })
        assertNotNull(excluderSystem)
        assertEquals(LibraryDirectoryConfig.DEFAULT_EXCLUDER_MANGA_ID, excluderSystem?.id)
        assertFalse(browsable.any { it.defaultKind == DefaultDirectoryKind.EXCLUDER_MANGA })
        assertEquals(2, browsable.size)
        assertEquals(
            LibraryDirectoryConfig.DEFAULT_DESTINATION_ID,
            LibraryDirectoryManager.defaultEntryIdOnOpen(config),
        )
    }
}
