package com.example

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.manga.CbzReformatUiState
import com.example.manga.MangaLibraryUiState
import com.example.manga.QuickConverterUiState
import com.example.manga.SeriesEditUiState
import com.example.ui.components.MangaLibraryScreen
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExcluderQuickAccessRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `excluder manga quick access button is visible beside search and clickable when library is empty`() {
        var clicks = 0
        composeTestRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = false) {
                MangaLibraryScreen(
                    state = MangaLibraryUiState(
                        hasValidPermission = true,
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
                    onExcluderViewerClick = { clicks++ },
                    onReopenSeriesEdit = {},
                    onEditSeries = {},
                    onOpenChapter = { _, _ -> },
                    onEditChapterInfo = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("library_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("library_excluder_viewer_button")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertContentDescriptionEquals("Excluder Manga")
            .performClick()

        composeTestRule.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test
    fun `excluder manga quick access button remains accessible without library permission`() {
        var clicks = 0
        composeTestRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                MangaLibraryScreen(
                    state = MangaLibraryUiState(
                        hasValidPermission = false,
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
                    onExcluderViewerClick = { clicks++ },
                    onReopenSeriesEdit = {},
                    onEditSeries = {},
                    onOpenChapter = { _, _ -> },
                    onEditChapterInfo = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("library_excluder_viewer_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Excluder Manga")
            .performClick()
        assertEquals(1, clicks)
    }
}
