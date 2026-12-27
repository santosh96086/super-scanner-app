package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.engine.SharePrintHelper
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.FolderEntity
import com.example.data.local.LocalDocumentEntity
import com.example.data.local.PreferencesManager
import com.example.data.model.DEVELOPER_EMAIL
import com.example.data.model.DocCategory
import com.example.data.model.UiState
import com.example.data.repository.FirebaseUserRepository
import com.example.data.repository.GoogleDriveRepository
import com.example.data.repository.LocalDocumentRepository
import com.example.data.repository.signOutUser
import com.example.ui.components.TextInputDialog
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.HindiStrings
import com.example.ui.i18n.LocalStrings
import com.example.ui.i18n.S
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ConverterScreen
import com.example.ui.screens.DriveScreen
import com.example.ui.screens.ExcelEditorScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PdfCompressorScreen
import com.example.ui.screens.PdfPageManagerScreen
import com.example.ui.screens.PdfViewerScreen
import com.example.ui.screens.PptEditorScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.WordEditorScreen
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SuperScannerTheme
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import java.io.File

private enum class MainTab(val testTag: String) {
    HOME("nav_home"),
    FILES("nav_files"),
    DRIVE("nav_drive"),
    SETTINGS("nav_settings")
}

private sealed interface AppRoute {
    data object Shell : AppRoute
    data object Scanner : AppRoute
    data class PdfViewer(val doc: LocalDocumentEntity) : AppRoute
    data class PageManager(val doc: LocalDocumentEntity?) : AppRoute
    data object Compressor : AppRoute
    data object Converter : AppRoute
    data class WordEditor(val doc: LocalDocumentEntity?) : AppRoute
    data class ExcelEditor(val doc: LocalDocumentEntity?) : AppRoute
    data class PptEditor(val doc: LocalDocumentEntity?) : AppRoute
    data object AdminDashboard : AppRoute
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefsManager = PreferencesManager(applicationContext)
        setContent {
            val prefs by prefsManager.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
            val strings = if (prefs.language == "hi") HindiStrings else EnglishStrings
            val scope = rememberCoroutineScope()

            SuperScannerTheme(themeMode = prefs.themeMode) {
                CompositionLocalProvider(LocalStrings provides strings) {
                    var showSplash by remember { mutableStateOf(true) }
                    var currentUid by remember { mutableStateOf(Firebase.auth.currentUser?.uid) }

                    DisposableEffect(Unit) {
                        val listener = FirebaseAuth.AuthStateListener { auth ->
                            currentUid = auth.currentUser?.uid
                        }
                        Firebase.auth.addAuthStateListener(listener)
                        onDispose { Firebase.auth.removeAuthStateListener(listener) }
                    }

                    when {
                        showSplash -> SplashScreen(onFinished = { showSplash = false })
                        currentUid == null -> AuthScreen(
                            language = prefs.language,
                            onToggleLanguage = {
                                scope.launch {
                                    prefsManager.setLanguage(if (prefs.language == "hi") "en" else "hi")
                                }
                            },
                            onAuthSuccess = {
                                currentUid = Firebase.auth.currentUser?.uid
                            }
                        )
                        else -> {
                            val uid = currentUid!!
                            key(uid) {
                                AuthenticatedSuperScannerApp(
                                    uid = uid,
                                    prefsManager = prefsManager,
                                    onSignedOut = { currentUid = null }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedSuperScannerApp(
    uid: String,
    prefsManager: PreferencesManager,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val db = remember(appContext) {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    val userRepo = remember(db) { FirebaseUserRepository(db) }
    val localRepo = remember(appContext) {
        LocalDocumentRepository(appContext, AppDatabase.getInstance(appContext))
    }
    val driveRepo = remember(appContext) { GoogleDriveRepository(appContext) }

    val mainVm: MainViewModel = viewModel(
        key = "main_$uid",
        factory = viewModelFactory {
            initializer { MainViewModel(uid, userRepo, localRepo, driveRepo, prefsManager) }
        }
    )
    val adminVm: AdminViewModel = viewModel(
        key = "admin_$uid",
        factory = viewModelFactory {
            initializer { AdminViewModel(userRepo) }
        }
    )

    val s = S()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(mainVm) {
        mainVm.message.collect { snackbarHostState.showSnackbar(it) }
    }

    val profileState by mainVm.profileState.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data
    val appConfig by mainVm.appConfig.collectAsStateWithLifecycle()
    val prefs by mainVm.preferences.collectAsStateWithLifecycle()
    val allDocs by mainVm.allDocuments.collectAsStateWithLifecycle()
    val recentDocs by mainVm.recentDocuments.collectAsStateWithLifecycle()
    val filteredDocs by mainVm.filteredDocuments.collectAsStateWithLifecycle()
    val folders by mainVm.folders.collectAsStateWithLifecycle()
    val searchQuery by mainVm.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by mainVm.selectedCategory.collectAsStateWithLifecycle()
    val selectedFolder by mainVm.selectedFolder.collectAsStateWithLifecycle()
    val sortOrder by mainVm.sortOrder.collectAsStateWithLifecycle()

    val driveToken by mainVm.driveToken.collectAsStateWithLifecycle()
    val driveFiles by mainVm.driveFiles.collectAsStateWithLifecycle()
    val driveBusy by mainVm.driveBusy.collectAsStateWithLifecycle()
    val driveProgress by mainVm.driveProgress.collectAsStateWithLifecycle()
    val driveError by mainVm.driveError.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(MainTab.HOME) }
    var currentRoute by remember { mutableStateOf<AppRoute>(AppRoute.Shell) }
    var menuTargetDoc by remember { mutableStateOf<LocalDocumentEntity?>(null) }
    var renameTargetDoc by remember { mutableStateOf<LocalDocumentEntity?>(null) }
    var moveTargetDoc by remember { mutableStateOf<LocalDocumentEntity?>(null) }
    var deleteTargetDoc by remember { mutableStateOf<LocalDocumentEntity?>(null) }

    val pdfDocs = remember(allDocs) {
        allDocs.filter { it.extension.equals("pdf", ignoreCase = true) }
    }

    val fileImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            mainVm.importFile(uri)
        }
    }

    fun openDocument(doc: LocalDocumentEntity) {
        mainVm.markOpened(doc.id)
        currentRoute = when (doc.extension.lowercase()) {
            "pdf" -> AppRoute.PdfViewer(doc)
            "doc", "docx", "txt" -> AppRoute.WordEditor(doc)
            "xls", "xlsx", "csv" -> AppRoute.ExcelEditor(doc)
            "ppt", "pptx" -> AppRoute.PptEditor(doc)
            else -> {
                SharePrintHelper.shareFile(context, File(doc.filePath))
                AppRoute.Shell
            }
        }
    }

    // Blocked account gate (never applies to Owner)
    if (profile != null && profile.blocked && !profile.isOwner) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Block, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            Text("Account Suspended", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                s.blockedBanner,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$DEVELOPER_EMAIL"))
                    runCatching { context.startActivity(intent) }
                }
            ) {
                Icon(Icons.Filled.Email, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Contact Support")
            }
            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = { signOutUser(credentialManager, scope, onSignedOut) }
            ) { Text(s.signOut) }
        }
        return
    }

    // Full-screen feature routes with Snackbar overlay
    Box(modifier = Modifier.fillMaxSize()) {
        when (val route = currentRoute) {
            AppRoute.Shell -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 700.dp

                    val navContent: @Composable () -> Unit = {
                        when (activeTab) {
                            MainTab.HOME -> HomeScreen(
                                profile = profile,
                                appConfig = appConfig,
                                recentDocs = recentDocs,
                                onScan = { currentRoute = AppRoute.Scanner },
                                onImport = { fileImporter.launch(arrayOf("*/*")) },
                                onOpenPdfStudio = {
                                    val firstPdf = pdfDocs.firstOrNull()
                                    if (firstPdf != null) currentRoute = AppRoute.PdfViewer(firstPdf)
                                    else fileImporter.launch(arrayOf("application/pdf"))
                                },
                                onOpenPageManager = { currentRoute = AppRoute.PageManager(pdfDocs.firstOrNull()) },
                                onOpenWord = { currentRoute = AppRoute.WordEditor(null) },
                                onOpenExcel = { currentRoute = AppRoute.ExcelEditor(null) },
                                onOpenPpt = { currentRoute = AppRoute.PptEditor(null) },
                                onOpenCompressor = { currentRoute = AppRoute.Compressor },
                                onOpenConverter = { currentRoute = AppRoute.Converter },
                                onOpenAdmin = { currentRoute = AppRoute.AdminDashboard },
                                onOpenAllFiles = { activeTab = MainTab.FILES },
                                onOpenDoc = ::openDocument,
                                onToggleStar = { mainVm.toggleStar(it) },
                                onDocMenu = { menuTargetDoc = it }
                            )
                            MainTab.FILES -> FilesScreen(
                                docs = filteredDocs,
                                folders = folders,
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategory,
                                selectedFolder = selectedFolder,
                                sortOrder = sortOrder,
                                onSearchChange = mainVm::setSearchQuery,
                                onCategoryChange = mainVm::setSelectedCategory,
                                onFolderChange = mainVm::setSelectedFolder,
                                onSortChange = mainVm::setSortOrder,
                                onImportFile = { fileImporter.launch(arrayOf("*/*")) },
                                onCreateFolder = mainVm::createFolder,
                                onOpenDoc = ::openDocument,
                                onToggleStar = { mainVm.toggleStar(it) },
                                onDocMenu = { menuTargetDoc = it },
                                onBatchDelete = { list -> list.forEach { mainVm.deleteDocument(it) } }
                            )
                            MainTab.DRIVE -> DriveScreen(
                                profile = profile,
                                appConfig = appConfig,
                                driveToken = driveToken,
                                driveFiles = driveFiles,
                                driveBusy = driveBusy,
                                driveProgress = driveProgress,
                                driveError = driveError,
                                localDocs = allDocs,
                                onConnectDrive = { onNeedsConsent -> mainVm.requestDriveAuth(onNeedsConsent) },
                                onConsentComplete = { mainVm.onDriveConsentResult() },
                                onRefresh = { mainVm.refreshDriveFiles(it) },
                                onCreateFolder = { mainVm.createDriveFolder(it) },
                                onUploadDoc = { mainVm.uploadToDrive(it) },
                                onDownloadFile = { mainVm.downloadDriveFile(it) },
                                onRenameFile = { item, newName -> mainVm.renameDriveFile(item, newName) },
                                onDeleteFile = { mainVm.deleteDriveFile(it) }
                            )
                            MainTab.SETTINGS -> SettingsScreen(
                                profile = profile,
                                prefs = prefs,
                                onUpdateDisplayName = mainVm::updateDisplayName,
                                onLanguageChange = mainVm::updateLanguage,
                                onThemeChange = mainVm::updateTheme,
                                onDefaultSaveChange = { mainVm.updateDefaults(saveLocation = it) },
                                onScannerQualityChange = { mainVm.updateDefaults(scannerQuality = it) },
                                onPdfCompressionChange = { mainVm.updateDefaults(pdfCompression = it) },
                                onNotificationsToggle = { enabled ->
                                    scope.launch { prefsManager.setNotificationsEnabled(enabled) }
                                },
                                onOpenDrive = { activeTab = MainTab.DRIVE },
                                onOpenAdmin = { currentRoute = AppRoute.AdminDashboard },
                                onSignOut = { signOutUser(credentialManager, scope, onSignedOut) },
                                onDeleteAccount = {
                                    mainVm.deleteAccount {
                                        signOutUser(credentialManager, scope, onSignedOut)
                                    }
                                }
                            )
                        }
                    }

                    if (useRail) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                Spacer(Modifier.height(12.dp))
                                FloatingActionButton(
                                    onClick = { currentRoute = AppRoute.Scanner },
                                    containerColor = RoyalBlue,
                                    contentColor = Color.White,
                                    modifier = Modifier.testTag("fab_scan_rail")
                                ) {
                                    Icon(Icons.Filled.DocumentScanner, contentDescription = s.scanDocument)
                                }
                                Spacer(Modifier.height(16.dp))
                                MainTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = { Icon(tabIcon(tab, selected), contentDescription = tabLabel(tab, s)) },
                                        label = { Text(tabLabel(tab, s)) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                                if (profile?.isSuperAdminOrOwner == true) {
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { currentRoute = AppRoute.AdminDashboard },
                                        icon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = s.admin) },
                                        label = { Text(s.admin) },
                                        modifier = Modifier.testTag("nav_admin_rail")
                                    )
                                }
                            }
                            Scaffold(
                                contentWindowInsets = WindowInsets.safeDrawing,
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                modifier = Modifier.weight(1f)
                            ) { padding ->
                                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                                    navContent()
                                }
                            }
                        }
                    } else {
                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            floatingActionButton = {
                                if (activeTab == MainTab.HOME || activeTab == MainTab.FILES) {
                                    FloatingActionButton(
                                        onClick = { currentRoute = AppRoute.Scanner },
                                        containerColor = RoyalBlue,
                                        contentColor = Color.White,
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier.testTag("fab_scan")
                                    ) {
                                        Icon(Icons.Filled.DocumentScanner, contentDescription = s.scanDocument)
                                    }
                                }
                            },
                            bottomBar = {
                                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                    MainTab.entries.forEach { tab ->
                                        val selected = activeTab == tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { activeTab = tab },
                                            icon = { Icon(tabIcon(tab, selected), contentDescription = tabLabel(tab, s)) },
                                            label = { Text(tabLabel(tab, s), maxLines = 1) },
                                            modifier = Modifier.testTag(tab.testTag)
                                        )
                                    }
                                }
                            }
                        ) { padding ->
                            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                                navContent()
                            }
                        }
                    }
                }
            }

            AppRoute.Scanner -> ScannerScreen(
                scansDir = localRepo.scansDir,
                onSaved = { file, title, cat, pages, ocr ->
                    scope.launch {
                        val saved = mainVm.registerAndSyncFile(file, title, cat, pages, ocr, isScan = true)
                        mainVm.emitMessage("Saved scan: ${saved.title}")
                        currentRoute = AppRoute.PdfViewer(saved)
                    }
                },
                onBack = { currentRoute = AppRoute.Shell }
            )

            is AppRoute.PdfViewer -> PdfViewerScreen(
                doc = route.doc,
                localRepo = localRepo,
                exportsDir = localRepo.exportsDir,
                onSavedAs = { file, title, cat, pages, ocr ->
                    scope.launch {
                        mainVm.registerAndSyncFile(file, title, cat, pages, ocr)
                        mainVm.emitMessage("Saved PDF: $title")
                    }
                },
                onSaveOcr = mainVm::saveOcrResult,
                onOpenPageManager = { doc -> currentRoute = AppRoute.PageManager(doc) },
                onNotify = mainVm::emitMessage,
                onBack = { currentRoute = AppRoute.Shell }
            )

            is AppRoute.PageManager -> PdfPageManagerScreen(
                sourceDoc = route.doc,
                allPdfDocs = pdfDocs,
                exportsDir = localRepo.exportsDir,
                onSaved = { file, title, cat, pages, ocr ->
                    scope.launch {
                        val saved = mainVm.registerAndSyncFile(file, title, cat, pages, ocr)
                        mainVm.emitMessage("Saved modified PDF: $title")
                        currentRoute = AppRoute.PdfViewer(saved)
                    }
                },
                onNotify = mainVm::emitMessage,
                onBack = { currentRoute = AppRoute.Shell }
            )

            AppRoute.Compressor -> PdfCompressorScreen(
                pdfDocs = pdfDocs,
                exportsDir = localRepo.exportsDir,
                onSaved = { file, title, cat, pages, ocr ->
                    scope.launch {
                        mainVm.registerAndSyncFile(file, title, cat, pages, ocr)
                        mainVm.emitMessage("Compressed PDF saved: $title")
                    }
                },
                onNotify = mainVm::emitMessage,
                onBack = { currentRoute = AppRoute.Shell }
            )

            AppRoute.Converter -> ConverterScreen(
                docs = allDocs,
                exportsDir = localRepo.exportsDir,
                onSaved = { file, title, cat, pages, ocr ->
                    scope.launch {
                        mainVm.registerAndSyncFile(file, title, cat, pages, ocr)
                        mainVm.emitMessage("Converted file saved: $title")
                    }
                },
                onNotify = mainVm::emitMessage,
                onBack = { currentRoute = AppRoute.Shell }
            )

            is AppRoute.WordEditor -> WordEditorScreen(
                existingDoc = route.doc,
                docsDir = localRepo.docsDir,
                exportsDir = localRepo.exportsDir,
                onSaved = { file, title, cat, pages, ocr ->
                    scope.launch {
                        mainVm.registerAndSyncFile(file, title, cat, pages, ocr)
                        mainVm.emitMessage("Saved $title")
                    }
                },
                onNotify = mainVm::emitMessage,
                onBack = { currentRoute = AppRoute.Shell }
            )

            is AppRoute.ExcelEditor -> ExcelEditorScreen(
                existingDoc = route.doc,
                docsDir = localRepo.docsDir,
                exportsDir = localRepo.exportsDir,
                onSaved = { file, title, cat, pages, ocr ->
                    scope.launch {
                        mainVm.registerAndSyncFile(file, title, cat, pages, ocr)
                        mainVm.emitMessage("Saved $title")
                    }
                },
                onNotify = mainVm::emitMessage,
                onBack = { currentRoute = AppRoute.Shell }
            )

            is AppRoute.PptEditor -> PptEditorScreen(
                existingDoc = route.doc,
                docsDir = localRepo.docsDir,
                exportsDir = localRepo.exportsDir,
                onSaved = { file, title, cat, pages, ocr ->
                    scope.launch {
                        mainVm.registerAndSyncFile(file, title, cat, pages, ocr)
                        mainVm.emitMessage("Saved $title")
                    }
                },
                onNotify = mainVm::emitMessage,
                onBack = { currentRoute = AppRoute.Shell }
            )

            AppRoute.AdminDashboard -> AdminDashboardScreen(
                currentProfile = profile,
                adminViewModel = adminVm,
                onNotify = mainVm::emitMessage,
                onBack = { currentRoute = AppRoute.Shell }
            )
        }

        // Overlay snackbar for non-shell full-screen routes
        if (currentRoute != AppRoute.Shell) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp, start = 16.dp, end = 16.dp)
            ) {
                SnackbarHost(snackbarHostState)
            }
        }
    }

    // Document options modal bottom sheet
    menuTargetDoc?.let { doc ->
        ModalBottomSheet(onDismissRequest = { menuTargetDoc = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(doc.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${doc.extension.uppercase()} • ${doc.folderName} • ${doc.pageCount}p",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                SheetActionItem(Icons.Filled.OpenInNew, "Open Document") {
                    menuTargetDoc = null; openDocument(doc)
                }
                if (doc.extension.equals("pdf", true)) {
                    SheetActionItem(Icons.Filled.Layers, s.pageManager) {
                        menuTargetDoc = null; currentRoute = AppRoute.PageManager(doc)
                    }
                    SheetActionItem(Icons.Filled.Print, s.print) {
                        menuTargetDoc = null; SharePrintHelper.printPdfFile(context, File(doc.filePath), doc.title)
                    }
                }
                SheetActionItem(Icons.Filled.DriveFileRenameOutline, s.rename) {
                    renameTargetDoc = doc; menuTargetDoc = null
                }
                SheetActionItem(Icons.Filled.DriveFileMove, "Move to Folder") {
                    moveTargetDoc = doc; menuTargetDoc = null
                }
                SheetActionItem(Icons.Filled.ContentCopy, "Duplicate Copy") {
                    menuTargetDoc = null; mainVm.copyDocument(doc)
                }
                SheetActionItem(if (doc.starred) Icons.Outlined.StarBorder else Icons.Filled.Star, if (doc.starred) "Remove Star" else "Add to Starred") {
                    menuTargetDoc = null; mainVm.toggleStar(doc)
                }
                SheetActionItem(Icons.Filled.CloudUpload, "Upload to Google Drive") {
                    menuTargetDoc = null
                    mainVm.uploadToDrive(doc)
                }
                SheetActionItem(Icons.Filled.Share, "Share (Android / WhatsApp / Email)") {
                    menuTargetDoc = null
                    SharePrintHelper.shareFile(context, File(doc.filePath))
                }
                SheetActionItem(Icons.Filled.Delete, s.delete, tint = ErrorRed) {
                    deleteTargetDoc = doc; menuTargetDoc = null
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    renameTargetDoc?.let { doc ->
        TextInputDialog(
            title = s.rename,
            label = "Document title",
            initialValue = doc.title,
            confirmLabel = s.save,
            onDismiss = { renameTargetDoc = null },
            onConfirm = { newTitle -> mainVm.renameDocument(doc, newTitle) }
        )
    }

    moveTargetDoc?.let { doc ->
        MoveToFolderDialog(
            folders = folders,
            onDismiss = { moveTargetDoc = null },
            onSelect = { folderName ->
                mainVm.moveDocument(doc, folderName)
                moveTargetDoc = null
            }
        )
    }

    deleteTargetDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleteTargetDoc = null },
            title = { Text("Delete Document?") },
            text = { Text("Permanently remove \"${doc.title}.${doc.extension}\" from your device and cloud metadata?") },
            confirmButton = {
                TextButton(onClick = {
                    mainVm.deleteDocument(doc)
                    deleteTargetDoc = null
                }) { Text(s.delete, color = ErrorRed) }
            },
            dismissButton = { TextButton(onClick = { deleteTargetDoc = null }) { Text(s.cancel) } }
        )
    }
}

@Composable
private fun SheetActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun MoveToFolderDialog(
    folders: List<FolderEntity>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val allFolderNames = remember(folders) {
        listOf("Root") + folders.map { it.name }.filter { it != "Root" }.distinct()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                allFolderNames.forEach { name ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(name) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    MainTab.FILES -> if (selected) Icons.Filled.Folder else Icons.Outlined.Folder
    MainTab.DRIVE -> if (selected) Icons.Filled.Cloud else Icons.Outlined.Cloud
    MainTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}

private fun tabLabel(tab: MainTab, s: com.example.ui.i18n.AppStrings) = when (tab) {
    MainTab.HOME -> s.home
    MainTab.FILES -> s.files
    MainTab.DRIVE -> s.drive
    MainTab.SETTINGS -> s.settings
}
