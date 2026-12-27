package com.example.ui.screens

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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.AppConfig
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.formatFileSize
import com.example.ui.components.BrandLogoMark
import com.example.ui.components.DocumentRowCard
import com.example.ui.components.EmptyDocumentsState
import com.example.ui.i18n.S
import com.example.ui.theme.ExcelGreen
import com.example.ui.theme.ImagePurple
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.PdfRed
import com.example.ui.theme.PptOrange
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.ScanCyan
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.WordBlue

private data class QuickTool(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
fun HomeScreen(
    profile: UserProfile?,
    appConfig: AppConfig?,
    recentDocs: List<LocalDocumentEntity>,
    onScan: () -> Unit,
    onImport: () -> Unit,
    onOpenPdfStudio: () -> Unit,
    onOpenPageManager: () -> Unit,
    onOpenWord: () -> Unit,
    onOpenExcel: () -> Unit,
    onOpenPpt: () -> Unit,
    onOpenCompressor: () -> Unit,
    onOpenConverter: () -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenAllFiles: () -> Unit,
    onOpenDoc: (LocalDocumentEntity) -> Unit,
    onToggleStar: (LocalDocumentEntity) -> Unit,
    onDocMenu: (LocalDocumentEntity) -> Unit
) {
    val s = S()
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_scanner_hero) else null
    val tools = listOf(
        QuickTool("scan", s.scanDocument, Icons.Filled.DocumentScanner, ScanCyan, onScan),
        QuickTool("pdf", s.pdfReader, Icons.Filled.PictureAsPdf, PdfRed, onOpenPdfStudio),
        QuickTool("pages", s.pageManager, Icons.Filled.Layers, RoyalBlue, onOpenPageManager),
        QuickTool("word", s.wordEditor, Icons.Filled.Description, WordBlue, onOpenWord),
        QuickTool("excel", s.excelEditor, Icons.Filled.TableChart, ExcelGreen, onOpenExcel),
        QuickTool("ppt", s.pptEditor, Icons.Filled.Slideshow, PptOrange, onOpenPpt),
        QuickTool("compress", s.compressPdf, Icons.Filled.Compress, ImagePurple, onOpenCompressor),
        QuickTool("convert", s.converter, Icons.Filled.SwapHoriz, Color(0xFF0F766E), onOpenConverter)
    )

    val usedBytes = recentDocs.sumOf { it.sizeBytes }.coerceAtLeast(profile?.storageUsedBytes ?: 0L)
    val quotaBytes = (profile?.storageQuotaBytes ?: 524_288_000L).coerceAtLeast(1L)
    val usageFraction = (usedBytes.toFloat() / quotaBytes.toFloat()).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandLogoMark(sizeDp = 40)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = s.appName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = profile?.displayName?.ifBlank { "Workspace" } ?: "Workspace",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (profile != null) {
                    val badgeText = when (profile.userRole) {
                        UserRole.OWNER_ADMIN -> "OWNER"
                        UserRole.SUPER_ADMIN -> "ADMIN"
                        UserRole.CLIENT -> "CLIENT"
                    }
                    val badgeColor = when (profile.userRole) {
                        UserRole.OWNER_ADMIN -> RoyalBlue
                        UserRole.SUPER_ADMIN -> ScanCyan
                        UserRole.CLIENT -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val badgeFg = if (profile.userRole == UserRole.CLIENT) MaterialTheme.colorScheme.onSurfaceVariant else Color.White
                    Surface(
                        color = badgeColor,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Announcement Banner (if admin published one)
        if (!appConfig?.announcement.isNullOrBlank()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = appConfig!!.announcement,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Hero Action Banner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                ) {
                    AsyncImage(
                        model = R.drawable.img_scanner_hero,
                        contentDescription = "Super Scanner banner",
                        placeholder = previewPainter,
                        error = previewPainter,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(NavyDeep.copy(alpha = 0.94f), NavyDeep.copy(alpha = 0.55f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Smart Document Studio",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "HD Scan • OCR • PDF • Office • Drive",
                                style = MaterialTheme.typography.bodySmall,
                                color = SkyAccent
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onScan,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                modifier = Modifier.testTag("home_scan_button")
                            ) {
                                Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.scan, color = Color.White)
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .clickable(onClick = onImport)
                                    .testTag("home_import_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.importFile, color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Super Admin Shortcut Card (Only visible to Owner & Additional Super Admin)
        if (profile?.isSuperAdminOrOwner == true) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAdmin)
                        .testTag("home_admin_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = NavyDeep)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(RoyalBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = "Admin Dashboard", tint = Color.White)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.adminDashboard,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = if (profile.isOwner) "Owner controls • Manage Super Admins, users & logs"
                                else "Super Admin • Users, logs & cloud settings",
                                style = MaterialTheme.typography.bodySmall,
                                color = SkyAccent
                            )
                        }
                    }
                }
            }
        }

        // Quick Tools Grid (2 rows of 4)
        item {
            Text(
                text = s.quickTools,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tools.chunked(4).forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTools.forEach { tool ->
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = tool.onClick)
                                    .testTag("tool_${tool.id}"),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(tool.tint.copy(alpha = 0.13f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = tool.icon,
                                            contentDescription = tool.label,
                                            tint = tool.tint,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = tool.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Storage Meter Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.TextSnippet, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Document Storage", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "${formatFileSize(usedBytes)} / ${formatFileSize(quotaBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { usageFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }

        // Recent Documents Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.recentDocuments,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(onClick = onOpenAllFiles) {
                    Text(s.seeAll)
                }
            }
        }

        if (recentDocs.isEmpty()) {
            item {
                EmptyDocumentsState(
                    title = s.noDocuments,
                    subtitle = s.noDocumentsHint,
                    actionLabel = s.scanDocument,
                    onAction = onScan
                )
            }
        } else {
            items(recentDocs.take(6), key = { it.id }) { doc ->
                DocumentRowCard(
                    doc = doc,
                    onClick = { onOpenDoc(doc) },
                    onToggleStar = { onToggleStar(doc) },
                    onMenuClick = { onDocMenu(doc) }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
