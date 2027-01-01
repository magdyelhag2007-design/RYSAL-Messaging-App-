package com.example.data.firebase

import com.example.data.model.AccountStatus
import com.example.data.model.AppRelease
import com.example.data.model.AuditLog
import com.example.data.model.AuditResult
import com.example.data.model.CallLog
import com.example.data.model.CallLogStatus
import com.example.data.model.CallType
import com.example.data.model.OwnerDashboardStats
import com.example.data.model.OwnerMetric
import com.example.data.model.OwnerMetricType
import com.example.data.model.ReportItem
import com.example.data.model.ReportStatus
import com.example.data.model.Story
import com.example.data.model.SystemConfig
import com.example.data.model.UserProfile
import com.example.data.model.VerifiedRegistry
import com.example.data.model.normalizeUsername
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class RysalSocialRepository(
    private val db: FirebaseFirestore,
    private val repo: RysalRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    // --- STORIES (24H) ---

    fun observeStories(uid: String): Flow<List<Story>> =
        db.collection("stories")
            .whereArrayContains("allowedUids", uid)
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { st ->
                        if (st.authorUid == uid) {
                            // Owner sees their own stories (UI separates active vs expired/archived)
                            true
                        } else {
                            !st.isExpired(nowMs) && !st.archived && uid !in st.hiddenFromUids
                        }
                    }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, "stories")
                throw error
            }

    suspend fun postStory(
        me: UserProfile,
        caption: String,
        mediaInlineData: String?,
        bgColorHex: String,
        friendUids: List<String>,
        hiddenUids: List<String>
    ): Result<Unit> = try {
        val uid = requireUid()
        val cleanCaption = caption.trim().take(300)
        val cleanMedia = mediaInlineData?.takeIf { it.isNotBlank() }
        if (cleanCaption.isBlank() && cleanMedia == null) {
            return Result.failure(IllegalArgumentException("أضف نصًا أو صورة لنشر القصة"))
        }
        if (cleanMedia != null && cleanMedia.length > com.example.data.media.MediaValidation.MAX_INLINE_BASE64_CHARS) {
            return Result.failure(IllegalArgumentException("حجم الصورة يتجاوز الحد المسموح داخل Firestore. اختر صورة أصغر."))
        }
        val storyId = "st_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        val allowed = com.example.data.media.StoryPrivacyHelper.buildAllowedUids(
            me = me,
            friendUids = friendUids,
            hiddenUids = hiddenUids
        )
        val safeHidden = hiddenUids.filter { it.isNotBlank() && it != uid }.distinct().take(50)
        val payload = mutableMapOf<String, Any?>(
            "authorUid" to uid,
            "authorUsername" to me.username,
            "authorDisplayName" to me.displayName,
            "caption" to cleanCaption,
            "mediaType" to if (cleanMedia != null) "IMAGE" else "TEXT",
            "mediaInlineData" to cleanMedia,
            "bgColorHex" to bgColorHex.take(16),
            "allowedUids" to allowed,
            "hiddenFromUids" to safeHidden,
            "viewerUids" to emptyList<String>(),
            "archived" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "expiresAtMs" to (System.currentTimeMillis() + com.example.data.media.StoryPrivacyHelper.STORY_TTL_MS)
        ).filterValues { it != null } as Map<String, Any>

        db.collection("stories").document(storyId).set(payload).await()
        repo.recordMetric(OwnerMetricType.STORY_POST)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "stories")
        Result.failure(e)
    }

    suspend fun markStoryViewed(story: Story): Result<Unit> = try {
        val uid = requireUid()
        if (story.authorUid == uid || uid in story.viewerUids || story.isExpired()) return Result.success(Unit)
        val ref = db.collection("stories").document(story.id)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            if (!snap.exists()) return@runTransaction
            val existing = (snap.get("viewerUids") as? List<*>)?.mapNotNull { it as? String }?.distinct().orEmpty()
            if (uid !in existing && existing.size < 100) {
                tx.update(ref, mapOf("viewerUids" to (existing + uid).distinct().take(100)))
            }
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun archiveStory(storyId: String, archived: Boolean): Result<Unit> = try {
        db.collection("stories").document(storyId).update(mapOf("archived" to archived)).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "stories/$storyId")
        Result.failure(e)
    }

    suspend fun deleteStory(storyId: String): Result<Unit> = try {
        db.collection("stories").document(storyId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "stories/$storyId")
        Result.failure(e)
    }

    // --- CALL LOGS (Signaling-Ready Schema; Honest: No Fake Audio/Video Calling) ---

    fun observeCalls(uid: String): Flow<List<CallLog>> =
        db.collection("calls")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(CallLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, "calls")
                throw error
            }

    suspend fun logCallAttempt(
        me: UserProfile,
        calleeUid: String,
        calleeName: String,
        callType: CallType
    ): Result<Unit> = try {
        val uid = requireUid()
        val id = "call_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        db.collection("calls").document(id).set(
            mapOf(
                "callerUid" to uid,
                "calleeUid" to calleeUid,
                "callerName" to me.displayName.take(60),
                "calleeName" to calleeName.take(60),
                "callType" to callType.name,
                "status" to CallLogStatus.UNAVAILABLE.name,
                "memberUids" to listOf(uid, calleeUid),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "calls")
        Result.failure(e)
    }

    // --- REPORTS ---

    suspend fun submitReport(
        targetUid: String,
        targetUsername: String,
        reason: String,
        details: String
    ): Result<Unit> = try {
        val uid = requireUid()
        val id = "rep_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        db.collection("reports").document(id).set(
            mapOf(
                "reporterUid" to uid,
                "targetUid" to targetUid,
                "targetUsername" to targetUsername.lowercase().take(24),
                "reason" to reason.trim().take(100),
                "details" to details.trim().take(1000),
                "status" to ReportStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "reports")
        Result.failure(e)
    }

    // --- APP RELEASES (ACTIVE ONLY FOR REGULAR USERS) ---

    fun observeActiveReleases(): Flow<List<AppRelease>> =
        db.collection("releases")
            .whereEqualTo("active", true)
            .snapshots()
            .map { snap ->
                snap.toObjects(AppRelease::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.versionCode }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsError ?: error, OperationType.LIST, "releases")
                throw error
            }

    // --- OWNER-ONLY ADMIN FUNCTIONS (ALL SERVER-ENFORCED BY firestore.rules) ---

    fun observeAllUsersForOwner(): Flow<List<UserProfile>> =
        db.collection("users").snapshots()
            .map { snap ->
                snap.documents.mapNotNull { document ->
                    document.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )?.takeIf { profile ->
                        profile.uid.isNotBlank() && profile.uid == document.id
                    }
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "users")
                throw error
            }

    fun observeAllReportsForOwner(): Flow<List<ReportItem>> =
        db.collection("reports").snapshots()
            .map { snap ->
                snap.toObjects(ReportItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "reports")
                throw error
            }

    fun observeAllReleasesForOwner(): Flow<List<AppRelease>> =
        db.collection("releases").snapshots()
            .map { snap ->
                snap.toObjects(AppRelease::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.versionCode }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "releases")
                throw error
            }

    fun observeAuditLogsForOwner(): Flow<List<AuditLog>> =
        db.collection("audit_logs").snapshots()
            .map { snap ->
                snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "audit_logs")
                throw error
            }

    fun observeOwnerMetrics(): Flow<List<OwnerMetric>> =
        db.collection("owner_metrics").snapshots()
            .map { snap ->
                snap.toObjects(OwnerMetric::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "owner_metrics")
                throw error
            }

    fun computeStats(
        users: List<UserProfile>,
        metrics: List<OwnerMetric>,
        reports: List<ReportItem>,
        releases: List<AppRelease>
    ): OwnerDashboardStats {
        val now = System.currentTimeMillis()
        val dayMs = 24L * 60L * 60L * 1000L
        return OwnerDashboardStats(
            totalUsers = users.size,
            activeUsers = users.count { it.online || ((now - (it.lastSeenAt?.toDate()?.time ?: 0L)) < dayMs) },
            newToday = users.count { (now - (it.createdAt?.toDate()?.time ?: 0L)) < dayMs },
            newWeek = users.count { (now - (it.createdAt?.toDate()?.time ?: 0L)) < 7L * dayMs },
            newMonth = users.count { (now - (it.createdAt?.toDate()?.time ?: 0L)) < 30L * dayMs },
            totalConversations = metrics.count { it.metricType == OwnerMetricType.CONVERSATION_CREATE.name },
            totalGroups = metrics.count { it.metricType == OwnerMetricType.GROUP_CREATE.name },
            totalMessages = metrics.count { it.metricType == OwnerMetricType.MESSAGE_SENT.name },
            totalVoice = metrics.count { it.metricType == OwnerMetricType.VOICE_SENT.name },
            totalMedia = metrics.count { it.metricType == OwnerMetricType.MEDIA_SENT.name },
            totalFiles = metrics.count { it.metricType == OwnerMetricType.FILE_SENT.name },
            totalStories = metrics.count { it.metricType == OwnerMetricType.STORY_POST.name },
            sendErrors = metrics.count { it.metricType == OwnerMetricType.SEND_ERROR.name },
            openReports = reports.count { it.status == ReportStatus.OPEN.name || it.status == ReportStatus.REVIEWING.name },
            totalReleases = releases.size
        )
    }

    suspend fun ownerSetUserStatus(targetUid: String, newStatus: AccountStatus): Result<Unit> = try {
        db.collection("users").document(targetUid).update(
            mapOf("accountStatus" to newStatus.name, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        repo.logAudit("USER_STATUS_${newStatus.name}", targetUid, AuditResult.SUCCESS, "Status updated to ${newStatus.name}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        repo.logAudit("USER_STATUS_${newStatus.name}", targetUid, AuditResult.DENIED, e.message.orEmpty())
        handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
        Result.failure(e)
    }

    suspend fun ownerUpdateReportStatus(reportId: String, status: ReportStatus): Result<Unit> = try {
        db.collection("reports").document(reportId).update(
            mapOf("status" to status.name, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        repo.logAudit("REPORT_${status.name}", reportId, AuditResult.SUCCESS, "Report marked ${status.name}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "reports/$reportId")
        Result.failure(e)
    }

    suspend fun ownerUpdateSystemConfig(config: SystemConfig, registrationOpen: Boolean): Result<Unit> = try {
        db.collection("system").document("config").set(
            mapOf(
                "maintenanceMode" to config.maintenanceMode,
                "maxFileSizeMb" to config.maxFileSizeMb.coerceIn(1L, 100L),
                "announcement" to config.announcement.trim().take(500),
                "minSupportedVersionCode" to config.minSupportedVersionCode.coerceAtLeast(1L),
                "latestVersionCode" to config.latestVersionCode.coerceAtLeast(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        db.collection("system").document("owner_lock").update(
            mapOf("registrationOpen" to registrationOpen, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        repo.logAudit("SYSTEM_CONFIG_UPDATE", "system/config", AuditResult.SUCCESS, "registrationOpen=$registrationOpen, maint=${config.maintenanceMode}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        repo.logAudit("SYSTEM_CONFIG_UPDATE", "system/config", AuditResult.DENIED, e.message.orEmpty())
        handleFirestoreError(e, OperationType.UPDATE, "system/config")
        Result.failure(e)
    }

    suspend fun ownerPublishRelease(
        versionCode: Long,
        versionName: String,
        changelog: String,
        downloadUrl: String,
        sha256: String,
        mandatory: Boolean
    ): Result<Unit> = try {
        val uid = requireUid()
        val id = "rel_v$versionCode"
        db.collection("releases").document(id).set(
            mapOf(
                "versionCode" to versionCode,
                "versionName" to versionName.trim().take(40),
                "changelog" to changelog.trim().take(2000),
                "downloadUrl" to downloadUrl.trim().take(1000),
                "sha256" to sha256.trim().take(128),
                "mandatory" to mandatory,
                "active" to true,
                "publishedByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        repo.logAudit("RELEASE_PUBLISH", id, AuditResult.SUCCESS, "Published $versionName ($versionCode)")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        repo.logAudit("RELEASE_PUBLISH", "rel_v$versionCode", AuditResult.DENIED, e.message.orEmpty())
        handleFirestoreError(e, OperationType.CREATE, "releases")
        Result.failure(e)
    }

    suspend fun ownerToggleReleaseActive(release: AppRelease): Result<Unit> = try {
        val next = !release.active
        db.collection("releases").document(release.id).update(
            mapOf("active" to next, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        repo.logAudit(if (next) "RELEASE_ENABLE" else "RELEASE_PAUSE", release.id, AuditResult.SUCCESS, "active=$next")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "releases/${release.id}")
        Result.failure(e)
    }

    // --- VERIFIED BLUE-TICK REGISTRY (OWNER-ONLY WRITE, ZERO SELF-VERIFICATION) ---

    fun observeVerifiedRegistry(): Flow<VerifiedRegistry> =
        db.collection("system").document("verified_registry").snapshots()
            .map { snap ->
                if (!snap.exists()) VerifiedRegistry()
                else snap.toObject(VerifiedRegistry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: VerifiedRegistry()
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsError ?: error, OperationType.GET, "system/verified_registry")
                throw error
            }

    suspend fun ownerSetUserVerified(
        targetUid: String,
        targetUsername: String,
        verified: Boolean,
        ownerUid: String
    ): Result<Unit> = try {
        if (targetUid == ownerUid && !verified) {
            return Result.failure(IllegalStateException("لا يمكن إزالة التوثيق عن حساب المالك الأصلي"))
        }
        val cleanUname = normalizeUsername(targetUsername)
        val ref = db.collection("system").document("verified_registry")
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            val cur = snap.toObject(VerifiedRegistry::class.java) ?: VerifiedRegistry()
            val uids = cur.verifiedUids.filter { it.isNotBlank() }.toMutableSet()
            val names = cur.verifiedUsernames.map { normalizeUsername(it) }.filter { it.isNotBlank() }.toMutableSet()
            if (verified) {
                uids.add(targetUid)
                if (cleanUname.length >= 3) names.add(cleanUname)
            } else {
                uids.remove(targetUid)
                if (cleanUname.isNotBlank()) names.remove(cleanUname)
            }
            tx.set(
                ref,
                mapOf(
                    "verifiedUids" to uids.toList().take(500),
                    "verifiedUsernames" to names.toList().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        repo.logAudit(
            if (verified) "USER_VERIFY" else "USER_UNVERIFY",
            targetUid,
            AuditResult.SUCCESS,
            "${if (verified) "Verified" else "Unverified"} @$cleanUname"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        repo.logAudit(
            if (verified) "USER_VERIFY" else "USER_UNVERIFY",
            targetUid,
            AuditResult.DENIED,
            e.message.orEmpty()
        )
        handleFirestoreError(e, OperationType.UPDATE, "system/verified_registry")
        Result.failure(e)
    }
}
