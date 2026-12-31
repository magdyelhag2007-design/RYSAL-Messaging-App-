package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.RysalSocialRepository
import com.example.data.firebase.extractFirestoreErrorMessage
import com.example.data.model.AccountStatus
import com.example.data.model.AppRelease
import com.example.data.model.AuditLog
import com.example.data.model.OwnerDashboardStats
import com.example.data.model.OwnerMetric
import com.example.data.model.ReportItem
import com.example.data.model.ReportStatus
import com.example.data.model.SystemConfig
import com.example.data.model.UserProfile
import com.example.data.model.VerifiedRegistry
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Instantiated ONLY inside OWNER-gated UI. All underlying queries and mutations
 * are enforced server-side by firestore.rules checking /system/owner_lock.ownerUid.
 */
class OwnerAdminViewModel(
    private val socialRepo: RysalSocialRepository
) : ViewModel() {

    private val _feedback = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedback = _feedback.asSharedFlow()

    val users: StateFlow<List<UserProfile>> = socialRepo.observeAllUsersForOwner()
        .catch { e -> if (isPureCancellation(e)) throw e; emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reports: StateFlow<List<ReportItem>> = socialRepo.observeAllReportsForOwner()
        .catch { e -> if (isPureCancellation(e)) throw e; emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val releases: StateFlow<List<AppRelease>> = socialRepo.observeAllReleasesForOwner()
        .catch { e -> if (isPureCancellation(e)) throw e; emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val auditLogs: StateFlow<List<AuditLog>> = socialRepo.observeAuditLogsForOwner()
        .catch { e -> if (isPureCancellation(e)) throw e; emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val metrics: StateFlow<List<OwnerMetric>> = socialRepo.observeOwnerMetrics()
        .catch { e -> if (isPureCancellation(e)) throw e; emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val verifiedRegistry: StateFlow<VerifiedRegistry> = socialRepo.observeVerifiedRegistry()
        .catch { e -> if (isPureCancellation(e)) throw e; emit(VerifiedRegistry()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), VerifiedRegistry())

    val stats: StateFlow<OwnerDashboardStats> = combine(users, metrics, reports, releases) { u, m, r, rel ->
        socialRepo.computeStats(u, m, r, rel)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), OwnerDashboardStats())

    fun setUserStatus(targetUid: String, status: AccountStatus) {
        viewModelScope.launch {
            socialRepo.ownerSetUserStatus(targetUid, status)
                .onSuccess { _feedback.tryEmit("تم تحديث حالة الحساب إلى ${status.name}") }
                .onFailure { _feedback.tryEmit(extractFirestoreErrorMessage(it, "فشل التحديث")) }
        }
    }

    fun setUserVerified(targetUid: String, targetUsername: String, verified: Boolean, ownerUid: String) {
        viewModelScope.launch {
            socialRepo.ownerSetUserVerified(targetUid, targetUsername, verified, ownerUid)
                .onSuccess {
                    _feedback.tryEmit(
                        if (verified) "تم توثيق @$targetUsername بالعلامة الزرقاء ✓"
                        else "تم إزالة التوثيق عن @$targetUsername"
                    )
                }
                .onFailure { _feedback.tryEmit(extractFirestoreErrorMessage(it, "فشل تحديث التوثيق")) }
        }
    }

    fun updateReportStatus(reportId: String, status: ReportStatus) {
        viewModelScope.launch {
            socialRepo.ownerUpdateReportStatus(reportId, status)
                .onSuccess { _feedback.tryEmit("تم تحديث حالة البلاغ") }
                .onFailure { _feedback.tryEmit(extractFirestoreErrorMessage(it, "فشل التحديث")) }
        }
    }

    fun updateSystemConfig(config: SystemConfig, registrationOpen: Boolean) {
        viewModelScope.launch {
            socialRepo.ownerUpdateSystemConfig(config, registrationOpen)
                .onSuccess { _feedback.tryEmit("تم حفظ إعدادات النظام بنجاح") }
                .onFailure { _feedback.tryEmit(extractFirestoreErrorMessage(it, "فشل حفظ الإعدادات")) }
        }
    }

    fun publishRelease(
        versionCode: Long,
        versionName: String,
        changelog: String,
        downloadUrl: String,
        sha256: String,
        mandatory: Boolean
    ) {
        viewModelScope.launch {
            socialRepo.ownerPublishRelease(versionCode, versionName, changelog, downloadUrl, sha256, mandatory)
                .onSuccess { _feedback.tryEmit("تم نشر الإصدار $versionName") }
                .onFailure { _feedback.tryEmit(extractFirestoreErrorMessage(it, "فشل نشر الإصدار")) }
        }
    }

    fun toggleReleaseActive(release: AppRelease) {
        viewModelScope.launch {
            socialRepo.ownerToggleReleaseActive(release)
                .onSuccess { _feedback.tryEmit(if (release.active) "تم إيقاف الإصدار مؤقتًا" else "تم إعادة تفعيل الإصدار") }
                .onFailure { _feedback.tryEmit(extractFirestoreErrorMessage(it, "فشل العملية")) }
        }
    }

    private fun isPureCancellation(error: Throwable): Boolean {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        return fsError == null && error is CancellationException
    }
}
