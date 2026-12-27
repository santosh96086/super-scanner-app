package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ActivityLog
import com.example.data.model.AdminGrant
import com.example.data.model.AppConfig
import com.example.data.model.LoginHistory
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.FirebaseUserRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
    private val userRepo: FirebaseUserRepository
) : ViewModel() {

    private val _feedback = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedback = _feedback.asSharedFlow()

    val usersState: StateFlow<UiState<List<UserProfile>>> = userRepo.observeAllUsers()
        .map<List<UserProfile>, UiState<List<UserProfile>>> { UiState.Success(it) }
        .catch { e -> handleStreamError(e, "users") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val grantsState: StateFlow<UiState<List<AdminGrant>>> = userRepo.observeAdminGrants()
        .map<List<AdminGrant>, UiState<List<AdminGrant>>> { UiState.Success(it) }
        .catch { e -> handleStreamError(e, "admin_grants") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val logsState: StateFlow<UiState<List<ActivityLog>>> = userRepo.observeActivityLogs()
        .map<List<ActivityLog>, UiState<List<ActivityLog>>> { UiState.Success(it) }
        .catch { e -> handleStreamError(e, "activity_logs") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val loginHistoryState: StateFlow<UiState<List<LoginHistory>>> = userRepo.observeLoginHistory()
        .map<List<LoginHistory>, UiState<List<LoginHistory>>> { UiState.Success(it) }
        .catch { e -> handleStreamError(e, "login_history") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val appConfig: StateFlow<AppConfig?> = userRepo.observeAppConfig()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val plansState: StateFlow<UiState<List<SubscriptionPlan>>> = userRepo.observePlans(onlyActive = false)
        .map<List<SubscriptionPlan>, UiState<List<SubscriptionPlan>>> { UiState.Success(it) }
        .catch { e -> handleStreamError(e, "plans") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private suspend fun handleStreamError(
        error: Throwable,
        tag: String,
        emitErr: suspend (String) -> Unit
    ) {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val root = fsErr ?: error
        Log.w("AdminVM", "Error observing $tag", root)
        emitErr(root.message ?: "Failed to load $tag")
    }

    fun addSuperAdmin(email: String) {
        viewModelScope.launch {
            userRepo.addSuperAdminGrant(email)
                .onSuccess { _feedback.tryEmit("Added $email as Super Admin") }
                .onFailure { _feedback.tryEmit(it.localizedMessage ?: "Permission denied") }
        }
    }

    fun removeSuperAdmin(email: String, uid: String? = null) {
        viewModelScope.launch {
            userRepo.revokeSuperAdminGrant(email, uid)
                .onSuccess { _feedback.tryEmit("Removed Super Admin: $email") }
                .onFailure { _feedback.tryEmit(it.localizedMessage ?: "Cannot remove Owner") }
        }
    }

    fun toggleBlockUser(user: UserProfile) {
        viewModelScope.launch {
            userRepo.setUserBlocked(user.userId, !user.blocked, user.email)
                .onSuccess { _feedback.tryEmit(if (!user.blocked) "Blocked ${user.email}" else "Unblocked ${user.email}") }
                .onFailure { _feedback.tryEmit(it.localizedMessage ?: "Failed to update user") }
        }
    }

    fun savePermissions(
        user: UserProfile,
        canScan: Boolean,
        canEditOffice: Boolean,
        canExportPdf: Boolean,
        canUseDrive: Boolean,
        quotaMb: Long
    ) {
        viewModelScope.launch {
            userRepo.updateUserPermissions(user.userId, canScan, canEditOffice, canExportPdf, canUseDrive, quotaMb)
                .onSuccess { _feedback.tryEmit("Saved permissions for ${user.displayName}") }
                .onFailure { _feedback.tryEmit(it.localizedMessage ?: "Failed to update permissions") }
        }
    }

    fun saveConfig(
        defaultQuotaMb: Long,
        driveEnabled: Boolean,
        subscriptionsEnabled: Boolean,
        maintenanceMode: Boolean,
        announcement: String
    ) {
        viewModelScope.launch {
            userRepo.saveAppConfig(defaultQuotaMb, driveEnabled, subscriptionsEnabled, maintenanceMode, announcement)
                .onSuccess { _feedback.tryEmit("App configuration saved") }
                .onFailure { _feedback.tryEmit(it.localizedMessage ?: "Failed to save config") }
        }
    }

    fun createPlan(name: String, quotaMb: Long, priceInr: Long, features: String) {
        viewModelScope.launch {
            userRepo.savePlan(name, quotaMb, priceInr, features)
                .onSuccess { _feedback.tryEmit("Plan '$name' created") }
                .onFailure { _feedback.tryEmit(it.localizedMessage ?: "Failed to create plan") }
        }
    }

    fun deletePlan(planId: String) {
        viewModelScope.launch {
            userRepo.deletePlan(planId)
                .onSuccess { _feedback.tryEmit("Plan removed") }
                .onFailure { _feedback.tryEmit(it.localizedMessage ?: "Failed to delete plan") }
        }
    }
}
