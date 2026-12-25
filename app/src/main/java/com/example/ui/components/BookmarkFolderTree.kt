package com.example.ui.components

import com.example.ui.design.TsAnimatedVisibility as AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.browser.UrlUtils
import com.example.data.db.BookmarkEntity
import com.example.data.db.BookmarkFolderEntity
import com.example.ui.design.TsRadius

/**
 * Pure helper functions for building and filtering hierarchical bookmark folder trees.
 * Shared across UI and unit tests.
 */
object BookmarkTreeHelper {
    fun ensureRootFolders(folders: List<BookmarkFolderEntity>): List<BookmarkFolderEntity> {
        val byId = LinkedHashMap<String, BookmarkFolderEntity>()
        val existingLocal = folders.firstOrNull { it.id == BookmarkFolderEntity.SYSTEM_LOCAL_ID }
        val existingPrivate = folders.firstOrNull { it.id == BookmarkFolderEntity.SYSTEM_PRIVATE_ID }
        byId[BookmarkFolderEntity.SYSTEM_LOCAL_ID] = BookmarkFolderEntity(
            id = BookmarkFolderEntity.SYSTEM_LOCAL_ID,
            name = BookmarkFolderEntity.SYSTEM_LOCAL_NAME,
            parentFolderId = null,
            orderIndex = 0,
            isSystem = true,
            createdAt = existingLocal?.createdAt ?: 0L,
        )
        byId[BookmarkFolderEntity.SYSTEM_PRIVATE_ID] = BookmarkFolderEntity(
            id = BookmarkFolderEntity.SYSTEM_PRIVATE_ID,
            name = BookmarkFolderEntity.SYSTEM_PRIVATE_NAME,
            parentFolderId = null,
            orderIndex = 1,
            isSystem = true,
            createdAt = existingPrivate?.createdAt ?: 0L,
        )
        folders.forEach { folder ->
            if (folder.id != BookmarkFolderEntity.SYSTEM_LOCAL_ID &&
                folder.id != BookmarkFolderEntity.SYSTEM_PRIVATE_ID &&
                !byId.containsKey(folder.id)
            ) {
                byId[folder.id] = folder
            }
        }
        return byId.values.sortedWith(
            compareBy<BookmarkFolderEntity> { it.orderIndex }.thenBy { it.name.lowercase() },
        )
    }

    fun childFoldersOf(
        allFolders: List<BookmarkFolderEntity>,
        parentId: String?,
    ): List<BookmarkFolderEntity> {
        val validIds = allFolders.mapTo(HashSet()) { it.id }
        return allFolders.filter { folder ->
            val effectiveParent = folder.parentFolderId?.takeIf { it in validIds && it != folder.id }
            effectiveParent == parentId
        }.sortedWith(compareBy<BookmarkFolderEntity> { it.orderIndex }.thenBy { it.name.lowercase() })
    }

    fun bookmarksByFolder(
        allFolders: List<BookmarkFolderEntity>,
        bookmarks: List<BookmarkEntity>,
    ): Map<String, List<BookmarkEntity>> {
        val validIds = allFolders.mapTo(HashSet()) { it.id }
        return bookmarks.groupBy { bm ->
            bm.folderId.takeIf { it in validIds } ?: BookmarkFolderEntity.SYSTEM_LOCAL_ID
        }
    }

    fun filterBookmarks(
        bookmarks: List<BookmarkEntity>,
        query: String,
    ): List<BookmarkEntity> {
        val q = query.trim()
        if (q.isEmpty()) return bookmarks
        return bookmarks.filter { bm ->
            bm.title.contains(q, ignoreCase = true) || bm.url.contains(q, ignoreCase = true)
        }
    }

    fun totalBookmarksInSubtree(
        folderId: String,
        allFolders: List<BookmarkFolderEntity>,
        groupedBookmarks: Map<String, List<BookmarkEntity>>,
        visited: MutableSet<String> = HashSet(),
    ): Int {
        if (!visited.add(folderId)) return 0
        val direct = groupedBookmarks[folderId]?.size ?: 0
        val childrenSum = childFoldersOf(allFolders, folderId).sumOf { child ->
            totalBookmarksInSubtree(child.id, allFolders, groupedBookmarks, visited)
        }
        return direct + childrenSum
    }

    fun flattenFolderOrder(
        allFolders: List<BookmarkFolderEntity>,
    ): List<Pair<BookmarkFolderEntity, Int>> {
        val safe = ensureRootFolders(allFolders)
        val out = ArrayList<Pair<BookmarkFolderEntity, Int>>()
        val visited = HashSet<String>()
        fun walk(parentId: String?, depth: Int) {
            childFoldersOf(safe, parentId).forEach { folder ->
                if (!visited.add(folder.id)) return@forEach
                out.add(folder to depth)
                walk(folder.id, depth + 1)
            }
        }
        walk(null, 0)
        return out
    }
}

