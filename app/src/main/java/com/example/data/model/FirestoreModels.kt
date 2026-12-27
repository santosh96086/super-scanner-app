package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val role: String = UserRole.CLIENT.key,
    val blocked: Boolean = false,
    val storageUsedBytes: Long = 0L,
    val storageQuotaBytes: Long = 524_288_000L, // 500 MB default
    val scanCount: Long = 0L,
    val docCount: Long = 0L,
    val language: String = "en",
    val themeMode: String = "system",
    val defaultSaveLocation: String = "local",
    val scannerQuality: String = "hd",
    val pdfCompression: String = "medium",
    val canScan: Boolean = true,
    val canEditOffice: Boolean = true,
    val canExportPdf: Boolean = true,
    val canUseDrive: Boolean = true,
    @ServerTimestamp val lastLoginAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val userRole: UserRole get() = UserRole.fromKey(role)
    @get:Exclude val isOwner: Boolean get() = userRole == UserRole.OWNER_ADMIN
    @get:Exclude val isSuperAdminOrOwner: Boolean get() = (userRole == UserRole.OWNER_ADMIN || userRole == UserRole.SUPER_ADMIN) && !blocked
}

@Keep
@IgnoreExtraProperties
data class UserDocumentMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = DocCategory.PDF.key,
    val extension: String = "pdf",
    val sizeBytes: Long = 0L,
    val pageCount: Long = 1L,
    val folderName: String = "Root",
    val starred: Boolean = false,
    val storageLocation: String = "local",
    val driveFileId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminGrant(
    @DocumentId val id: String = "",
    val email: String = "",
    val grantedByUid: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val action: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LoginHistory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val eventType: String = "LOGIN",
    val deviceLabel: String = "Android",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "",
    val defaultQuotaMb: Long = 500L,
    val driveEnabled: Boolean = true,
    val subscriptionsEnabled: Boolean = true,
    val maintenanceMode: Boolean = false,
    val announcement: String = "",
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionPlan(
    @DocumentId val id: String = "",
    val name: String = "",
    val storageQuotaMb: Long = 1024L,
    val priceInr: Long = 0L,
    val features: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
