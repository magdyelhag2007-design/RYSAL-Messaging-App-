package com.example.data.firebase

import android.content.Context
import android.os.Build
import com.example.R
import com.example.data.local.CachedConversationEntity
import com.example.data.local.PendingOutgoingEntity
import com.example.data.local.RysalCacheDao
import com.example.data.model.AccountStatus
import com.example.data.model.AuditResult
import com.example.data.model.ChatMessage
import com.example.data.model.ContactEntry
import com.example.data.model.ContactRelation
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.FriendRequest
import com.example.data.model.FriendRequestStatus
import com.example.data.model.MessageStatus
import com.example.data.model.MessageType
import com.example.data.model.OwnerLock
import com.example.data.model.OwnerMetricType
import com.example.data.model.PrivacyLevel
import com.example.data.model.SystemConfig
import com.example.data.model.UserAvatar
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.UserSession
import com.example.data.model.UsernameIndex
import com.example.data.model.directConversationId
import com.example.data.model.isValidUsernameFormat
import com.example.data.model.normalizeUsername
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class RysalRepository(
    val db: FirebaseFirestore,
    private val cacheDao: RysalCacheDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context, cacheDao: RysalCacheDao) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        cacheDao
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    // --- OWNER LOCK & SYSTEM CONFIG ---

    fun observeOwnerLock(): Flow<OwnerLock?> =
        db.collection("system").document("owner_lock").snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(OwnerLock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsError ?: error, OperationType.GET, "system/owner_lock")
                throw error
            }

    fun observeSystemConfig(): Flow<SystemConfig?> =
        db.collection("system").document("config").snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(SystemConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsError ?: error, OperationType.GET, "system/config")
                throw error
            }

    suspend fun getOwnerLockOnce(): Result<OwnerLock?> = runCatching {
        requireUid()
        val snap = db.collection("system").document("owner_lock").get().await()
        if (!snap.exists()) null
        else snap.toObject(OwnerLock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }.onFailure { if (it is CancellationException) throw it; handleFirestoreError(it, OperationType.GET, "system/owner_lock") }

    // --- USER PROFILE & ATOMIC FIRST-OWNER BOOTSTRAP ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        combine(
            db.collection("users").document(uid).snapshots(),
            db.collection("userAvatars").document(uid).snapshots()
        ) { profileSnap, avatarSnap ->
            if (!profileSnap.exists()) {
                null
            } else {
                profileSnap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.takeIf { it.uid == uid }?.copy(
                    avatarInline = avatarSnap.getString("imageBase64")
                        ?: profileSnap.getString("avatarInline")
                )
            }
        }.catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            if (auth.currentUser?.uid == uid) {
                handleFirestoreError(fsError ?: error, OperationType.GET, "users/$uid")
            }
            throw error
        }

    companion object {
        const val DESIGNATED_OWNER_EMAIL = "magdyelhaag2@gmail.com"
    }

    /**
     * Atomically creates profile. NO role is accepted from the UI.
     * The server assigns OWNER strictly ONCE to the verified designated owner email
     * with public registration CLOSED (registrationOpen = false) until explicitly opened
     * from inside the Owner Panel. Every subsequent account gets USER only.
     */
    suspend fun completeOnboarding(
        rawUsername: String,
        displayName: String,
        bio: String,
        appVersionCode: Long = 1L
    ): Result<UserRole> {
        val cleanUsername = normalizeUsername(rawUsername)
        val trimmedName = displayName.trim().take(60)
        val trimmedBio = bio.trim().take(200)
        if (!isValidUsernameFormat(cleanUsername)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم يجب أن يكون 3-24 حرفًا إنجليزيًا صغيرًا أو أرقام أو _"))
        }
        if (trimmedName.isBlank()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال الاسم الظاهر"))
        }
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Authentication required.")
            val uid = user.uid
            val email = user.email.orEmpty()
            val emailVerified = user.isEmailVerified

            val lockSnap = db.collection("system").document("owner_lock").get().await()
            val lockExists = lockSnap.exists()
            val isDesignated = emailVerified && email.equals(DESIGNATED_OWNER_EMAIL, ignoreCase = true)

            if (!lockExists && !isDesignated) {
                return Result.failure(IllegalStateException("التسجيل غير متاح حاليًا."))
            }
            if (lockExists && lockSnap.getBoolean("registrationOpen") != true) {
                return Result.failure(IllegalStateException("التسجيل مغلق مؤقتًا. يرجى المحاولة لاحقًا."))
            }

            // Check username availability first
            val unameRef = db.collection("usernames").document(cleanUsername)
            val existingUname = unameRef.get().await()
            if (existingUname.exists() && existingUname.getString("uid") != uid) {
                return Result.failure(IllegalStateException("اسم المستخدم @$cleanUsername محجوز بالفعل"))
            }

            val shouldBootstrapOwner = !lockExists && isDesignated
            val role = if (shouldBootstrapOwner) UserRole.OWNER else UserRole.USER
            val batch = db.batch()
            if (shouldBootstrapOwner) {
                val lockRef = db.collection("system").document("owner_lock")
                batch.set(
                    lockRef,
                    mapOf(
                        "ownerUid" to uid,
                        "ownerUsername" to cleanUsername,
                        "registrationOpen" to false, // Keep closed until Magdy explicitly opens it from inside the panel!
                        "establishedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val userRef = db.collection("users").document(uid)
            batch.set(
                userRef,
                mapOf(
                    "uid" to uid,
                    "username" to cleanUsername,
                    "displayName" to trimmedName,
                    "bio" to trimmedBio,
                    "role" to role.name,
                    "accountStatus" to AccountStatus.ACTIVE.name,
                    "privacyLastSeen" to PrivacyLevel.FRIENDS.name,
                    "privacyPhoto" to PrivacyLevel.EVERYONE.name,
                    "privacyStories" to PrivacyLevel.FRIENDS.name,
                    "online" to true,
                    "appVersionCode" to appVersionCode,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                unameRef,
                mapOf(
                    "uid" to uid,
                    "username" to cleanUsername,
                    "displayName" to trimmedName,
                    "bio" to trimmedBio,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val privateRef = userRef.collection("private").document("account")
            batch.set(
                privateRef,
                mapOf(
                    "uid" to uid,
                    "email" to email.take(200),
                    "emailVerified" to emailVerified,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()

            if (shouldBootstrapOwner) {
                db.collection("system").document("config").set(
                    mapOf(
                        "maintenanceMode" to false,
                        "maxFileSizeMb" to 25L,
                        "announcement" to "",
                        "minSupportedVersionCode" to 1L,
                        "latestVersionCode" to appVersionCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logAudit("OWNER_BOOTSTRAP", uid, AuditResult.SUCCESS, "Sole OWNER established with registration closed: @$cleanUsername")
            }
            recordMetric(OwnerMetricType.USER_JOIN)
            Result.success(role)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/onboarding")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String,
        username: String,
        avatarInline: String? = null
    ): Result<Unit> {
        val trimmedName = displayName.trim().take(60)
        val trimmedBio = bio.trim().take(200)

        if (trimmedName.isBlank()) {
            return Result.failure(IllegalArgumentException("الاسم مطلوب"))
        }
        if (!isValidUsernameFormat(username)) {
            return Result.failure(IllegalArgumentException("اسم المستخدم يجب أن يكون 3-24 حرفًا إنجليزيًا صغيرًا أو أرقام أو _"))
        }
        val newUsername = normalizeUsername(username)

        if (avatarInline != null && avatarInline.length > 120_000) {
            return Result.failure(IllegalArgumentException("حجم الصورة أكبر من الحد المسموح بعد الضغط"))
        }

        return try {
            val uid = requireUid()
            val userRef = db.collection("users").document(uid)
            val lockRef = db.collection("system").document("owner_lock")
            val usernames = db.collection("usernames")
            val avatarRef = db.collection("userAvatars").document(uid)

            db.runTransaction { transaction ->
                val userSnapshot = transaction.get(userRef)
                val lockSnapshot = transaction.get(lockRef)

                if (!userSnapshot.exists() || userSnapshot.getString("uid") != uid) {
                    throw IllegalStateException("تعذر العثور على ملفك الشخصي")
                }

                val oldUsername = normalizeUsername(userSnapshot.getString("username").orEmpty())
                if (!isValidUsernameFormat(oldUsername)) {
                    throw IllegalStateException("اسم المستخدم الحالي غير صالح؛ يرجى التواصل مع الدعم")
                }

                val oldIndexRef = usernames.document(oldUsername)
                val newIndexRef = usernames.document(newUsername)
                val oldIndexSnapshot = transaction.get(oldIndexRef)
                val newIndexSnapshot = if (newUsername == oldUsername) {
                    oldIndexSnapshot
                } else {
                    transaction.get(newIndexRef)
                }
                val avatarSnapshot = transaction.get(avatarRef)

                if (!oldIndexSnapshot.exists() || oldIndexSnapshot.getString("uid") != uid) {
                    throw IllegalStateException("تعذر التحقق من حجز اسم المستخدم الحالي")
                }
                if (newUsername != oldUsername && newIndexSnapshot.exists()) {
                    throw IllegalStateException("اسم المستخدم محجوز بالفعل، اختر اسمًا آخر")
                }

                val now = FieldValue.serverTimestamp()

                val profilePayload = mutableMapOf<String, Any>(
                    "username" to newUsername,
                    "displayName" to trimmedName,
                    "bio" to trimmedBio,
                    "updatedAt" to now
                )
                profilePayload["avatarInline"] = FieldValue.delete()

                val indexPayload = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "username" to newUsername,
                    "displayName" to trimmedName,
                    "bio" to trimmedBio,
                    "createdAt" to (
                        oldIndexSnapshot.get("createdAt")
                            ?: userSnapshot.get("createdAt")
                            ?: FieldValue.serverTimestamp()
                    ),
                    "updatedAt" to now
                )

                val preservedAvatar = avatarInline
                    ?: userSnapshot.getString("avatarInline")
                    ?: oldIndexSnapshot.getString("avatarInline")
                    ?: avatarSnapshot.getString("imageBase64")

                transaction.update(userRef, profilePayload)

                if (preservedAvatar != null) {
                    transaction.set(
                        avatarRef,
                        mapOf(
                            "uid" to uid,
                            "imageBase64" to preservedAvatar,
                            "revision" to ((avatarSnapshot.getLong("revision") ?: 0L) + 1L),
                            "updatedAt" to now
                        )
                    )
                }

                if (newUsername == oldUsername) {
                    val indexUpdate = mutableMapOf<String, Any>(
                        "displayName" to trimmedName,
                        "bio" to trimmedBio,
                        "updatedAt" to now
                    )
                    indexUpdate["avatarInline"] = FieldValue.delete()
                    transaction.update(oldIndexRef, indexUpdate)
                } else {
                    transaction.set(newIndexRef, indexPayload)
                    transaction.delete(oldIndexRef)

                    if (lockSnapshot.exists() && lockSnapshot.getString("ownerUid") == uid) {
                        transaction.update(
                            lockRef,
                            mapOf(
                                "ownerUsername" to newUsername,
                                "updatedAt" to now
                            )
                        )
                    }
                }

                Unit
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/profile")
            Result.failure(e)
        }
    }

    suspend fun updatePrivacy(
        lastSeen: PrivacyLevel,
        photo: PrivacyLevel,
        stories: PrivacyLevel
    ): Result<Unit> = try {
        val uid = requireUid()
        val userRef = db.collection("users").document(uid)
        val avatarRef = db.collection("userAvatars").document(uid)
        val privacyUpdates = mapOf(
                "privacyLastSeen" to lastSeen.name,
                "privacyPhoto" to photo.name,
                "privacyStories" to stories.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        db.runTransaction { transaction ->
            val userSnapshot = transaction.get(userRef)
            val avatarSnapshot = transaction.get(avatarRef)
            transaction.update(userRef, privacyUpdates)

            if (userSnapshot.getString("privacyPhoto") != photo.name && avatarSnapshot.exists()) {
                val revision = avatarSnapshot.getLong("revision") ?: 0L
                transaction.update(
                    avatarRef,
                    mapOf(
                        "revision" to (revision + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            Unit
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/privacy")
        Result.failure(e)
    }

    suspend fun updatePresence(online: Boolean): Result<Unit> = try {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        db.collection("users").document(uid).update(
            mapOf(
                "online" to online,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Non-fatal presence update
        Result.failure(e)
    }

    // --- SESSIONS (REMOTE SIGN-OUT) ---

    suspend fun registerSession(sessionId: String, appVersionCode: Long = 1L): Result<Unit> = try {
        val uid = requireUid()
        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80).ifBlank { "Android Device" }
        val ref = db.collection("users").document(uid).collection("sessions").document(sessionId)
        val snap = ref.get().await()
        if (snap.exists()) {
            ref.update(
                mapOf(
                    "deviceName" to deviceName,
                    "appVersionCode" to appVersionCode,
                    "revoked" to false,
                    "lastActiveAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            ref.set(
                mapOf(
                    "uid" to uid,
                    "deviceName" to deviceName,
                    "platform" to "Android",
                    "appVersionCode" to appVersionCode,
                    "revoked" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/sessions")
        Result.failure(e)
    }

    fun observeSessions(uid: String): Flow<List<UserSession>> =
        db.collection("users").document(uid).collection("sessions").snapshots()
            .map { it.toObjects(UserSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, "users/$uid/sessions")
                throw error
            }

    suspend fun revokeSession(sessionId: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("users").document(uid).collection("sessions").document(sessionId)
            .update(mapOf("revoked" to true, "lastActiveAt" to FieldValue.serverTimestamp()))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/sessions/$sessionId")
        Result.failure(e)
    }

    suspend fun revokeOtherSessions(currentSessionId: String): Result<Int> = try {
        val uid = requireUid()
        val snap = db.collection("users").document(uid).collection("sessions").get().await()
        val batch = db.batch()
        var count = 0
        for (doc in snap.documents) {
            if (doc.id != currentSessionId && doc.getBoolean("revoked") != true) {
                batch.update(doc.reference, mapOf("revoked" to true, "lastActiveAt" to FieldValue.serverTimestamp()))
                count++
            }
        }
        if (count > 0) batch.commit().await()
        Result.success(count)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/sessions")
        Result.failure(e)
    }

    // --- EXACT @USERNAME SEARCH ONLY (ZERO LISTING / ZERO SUGGESTIONS) ---

    suspend fun findUserByExactUsername(rawUsername: String): Result<UsernameIndex?> {
        val clean = normalizeUsername(rawUsername)
        if (!isValidUsernameFormat(clean)) {
            return Result.failure(IllegalArgumentException("أدخل اسم مستخدم صالح (3-24 حرفًا إنجليزيًا/أرقام/_)"))
        }
        return try {
            requireUid()
            val snap = db.collection("usernames").document(clean).get().await()
            if (!snap.exists()) Result.success(null)
            else Result.success(snap.toObject(UsernameIndex::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "usernames/$clean")
            Result.failure(e)
        }
    }

    // --- FRIEND REQUESTS & CONTACTS ---

    fun observeFriendRequests(uid: String): Flow<List<FriendRequest>> =
        db.collection("friend_requests")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, "friend_requests")
                throw error
            }

    fun observeContacts(uid: String): Flow<List<ContactEntry>> =
        db.collection("users").document(uid).collection("contacts")
            .snapshots()
            .map { snap ->
                snap.toObjects(ContactEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.friendDisplayName.lowercase() }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, "users/$uid/contacts")
                throw error
            }

    suspend fun sendFriendRequest(me: UserProfile, target: UsernameIndex): Result<Unit> = try {
        val uid = requireUid()
        if (target.uid == uid) return Result.failure(IllegalArgumentException("لا يمكنك إضافة نفسك"))

        // Prevent sending request to an existing friend
        val contactSnap = db.collection("users").document(uid)
            .collection("contacts").document(target.uid).get().await()
        if (contactSnap.exists()) {
            val relation = contactSnap.getString("relation")
            return if (relation == ContactRelation.BLOCKED.name) {
                Result.failure(IllegalStateException("هذا المستخدم محظور في قائمتك — ألغِ الحظر أولًا"))
            } else {
                Result.failure(IllegalStateException("أنتما أصدقاء بالفعل"))
            }
        }

        // Check if target already sent a pending request to me (reverse ID)
        val reverseRef = db.collection("friend_requests").document("${target.uid}_${uid}")
        val reverseSnap = reverseRef.get().await()
        if (reverseSnap.exists()) {
            val revStatus = reverseSnap.getString("status")
            if (revStatus == FriendRequestStatus.PENDING.name) {
                return Result.failure(IllegalStateException("لديك طلب صداقة وارد من @${target.username} بالفعل — اقبله من قسم الطلبات الواردة"))
            }
            if (revStatus == FriendRequestStatus.ACCEPTED.name) {
                return Result.failure(IllegalStateException("أنتما أصدقاء بالفعل"))
            }
        }

        val reqId = "${uid}_${target.uid}"
        val ref = db.collection("friend_requests").document(reqId)
        val existing = ref.get().await()
        if (existing.exists()) {
            val status = existing.getString("status")
            if (status == FriendRequestStatus.PENDING.name) {
                return Result.failure(IllegalStateException("تم إرسال طلب صداقة مسبقًا وينتظر القبول"))
            }
            if (status == FriendRequestStatus.ACCEPTED.name) {
                return Result.failure(IllegalStateException("أنتما أصدقاء بالفعل"))
            }
            ref.update(mapOf("status" to FriendRequestStatus.PENDING.name, "updatedAt" to FieldValue.serverTimestamp())).await()
        } else {
            ref.set(
                mapOf(
                    "fromUid" to uid,
                    "toUid" to target.uid,
                    "fromUsername" to me.username,
                    "fromDisplayName" to me.displayName,
                    "toUsername" to target.username,
                    "toDisplayName" to target.displayName,
                    "status" to FriendRequestStatus.PENDING.name,
                    "memberUids" to listOf(uid, target.uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "friend_requests")
        Result.failure(e)
    }

    suspend fun respondToFriendRequest(request: FriendRequest, accept: Boolean): Result<Unit> = try {
        val uid = requireUid()
        if (request.toUid != uid) return Result.failure(IllegalStateException("غير مصرح"))
        val batch = db.batch()
        val reqRef = db.collection("friend_requests").document(request.id)
        val newStatus = if (accept) FriendRequestStatus.ACCEPTED.name else FriendRequestStatus.REJECTED.name
        batch.update(reqRef, mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp()))
        if (accept) {
            val myContactRef = db.collection("users").document(uid).collection("contacts").document(request.fromUid)
            batch.set(
                myContactRef,
                mapOf(
                    "ownerUid" to uid,
                    "friendUid" to request.fromUid,
                    "friendUsername" to request.fromUsername,
                    "friendDisplayName" to request.fromDisplayName,
                    "relation" to ContactRelation.FRIEND.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val peerContactRef = db.collection("users").document(request.fromUid).collection("contacts").document(uid)
            batch.set(
                peerContactRef,
                mapOf(
                    "ownerUid" to request.fromUid,
                    "friendUid" to uid,
                    "friendUsername" to request.toUsername,
                    "friendDisplayName" to request.toDisplayName,
                    "relation" to ContactRelation.FRIEND.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "friend_requests/${request.id}")
        Result.failure(e)
    }

    suspend fun setContactRelation(contact: ContactEntry, relation: ContactRelation): Result<Unit> = try {
        val uid = requireUid()
        db.collection("users").document(uid).collection("contacts").document(contact.friendUid)
            .update(mapOf("relation" to relation.name, "updatedAt" to FieldValue.serverTimestamp()))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/contacts")
        Result.failure(e)
    }

    suspend fun removeContact(friendUid: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("users").document(uid).collection("contacts").document(friendUid).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/contacts/$friendUid")
        Result.failure(e)
    }

    // --- CONVERSATIONS & GROUPS ---

    fun observeConversations(uid: String): Flow<List<Conversation>> =
        db.collection("conversations")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<Conversation> { uid in it.pinnedBy }
                            .thenByDescending { it.lastMessageAt?.toDate()?.time ?: 0L }
                    )
                // Cache locally in Room for instant offline viewing
                cacheDao.upsertConversations(
                    list.map { c ->
                        CachedConversationEntity(
                            id = c.id,
                            type = c.type,
                            title = c.displayTitle(uid),
                            lastMessageText = c.lastMessageText,
                            lastMessageType = c.lastMessageType,
                            lastMessageAtMs = c.lastMessageAt?.toDate()?.time ?: 0L,
                            pinned = uid in c.pinnedBy,
                            archived = uid in c.archivedBy,
                            muted = uid in c.mutedBy
                        )
                    }
                )
                list
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, "conversations")
                throw error
            }

    suspend fun getOrCreateDirectConversation(me: UserProfile, friend: ContactEntry): Result<Conversation> = try {
        val uid = requireUid()
        val convId = directConversationId(uid, friend.friendUid)
        val ref = db.collection("conversations").document(convId)
        val snap = ref.get().await()
        if (snap.exists()) {
            val conv = snap.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)!!
            Result.success(conv)
        } else {
            val members = listOf(uid, friend.friendUid).sorted()
            val payload = mapOf(
                "type" to ConversationType.DIRECT.name,
                "memberUids" to members,
                "adminUids" to members,
                "ownerUid" to uid,
                "title" to "",
                "description" to "",
                "inviteCode" to "",
                "participantNames" to mapOf(uid to me.displayName, friend.friendUid to friend.friendDisplayName),
                "participantUsernames" to mapOf(uid to me.username, friend.friendUid to friend.friendUsername),
                "lastMessageText" to "",
                "lastMessageType" to MessageType.TEXT.name,
                "lastMessageSenderUid" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "archivedBy" to emptyList<String>(),
                "mutedBy" to emptyList<String>(),
                "pinnedBy" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            recordMetric(OwnerMetricType.CONVERSATION_CREATE)
            val created = ref.get().await().toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)!!
            Result.success(created)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "conversations")
        Result.failure(e)
    }

    suspend fun createGroup(
        me: UserProfile,
        title: String,
        description: String,
        selectedFriends: List<ContactEntry>
    ): Result<Conversation> {
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("أدخل اسم المجموعة"))
        return try {
            val uid = requireUid()
            val convId = "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val inviteCode = UUID.randomUUID().toString().replace("-", "").take(10).uppercase()
            val memberUids = (listOf(uid) + selectedFriends.map { it.friendUid }).distinct().take(50)
            val namesMap = mutableMapOf(uid to me.displayName)
            val usernamesMap = mutableMapOf(uid to me.username)
            selectedFriends.forEach {
                namesMap[it.friendUid] = it.friendDisplayName
                usernamesMap[it.friendUid] = it.friendUsername
            }
            val ref = db.collection("conversations").document(convId)
            ref.set(
                mapOf(
                    "type" to ConversationType.GROUP.name,
                    "memberUids" to memberUids,
                    "adminUids" to listOf(uid),
                    "ownerUid" to uid,
                    "title" to cleanTitle,
                    "description" to description.trim().take(300),
                    "inviteCode" to inviteCode,
                    "participantNames" to namesMap,
                    "participantUsernames" to usernamesMap,
                    "lastMessageText" to "تم إنشاء المجموعة",
                    "lastMessageType" to MessageType.SYSTEM.name,
                    "lastMessageSenderUid" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "archivedBy" to emptyList<String>(),
                    "mutedBy" to emptyList<String>(),
                    "pinnedBy" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recordMetric(OwnerMetricType.GROUP_CREATE)
            val created = ref.get().await().toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)!!
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/group")
            Result.failure(e)
        }
    }

    suspend fun toggleConversationFlag(conv: Conversation, field: String): Result<Unit> = try {
        val uid = requireUid()
        val current = when (field) {
            "pinnedBy" -> conv.pinnedBy
            "archivedBy" -> conv.archivedBy
            "mutedBy" -> conv.mutedBy
            else -> return Result.failure(IllegalArgumentException("Unknown flag"))
        }
        val next = if (uid in current) current - uid else current + uid
        db.collection("conversations").document(conv.id)
            .update(mapOf(field to next, "updatedAt" to FieldValue.serverTimestamp()))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}")
        Result.failure(e)
    }

    suspend fun updateTyping(conversationId: String, typing: Boolean): Result<Unit> = try {
        val uid = requireUid()
        val payload = if (typing) {
            mapOf("typingUid" to uid, "typingUpdatedAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp())
        } else {
            mapOf("typingUid" to "", "typingUpdatedAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp())
        }
        db.collection("conversations").document(conversationId).update(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateGroupInfo(conv: Conversation, title: String, description: String): Result<Unit> = try {
        db.collection("conversations").document(conv.id).update(
            mapOf(
                "title" to title.trim().take(80),
                "description" to description.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}")
        Result.failure(e)
    }

    suspend fun leaveGroup(conv: Conversation): Result<Unit> = try {
        val uid = requireUid()
        if (conv.memberUids.size <= 1) {
            return Result.failure(IllegalStateException("أنت العضو الوحيد — يمكنك حذف المجموعة بدل المغادرة"))
        }
        val nextAdmins = conv.adminUids.filter { it != uid }.ifEmpty {
            listOf(conv.memberUids.first { it != uid })
        }
        db.collection("conversations").document(conv.id).update(
            mapOf(
                "memberUids" to conv.memberUids.filter { it != uid },
                "adminUids" to nextAdmins,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}")
        Result.failure(e)
    }

    suspend fun deleteGroup(conv: Conversation): Result<Unit> = try {
        db.collection("conversations").document(conv.id).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "conversations/${conv.id}")
        Result.failure(e)
    }

    // --- MESSAGES WITH UUID IDEMPOTENCY, OFFLINE QUEUE & DELIVERY/READ RECEIPTS ---

    fun observeMessages(conversationId: String, currentUid: String): Flow<List<ChatMessage>> =
        db.collection("conversations").document(conversationId).collection("messages")
            .whereArrayContains("memberUids", currentUid)
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                val list = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filterNot { isHiddenSystemMessage(it) }
                    .filter { m -> m.expiresAtMs == null || m.expiresAtMs <= 0L || m.expiresAtMs > nowMs }
                    .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                // Persist messages locally in Room so history remains readable offline / after restart
                cacheDao.upsertMessages(
                    list.map { m ->
                        com.example.data.local.CachedMessageEntity(
                            id = m.id,
                            conversationId = m.conversationId,
                            senderUid = m.senderUid,
                            senderName = m.senderName,
                            text = if (m.deletedForAll) "" else m.text,
                            type = m.type,
                            status = m.status,
                            createdAtMs = m.createdAt?.toDate()?.time ?: 0L,
                            voiceDurationSec = m.voiceDurationSec ?: 0L,
                            attachmentName = m.attachmentName.orEmpty(),
                            pendingUpload = false,
                            retryCount = 0
                        )
                    }
                )
                list
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(fsError ?: error, OperationType.LIST, "conversations/$conversationId/messages")
                }
                throw error
            }

    fun observePendingForConversation(conversationId: String): Flow<List<PendingOutgoingEntity>> =
        cacheDao.observePendingForConversation(conversationId)

    suspend fun enqueueAndSendMessage(
        conv: Conversation,
        me: UserProfile,
        text: String,
        type: MessageType = MessageType.TEXT,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false,
        mediaInlineData: String? = null,
        voiceDurationSec: Long? = null,
        waveform: List<Int>? = null,
        attachmentName: String? = null,
        attachmentMime: String? = null,
        attachmentSizeBytes: Long? = null,
        existingMessageId: String? = null,
        topicId: String? = null,
        isAnnouncement: Boolean = false
    ): Result<String> {
        val uid = try { requireUid() } catch (e: Exception) { return Result.failure(e) }
        val messageId = existingMessageId ?: "msg_${UUID.randomUUID().toString().replace("-", "")}"
        val cleanText = text.trim().take(4000)

        // Persist in Room offline queue FIRST so zero messages can ever be lost!
        val pending = PendingOutgoingEntity(
            messageId = messageId,
            conversationId = conv.id,
            senderUid = uid,
            senderName = me.displayName,
            memberUidsCsv = conv.memberUids.joinToString(","),
            text = cleanText,
            type = type.name,
            replyToId = replyTo?.id,
            replyToText = replyTo?.text?.take(300),
            replyToSender = replyTo?.senderName?.take(60),
            forwarded = forwarded,
            mediaInlineData = mediaInlineData,
            voiceDurationSec = voiceDurationSec,
            waveformCsv = waveform?.take(64)?.joinToString(","),
            attachmentName = attachmentName?.take(120),
            attachmentMime = attachmentMime?.take(100),
            attachmentSizeBytes = attachmentSizeBytes,
            createdAtMs = System.currentTimeMillis(),
            failed = false,
            retryCount = 0
        )
        cacheDao.upsertPending(pending)

        val expiresAtMs = if (conv.disappearingTtlSec > 0L) {
            System.currentTimeMillis() + conv.disappearingTtlSec * 1000L
        } else null

        return flushPendingMessage(
            pending = pending,
            expiresAtMs = expiresAtMs,
            topicId = topicId,
            isAnnouncement = isAnnouncement
        )
    }

    suspend fun flushPendingMessage(
        pending: PendingOutgoingEntity,
        expiresAtMs: Long? = null,
        topicId: String? = null,
        isAnnouncement: Boolean = false
    ): Result<String> {
        val members = pending.memberUidsCsv.split(",").filter { it.isNotBlank() }
        val msgRef = db.collection("conversations").document(pending.conversationId)
            .collection("messages").document(pending.messageId)
        val convRef = db.collection("conversations").document(pending.conversationId)
        return try {
            val payload = mutableMapOf<String, Any?>(
                "conversationId" to pending.conversationId,
                "senderUid" to pending.senderUid,
                "senderName" to pending.senderName.take(60),
                "memberUids" to members,
                "text" to pending.text.take(4000),
                "type" to pending.type,
                "status" to MessageStatus.SENT.name,
                "replyToId" to pending.replyToId,
                "replyToText" to pending.replyToText,
                "replyToSender" to pending.replyToSender,
                "forwarded" to pending.forwarded,
                "edited" to false,
                "pinned" to false,
                "deletedForAll" to false,
                "deletedForUids" to emptyList<String>(),
                "deliveredToUids" to emptyList<String>(),
                "readByUids" to emptyList<String>(),
                "attachmentName" to pending.attachmentName,
                "attachmentMime" to pending.attachmentMime,
                "attachmentSizeBytes" to pending.attachmentSizeBytes,
                "mediaInlineData" to pending.mediaInlineData,
                "voiceDurationSec" to pending.voiceDurationSec,
                "waveform" to pending.waveformCsv?.split(",")?.mapNotNull { it.toLongOrNull() },
                "expiresAtMs" to expiresAtMs,
                "editHistory" to emptyList<String>(),
                "reactions" to emptyMap<String, String>(),
                "reactionNames" to emptyMap<String, String>(),
                "topicId" to topicId,
                "isAnnouncement" to isAnnouncement,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val preview = when (pending.type) {
                MessageType.VOICE.name -> "رسالة صوتية (${pending.voiceDurationSec ?: 0}ث)"
                MessageType.IMAGE.name -> "صورة"
                MessageType.VIDEO.name -> "فيديو"
                MessageType.FILE.name -> pending.attachmentName ?: "ملف"
                else -> pending.text.take(200)
            }

            // Use set with deterministic messageId (idempotent retry — never duplicates!)
            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                convRef,
                mapOf(
                    "lastMessageText" to preview.take(240),
                    "lastMessageType" to pending.type,
                    "lastMessageSenderUid" to pending.senderUid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUid" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            cacheDao.deletePending(pending.messageId)

            val metric = when (pending.type) {
                MessageType.VOICE.name -> OwnerMetricType.VOICE_SENT
                MessageType.IMAGE.name, MessageType.VIDEO.name -> OwnerMetricType.MEDIA_SENT
                MessageType.FILE.name -> OwnerMetricType.FILE_SENT
                else -> OwnerMetricType.MESSAGE_SENT
            }
            recordMetric(metric)
            Result.success(pending.messageId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cacheDao.markPendingFailure(pending.messageId, failed = true)
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            recordMetric(OwnerMetricType.SEND_ERROR)
            Result.failure(e)
        }
    }

    suspend fun flushAllPendingMessages(): Int {
        val all = cacheDao.getAllPendingOutgoing()
        var flushed = 0
        for (item in all) {
            if (flushPendingMessage(item).isSuccess) flushed++
        }
        return flushed
    }

    suspend fun markMessagesDeliveredAndRead(
        conversationId: String,
        messages: List<ChatMessage>,
        markRead: Boolean
    ) {
        val uid = auth.currentUser?.uid ?: return
        val toUpdate = messages.filter {
            !isHiddenSystemMessage(it) &&
                it.senderUid != uid && !it.deletedForAll &&
                ((uid !in it.deliveredToUids) || (markRead && uid !in it.readByUids))
        }.take(25)
        if (toUpdate.isEmpty()) return
        try {
            val batch = db.batch()
            for (msg in toUpdate) {
                val delivered = (msg.deliveredToUids + uid).distinct().take(50)
                val read = if (markRead) (msg.readByUids + uid).distinct().take(50) else msg.readByUids
                val newStatus = if (read.isNotEmpty()) MessageStatus.READ.name else MessageStatus.DELIVERED.name
                val ref = db.collection("conversations").document(conversationId)
                    .collection("messages").document(msg.id)
                batch.update(
                    ref,
                    mapOf(
                        "deliveredToUids" to delivered,
                        "readByUids" to read,
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Safe ignore during teardown
        }
    }

    suspend fun editMessage(conversationId: String, messageId: String, newText: String): Result<Unit> = try {
        db.collection("conversations").document(conversationId).collection("messages").document(messageId)
            .update(
                mapOf(
                    "text" to newText.trim().take(4000),
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "messages/$messageId")
        Result.failure(e)
    }

    suspend fun deleteMessageForAll(conversationId: String, messageId: String): Result<Unit> = try {
        db.collection("conversations").document(conversationId).collection("messages").document(messageId)
            .update(
                mapOf(
                    "text" to "",
                    "deletedForAll" to true,
                    "mediaInlineData" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "messages/$messageId")
        Result.failure(e)
    }

    suspend fun deleteMessageForMe(conversationId: String, msg: ChatMessage): Result<Unit> = try {
        val uid = requireUid()
        db.collection("conversations").document(conversationId).collection("messages").document(msg.id)
            .update(
                mapOf(
                    "deletedForUids" to (msg.deletedForUids + uid).distinct().take(50),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "messages/${msg.id}")
        Result.failure(e)
    }

    suspend fun togglePinMessage(conversationId: String, msg: ChatMessage): Result<Unit> = try {
        val nextPin = !msg.pinned
        db.collection("conversations").document(conversationId).collection("messages").document(msg.id)
            .update(mapOf("pinned" to nextPin, "updatedAt" to FieldValue.serverTimestamp()))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "messages/${msg.id}")
        Result.failure(e)
    }

    suspend fun recordMetric(type: OwnerMetricType) {
        try {
            val uid = auth.currentUser?.uid ?: return
            db.collection("owner_metrics").document("m_${UUID.randomUUID().toString().replace("-", "").take(20)}")
                .set(
                    mapOf(
                        "actorUid" to uid,
                        "metricType" to type.name,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        } catch (_: Exception) {
            // Non-blocking analytics
        }
    }

    suspend fun logAudit(action: String, targetId: String, result: AuditResult, details: String) {
        try {
            val uid = auth.currentUser?.uid ?: return
            db.collection("audit_logs").document("a_${UUID.randomUUID().toString().replace("-", "").take(20)}")
                .set(
                    mapOf(
                        "actorUid" to uid,
                        "action" to action.take(80),
                        "targetId" to targetId.take(128),
                        "result" to result.name,
                        "details" to details.take(500),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        } catch (_: Exception) {
            // Non-blocking audit
        }
    }
}
