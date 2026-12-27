package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.AppConfig
import com.example.data.model.UserProfile
import com.example.data.model.formatFileSize
import com.example.data.repository.DriveFileItem
import com.example.ui.components.TextInputDialog
import com.example.ui.i18n.S
import com.example.ui.theme.ExcelGreen
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.PdfRed
import com.example.ui.theme.PptOrange
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WordBlue

@Composable
fun DriveScreen(
    profile: UserProfile?,
    appConfig: AppConfig?,
    driveToken: String?,
    driveFiles: List<DriveFileItem>,
    driveBusy: Boolean,
    driveProgress: Float,
    driveError: String?,
    localDocs: List<LocalDocumentEntity>,
    onConnectDrive: (onNeedsConsent: (android.app.PendingIntent) -> Unit) -> Unit,
    onConsentComplete: () -> Unit,
    onRefresh: (String?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onUploadDoc: (LocalDocumentEntity) -> Unit,
    onDownloadFile: (DriveFileItem) -> Unit,
    onRenameFile: (DriveFileItem, String) -> Unit,
    onDeleteFile: (DriveFileItem) -> Unit
) {
    val s = S()
    val folderStack = remember { mutableStateListOf<Pair<String?, String>>(null to "My Drive") }
    var showCreateFolder by remember { mutableStateOf(false) }
    var showUploadPicker by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DriveFileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<DriveFileItem?>(null) }

    val driveEnabled = (appConfig?.driveEnabled ?: true) && (profile?.canUseDrive ?: true)

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onConsentComplete()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(NavyDeep, RoyalBlue)))
                        .padding(18.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (driveToken != null) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
                                    contentDescription = "Google Drive",
                                    tint = if (driveToken != null) SkyAccent else Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (driveToken != null) s.driveConnected else "Google Drive Cloud",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = profile?.email?.ifBlank { "Personal Drive workspace" }
                                        ?: "Personal Drive workspace",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        if (!driveEnabled) {
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.CloudOff, contentDescription = null, tint = Color(0xFFFCD34D))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Google Drive access is disabled by administrator policy.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                }
                            }
                        } else if (driveToken == null) {
                            Button(
                                onClick = { onConnectDrive { pending ->
                                    consentLauncher.launch(IntentSenderRequest.Builder(pending).build())
                                } },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("drive_connect_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(s.driveConnect)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { showUploadPicker = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("drive_upload_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.uploadToDrive, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { showCreateFolder = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("drive_new_folder_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.createFolder, color = Color.White, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Info note on local vs Drive storage
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Uses your private Google Drive (drive.file scope). Enable Google Drive API and OAuth consent screen in Google Cloud Console if authorization prompts fail.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (driveBusy) {
            item {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (driveProgress > 0f) {
                        LinearProgressIndicator(
                            progress = { driveProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "Uploading… ${(driveProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Syncing with Google Drive…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (driveError != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = driveError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (driveToken == null) {
                                    onConnectDrive { pending ->
                                        consentLauncher.launch(IntentSenderRequest.Builder(pending).build())
                                    }
                                } else {
                                    onRefresh(folderStack.lastOrNull()?.first)
                                }
                            }
                        ) {
                            Text(s.retry)
                        }
                    }
                }
            }
        }

        if (driveToken != null && driveEnabled) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (folderStack.size > 1) {
                        IconButton(
                            onClick = {
                                folderStack.removeAt(folderStack.lastIndex)
                                onRefresh(folderStack.lastOrNull()?.first)
                            },
                            modifier = Modifier.testTag("drive_folder_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Parent folder")
                        }
                    }
                    Text(
                        text = folderStack.joinToString(" / ") { it.second },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onRefresh(folderStack.lastOrNull()?.first) },
                        modifier = Modifier.testTag("drive_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh Drive")
                    }
                }
            }

            if (driveFiles.isEmpty() && !driveBusy) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Filled.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("No Drive files in this folder yet", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Upload a scanned PDF or Office document to back it up.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(driveFiles, key = { it.id }) { item ->
                    DriveFileRowCard(
                        item = item,
                        onOpen = {
                            if (item.isFolder) {
                                folderStack.add(item.id to item.name)
                                onRefresh(item.id)
                            } else {
                                onDownloadFile(item)
                            }
                        },
                        onDownload = { onDownloadFile(item) },
                        onRename = { renameTarget = item },
                        onDelete = { deleteTarget = item }
                    )
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showCreateFolder) {
        TextInputDialog(
            title = s.createFolder,
            label = "Folder name",
            confirmLabel = "Create",
            onDismiss = { showCreateFolder = false },
            onConfirm = { name -> onCreateFolder(name) }
        )
    }

    if (showUploadPicker) {
        AlertDialog(
            onDismissRequest = { showUploadPicker = false },
            title = { Text("Select Local Document") },
            text = {
                if (localDocs.isEmpty()) {
                    Text("No local documents found yet. Scan or create a file first.")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(localDocs, key = { it.id }) { doc ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showUploadPicker = false
                                        onUploadDoc(doc)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(doc.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "${doc.extension.uppercase()} • ${formatFileSize(doc.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUploadPicker = false }) { Text("Close") } }
        )
    }

    renameTarget?.let { item ->
        TextInputDialog(
            title = s.rename,
            label = "New name",
            initialValue = item.name,
            confirmLabel = s.save,
            onDismiss = { renameTarget = null },
            onConfirm = { newName -> onRenameFile(item, newName) }
        )
    }

    deleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete from Google Drive?") },
            text = { Text("Are you sure you want to permanently remove \"${item.name}\" from Google Drive?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFile(item)
                        deleteTarget = null
                    }
                ) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(s.cancel) } }
        )
    }
}

@Composable
private fun DriveFileRowCard(
    item: DriveFileItem,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val (icon, tint) = when {
        item.isFolder -> Icons.Filled.Folder to RoyalBlue
        item.mimeType.contains("pdf") -> Icons.Filled.PictureAsPdf to PdfRed
        item.mimeType.contains("word") || item.name.endsWith(".docx", true) -> Icons.Filled.Description to WordBlue
        item.mimeType.contains("sheet") || item.name.endsWith(".xlsx", true) || item.name.endsWith(".csv", true) -> Icons.Filled.TableChart to ExcelGreen
        item.mimeType.contains("presentation") || item.name.endsWith(".pptx", true) -> Icons.Filled.Slideshow to PptOrange
        else -> Icons.Filled.Description to SuccessGreen
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (item.isFolder) "Folder" else formatFileSize(item.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Drive file options")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (!item.isFolder) {
                        DropdownMenuItem(
                            text = { Text("Download to device") },
                            leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                            onClick = { menuExpanded = false; onDownload() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                        onClick = { menuExpanded = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}
