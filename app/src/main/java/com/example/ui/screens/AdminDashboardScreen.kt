package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivityLog
import com.example.data.model.AdminGrant
import com.example.data.model.AppConfig
import com.example.data.model.LoginHistory
import com.example.data.model.OWNER_ADMIN_EMAIL
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.formatFileSize
import com.example.ui.components.MetricStatCard
import com.example.ui.components.formatShortDate
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ExcelGreen
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.ScanCyan
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.AdminViewModel

@Composable
fun AdminDashboardScreen(
    currentProfile: UserProfile?,
    adminViewModel: AdminViewModel,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    if (currentProfile?.isSuperAdminOrOwner != true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(12.dp))
            Text("Admin Access Required", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Only the Owner Super Admin or authorized Super Admins can view this console.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onBack) { Text("Return Home") }
        }
        return
    }

    LaunchedEffect(Unit) {
        adminViewModel.feedback.collect { onNotify(it) }
    }

    val usersState by adminViewModel.usersState.collectAsStateWithLifecycle()
    val grantsState by adminViewModel.grantsState.collectAsStateWithLifecycle()
    val logsState by adminViewModel.logsState.collectAsStateWithLifecycle()
    val loginState by adminViewModel.loginHistoryState.collectAsStateWithLifecycle()
    val config by adminViewModel.appConfig.collectAsStateWithLifecycle()
    val plansState by adminViewModel.plansState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Users", "Admins", "Logs", "Config & Plans")
    val isOwner = currentProfile.isOwner

    val usersList = (usersState as? UiState.Success)?.data.orEmpty()
    val totalUsers = usersList.size
    val activeUsers = usersList.count { !it.blocked }
    val blockedUsers = usersList.count { it.blocked }
    val superAdminCount = usersList.count { it.userRole == UserRole.OWNER_ADMIN || it.userRole == UserRole.SUPER_ADMIN }
    val totalDocs = usersList.sumOf { it.docCount }
    val totalScans = usersList.sumOf { it.scanCount }
    val totalStorage = usersList.sumOf { it.storageUsedBytes }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Surface(
            color = NavyDeep,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = SkyAccent)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Super Admin Console",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isOwner) "Owner Super Admin • Full Control" else "Additional Super Admin",
                        style = MaterialTheme.typography.labelSmall,
                        color = SkyAccent
                    )
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("admin_tab_$index")
                )
            }
        }

        when (selectedTab) {
            0 -> UsersTab(
                usersState = usersState,
                totalUsers = totalUsers,
                activeUsers = activeUsers,
                blockedUsers = blockedUsers,
                superAdminCount = superAdminCount,
                totalDocs = totalDocs,
                totalScans = totalScans,
                totalStorage = totalStorage,
                onToggleBlock = { adminViewModel.toggleBlockUser(it) },
                onSavePermissions = { user, scan, office, pdf, drive, quota ->
                    adminViewModel.savePermissions(user, scan, office, pdf, drive, quota)
                }
            )
            1 -> AdminsTab(
                isOwner = isOwner,
                grantsState = grantsState,
                users = usersList,
                onAddAdmin = { adminViewModel.addSuperAdmin(it) },
                onRemoveAdmin = { email, uid -> adminViewModel.removeSuperAdmin(email, uid) }
            )
            2 -> LogsTab(logsState = logsState, loginState = loginState)
            3 -> ConfigPlansTab(
                appConfig = config,
                plansState = plansState,
                onSaveConfig = { quota, drive, subs, maint, ann ->
                    adminViewModel.saveConfig(quota, drive, subs, maint, ann)
                },
                onCreatePlan = { name, quota, price, feat ->
                    adminViewModel.createPlan(name, quota, price, feat)
                },
                onDeletePlan = { adminViewModel.deletePlan(it) }
            )
        }
    }
}

