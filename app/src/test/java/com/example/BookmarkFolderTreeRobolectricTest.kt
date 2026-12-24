package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupBookmarkFolderRecord
import com.example.data.backup.BackupBookmarkRecord
import com.example.data.backup.BackupParseResult
import com.example.data.backup.BrowserBackupSnapshot
import com.example.data.backup.BrowserBackupZipCodec
import com.example.data.backup.BrowserDataBackupCodec
import com.example.data.backup.ImportMode
import com.example.data.db.BookmarkEntity
import com.example.data.db.BookmarkFolderEntity
import com.example.data.db.BrowserDatabase
import com.example.data.prefs.BrowserPreferences
import com.example.data.repository.AddBookmarkResult
import com.example.data.repository.BrowserRepository
import com.example.ui.components.BookmarkFolderTree
import com.example.ui.theme.TrueSeekrBrowserTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookmarkFolderTreeRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: BrowserDatabase
    private lateinit var repo: BrowserRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BrowserDatabase::class.java)
            .addCallback(BrowserDatabase.DEFAULT_CALLBACK)
            .allowMainThreadQueries()
            .build()
        repo = BrowserRepository(db, BrowserPreferences(context))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `1 fresh install seeds Local and Private root folders`() = runBlocking {
        val folders = repo.getBookmarkFoldersOnce()
        val local = folders.firstOrNull { it.id == BookmarkFolderEntity.SYSTEM_LOCAL_ID }
        val privateFolder = folders.firstOrNull { it.id == BookmarkFolderEntity.SYSTEM_PRIVATE_ID }
        assertNotNull(local)
        assertNotNull(privateFolder)
        assertEquals("Local", local!!.name)
        assertEquals("Private", privateFolder!!.name)
        assertEquals(0, local.orderIndex)
        assertEquals(1, privateFolder.orderIndex)
        assertTrue(local.isSystem)
        assertTrue(privateFolder.isSystem)
        assertEquals(null, local.parentFolderId)
        assertEquals(null, privateFolder.parentFolderId)
    }

    @Test
    fun `2 room migration 7 to 8 preserves existing bookmarks and assigns them to Local`() {
        val dbFile = File.createTempFile("trueseekr_v7_", ".db", context.cacheDir)
        try {
            val v7Config = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `bookmarks` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `title` TEXT NOT NULL,
                                `url` TEXT NOT NULL,
                                `createdAt` INTEGER NOT NULL
                            )
                            """.trimIndent(),
                        )
                        db.execSQL(
                            "CREATE UNIQUE INDEX IF NOT EXISTS `index_bookmarks_url` ON `bookmarks` (`url`)",
                        )
                        db.execSQL(
                            "INSERT INTO `bookmarks` (`id`, `title`, `url`, `createdAt`) VALUES (42, 'Example Manga', 'https://example.org/manga', 1700000000000)",
                        )
                        db.execSQL(
                            "INSERT INTO `bookmarks` (`id`, `title`, `url`, `createdAt`) VALUES (43, 'Gecko Docs', 'https://firefox-source-docs.mozilla.org', 1700000001000)",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            val helper = FrameworkSQLiteOpenHelperFactory().create(v7Config)
            val sqlDb = helper.writableDatabase
            BrowserDatabase.MIGRATION_7_8.migrate(sqlDb)

            sqlDb.query("SELECT id, name, parentFolderId, orderIndex, isSystem FROM bookmark_folders ORDER BY orderIndex").use { c ->
                val rows = mutableListOf<Triple<String, String, Int>>()
                while (c.moveToNext()) {
                    rows.add(Triple(c.getString(0), c.getString(1), c.getInt(4)))
                }
                assertEquals(2, rows.size)
                assertEquals(Triple("system_local", "Local", 1), rows[0])
                assertEquals(Triple("system_private", "Private", 1), rows[1])
            }

            sqlDb.query("SELECT id, title, url, createdAt, folderId FROM bookmarks ORDER BY id").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(42L, c.getLong(0))
                assertEquals("Example Manga", c.getString(1))
                assertEquals("https://example.org/manga", c.getString(2))
                assertEquals(1700000000000L, c.getLong(3))
                assertEquals(BookmarkFolderEntity.SYSTEM_LOCAL_ID, c.getString(4))
                assertTrue(c.moveToNext())
                assertEquals(43L, c.getLong(0))
                assertEquals(BookmarkFolderEntity.SYSTEM_LOCAL_ID, c.getString(4))
            }

            // Unique URL index must still exist after migration
            val duplicateRejected = try {
                sqlDb.execSQL(
                    "INSERT INTO `bookmarks` (`title`, `url`, `createdAt`, `folderId`) VALUES ('Dup', 'https://example.org/manga', 1700000002000, 'system_local')",
                )
                false
            } catch (_: android.database.sqlite.SQLiteConstraintException) {
                true
            }
            assertTrue("Unique URL index must be preserved", duplicateRejected)
            helper.close()
            assertEquals(SQLiteDatabase.OPEN_READONLY, SQLiteDatabase.OPEN_READONLY)
        } finally {
            dbFile.delete()
        }
    }

    @Test
    fun `3 add bookmark always targets Local even when Private exists`() = runBlocking {
        val result = repo.addBookmarkToLocal("https://example.org/a", "Page A")
        assertTrue(result is AddBookmarkResult.Added)
        val added = result as AddBookmarkResult.Added
        assertEquals(BookmarkFolderEntity.SYSTEM_LOCAL_ID, added.folder.id)
        assertEquals(BookmarkFolderEntity.SYSTEM_LOCAL_ID, added.bookmark.folderId)
        assertEquals("Local", added.folder.name)
    }

    @Test
    fun `4 duplicate URL is prevented and reports actual existing folder`() = runBlocking {
        val first = repo.addBookmarkToLocal("https://example.org/dup", "Dup Page") as AddBookmarkResult.Added
        assertTrue(repo.moveBookmarkToFolder(first.bookmark.id, BookmarkFolderEntity.SYSTEM_PRIVATE_ID))

        val second = repo.addBookmarkToLocal("https://example.org/dup", "Dup Again")
        assertTrue(second is AddBookmarkResult.AlreadyExists)
        val existing = second as AddBookmarkResult.AlreadyExists
        assertEquals(first.bookmark.id, existing.bookmark.id)
        assertEquals(BookmarkFolderEntity.SYSTEM_PRIVATE_ID, existing.folder.id)
        assertEquals("Private", existing.folder.name)
        assertEquals(1, repo.getBookmarksOnce().size)
    }

    @Test
    fun `5 move bookmark to Private preserves same record id without duplicates`() = runBlocking {
        val added = repo.addBookmarkToLocal("https://example.org/move", "Move Me") as AddBookmarkResult.Added
        assertTrue(repo.moveBookmarkToFolder(added.bookmark.id, BookmarkFolderEntity.SYSTEM_PRIVATE_ID))
        val all = repo.getBookmarksOnce()
        assertEquals(1, all.size)
        assertEquals(added.bookmark.id, all.first().id)
        assertEquals(BookmarkFolderEntity.SYSTEM_PRIVATE_ID, all.first().folderId)
    }

    @Test
    fun `6 expand and collapse folders works in BookmarkFolderTree`() {
        val folders = BookmarkFolderEntity.defaultSystemFolders(1L)
        val bookmarks = listOf(
            BookmarkEntity(id = 1L, title = "Local Item", url = "https://local.example", folderId = BookmarkFolderEntity.SYSTEM_LOCAL_ID),
            BookmarkEntity(id = 2L, title = "Private Item", url = "https://private.example", folderId = BookmarkFolderEntity.SYSTEM_PRIVATE_ID),
        )
        composeTestRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = false) {
                BookmarkFolderTree(
                    folders = folders,
                    bookmarks = bookmarks,
                    onOpenInCurrentTab = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        // Local is initially expanded; Private is collapsed
        composeTestRule.onNodeWithText("Local Item").assertIsDisplayed()
        composeTestRule.onNodeWithText("Private Item").assertDoesNotExist()

        // Expand Private
        composeTestRule.onNodeWithTag("bookmark_folder_row_${BookmarkFolderEntity.SYSTEM_PRIVATE_ID}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Private Item").assertIsDisplayed()

        // Collapse Local
        composeTestRule.onNodeWithTag("bookmark_folder_row_${BookmarkFolderEntity.SYSTEM_LOCAL_ID}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Local Item").assertDoesNotExist()
    }

    @Test
    fun `7 empty folder state is rendered for empty Local and Private folders`() {
        val folders = BookmarkFolderEntity.defaultSystemFolders(1L)
        composeTestRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = false) {
                BookmarkFolderTree(
                    folders = folders,
                    bookmarks = emptyList(),
                    onOpenInCurrentTab = {},
                    initiallyExpandedIds = setOf(
                        BookmarkFolderEntity.SYSTEM_LOCAL_ID,
                        BookmarkFolderEntity.SYSTEM_PRIVATE_ID,
                    ),
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bookmark_folder_empty_${BookmarkFolderEntity.SYSTEM_LOCAL_ID}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("bookmark_folder_empty_${BookmarkFolderEntity.SYSTEM_PRIVATE_ID}").assertIsDisplayed()
    }

    @Test
    fun `8 cross-folder search finds matching bookmarks across Local Private and subfolders`() {
        val sub = BookmarkFolderEntity(
            id = "folder_sub",
            name = "Manga",
            parentFolderId = BookmarkFolderEntity.SYSTEM_LOCAL_ID,
            orderIndex = 2,
            isSystem = false,
            createdAt = 1L,
        )
        val folders = BookmarkFolderEntity.defaultSystemFolders(1L) + sub
        val bookmarks = listOf(
            BookmarkEntity(id = 1L, title = "Alpha Guide", url = "https://alpha.example", folderId = BookmarkFolderEntity.SYSTEM_LOCAL_ID),
            BookmarkEntity(id = 2L, title = "Alpha Vault", url = "https://vault.example", folderId = BookmarkFolderEntity.SYSTEM_PRIVATE_ID),
            BookmarkEntity(id = 3L, title = "Alpha Chapter 1", url = "https://ch1.example", folderId = "folder_sub"),
            BookmarkEntity(id = 4L, title = "Unrelated Page", url = "https://other.example", folderId = BookmarkFolderEntity.SYSTEM_LOCAL_ID),
        )
        composeTestRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = false) {
                BookmarkFolderTree(
                    folders = folders,
                    bookmarks = bookmarks,
                    onOpenInCurrentTab = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bookmark_search_input").performTextInput("Alpha")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Alpha Guide").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alpha Vault").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alpha Chapter 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unrelated Page").assertDoesNotExist()
    }

    @Test
    fun `9 backup v8 JSON and ZIP round trip preserves folder tree and bookmark folderId`() {
        val snapshot = BrowserBackupSnapshot(
            version = BrowserBackupSnapshot.CURRENT_VERSION,
            exportedAtMs = 1_766_300_000_000L,
            bookmarkFolders = listOf(
                BackupBookmarkFolderRecord("system_local", "Local", null, 0, true, 100L),
                BackupBookmarkFolderRecord("system_private", "Private", null, 1, true, 100L),
                BackupBookmarkFolderRecord("folder_manga", "Manga", "system_local", 2, false, 200L),
            ),
            bookmarks = listOf(
                BackupBookmarkRecord("One Piece", "https://op.example", 300L, "folder_manga"),
                BackupBookmarkRecord("Secret Note", "https://secret.example", 301L, "system_private"),
            ),
        )

        assertEquals(8, BrowserBackupSnapshot.CURRENT_VERSION)
        val json = BrowserDataBackupCodec.encode(snapshot)
        val decodedJson = BrowserDataBackupCodec.decode(json) as BackupParseResult.Success
        assertEquals(8, decodedJson.snapshot.version)
        assertEquals(3, decodedJson.snapshot.bookmarkFolders.size)
        assertEquals("folder_manga", decodedJson.snapshot.bookmarks[0].folderId)
        assertEquals("system_private", decodedJson.snapshot.bookmarks[1].folderId)

        val zipBytes = BrowserBackupZipCodec.encodeToZipBytes(snapshot)
        val decodedZip = BrowserBackupZipCodec.decodeZip(zipBytes) as BackupParseResult.Success
        assertEquals(3, decodedZip.snapshot.bookmarkFolders.size)
        assertEquals("system_local", decodedZip.snapshot.bookmarkFolders.first { it.id == "folder_manga" }.parentFolderId)
        assertEquals("folder_manga", decodedZip.snapshot.bookmarks[0].folderId)
        assertEquals("system_private", decodedZip.snapshot.bookmarks[1].folderId)
    }

    @Test
    fun `10 legacy v1 through v7 backups import cleanly and assign bookmarks to Local`() {
        for (ver in 1..7) {
            val legacyJson = """{"format":"trueseekr_browser_backup","version":$ver,"bookmarks":[{"title":"Legacy $ver","url":"https://legacy-$ver.example","createdAt":1000}]}"""
            val parsed = BrowserDataBackupCodec.decode(legacyJson)
            assertTrue("Expected v$ver to decode cleanly", parsed is BackupParseResult.Success)
            val snap = (parsed as BackupParseResult.Success).snapshot
            assertEquals(BookmarkFolderEntity.SYSTEM_LOCAL_ID, snap.bookmarks.first().folderId)
            assertTrue(snap.bookmarkFolders.any { it.id == BookmarkFolderEntity.SYSTEM_LOCAL_ID })
            assertTrue(snap.bookmarkFolders.any { it.id == BookmarkFolderEntity.SYSTEM_PRIVATE_ID })
        }
    }

    @Test
    fun `11 merge behavior prevents duplicate URLs and resolves folder id collisions safely`() = runBlocking {
        val existingFolder = BookmarkFolderEntity("folder_dup", "Existing", BookmarkFolderEntity.SYSTEM_LOCAL_ID, 2, false, 100L)
        db.bookmarkFolderDao().upsert(existingFolder)
        db.bookmarkDao().insert(
            BookmarkEntity(title = "Existing Site", url = "https://same.example", folderId = "folder_dup"),
        )

        val incoming = BrowserBackupSnapshot(
            version = 8,
            bookmarkFolders = listOf(
                BackupBookmarkFolderRecord("folder_dup", "Imported Renamed", "system_private", 3, false, 200L),
            ),
            bookmarks = listOf(
                BackupBookmarkRecord("Duplicate Url", "https://same.example", 300L, "folder_dup"),
                BackupBookmarkRecord("Brand New", "https://new.example", 301L, "folder_dup"),
            ),
        )
        repo.applyBackupSnapshot(incoming, ImportMode.MERGE, "Home")

        val allFolders = repo.getBookmarkFoldersOnce()
        val allBookmarks = repo.getBookmarksOnce()
        assertEquals(2, allBookmarks.size)
        assertEquals(1, allBookmarks.count { it.url == "https://same.example" })
        val importedFolder = allFolders.firstOrNull { it.name == "Imported Renamed" }
        assertNotNull(importedFolder)
        assertTrue(importedFolder!!.id != "folder_dup")
        val newBookmark = allBookmarks.first { it.url == "https://new.example" }
        assertEquals(importedFolder.id, newBookmark.folderId)
    }

    @Test
    fun `12 replace behavior preserves Local and Private root folders even when backup is empty`() = runBlocking {
        repo.addBookmarkToLocal("https://old.example", "Old")
        repo.createBookmarkFolder("Custom Old", BookmarkFolderEntity.SYSTEM_LOCAL_ID)

        val emptyBackup = BrowserBackupSnapshot(version = 8)
        repo.applyBackupSnapshot(emptyBackup, ImportMode.REPLACE, "Home")

        val folders = repo.getBookmarkFoldersOnce()
        val bookmarks = repo.getBookmarksOnce()
        assertTrue(bookmarks.isEmpty())
        assertEquals(2, folders.size)
        assertTrue(folders.any { it.id == BookmarkFolderEntity.SYSTEM_LOCAL_ID && it.isSystem })
        assertTrue(folders.any { it.id == BookmarkFolderEntity.SYSTEM_PRIVATE_ID && it.isSystem })
    }

    @Test
    fun `13 no dangling folder ids after decode merge replace or folder delete`() = runBlocking {
        val rawJson = """{"format":"trueseekr_browser_backup","version":8,"bookmarks":[{"title":"Orphan","url":"https://orphan.example","createdAt":10,"folderId":"missing_folder_id"}]}"""
        val decoded = BrowserDataBackupCodec.decode(rawJson) as BackupParseResult.Success
        val replaced = BrowserDataBackupCodec.prepareReplaceBookmarkTree(
            decoded.snapshot.bookmarkFolders,
            decoded.snapshot.bookmarks,
        )
        val validIdsAfterReplace = replaced.folders.map { it.id }.toSet()
        assertTrue(replaced.bookmarks.all { it.folderId in validIdsAfterReplace })
        assertEquals(BookmarkFolderEntity.SYSTEM_LOCAL_ID, replaced.bookmarks.first().folderId)

        // Delete non-system folder moves its bookmarks back to Local
        val custom = repo.createBookmarkFolder("Temp", BookmarkFolderEntity.SYSTEM_LOCAL_ID)!!
        val added = repo.addBookmarkToLocal("https://temp.example", "Temp Site") as AddBookmarkResult.Added
        assertTrue(repo.moveBookmarkToFolder(added.bookmark.id, custom.id))
        assertTrue(repo.deleteBookmarkFolder(custom.id))
        val remaining = repo.getBookmarksOnce().first { it.id == added.bookmark.id }
        assertEquals(BookmarkFolderEntity.SYSTEM_LOCAL_ID, remaining.folderId)
    }

    @Test
    fun `14 system folders Local and Private cannot be deleted or renamed`() = runBlocking {
        assertFalse(repo.renameBookmarkFolder(BookmarkFolderEntity.SYSTEM_LOCAL_ID, "Hacked Local"))
        assertFalse(repo.renameBookmarkFolder(BookmarkFolderEntity.SYSTEM_PRIVATE_ID, "Hacked Private"))
        assertFalse(repo.deleteBookmarkFolder(BookmarkFolderEntity.SYSTEM_LOCAL_ID))
        assertFalse(repo.deleteBookmarkFolder(BookmarkFolderEntity.SYSTEM_PRIVATE_ID))

        val folders = repo.getBookmarkFoldersOnce()
        assertEquals("Local", folders.first { it.id == BookmarkFolderEntity.SYSTEM_LOCAL_ID }.name)
        assertEquals("Private", folders.first { it.id == BookmarkFolderEntity.SYSTEM_PRIVATE_ID }.name)
    }
}
