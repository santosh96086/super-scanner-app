package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.engine.SharePrintHelper
import com.example.data.local.FolderEntity
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.SortOrder
import com.example.ui.components.DocumentRowCard
import com.example.ui.components.EmptyDocumentsState
import com.example.ui.components.TextInputDialog
import com.example.ui.i18n.S
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(
    docs: List<LocalDocumentEntity>,
    folders: List<FolderEntity>,
    searchQuery: String,
    selectedCategory: String,
    selectedFolder: String,
    sortOrder: SortOrder,
    onSearchChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onFolderChange: (String) -> Unit,
    onSortChange: (SortOrder) -> Unit,
    onImportFile: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onOpenDoc: (LocalDocumentEntity) -> Unit,
    onToggleStar: (LocalDocumentEntity) -> Unit,
    onDocMenu: (LocalDocumentEntity) -> Unit,
    onBatchDelete: (List<LocalDocumentEntity>) -> Unit
) {
    val s = S()
    val context = LocalContext.current
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<Long>() }
    val multiSelect = selectedIds.isNotEmpty()

    val categories = listOf(
        "ALL" to s.allDocs,
        "PDF" to s.pdfFiles,
        "WORD" to s.wordFiles,
        "EXCEL" to s.excelFiles,
        "PPT" to s.pptFiles,
        "SCAN" to s.scannedDocs,
        "IMAGE" to s.images,
        "RECENT" to s.recent,
        "STARRED" to s.starred,
        "DOWNLOADS" to s.downloads
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Header or Multi-Select Contextual Bar
        if (multiSelect) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedIds.clear() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val first = docs.firstOrNull { it.id in selectedIds }
                        if (first != null) SharePrintHelper.shareFile(context, File(first.filePath))
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share selected")
                    }
                    IconButton(onClick = { showBatchDeleteConfirm = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.files,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showNewFolder = true }, modifier = Modifier.testTag("files_new_folder")) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = s.newFolder)
                }
                IconButton(onClick = onImportFile, modifier = Modifier.testTag("files_import_button")) {
                    Icon(Icons.Filled.UploadFile, contentDescription = s.importFile)
                }
                IconButton(onClick = { showSortMenu = true }, modifier = Modifier.testTag("files_sort_button")) {
                    Icon(Icons.Filled.Sort, contentDescription = "Sort")
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(if (order == sortOrder) "• ${order.label}" else order.label) },
                                onClick = { onSortChange(order); showSortMenu = false }
                            )
                        }
                    }
                }
            }
        }

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(s.searchHint) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("files_search_input")
        )

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { (key, label) ->
                FilterChip(
                    selected = selectedCategory == key,
                    onClick = { onCategoryChange(key) },
                    label = { Text(label) }
                )
            }
        }

        // Folder Filter Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedFolder == "ALL",
                onClick = { onFolderChange("ALL") },
                label = { Text("All Folders") }
            )
            FilterChip(
                selected = selectedFolder == "Root",
                onClick = { onFolderChange("Root") },
                leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Root") }
            )
            folders.forEach { folder ->
                FilterChip(
                    selected = selectedFolder == folder.name,
                    onClick = { onFolderChange(folder.name) },
                    leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(folder.name) }
                )
            }
        }

        // Document List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (docs.isEmpty()) {
                item {
                    EmptyDocumentsState(
                        title = "No matching documents",
                        subtitle = "Import a PDF, Office file, or image, or change your active filter.",
                        actionLabel = s.importFile,
                        onAction = onImportFile
                    )
                }
            } else {
                items(docs, key = { it.id }) { doc ->
                    val isSel = doc.id in selectedIds
                    DocumentRowCard(
                        doc = doc,
                        selected = isSel,
                        onClick = {
                            if (multiSelect) {
                                if (isSel) selectedIds.remove(doc.id) else selectedIds.add(doc.id)
                            } else onOpenDoc(doc)
                        },
                        onToggleStar = { onToggleStar(doc) },
                        onMenuClick = { onDocMenu(doc) },
                        modifier = Modifier.combinedClickable(
                            onClick = {
                                if (multiSelect) {
                                    if (isSel) selectedIds.remove(doc.id) else selectedIds.add(doc.id)
                                } else onOpenDoc(doc)
                            },
                            onLongClick = {
                                if (isSel) selectedIds.remove(doc.id) else selectedIds.add(doc.id)
                            }
                        )
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showNewFolder) {
        TextInputDialog(
            title = s.newFolder,
            label = "Folder name",
            confirmLabel = "Create",
            onDismiss = { showNewFolder = false },
            onConfirm = { onCreateFolder(it) }
        )
    }

    if (showBatchDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text("Delete ${selectedIds.size} files?") },
            text = { Text("Selected files will be permanently removed from local storage.") },
            confirmButton = {
                TextButton(onClick = {
                    onBatchDelete(docs.filter { it.id in selectedIds })
                    selectedIds.clear()
                    showBatchDeleteConfirm = false
                }) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) { Text(s.cancel) }
            }
        )
    }
}
