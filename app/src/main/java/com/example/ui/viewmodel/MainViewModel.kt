package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.engine.SharePrintHelper
import com.example.data.local.AppPreferences
import com.example.data.local.FolderEntity
import com.example.data.local.LocalDocumentEntity
import com.example.data.local.PreferencesManager
import com.example.data.model.AppConfig
import com.example.data.model.DocCategory
import com.example.data.model.SortOrder
import com.example.data.model.UiState
import com.example.data.model.UserDocumentMeta
import com.example.data.model.UserProfile
import com.example.data.repository.DriveAuthResult
import com.example.data.repository.DriveFileItem
import com.example.data.repository.FirebaseUserRepository
import com.example.data.repository.GoogleDriveRepository
import com.example.data.repository.LocalDocumentRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(
    val userId: String,
    val userRepo: FirebaseUserRepository,
    val localRepo: LocalDocumentRepository,
    val driveRepo: GoogleDriveRepository,
    val prefsManager: PreferencesManager
) : ViewModel() {

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val message = _message.asSharedFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = userRepo.observeProfile(userId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w("MainVM", "Profile stream error", root)
            emit(UiState.Error(root.message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val appConfig: StateFlow<AppConfig?> = userRepo.observeAppConfig()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val preferences: StateFlow<AppPreferences> = prefsManager.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppPreferences())

    val allDocuments: StateFlow<List<LocalDocumentEntity>> = localRepo.observeDocuments(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recentDocuments: StateFlow<List<LocalDocumentEntity>> = localRepo.observeRecent(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val folders: StateFlow<List<FolderEntity>> = localRepo.observeFolders(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Filtering & search state for Files tab
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("ALL")
    val selectedCategory = _selectedCategory.asStateFlow()

    private val _selectedFolder = MutableStateFlow("ALL")
    val selectedFolder = _selectedFolder.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.DATE_DESC)
    val sortOrder = _sortOrder.asStateFlow()

    val filteredDocuments: StateFlow<List<LocalDocumentEntity>> = combine(
        allDocuments, _searchQuery, _selectedCategory, _selectedFolder, _sortOrder
    ) { docs, query, cat, folder, sort ->
        docs.filter { doc ->
            val matchQ = query.isBlank() ||
                doc.title.contains(query, ignoreCase = true) ||
                doc.ocrText.contains(query, ignoreCase = true) ||
                doc.extension.contains(query, ignoreCase = true)
            val matchCat = when (cat) {
                "ALL" -> true
                "RECENT" -> true
                "STARRED" -> doc.starred
                "DOWNLOADS" -> doc.isDownload
                else -> doc.category == cat
            }
            val matchFolder = folder == "ALL" || doc.folderName == folder
            matchQ && matchCat && matchFolder
        }.let { list ->
            when {
                cat == "RECENT" -> list.sortedByDescending { it.lastOpenedAt }
                sort == SortOrder.DATE_DESC -> list.sortedByDescending { it.updatedAt }
                sort == SortOrder.DATE_ASC -> list.sortedBy { it.updatedAt }
                sort == SortOrder.NAME_ASC -> list.sortedBy { it.title.lowercase() }
                sort == SortOrder.SIZE_DESC -> list.sortedByDescending { it.sizeBytes }
                else -> list
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Drive State
    private val _driveToken = MutableStateFlow<String?>(null)
    val driveToken = _driveToken.asStateFlow()

    private val _driveFiles = MutableStateFlow<List<DriveFileItem>>(emptyList())
    val driveFiles = _driveFiles.asStateFlow()

    private val _driveFolderId = MutableStateFlow<String?>(null)
    val driveFolderId = _driveFolderId.asStateFlow()

    private val _driveBusy = MutableStateFlow(false)
    val driveBusy = _driveBusy.asStateFlow()

    private val _driveProgress = MutableStateFlow(0f)
    val driveProgress = _driveProgress.asStateFlow()

    private val _driveError = MutableStateFlow<String?>(null)
    val driveError = _driveError.asStateFlow()

    init {
        viewModelScope.launch {
            userRepo.ensureUserProfile().onSuccess { profile ->
                prefsManager.setLanguage(profile.language)
                prefsManager.setThemeMode(profile.themeMode)
                prefsManager.setDefaultSaveLocation(profile.defaultSaveLocation)
                prefsManager.setScannerQuality(profile.scannerQuality)
                prefsManager.setPdfCompression(profile.pdfCompression)
            }.onFailure {
                _message.tryEmit(it.localizedMessage ?: "Profile sync issue")
            }
        }
    }

    fun emitMessage(text: String) {
        _message.tryEmit(text)
    }

    fun setSearchQuery(q: String) { _searchQuery.value = q }
    fun setSelectedCategory(cat: String) { _selectedCategory.value = cat }
    fun setSelectedFolder(folder: String) { _selectedFolder.value = folder }
    fun setSortOrder(order: SortOrder) { _sortOrder.value = order }

    fun importFile(uri: Uri) {
        viewModelScope.launch {
            localRepo.importFromUri(userId, uri).onSuccess { doc ->
                syncCreatedDoc(doc, isScan = false)
                _message.tryEmit("Imported ${doc.title}")
            }.onFailure {
                _message.tryEmit(it.localizedMessage ?: "Import failed")
            }
        }
    }

    suspend fun registerAndSyncFile(
        file: File,
        title: String,
        category: DocCategory,
        pageCount: Int = 1,
        ocrText: String = "",
        isScan: Boolean = false
    ): LocalDocumentEntity {
        val doc = localRepo.registerFile(
            uid = userId,
            file = file,
            title = title,
            category = category,
            pageCount = pageCount,
            ocrText = ocrText
        )
        syncCreatedDoc(doc, isScan)
        return doc
    }

    private fun syncCreatedDoc(doc: LocalDocumentEntity, isScan: Boolean) {
        viewModelScope.launch {
            userRepo.syncDocumentMeta(
                userId,
                UserDocumentMeta(
                    userId = userId,
                    title = doc.title,
                    category = doc.category,
                    extension = doc.extension,
                    sizeBytes = doc.sizeBytes,
                    pageCount = doc.pageCount.toLong(),
                    folderName = doc.folderName,
                    starred = doc.starred,
                    storageLocation = "local"
                )
            )
            userRepo.bumpUsageCounters(
                uid = userId,
                deltaBytes = doc.sizeBytes,
                deltaDocs = 1L,
                deltaScans = if (isScan) 1L else 0L
            )
            userRepo.logActivity(
                action = if (isScan) "SCAN_SAVED" else "DOC_CREATED",
                details = "${doc.title}.${doc.extension} (${doc.pageCount}p)"
            )
        }
    }

    fun renameDocument(doc: LocalDocumentEntity, newTitle: String) {
        viewModelScope.launch {
            localRepo.renameDocument(userId, doc.id, newTitle)
            _message.tryEmit("Renamed to $newTitle")
        }
    }

    fun deleteDocument(doc: LocalDocumentEntity) {
        viewModelScope.launch {
            localRepo.deleteDocument(userId, doc)
            userRepo.bumpUsageCounters(userId, deltaBytes = -doc.sizeBytes, deltaDocs = -1L, deltaScans = 0L)
            doc.firestoreDocId?.let { userRepo.deleteDocumentMeta(userId, it) }
            _message.tryEmit("Deleted ${doc.title}")
        }
    }

    fun copyDocument(doc: LocalDocumentEntity) {
        viewModelScope.launch {
            localRepo.copyDocument(userId, doc)?.let {
                syncCreatedDoc(it, isScan = false)
                _message.tryEmit("Created copy of ${doc.title}")
            }
        }
    }

    fun toggleStar(doc: LocalDocumentEntity) {
        viewModelScope.launch { localRepo.toggleStar(userId, doc) }
    }

    fun moveDocument(doc: LocalDocumentEntity, folder: String) {
        viewModelScope.launch {
            localRepo.moveDocument(userId, doc.id, folder)
            _message.tryEmit("Moved to $folder")
        }
    }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            localRepo.createFolder(userId, name)
            _message.tryEmit("Created folder $name")
        }
    }

    fun markOpened(docId: Long) {
        viewModelScope.launch { localRepo.markOpened(userId, docId) }
    }

    fun saveOcrResult(docId: Long, text: String) {
        viewModelScope.launch {
            localRepo.updateOcrText(userId, docId, text)
            userRepo.logActivity("OCR_COMPLETED", "Doc #$docId (${text.length} chars)")
            _message.tryEmit("OCR text saved & searchable")
        }
    }

    // --- PREFERENCES ---
    fun updateLanguage(lang: String) {
        viewModelScope.launch {
            prefsManager.setLanguage(lang)
            userRepo.updatePreferences(userId, language = lang)
        }
    }

    fun updateTheme(mode: String) {
        viewModelScope.launch {
            prefsManager.setThemeMode(mode)
            userRepo.updatePreferences(userId, themeMode = mode)
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            userRepo.updatePreferences(userId, displayName = name).onSuccess {
                _message.tryEmit("Profile updated")
            }.onFailure {
                _message.tryEmit(it.localizedMessage ?: "Update failed")
            }
        }
    }

    fun updateDefaults(
        saveLocation: String? = null,
        scannerQuality: String? = null,
        pdfCompression: String? = null
    ) {
        viewModelScope.launch {
            saveLocation?.let { prefsManager.setDefaultSaveLocation(it) }
            scannerQuality?.let { prefsManager.setScannerQuality(it) }
            pdfCompression?.let { prefsManager.setPdfCompression(it) }
            userRepo.updatePreferences(
                userId,
                defaultSaveLocation = saveLocation,
                scannerQuality = scannerQuality,
                pdfCompression = pdfCompression
            )
        }
    }

    // --- GOOGLE DRIVE ---
    fun requestDriveAuth(onNeedsConsent: (android.app.PendingIntent) -> Unit) {
        viewModelScope.launch {
            _driveBusy.value = true
            _driveError.value = null
            when (val res = driveRepo.authorizeDrive()) {
                is DriveAuthResult.Authorized -> {
                    _driveToken.value = res.accessToken
                    refreshDriveFiles()
                }
                is DriveAuthResult.NeedsConsent -> {
                    _driveBusy.value = false
                    onNeedsConsent(res.pendingIntent)
                }
                is DriveAuthResult.Failed -> {
                    _driveBusy.value = false
                    _driveError.value = res.message
                }
            }
        }
    }

    fun onDriveConsentResult() {
        viewModelScope.launch {
            _driveBusy.value = true
            when (val res = driveRepo.authorizeDrive()) {
                is DriveAuthResult.Authorized -> {
                    _driveToken.value = res.accessToken
                    refreshDriveFiles()
                }
                is DriveAuthResult.Failed -> {
                    _driveBusy.value = false
                    _driveError.value = res.message
                }
                is DriveAuthResult.NeedsConsent -> {
                    _driveBusy.value = false
                    _driveError.value = "Consent cancelled"
                }
            }
        }
    }

    fun refreshDriveFiles(folderId: String? = _driveFolderId.value) {
        val token = _driveToken.value ?: return
        viewModelScope.launch {
            _driveBusy.value = true
            _driveError.value = null
            _driveFolderId.value = folderId
            driveRepo.listFiles(token, folderId).onSuccess {
                _driveFiles.value = it
            }.onFailure {
                _driveError.value = it.localizedMessage ?: "Failed to list Drive files"
            }
            _driveBusy.value = false
        }
    }

    fun createDriveFolder(name: String) {
        val token = _driveToken.value ?: return
        viewModelScope.launch {
            _driveBusy.value = true
            driveRepo.createFolder(token, name, _driveFolderId.value).onSuccess {
                refreshDriveFiles()
                _message.tryEmit("Drive folder created")
            }.onFailure {
                _driveError.value = it.localizedMessage
            }
            _driveBusy.value = false
        }
    }

    fun uploadToDrive(doc: LocalDocumentEntity) {
        val token = _driveToken.value ?: run {
            _message.tryEmit("Connect Google Drive first")
            return
        }
        viewModelScope.launch {
            _driveBusy.value = true
            _driveProgress.value = 0.05f
            val file = File(doc.filePath)
            driveRepo.uploadFile(
                token = token,
                file = file,
                mimeType = SharePrintHelper.mimeForExtension(doc.extension),
                parentId = _driveFolderId.value,
                onProgress = { _driveProgress.value = it }
            ).onSuccess {
                refreshDriveFiles()
                userRepo.logActivity("DRIVE_UPLOAD", "Uploaded ${doc.title}.${doc.extension}")
                _message.tryEmit("Uploaded ${doc.title} to Drive")
            }.onFailure {
                _driveError.value = it.localizedMessage ?: "Upload failed"
                _message.tryEmit("Upload failed")
            }
            _driveProgress.value = 0f
            _driveBusy.value = false
        }
    }

    fun downloadDriveFile(item: DriveFileItem) {
        val token = _driveToken.value ?: return
        viewModelScope.launch {
            _driveBusy.value = true
            val dest = File(localRepo.docsDir, item.name)
            driveRepo.downloadFile(token, item.id, dest).onSuccess { f ->
                registerAndSyncFile(
                    file = f,
                    title = f.nameWithoutExtension,
                    category = DocCategory.fromExtension(f.extension),
                    pageCount = 1
                )
                _message.tryEmit("Downloaded ${item.name}")
            }.onFailure {
                _driveError.value = it.localizedMessage ?: "Download failed"
            }
            _driveBusy.value = false
        }
    }

    fun renameDriveFile(item: DriveFileItem, newName: String) {
        val token = _driveToken.value ?: return
        viewModelScope.launch {
            driveRepo.renameFile(token, item.id, newName).onSuccess {
                refreshDriveFiles()
                _message.tryEmit("Renamed in Drive")
            }.onFailure { _driveError.value = it.localizedMessage }
        }
    }

    fun deleteDriveFile(item: DriveFileItem) {
        val token = _driveToken.value ?: return
        viewModelScope.launch {
            driveRepo.deleteFile(token, item.id).onSuccess {
                refreshDriveFiles()
                _message.tryEmit("Deleted from Drive")
            }.onFailure { _driveError.value = it.localizedMessage }
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            userRepo.deleteCurrentUserAccount().onSuccess {
                onDeleted()
            }.onFailure {
                _message.tryEmit(it.localizedMessage ?: "Owner account cannot be deleted")
            }
        }
    }
}
