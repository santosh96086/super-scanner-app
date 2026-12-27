package com.example.data.repository

import android.content.Context
import android.os.Build
import com.example.R
import com.example.data.model.ActivityLog
import com.example.data.model.AdminGrant
import com.example.data.model.AppConfig
import com.example.data.model.EmailKey
import com.example.data.model.LoginHistory
import com.example.data.model.OWNER_ADMIN_EMAIL
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserDocumentMeta
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirebaseUserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("User must be signed in with Google.")

    private fun deviceLabel(): String =
        "${Build.MANUFACTURER} ${Build.MODEL}".take(100).ifBlank { "Android Device" }

    /**
     * Initializes or refreshes the signed-in user's profile and logs registration/login history.
     * Role elevation is enforced server-side in firestore.rules:
     * - OWNER_ADMIN only if Google-verified email == santosh96086@gmail.com
     * - SUPER_ADMIN only if an active /admin_grants/{emailKey} created by Owner exists
     */
    suspend fun ensureUserProfile(): Result<UserProfile> {
        val user = try { requireUser() } catch (e: Exception) { return Result.failure(e) }
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val email = (user.email ?: "").trim().lowercase()
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            val isOwnerEmail = user.isEmailVerified && email == OWNER_ADMIN_EMAIL.lowercase()

            if (!snap.exists()) {
                val hasGrant = if (!isOwnerEmail && user.isEmailVerified && email.isNotBlank()) {
                    try {
                        val grantSnap = db.collection("admin_grants")
                            .document(EmailKey.encode(email)).get().await()
                        grantSnap.exists() && grantSnap.getBoolean("active") == true
                    } catch (_: Exception) {
                        false
                    }
                } else false

                val role = when {
                    isOwnerEmail -> UserRole.OWNER_ADMIN.key
                    hasGrant -> UserRole.SUPER_ADMIN.key
                    else -> UserRole.CLIENT.key
                }
                val displayName = (user.displayName ?: email.substringBefore("@")).ifBlank { "User" }.take(100)
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "email" to email.ifBlank { "unknown@user.local" },
                    "displayName" to displayName,
                    "role" to role,
                    "blocked" to false,
                    "storageUsedBytes" to 0L,
                    "storageQuotaBytes" to 524_288_000L,
                    "scanCount" to 0L,
                    "docCount" to 0L,
                    "language" to "en",
                    "themeMode" to "system",
                    "defaultSaveLocation" to "local",
                    "scannerQuality" to "hd",
                    "pdfCompression" to "medium",
                    "canScan" to true,
                    "canEditOffice" to true,
                    "canExportPdf" to true,
                    "canUseDrive" to true,
                    "lastLoginAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                user.photoUrl?.toString()?.take(500)?.let { payload["photoUrl"] = it }
                ref.set(payload).await()
                recordLoginHistory(uid, email, "REGISTER")
                logActivity("USER_REGISTERED", "New account ($role)")
            } else {
                // Check if Owner granted SUPER_ADMIN while user was previously CLIENT
                val currentRole = snap.getString("role") ?: UserRole.CLIENT.key
                if (!isOwnerEmail && currentRole == UserRole.CLIENT.key && user.isEmailVerified && email.isNotBlank()) {
                    try {
                        val grantSnap = db.collection("admin_grants")
                            .document(EmailKey.encode(email)).get().await()
                        if (grantSnap.exists() && grantSnap.getBoolean("active") == true) {
                            ref.update(
                                mapOf("role" to UserRole.SUPER_ADMIN.key, "updatedAt" to FieldValue.serverTimestamp())
                            ).await()
                        }
                    } catch (_: Exception) {
                        // No grant exists — ignore cleanly
                    }
                }
                ref.update(
                    mapOf(
                        "lastLoginAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                recordLoginHistory(uid, email, "LOGIN")
            }

            val finalSnap = ref.get().await()
            val profile = finalSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(userId = uid, email = email, displayName = user.displayName ?: "User")
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fsErr ?: error, OperationType.GET, "users/$uid")
                }
                throw error
            }

    suspend fun updatePreferences(
        uid: String,
        displayName: String? = null,
        language: String? = null,
        themeMode: String? = null,
        defaultSaveLocation: String? = null,
        scannerQuality: String? = null,
        pdfCompression: String? = null
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val current = requireUser()
            check(current.uid == uid) { "Refusing cross-user preference update" }
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            displayName?.trim()?.take(100)?.takeIf { it.isNotEmpty() }?.let { updates["displayName"] = it }
            language?.takeIf { it in listOf("en", "hi") }?.let { updates["language"] = it }
            themeMode?.takeIf { it in listOf("system", "light", "dark") }?.let { updates["themeMode"] = it }
            defaultSaveLocation?.takeIf { it in listOf("local", "drive") }?.let { updates["defaultSaveLocation"] = it }
            scannerQuality?.takeIf { it in listOf("hd", "standard", "compact") }?.let { updates["scannerQuality"] = it }
            pdfCompression?.takeIf { it in listOf("high", "medium", "max") }?.let { updates["pdfCompression"] = it }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun bumpUsageCounters(
        uid: String,
        deltaBytes: Long,
        deltaDocs: Long,
        deltaScans: Long
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val curBytes = (snap.getLong("storageUsedBytes") ?: 0L) + deltaBytes
            val curDocs = (snap.getLong("docCount") ?: 0L) + deltaDocs
            val curScans = (snap.getLong("scanCount") ?: 0L) + deltaScans
            docRef.update(
                mapOf(
                    "storageUsedBytes" to curBytes.coerceAtLeast(0L),
                    "docCount" to curDocs.coerceAtLeast(0L),
                    "scanCount" to curScans.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncDocumentMeta(
        uid: String,
        docMeta: UserDocumentMeta
    ): Result<String> {
        val colRef = db.collection("users").document(uid).collection("documents")
        val docRef = if (docMeta.id.isNotBlank()) colRef.document(docMeta.id) else colRef.document()
        return try {
            val current = requireUser()
            check(current.uid == uid) { "Refusing cross-user document sync" }
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "title" to docMeta.title.trim().take(180).ifBlank { "Untitled" },
                "category" to docMeta.category,
                "extension" to docMeta.extension.take(12).ifBlank { "pdf" },
                "sizeBytes" to docMeta.sizeBytes.coerceAtLeast(0L),
                "pageCount" to docMeta.pageCount.coerceAtLeast(0L),
                "folderName" to docMeta.folderName.take(80).ifBlank { "Root" },
                "starred" to docMeta.starred,
                "storageLocation" to if (docMeta.storageLocation == "drive") "drive" else "local",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docMeta.driveFileId?.take(200)?.let { payload["driveFileId"] = it }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteDocumentMeta(uid: String, docId: String): Result<Unit> {
        val path = "users/$uid/documents/$docId"
        return try {
            if (docId.isBlank()) return Result.success(Unit)
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun logActivity(action: String, details: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.success(Unit)
        val docRef = db.collection("activity_logs").document()
        return try {
            val payload = mapOf(
                "userId" to user.uid,
                "userEmail" to (user.email ?: "unknown@user.local").take(200),
                "action" to action.take(80).ifBlank { "ACTION" },
                "details" to details.take(400),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordLoginHistory(uid: String, email: String, eventType: String): Result<Unit> {
        val docRef = db.collection("login_history").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "userEmail" to email.ifBlank { "unknown@user.local" }.take(200),
                "eventType" to eventType.take(20),
                "deviceLabel" to deviceLabel(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCurrentUserAccount(): Result<Unit> {
        val user = try { requireUser() } catch (e: Exception) { return Result.failure(e) }
        val uid = user.uid
        return try {
            db.collection("users").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    // --- ADMIN DASHBOARD QUERIES & ACTIONS ---

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        requireUser()
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap -> snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "users")
                    throw error
                }
        )
    }

    fun observeAdminGrants(): Flow<List<AdminGrant>> = flow {
        requireUser()
        emitAll(
            db.collection("admin_grants")
                .snapshots()
                .map { snap -> snap.toObjects(AdminGrant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "admin_grants")
                    throw error
                }
        )
    }

    fun observeActivityLogs(): Flow<List<ActivityLog>> = flow {
        requireUser()
        emitAll(
            db.collection("activity_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap -> snap.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "activity_logs")
                    throw error
                }
        )
    }

    fun observeLoginHistory(): Flow<List<LoginHistory>> = flow {
        requireUser()
        emitAll(
            db.collection("login_history")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap -> snap.toObjects(LoginHistory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "login_history")
                    throw error
                }
        )
    }

    fun observeAppConfig(): Flow<AppConfig?> =
        db.collection("app_config").document("global")
            .snapshots()
            .map { it.toObject(AppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(null)
            }

    fun observePlans(onlyActive: Boolean = false): Flow<List<SubscriptionPlan>> = flow {
        requireUser()
        val query: Query = if (onlyActive) {
            db.collection("plans").whereEqualTo("active", true)
        } else {
            db.collection("plans")
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(SubscriptionPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "plans")
                    throw error
                }
        )
    }

    suspend fun addSuperAdminGrant(targetEmail: String): Result<Unit> {
        val cleanEmail = targetEmail.trim().lowercase()
        val key = EmailKey.encode(cleanEmail)
        val path = "admin_grants/$key"
        return try {
            val owner = requireUser()
            require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Enter a valid email address" }
            require(cleanEmail != OWNER_ADMIN_EMAIL.lowercase()) { "Owner email is already permanent Super Admin" }
            val payload = mapOf(
                "email" to cleanEmail,
                "grantedByUid" to owner.uid,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("admin_grants").document(key).set(payload).await()
            // Also promote matching user doc if already registered
            val matching = db.collection("users").whereEqualTo("email", cleanEmail).get().await()
            matching.documents.forEach { doc ->
                if (doc.getString("role") != UserRole.OWNER_ADMIN.key) {
                    doc.reference.update(mapOf("role" to UserRole.SUPER_ADMIN.key, "updatedAt" to FieldValue.serverTimestamp())).await()
                }
            }
            logActivity("ADMIN_GRANTED", "Promoted $cleanEmail to Super Admin")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeSuperAdminGrant(email: String, targetUid: String? = null): Result<Unit> {
        val cleanEmail = email.trim().lowercase()
        val key = EmailKey.encode(cleanEmail)
        val path = "admin_grants/$key"
        return try {
            requireUser()
            require(cleanEmail != OWNER_ADMIN_EMAIL.lowercase()) { "Owner Super Admin cannot be removed" }
            db.collection("admin_grants").document(key).delete().await()
            if (!targetUid.isNullOrBlank()) {
                db.collection("users").document(targetUid).update(
                    mapOf("role" to UserRole.CLIENT.key, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            } else {
                val matching = db.collection("users").whereEqualTo("email", cleanEmail).get().await()
                matching.documents.forEach { doc ->
                    if (doc.getString("role") != UserRole.OWNER_ADMIN.key) {
                        doc.reference.update(mapOf("role" to UserRole.CLIENT.key, "updatedAt" to FieldValue.serverTimestamp())).await()
                    }
                }
            }
            logActivity("ADMIN_REVOKED", "Removed Super Admin role from $cleanEmail")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun setUserBlocked(targetUid: String, blocked: Boolean, targetEmail: String): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUser()
            db.collection("users").document(targetUid).update(
                mapOf("blocked" to blocked, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            logActivity(if (blocked) "USER_BLOCKED" else "USER_UNBLOCKED", targetEmail)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPermissions(
        targetUid: String,
        canScan: Boolean,
        canEditOffice: Boolean,
        canExportPdf: Boolean,
        canUseDrive: Boolean,
        quotaMb: Long
    ): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUser()
            db.collection("users").document(targetUid).update(
                mapOf(
                    "canScan" to canScan,
                    "canEditOffice" to canEditOffice,
                    "canExportPdf" to canExportPdf,
                    "canUseDrive" to canUseDrive,
                    "storageQuotaBytes" to (quotaMb.coerceAtLeast(10L) * 1024L * 1024L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity("PERMISSIONS_UPDATED", "Updated permissions for $targetUid")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAppConfig(
        defaultQuotaMb: Long,
        driveEnabled: Boolean,
        subscriptionsEnabled: Boolean,
        maintenanceMode: Boolean,
        announcement: String
    ): Result<Unit> {
        val path = "app_config/global"
        return try {
            val user = requireUser()
            val payload = mapOf(
                "defaultQuotaMb" to defaultQuotaMb.coerceIn(100L, 1048576L),
                "driveEnabled" to driveEnabled,
                "subscriptionsEnabled" to subscriptionsEnabled,
                "maintenanceMode" to maintenanceMode,
                "announcement" to announcement.trim().take(300),
                "updatedByUid" to user.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.document(path).set(payload).await()
            logActivity("CONFIG_UPDATED", "Updated global app settings")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun savePlan(
        name: String,
        storageQuotaMb: Long,
        priceInr: Long,
        features: String
    ): Result<Unit> {
        val docRef = db.collection("plans").document()
        return try {
            requireUser()
            val payload = mapOf(
                "name" to name.trim().take(60).ifBlank { "Plan" },
                "storageQuotaMb" to storageQuotaMb.coerceIn(100L, 1048576L),
                "priceInr" to priceInr.coerceIn(0L, 1_000_000L),
                "features" to features.trim().take(400),
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logActivity("PLAN_CREATED", "Created plan $name")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deletePlan(planId: String): Result<Unit> {
        val path = "plans/$planId"
        return try {
            requireUser()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
