package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Scanner
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AppPreferences
import com.example.data.model.DEVELOPER_EMAIL
import com.example.data.model.DEVELOPER_NAME
import com.example.data.model.DEVELOPER_PHONE
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.TextInputDialog
import com.example.ui.i18n.S
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.WarningAmber

@Composable
fun SettingsScreen(
    profile: UserProfile?,
    prefs: AppPreferences,
    onUpdateDisplayName: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    onThemeChange: (String) -> Unit,
    onDefaultSaveChange: (String) -> Unit,
    onScannerQualityChange: (String) -> Unit,
    onPdfCompressionChange: (String) -> Unit,
    onNotificationsToggle: (Boolean) -> Unit,
    onOpenDrive: () -> Unit,
    onOpenAdmin: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val s = S()
    val context = LocalContext.current
    var showEditName by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showTerms by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val roleLabel = when (profile?.userRole) {
        UserRole.OWNER_ADMIN -> s.ownerBadge
        UserRole.SUPER_ADMIN -> s.superAdminBadge
        else -> s.clientBadge
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Profile Header Card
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!profile?.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = profile?.photoUrl,
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName?.ifBlank { "Super Scanner User" } ?: "Super Scanner User",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = profile?.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                color = if (profile?.isOwner == true) WarningAmber else SkyAccent.copy(alpha = 0.28f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = roleLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (profile?.isOwner == true) NavyDeep else Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { showEditName = true },
                            modifier = Modifier.testTag("settings_edit_name")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit display name", tint = Color.White)
                        }
                    }
                }
            }
        }

        // Admin Shortcut
        if (profile?.isSuperAdminOrOwner == true) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAdmin)
                        .testTag("settings_open_admin"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.adminDashboard, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Manage users, roles, logs & global settings", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Language & Theme
        item {
            SettingsCard(title = "${s.language} & ${s.theme}") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(s.language, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = prefs.language == "en",
                        onClick = { onLanguageChange("en") },
                        label = { Text("English") },
                        modifier = Modifier.testTag("lang_en_chip")
                    )
                    FilterChip(
                        selected = prefs.language == "hi",
                        onClick = { onLanguageChange("hi") },
                        label = { Text("हिन्दी (Hindi)") },
                        modifier = Modifier.testTag("lang_hi_chip")
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(s.theme, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = prefs.themeMode == "system", onClick = { onThemeChange("system") }, label = { Text(s.systemMode) })
                    FilterChip(selected = prefs.themeMode == "light", onClick = { onThemeChange("light") }, label = { Text(s.lightMode) })
                    FilterChip(selected = prefs.themeMode == "dark", onClick = { onThemeChange("dark") }, label = { Text(s.darkMode) })
                }
            }
        }

        // Document Defaults
        item {
            SettingsCard(title = "Scanner & Document Defaults") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Save, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(s.storageLocation, style = MaterialTheme.typography.titleSmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = prefs.defaultSaveLocation == "local", onClick = { onDefaultSaveChange("local") }, label = { Text("Local Device") })
                    FilterChip(selected = prefs.defaultSaveLocation == "drive", onClick = { onDefaultSaveChange("drive") }, label = { Text("Google Drive") })
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Scanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(s.scannerQuality, style = MaterialTheme.typography.titleSmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = prefs.scannerQuality == "hd", onClick = { onScannerQualityChange("hd") }, label = { Text("HD") })
                    FilterChip(selected = prefs.scannerQuality == "standard", onClick = { onScannerQualityChange("standard") }, label = { Text("Standard") })
                    FilterChip(selected = prefs.scannerQuality == "compact", onClick = { onScannerQualityChange("compact") }, label = { Text("Compact") })
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(s.pdfCompressionDefault, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = prefs.pdfCompression == "high", onClick = { onPdfCompressionChange("high") }, label = { Text("High") })
                    FilterChip(selected = prefs.pdfCompression == "medium", onClick = { onPdfCompressionChange("medium") }, label = { Text("Medium") })
                    FilterChip(selected = prefs.pdfCompression == "max", onClick = { onPdfCompressionChange("max") }, label = { Text("Max") })
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Notifications", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = prefs.notificationsEnabled, onCheckedChange = onNotificationsToggle)
                }
            }
        }

        // Cloud & Legal
        item {
            SettingsCard(title = "Cloud & Legal") {
                SettingsActionRow(Icons.Filled.Cloud, "Google Drive Cloud Storage", "Sync or back up files", onOpenDrive)
                HorizontalDivider()
                SettingsActionRow(Icons.Filled.PrivacyTip, s.privacyPolicy, "How your data is protected") { showPrivacy = true }
                HorizontalDivider()
                SettingsActionRow(Icons.Filled.Description, s.termsConditions, "Usage guidelines & service terms") { showTerms = true }
            }
        }

        // About Developer
        item {
            SettingsCard(title = s.aboutDeveloper) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(DEVELOPER_NAME, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Creator & Developer • Super Scanner v1.0.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
                SettingsActionRow(
                    icon = Icons.Filled.Email,
                    title = DEVELOPER_EMAIL,
                    subtitle = "Tap to email developer"
                ) {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$DEVELOPER_EMAIL"))
                    runCatching { context.startActivity(intent) }
                }
                HorizontalDivider()
                SettingsActionRow(
                    icon = Icons.Filled.Phone,
                    title = DEVELOPER_PHONE,
                    subtitle = "Tap to call developer"
                ) {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$DEVELOPER_PHONE"))
                    runCatching { context.startActivity(intent) }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("App Version 1.0.0 • Native Android Edition", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Sign Out & Account Deletion
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_sign_out_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(s.signOut)
                }
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_delete_account_button")
                ) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = ErrorRed)
                    Spacer(Modifier.width(6.dp))
                    Text(s.deleteAccount, color = ErrorRed)
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showEditName) {
        TextInputDialog(
            title = "Edit Display Name",
            label = "Display name",
            initialValue = profile?.displayName.orEmpty(),
            confirmLabel = s.save,
            onDismiss = { showEditName = false },
            onConfirm = onUpdateDisplayName
        )
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text(s.privacyPolicy) },
            text = {
                Text(
                    "Super Scanner stores your scanned files and Office documents locally inside private app-scoped storage and optionally backs them up to your personal Google Drive using least-privilege drive.file access. On-device ML Kit OCR processes text locally without uploading document images. Account profile metadata and role settings are secured in Cloud Firestore with verified Google Sign-In."
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("Close") } }
        )
    }

    if (showTerms) {
        AlertDialog(
            onDismissRequest = { showTerms = false },
            title = { Text(s.termsConditions) },
            text = {
                Text(
                    "By using Super Scanner you agree to manage only documents you have permission to scan, edit, or share. Administrators may enforce storage quotas or suspend abusive accounts. The Owner Super Admin account is permanently protected from unauthorized modification or deletion."
                )
            },
            confirmButton = { TextButton(onClick = { showTerms = false }) { Text("Close") } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(if (profile?.isOwner == true) "Owner Account Protected" else "Delete Account?") },
            text = {
                Text(
                    if (profile?.isOwner == true)
                        "The Owner Super Admin account cannot be deleted from inside the app to protect system administration."
                    else
                        "This removes your cloud profile metadata and signs you out. Local documents remain on your device until app uninstall."
                )
            },
            confirmButton = {
                if (profile?.isOwner != true) {
                    TextButton(
                        onClick = {
                            showDeleteConfirm = false
                            onDeleteAccount()
                        }
                    ) { Text(s.delete, color = ErrorRed) }
                } else {
                    TextButton(onClick = { showDeleteConfirm = false }) { Text("OK") }
                }
            },
            dismissButton = {
                if (profile?.isOwner != true) {
                    TextButton(onClick = { showDeleteConfirm = false }) { Text(s.cancel) }
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