/**
 * Single shared reusable Bookmark Folder Tree composable used on both the Home StartPage
 * and the Bookmarks Bottom Sheet.
 *
 * Guarantees:
 * - Required root folders Local and Private are always displayed (even when empty).
 * - Full expand/collapse hierarchy with no arbitrary item cap.
 * - Cross-folder search with auto-expanding matching folders.
 * - Long title/URL safe ellipsis.
 * - Purple Material 3 styling consistent with TrueSeekr GeckoBrowser.
 */
@Composable
fun BookmarkFolderTree(
    folders: List<BookmarkFolderEntity>,
    bookmarks: List<BookmarkEntity>,
    onOpenInCurrentTab: (String) -> Unit,
    onOpenInNewTab: ((String) -> Unit)? = null,
    onMoveBookmark: ((BookmarkEntity) -> Unit)? = null,
    onDeleteBookmark: ((Long) -> Unit)? = null,
    onCreateFolder: ((name: String, parentFolderId: String?) -> Unit)? = null,
    onRenameFolder: ((folderId: String, newName: String) -> Unit)? = null,
    onDeleteFolder: ((folderId: String) -> Unit)? = null,
    showSearchBar: Boolean = true,
    showFolderManagement: Boolean = false,
    initiallyExpandedIds: Set<String> = setOf(BookmarkFolderEntity.SYSTEM_LOCAL_ID),
    modifier: Modifier = Modifier,
) {
    val safeFolders = remember(folders) { BookmarkTreeHelper.ensureRootFolders(folders) }
    var searchQuery by remember { mutableStateOf("") }
    val filteredBookmarks = remember(bookmarks, searchQuery) {
        BookmarkTreeHelper.filterBookmarks(bookmarks, searchQuery)
    }
    val groupedBookmarks = remember(safeFolders, filteredBookmarks) {
        BookmarkTreeHelper.bookmarksByFolder(safeFolders, filteredBookmarks)
    }
    val isSearching = searchQuery.trim().isNotEmpty()

    val expandedMap = remember {
        mutableStateMapOf<String, Boolean>().apply {
            initiallyExpandedIds.forEach { this[it] = true }
        }
    }

    var createDialogParentId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<BookmarkFolderEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<BookmarkFolderEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bookmark_folder_tree"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showSearchBar || (showFolderManagement && onCreateFolder != null)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showSearchBar) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.bookmarks_search_hint)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_clear_address),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(TsRadius.button),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bookmark_search_input"),
                    )
                }
                if (showFolderManagement && onCreateFolder != null) {
                    Surface(
                        shape = RoundedCornerShape(TsRadius.button),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(TsRadius.button))
                            .clickable {
                                createDialogParentId = BookmarkFolderEntity.SYSTEM_LOCAL_ID
                                showCreateDialog = true
                            }
                            .testTag("bookmark_new_folder_button"),
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CreateNewFolder,
                                contentDescription = stringResource(R.string.bookmark_folder_new),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }

        if (isSearching && filteredBookmarks.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(TsRadius.button),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bookmark_search_empty"),
            ) {
                Text(
                    text = stringResource(R.string.bookmark_folder_search_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            val rootFolders = remember(safeFolders) {
                BookmarkTreeHelper.childFoldersOf(safeFolders, null)
            }
            rootFolders.forEach { root ->
                BookmarkFolderBranch(
                    folder = root,
                    depth = 0,
                    allFolders = safeFolders,
                    groupedBookmarks = groupedBookmarks,
                    isSearching = isSearching,
                    expandedMap = expandedMap,
                    showFolderManagement = showFolderManagement,
                    onToggleExpand = { folderId ->
                        val cur = expandedMap[folderId] ?: false
                        expandedMap[folderId] = !cur
                    },
                    onOpenInCurrentTab = onOpenInCurrentTab,
                    onOpenInNewTab = onOpenInNewTab,
                    onMoveBookmark = onMoveBookmark,
                    onDeleteBookmark = onDeleteBookmark,
                    onRequestCreateSubfolder = if (onCreateFolder != null) {
                        { parentId ->
                            createDialogParentId = parentId
                            showCreateDialog = true
                        }
                    } else {
                        null
                    },
                    onRequestRenameFolder = if (onRenameFolder != null) {
                        { folder -> renameTarget = folder }
                    } else {
                        null
                    },
                    onRequestDeleteFolder = if (onDeleteFolder != null) {
                        { folder -> deleteTarget = folder }
                    } else {
                        null
                    },
                )
            }
        }
    }

    if (showCreateDialog && onCreateFolder != null) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(R.string.bookmark_folder_new)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.bookmark_folder_name_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bookmark_create_folder_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateFolder(trimmed, createDialogParentId)
                            showCreateDialog = false
                        }
                    },
                    enabled = newName.trim().isNotEmpty(),
                    modifier = Modifier.testTag("bookmark_create_folder_confirm"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    renameTarget?.let { target ->
        if (onRenameFolder != null && !target.isSystem) {
            var editedName by remember(target.id) { mutableStateOf(target.name) }
            AlertDialog(
                onDismissRequest = { renameTarget = null },
                title = { Text(stringResource(R.string.bookmark_folder_rename)) },
                text = {
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        label = { Text(stringResource(R.string.bookmark_folder_name_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bookmark_rename_folder_input"),
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val trimmed = editedName.trim()
                            if (trimmed.isNotEmpty()) {
                                onRenameFolder(target.id, trimmed)
                                renameTarget = null
                            }
                        },
                        enabled = editedName.trim().isNotEmpty(),
                        modifier = Modifier.testTag("bookmark_rename_folder_confirm"),
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { renameTarget = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }
    }

    deleteTarget?.let { target ->
        if (onDeleteFolder != null && !target.isSystem) {
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                title = { Text(stringResource(R.string.bookmark_folder_delete_confirm_title)) },
                text = {
                    Text(stringResource(R.string.bookmark_folder_delete_confirm_msg, target.name))
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteFolder(target.id)
                            deleteTarget = null
                        },
                        modifier = Modifier.testTag("bookmark_delete_folder_confirm"),
                    ) {
                        Text(stringResource(R.string.bookmark_folder_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteTarget = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }
    }
}

@Composable
private fun BookmarkFolderBranch(
    folder: BookmarkFolderEntity,
    depth: Int,
    allFolders: List<BookmarkFolderEntity>,
    groupedBookmarks: Map<String, List<BookmarkEntity>>,
    isSearching: Boolean,
    expandedMap: Map<String, Boolean>,
    showFolderManagement: Boolean,
    onToggleExpand: (String) -> Unit,
    onOpenInCurrentTab: (String) -> Unit,
    onOpenInNewTab: ((String) -> Unit)?,
    onMoveBookmark: ((BookmarkEntity) -> Unit)?,
    onDeleteBookmark: ((Long) -> Unit)?,
    onRequestCreateSubfolder: ((String) -> Unit)?,
    onRequestRenameFolder: ((BookmarkFolderEntity) -> Unit)?,
    onRequestDeleteFolder: ((BookmarkFolderEntity) -> Unit)?,
) {
    val childFolders = remember(allFolders, folder.id) {
        BookmarkTreeHelper.childFoldersOf(allFolders, folder.id)
    }
    val directBookmarks = groupedBookmarks[folder.id].orEmpty()
    val subtreeCount = remember(allFolders, groupedBookmarks, folder.id) {
        BookmarkTreeHelper.totalBookmarksInSubtree(folder.id, allFolders, groupedBookmarks)
    }
    if (isSearching && subtreeCount == 0) return

    val isExpanded = if (isSearching) {
        subtreeCount > 0
    } else {
        expandedMap[folder.id] ?: false
    }
    val indentPadding = (depth * 16).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentPadding),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(TsRadius.button),
            color = if (depth == 0) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (isExpanded) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(TsRadius.button))
                .clickable { onToggleExpand(folder.id) }
                .testTag("bookmark_folder_row_${folder.id}"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (isExpanded) {
                        Icons.Rounded.KeyboardArrowDown
                    } else {
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight
                    },
                    contentDescription = if (isExpanded) "Collapse ${folder.name}" else "Expand ${folder.name}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = if (folder.id == BookmarkFolderEntity.SYSTEM_PRIVATE_ID) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (folder.isSystem) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.bookmark_folder_system_badge),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Surface(
                    shape = RoundedCornerShape(TsRadius.pill),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = subtreeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                if (showFolderManagement && !folder.isSystem) {
                    if (onRequestRenameFolder != null) {
                        IconButton(
                            onClick = { onRequestRenameFolder(folder) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("bookmark_folder_rename_${folder.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.bookmark_folder_rename),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (onRequestDeleteFolder != null) {
                        IconButton(
                            onClick = { onRequestDeleteFolder(folder) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("bookmark_folder_delete_${folder.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.bookmark_folder_delete),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else if (showFolderManagement && onRequestCreateSubfolder != null) {
                    IconButton(
                        onClick = { onRequestCreateSubfolder(folder.id) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("bookmark_folder_add_sub_${folder.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = stringResource(R.string.bookmark_folder_new),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                childFolders.forEach { child ->
                    BookmarkFolderBranch(
                        folder = child,
                        depth = depth + 1,
                        allFolders = allFolders,
                        groupedBookmarks = groupedBookmarks,
                        isSearching = isSearching,
                        expandedMap = expandedMap,
                        showFolderManagement = showFolderManagement,
                        onToggleExpand = onToggleExpand,
                        onOpenInCurrentTab = onOpenInCurrentTab,
                        onOpenInNewTab = onOpenInNewTab,
                        onMoveBookmark = onMoveBookmark,
                        onDeleteBookmark = onDeleteBookmark,
                        onRequestCreateSubfolder = onRequestCreateSubfolder,
                        onRequestRenameFolder = onRequestRenameFolder,
                        onRequestDeleteFolder = onRequestDeleteFolder,
                    )
                }

                if (directBookmarks.isEmpty() && childFolders.isEmpty() && !isSearching) {
                    Surface(
                        shape = RoundedCornerShape(TsRadius.chip),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp)
                            .testTag("bookmark_folder_empty_${folder.id}"),
                    ) {
                        Text(
                            text = stringResource(R.string.bookmark_folder_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                } else {
                    directBookmarks.forEach { bookmark ->
                        BookmarkTreeItemRow(
                            bookmark = bookmark,
                            onOpenInCurrentTab = onOpenInCurrentTab,
                            onOpenInNewTab = onOpenInNewTab,
                            onMoveBookmark = onMoveBookmark,
                            onDeleteBookmark = onDeleteBookmark,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkTreeItemRow(
    bookmark: BookmarkEntity,
    onOpenInCurrentTab: (String) -> Unit,
    onOpenInNewTab: ((String) -> Unit)?,
    onMoveBookmark: ((BookmarkEntity) -> Unit)?,
    onDeleteBookmark: ((Long) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(TsRadius.chip),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TsRadius.chip))
            .clickable { onOpenInCurrentTab(bookmark.url) }
            .testTag("bookmark_item_${bookmark.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Bookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bookmark.title.ifBlank { UrlUtils.displayHostOrUrl(bookmark.url) },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = bookmark.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onMoveBookmark != null) {
                IconButton(
                    onClick = { onMoveBookmark(bookmark) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("bookmark_move_${bookmark.id}"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
                        contentDescription = stringResource(R.string.bookmark_folder_move_bookmark),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (onOpenInNewTab != null) {
                IconButton(
                    onClick = { onOpenInNewTab(bookmark.url) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("bookmark_open_new_tab_${bookmark.id}"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = stringResource(R.string.cd_open_in_new_tab),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (onDeleteBookmark != null) {
                IconButton(
                    onClick = { onDeleteBookmark(bookmark.id) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("bookmark_delete_${bookmark.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_bookmark),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun BookmarkFolderPickerDialog(
    folders: List<BookmarkFolderEntity>,
    currentFolderId: String,
    bookmarkTitle: String? = null,
    onSelectFolder: (String) -> Unit,
    onCreateFolder: ((String, String?) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val ordered = remember(folders) { BookmarkTreeHelper.flattenFolderOrder(folders) }
    var newFolderName by remember { mutableStateOf("") }
    var showNewFolderRow by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.bookmark_folder_picker_title))
                if (!bookmarkTitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = bookmarkTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ordered.forEach { (folder, depth) ->
                    val isCurrent = folder.id == currentFolderId
                    Surface(
                        shape = RoundedCornerShape(TsRadius.chip),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (depth * 14).dp)
                            .clip(RoundedCornerShape(TsRadius.chip))
                            .clickable {
                                onSelectFolder(folder.id)
                                onDismiss()
                            }
                            .testTag("bookmark_picker_folder_${folder.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = if (folder.id == BookmarkFolderEntity.SYSTEM_PRIVATE_ID) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = folder.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isCurrent) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                if (onCreateFolder != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    if (showNewFolderRow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = newFolderName,
                                onValueChange = { newFolderName = it },
                                placeholder = { Text(stringResource(R.string.bookmark_folder_name_hint)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    val clean = newFolderName.trim()
                                    if (clean.isNotEmpty()) {
                                        onCreateFolder(clean, BookmarkFolderEntity.SYSTEM_LOCAL_ID)
                                        newFolderName = ""
                                        showNewFolderRow = false
                                    }
                                },
                                enabled = newFolderName.trim().isNotEmpty(),
                            ) {
                                Text(stringResource(R.string.action_save))
                            }
                        }
                    } else {
                        TextButton(
                            onClick = { showNewFolderRow = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CreateNewFolder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.bookmark_folder_new))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