@Composable
private fun UsersTab(
    usersState: UiState<List<UserProfile>>,
    totalUsers: Int,
    activeUsers: Int,
    blockedUsers: Int,
    superAdminCount: Int,
    totalDocs: Long,
    totalScans: Long,
    totalStorage: Long,
    onToggleBlock: (UserProfile) -> Unit,
    onSavePermissions: (UserProfile, Boolean, Boolean, Boolean, Boolean, Long) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var editingUser by remember { mutableStateOf<UserProfile?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricStatCard("Total Users", "$totalUsers", Icons.Filled.Group, RoyalBlue, Modifier.weight(1f))
                    MetricStatCard("Active", "$activeUsers", Icons.Filled.CheckCircle, SuccessGreen, Modifier.weight(1f))
                    MetricStatCard("Blocked", "$blockedUsers", Icons.Filled.Block, ErrorRed, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricStatCard("Admins", "$superAdminCount", Icons.Filled.Shield, WarningAmber, Modifier.weight(1f))
                    MetricStatCard("Docs", "$totalDocs", Icons.Filled.Description, ScanCyan, Modifier.weight(1f))
                    MetricStatCard("Scans", "$totalScans", Icons.Filled.DocumentScanner, ExcelGreen, Modifier.weight(1f))
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CloudQueue, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Aggregate Storage Used: ${formatFileSize(totalStorage)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search users by name or email...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_user_search")
            )
        }

        when (usersState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item {
                Text(usersState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val filtered = usersState.data.filter {
                    search.isBlank() ||
                        it.displayName.contains(search, true) ||
                        it.email.contains(search, true)
                }
                items(filtered, key = { it.userId.ifBlank { it.id } }) { user ->
                    val protectedOwner = user.email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true) || user.isOwner
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = user.displayName.ifBlank { "User" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            color = when {
                                                protectedOwner -> WarningAmber.copy(alpha = 0.2f)
                                                user.userRole == UserRole.SUPER_ADMIN -> RoyalBlue.copy(alpha = 0.16f)
                                                user.blocked -> ErrorRed.copy(alpha = 0.16f)
                                                else -> SuccessGreen.copy(alpha = 0.14f)
                                            },
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = when {
                                                    protectedOwner -> "OWNER"
                                                    user.userRole == UserRole.SUPER_ADMIN -> "ADMIN"
                                                    user.blocked -> "BLOCKED"
                                                    else -> "CLIENT"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when {
                                                    protectedOwner -> WarningAmber
                                                    user.userRole == UserRole.SUPER_ADMIN -> RoyalBlue
                                                    user.blocked -> ErrorRed
                                                    else -> SuccessGreen
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = user.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${formatFileSize(user.storageUsedBytes)} / ${user.storageQuotaBytes / (1024 * 1024)} MB • ${user.docCount} docs • ${user.scanCount} scans",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!protectedOwner) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { editingUser = user }) {
                                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Permissions")
                                    }
                                    TextButton(onClick = { onToggleBlock(user) }) {
                                        Icon(
                                            imageVector = if (user.blocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                            contentDescription = null,
                                            tint = if (user.blocked) SuccessGreen else ErrorRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (user.blocked) "Unblock" else "Block",
                                            color = if (user.blocked) SuccessGreen else ErrorRed
                                        )
                                    }
                                }
                            } else {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Protected Owner account — cannot be blocked or downgraded.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarningAmber
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }

    editingUser?.let { u ->
        EditPermissionsDialog(
            user = u,
            onDismiss = { editingUser = null },
            onSave = { scan, office, pdf, drive, quotaMb ->
                onSavePermissions(u, scan, office, pdf, drive, quotaMb)
                editingUser = null
            }
        )
    }
}

@Composable
private fun EditPermissionsDialog(
    user: UserProfile,
    onDismiss: () -> Unit,
    onSave: (Boolean, Boolean, Boolean, Boolean, Long) -> Unit
) {
    var canScan by remember { mutableStateOf(user.canScan) }
    var canOffice by remember { mutableStateOf(user.canEditOffice) }
    var canPdf by remember { mutableStateOf(user.canExportPdf) }
    var canDrive by remember { mutableStateOf(user.canUseDrive) }
    var quotaText by remember { mutableStateOf((user.storageQuotaBytes / (1024L * 1024L)).coerceAtLeast(50L).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permissions: ${user.displayName.ifBlank { user.email }}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PermissionSwitchRow("Document Scanner", canScan) { canScan = it }
                PermissionSwitchRow("Office Editors (Word/Excel/PPT)", canOffice) { canOffice = it }
                PermissionSwitchRow("PDF Export & Compress", canPdf) { canPdf = it }
                PermissionSwitchRow("Google Drive Sync", canDrive) { canDrive = it }
                OutlinedTextField(
                    value = quotaText,
                    onValueChange = { quotaText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Storage Quota (MB)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val quotaMb = quotaText.toLongOrNull()?.coerceIn(50L, 50_000L) ?: 500L
                    onSave(canScan, canOffice, canPdf, canDrive, quotaMb)
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PermissionSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AdminsTab(
    isOwner: Boolean,
    grantsState: UiState<List<AdminGrant>>,
    users: List<UserProfile>,
    onAddAdmin: (String) -> Unit,
    onRemoveAdmin: (String, String?) -> Unit
) {
    var newEmail by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Owner Super Admin", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(OWNER_ADMIN_EMAIL, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Initialized securely via verified Google JWT claims. Protected from deletion or role downgrade.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isOwner) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Add Additional Super Admin", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = newEmail,
                            onValueChange = { newEmail = it },
                            label = { Text("Google Email ID") },
                            placeholder = { Text("admin@example.com") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_add_email_input")
                        )
                        Button(
                            onClick = {
                                if (newEmail.contains("@")) {
                                    onAddAdmin(newEmail.trim())
                                    newEmail = ""
                                }
                            },
                            enabled = newEmail.contains("@") && newEmail.contains("."),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_add_submit_button")
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Grant Super Admin Role")
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Only the Owner Super Admin ($OWNER_ADMIN_EMAIL) can add or remove Additional Super Admins.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        when (grantsState) {
            is UiState.Loading -> item { CircularProgressIndicator() }
            is UiState.Error -> item { Text(grantsState.message, color = MaterialTheme.colorScheme.error) }
            is UiState.Success -> {
                if (grantsState.data.isEmpty()) {
                    item {
                        Text(
                            "No additional Super Admins granted yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(grantsState.data, key = { it.id.ifBlank { it.email } }) { grant ->
                        val matchingUid = users.firstOrNull { it.email.equals(grant.email, ignoreCase = true) }?.userId
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = null, tint = RoyalBlue)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(grant.email, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = if (grant.active) "Active Super Admin" else "Revoked",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (grant.active) SuccessGreen else ErrorRed
                                    )
                                }
                                if (isOwner && grant.active && !grant.email.equals(OWNER_ADMIN_EMAIL, true)) {
                                    IconButton(onClick = { onRemoveAdmin(grant.email, matchingUid) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove Super Admin", tint = ErrorRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogsTab(
    logsState: UiState<List<ActivityLog>>,
    loginState: UiState<List<LoginHistory>>
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Login History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        when (loginState) {
            is UiState.Loading -> item { CircularProgressIndicator() }
            is UiState.Error -> item { Text(loginState.message, color = MaterialTheme.colorScheme.error) }
            is UiState.Success -> items(loginState.data.take(25), key = { "login_${it.id}_${it.createdAt?.seconds}" }) { row ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("${row.eventType} • ${row.userEmail}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "${row.deviceLabel} • ${row.createdAt?.let { formatShortDate(it.toDate().time) } ?: "Just now"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text("Application Activity Logs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        when (logsState) {
            is UiState.Loading -> item { CircularProgressIndicator() }
            is UiState.Error -> item { Text(logsState.message, color = MaterialTheme.colorScheme.error) }
            is UiState.Success -> items(logsState.data.take(40), key = { "act_${it.id}_${it.createdAt?.seconds}" }) { log ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(log.action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(log.details, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${log.userEmail} • ${log.createdAt?.let { formatShortDate(it.toDate().time) } ?: "Just now"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigPlansTab(
    appConfig: AppConfig?,
    plansState: UiState<List<SubscriptionPlan>>,
    onSaveConfig: (Long, Boolean, Boolean, Boolean, String) -> Unit,
    onCreatePlan: (String, Long, Long, String) -> Unit,
    onDeletePlan: (String) -> Unit
) {
    var quotaText by remember(appConfig?.defaultQuotaMb) { mutableStateOf((appConfig?.defaultQuotaMb ?: 500L).toString()) }
    var driveEnabled by remember(appConfig?.driveEnabled) { mutableStateOf(appConfig?.driveEnabled ?: true) }
    var subsEnabled by remember(appConfig?.subscriptionsEnabled) { mutableStateOf(appConfig?.subscriptionsEnabled ?: true) }
    var maintenance by remember(appConfig?.maintenanceMode) { mutableStateOf(appConfig?.maintenanceMode ?: false) }
    var announcement by remember(appConfig?.announcement) { mutableStateOf(appConfig?.announcement.orEmpty()) }

    var planName by remember { mutableStateOf("") }
    var planQuota by remember { mutableStateOf("2048") }
    var planPrice by remember { mutableStateOf("199") }
    var planFeatures by remember { mutableStateOf("HD Scans, PDF Tools, Cloud Backup") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Global App & Cloud Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = quotaText,
                        onValueChange = { quotaText = it.filter { c -> c.isDigit() } },
                        label = { Text("Default Client Storage Quota (MB)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    PermissionSwitchRow("Google Drive Sync Enabled", driveEnabled) { driveEnabled = it }
                    PermissionSwitchRow("Subscriptions & Plans Enabled", subsEnabled) { subsEnabled = it }
                    PermissionSwitchRow("Maintenance Mode", maintenance) { maintenance = it }
                    OutlinedTextField(
                        value = announcement,
                        onValueChange = { announcement = it },
                        label = { Text("Dashboard Announcement Banner") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onSaveConfig(
                                quotaText.toLongOrNull()?.coerceIn(50L, 50_000L) ?: 500L,
                                driveEnabled,
                                subsEnabled,
                                maintenance,
                                announcement.trim()
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_save_config_button")
                    ) {
                        Text("Save Configuration")
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Create Subscription Plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = planName, onValueChange = { planName = it }, label = { Text("Plan Name (e.g., Pro Monthly)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = planQuota, onValueChange = { planQuota = it.filter { c -> c.isDigit() } }, label = { Text("Quota MB") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = planPrice, onValueChange = { planPrice = it.filter { c -> c.isDigit() } }, label = { Text("Price (INR)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = planFeatures, onValueChange = { planFeatures = it }, label = { Text("Features Summary") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            if (planName.isNotBlank()) {
                                onCreatePlan(planName.trim(), planQuota.toLongOrNull() ?: 1024L, planPrice.toLongOrNull() ?: 0L, planFeatures.trim())
                                planName = ""
                            }
                        },
                        enabled = planName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Add Plan")
                    }
                }
            }
        }

        when (plansState) {
            is UiState.Loading -> item { CircularProgressIndicator() }
            is UiState.Error -> item { Text(plansState.message, color = MaterialTheme.colorScheme.error) }
            is UiState.Success -> items(plansState.data, key = { it.id.ifBlank { it.name } }) { plan ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${plan.name} — ₹${plan.priceInr}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${plan.storageQuotaMb} MB • ${plan.features}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDeletePlan(plan.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete plan", tint = ErrorRed)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}
