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
import com.example.data.model.StarredMessageItem
import com.example.data.model.SystemConfig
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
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
        db.collection("users").document(uid).snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.GET, "users/$uid")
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

            val lockRef = db.collection("system").document("owner_lock")
            val unameRef = db.collection("usernames").document(cleanUsername)
            val userRef = db.collection("users").document(uid)
            val privateRef = userRef.collection("private").document("account")

            var shouldBootstrapOwner = false
            var alreadyExisted = false
            var resolvedRole = UserRole.USER

            db.runTransaction { tx ->
                shouldBootstrapOwner = false
                alreadyExisted = false
                resolvedRole = UserRole.USER

                // All reads MUST precede writes in a Firestore transaction
                val existingUserSnap = tx.get(userRef)
                val lockSnap = tx.get(lockRef)
                val existingUname = tx.get(unameRef)

                if (existingUserSnap.exists()) {
                    alreadyExisted = true
                    val existingRole = existingUserSnap.getString("role")
                    resolvedRole = if (existingRole == UserRole.OWNER.name) UserRole.OWNER else UserRole.USER
                    return@runTransaction
                }

                val lockExists = lockSnap.exists()
                val isDesignated = emailVerified && email.equals(DESIGNATED_OWNER_EMAIL, ignoreCase = true)

                if (!lockExists && !isDesignated) {
                    throw IllegalStateException("التسجيل غير متاح حاليًا.")
                }
                if (lockExists && lockSnap.getBoolean("registrationOpen") != true) {
                    throw IllegalStateException("التسجيل مغلق مؤقتًا. يرجى المحاولة لاحقًا.")
                }
                if (existingUname.exists() && existingUname.getString("uid") != uid) {
                    throw IllegalStateException("اسم المستخدم @$cleanUsername محجوز بالفعل")
                }

                shouldBootstrapOwner = !lockExists && isDesignated
                resolvedRole = if (shouldBootstrapOwner) UserRole.OWNER else UserRole.USER

                if (shouldBootstrapOwner) {
                    tx.set(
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

                tx.set(
                    userRef,
                    mapOf(
                        "uid" to uid,
                        "username" to cleanUsername,
                        "displayName" to trimmedName,
                        "bio" to trimmedBio,
                        "role" to resolvedRole.name,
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

                tx.set(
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

                tx.set(
                    privateRef,
                    mapOf(
                        "uid" to uid,
                        "email" to email.take(200),
                        "emailVerified" to emailVerified,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            val role = resolvedRole
            if (alreadyExisted) {
                return Result.success(role)
            }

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
        if (trimmedName.isBlank()) return Result.failure(IllegalArgumentException("الاسم مطلوب"))
        if (avatarInline != null && avatarInline.length > 120_000) {
            return Result.failure(IllegalArgumentException("حجم الصورة أكبر من الحد المسموح بعد الضغط"))
        }
        return try {
            val uid = requireUid()
            val userRef = db.collection("users").document(uid)
            var authoritativeUsername = normalizeUsername(username)
            var displayNameChanged = false

            db.runTransaction { tx ->
                displayNameChanged = false
                val currentSnap = tx.get(userRef)
                if (!currentSnap.exists()) {
                    throw IllegalStateException("تعذّر العثور على ملف الحساب")
                }
                val oldDisplayName = currentSnap.getString("displayName").orEmpty()
                authoritativeUsername = normalizeUsername(
                    currentSnap.getString("username").orEmpty().ifBlank { username }
                )
                val unameRef = if (isValidUsernameFormat(authoritativeUsername)) {
                    db.collection("usernames").document(authoritativeUsername)
                } else null
                val unameSnap = unameRef?.let { tx.get(it) }

                val payload = mutableMapOf<String, Any>(
                    "displayName" to trimmedName,
                    "bio" to trimmedBio,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (avatarInline != null) {
                    payload["avatarInline"] = avatarInline
                }
                tx.update(userRef, payload)

                if (unameRef != null && unameSnap != null && unameSnap.exists() && unameSnap.getString("uid") == uid) {
                    val indexPayload = mutableMapOf<String, Any>(
                        "displayName" to trimmedName,
                        "bio" to trimmedBio,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (avatarInline != null) {
                        indexPayload["avatarInline"] = avatarInline
                    }
                    tx.update(unameRef, indexPayload)
                }
                displayNameChanged = oldDisplayName != trimmedName
            }.await()

            if (displayNameChanged && isValidUsernameFormat(authoritativeUsername)) {
                propagateProfileChange(uid, trimmedName, authoritativeUsername)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/profile")
            Result.failure(e)
        }
    }

    /**
     * Atomically changes the signed-in user's @username in Firestore:
     * 1. Claims usernames/{new} only if unused (or already owned by caller).
     * 2. Updates users/{uid}.username.
     * 3. Deletes usernames/{old} if owned by caller.
     * 4. Updates system/owner_lock.ownerUsername if caller is the sole OWNER.
     * 5. Propagates the new username to conversations, friend_requests, and friends' contacts.
     */
    suspend fun changeUsername(rawNewUsername: String): Result<String> {
        val cleanNew = normalizeUsername(rawNewUsername)
        if (!isValidUsernameFormat(cleanNew)) {
            return Result.failure(
                IllegalArgumentException("اسم المستخدم يجب أن يكون 3-24 حرفًا إنجليزيًا صغيرًا أو أرقامًا أو _")
            )
        }
        return try {
            val uid = requireUid()
            val userRef = db.collection("users").document(uid)
            val newUnameRef = db.collection("usernames").document(cleanNew)
            val lockRef = db.collection("system").document("owner_lock")

            var displayNameSnapshot = ""
            var oldUsernameSnapshot = ""

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                if (!userSnap.exists()) {
                    throw IllegalStateException("تعذّر العثور على ملف الحساب")
                }
                val currentUsername = normalizeUsername(userSnap.getString("username").orEmpty())
                oldUsernameSnapshot = currentUsername
                displayNameSnapshot = userSnap.getString("displayName").orEmpty().ifBlank { cleanNew }
                val bio = userSnap.getString("bio").orEmpty()
                val avatarInline = userSnap.getString("avatarInline")?.takeIf { it.isNotBlank() }

                if (currentUsername == cleanNew) {
                    return@runTransaction
                }

                val newSnap = tx.get(newUnameRef)
                if (newSnap.exists() && newSnap.getString("uid") != uid) {
                    throw IllegalStateException("اسم المستخدم @$cleanNew محجوز بالفعل")
                }

                val oldUnameRef = if (currentUsername.length >= 3) {
                    db.collection("usernames").document(currentUsername)
                } else null
                val oldSnap = oldUnameRef?.let { tx.get(it) }
                val lockSnap = tx.get(lockRef)

                val newIndexPayload = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "username" to cleanNew,
                    "displayName" to displayNameSnapshot.take(60),
                    "bio" to bio.take(200),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (avatarInline != null && avatarInline.length <= 120_000) {
                    newIndexPayload["avatarInline"] = avatarInline
                }

                tx.set(newUnameRef, newIndexPayload)
                tx.update(
                    userRef,
                    mapOf(
                        "username" to cleanNew,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (oldUnameRef != null && oldSnap != null && oldSnap.exists() &&
                    oldSnap.getString("uid") == uid && currentUsername != cleanNew
                ) {
                    tx.delete(oldUnameRef)
                }
                if (lockSnap.exists() && lockSnap.getString("ownerUid") == uid) {
                    tx.update(
                        lockRef,
                        mapOf(
                            "ownerUsername" to cleanNew,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            if (oldUsernameSnapshot != cleanNew) {
                propagateProfileChange(uid, displayNameSnapshot, cleanNew)
            }
            Result.success(cleanNew)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "usernames/$cleanNew")
            Result.failure(e)
        }
    }

    private suspend fun propagateProfileChange(uid: String, displayName: String, newUsername: String) {
        val safeName = displayName.trim().take(60).ifBlank { newUsername }
        // 1. Update participantNames & participantUsernames across ALL caller's conversations (chunked batches of 400)
        try {
            val convSnap = db.collection("conversations")
                .whereArrayContains("memberUids", uid)
                .get().await()
            for (chunk in convSnap.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "participantUsernames.$uid" to newUsername,
                            "participantNames.$uid" to safeName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
        } catch (_: Exception) {
            // Best-effort propagation; main user & usernames index already committed atomically
        }

        // 2. Update caller's username & displayName across ALL friend_requests (chunked batches of 400)
        try {
            val reqSnap = db.collection("friend_requests")
                .whereArrayContains("memberUids", uid)
                .get().await()
            val pendingUpdates = reqSnap.documents.mapNotNull { doc ->
                val fromUid = doc.getString("fromUid")
                val toUid = doc.getString("toUid")
                val updates = when (uid) {
                    fromUid -> mapOf(
                        "fromUsername" to newUsername,
                        "fromDisplayName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    toUid -> mapOf(
                        "toUsername" to newUsername,
                        "toDisplayName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    else -> null
                }
                if (updates != null) doc.reference to updates else null
            }
            for (chunk in pendingUpdates.chunked(400)) {
                val batch = db.batch()
                for ((ref, updates) in chunk) {
                    batch.update(ref, updates)
                }
                batch.commit().await()
            }
        } catch (_: Exception) {
            // Best-effort propagation
        }

        // 3. Update my username & displayName inside each friend's contact entry for me
        try {
            val contactsSnap = db.collection("users").document(uid).collection("contacts").get().await()
            for (doc in contactsSnap.documents) {
                val friendUid = doc.getString("friendUid") ?: doc.id
                if (friendUid.isBlank() || friendUid == uid) continue
                try {
                    val peerContactRef = db.collection("users").document(friendUid)
                        .collection("contacts").document(uid)
                    peerContactRef.update(
                        mapOf(
                            "friendUsername" to newUsername,
                            "friendDisplayName" to safeName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                    // Peer may have removed caller from contacts
                }
            }
        } catch (_: Exception) {
            // Best-effort propagation
        }
    }

    suspend fun updatePrivacy(
        lastSeen: PrivacyLevel,
        photo: PrivacyLevel,
        stories: PrivacyLevel
    ): Result<Unit> = try {
        val uid = requireUid()
        db.collection("users").document(uid).update(
            mapOf(
                "privacyLastSeen" to lastSeen.name,
                "privacyPhoto" to photo.name,
                "privacyStories" to stories.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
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

        val contactRef = db.collection("users").document(uid).collection("contacts").document(target.uid)
        val reverseRef = db.collection("friend_requests").document("${target.uid}_${uid}")
        val reqRef = db.collection("friend_requests").document("${uid}_${target.uid}")

        db.runTransaction { tx ->
            val contactSnap = tx.get(contactRef)
            if (contactSnap.exists()) {
                val relation = contactSnap.getString("relation")
                throw IllegalStateException(
                    if (relation == ContactRelation.BLOCKED.name) {
                        "هذا المستخدم محظور في قائمتك — ألغِ الحظر أولًا"
                    } else {
                        "أنتما أصدقاء بالفعل"
                    }
                )
            }

            val reverseSnap = tx.get(reverseRef)
            if (reverseSnap.exists()) {
                when (reverseSnap.getString("status")) {
                    FriendRequestStatus.PENDING.name ->
                        throw IllegalStateException("لديك طلب صداقة وارد من @${target.username} بالفعل — اقبله من قسم الطلبات الواردة")
                    FriendRequestStatus.ACCEPTED.name ->
                        throw IllegalStateException("أنتما أصدقاء بالفعل")
                }
            }

            val existing = tx.get(reqRef)
            if (existing.exists()) {
                val status = existing.getString("status")
                if (status == FriendRequestStatus.PENDING.name) {
                    throw IllegalStateException("تم إرسال طلب صداقة مسبقًا وينتظر القبول")
                }
                if (status == FriendRequestStatus.ACCEPTED.name) {
                    throw IllegalStateException("أنتما أصدقاء بالفعل")
                }
                tx.update(
                    reqRef,
                    mapOf(
                        "status" to FriendRequestStatus.PENDING.name,
                        "fromUsername" to me.username,
                        "fromDisplayName" to me.displayName,
                        "toUsername" to target.username,
                        "toDisplayName" to target.displayName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                tx.set(
                    reqRef,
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
                )
            }
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "friend_requests")
        Result.failure(e)
    }

    suspend fun cancelFriendRequest(request: FriendRequest): Result<Unit> = try {
        val uid = requireUid()
        if (request.fromUid != uid) return Result.failure(IllegalStateException("غير مصرح بإلغاء هذا الطلب"))
        val reqRef = db.collection("friend_requests").document(request.id)
        db.runTransaction { tx ->
            val snap = tx.get(reqRef)
            if (!snap.exists()) throw IllegalStateException("الطلب لم يعد موجودًا")
            val currentStatus = snap.getString("status")
            if (currentStatus != FriendRequestStatus.PENDING.name) {
                throw IllegalStateException("تم تحديث حالة الطلب بالفعل")
            }
            if (snap.getString("fromUid") != uid) {
                throw IllegalStateException("غير مصرح بإلغاء هذا الطلب")
            }
            tx.update(
                reqRef,
                mapOf(
                    "status" to FriendRequestStatus.CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "friend_requests/${request.id}")
        Result.failure(e)
    }

    suspend fun respondToFriendRequest(request: FriendRequest, accept: Boolean): Result<Unit> = try {
        val uid = requireUid()
        if (request.toUid != uid) return Result.failure(IllegalStateException("غير مصرح"))
        val reqRef = db.collection("friend_requests").document(request.id)
        val newStatus = if (accept) FriendRequestStatus.ACCEPTED.name else FriendRequestStatus.REJECTED.name
        db.runTransaction { tx ->
            val snap = tx.get(reqRef)
            if (!snap.exists()) throw IllegalStateException("الطلب لم يعد موجودًا")
            if (snap.getString("toUid") != uid) throw IllegalStateException("غير مصرح")
            if (snap.getString("status") != FriendRequestStatus.PENDING.name) {
                throw IllegalStateException("هذا الطلب لم يعد معلّقًا")
            }
            val fromUid = snap.getString("fromUid") ?: request.fromUid
            val fromUsername = snap.getString("fromUsername") ?: request.fromUsername
            val fromDisplayName = snap.getString("fromDisplayName") ?: request.fromDisplayName
            val toUsername = snap.getString("toUsername") ?: request.toUsername
            val toDisplayName = snap.getString("toDisplayName") ?: request.toDisplayName

            tx.update(reqRef, mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp()))
            if (accept) {
                val myContactRef = db.collection("users").document(uid).collection("contacts").document(fromUid)
                tx.set(
                    myContactRef,
                    mapOf(
                        "ownerUid" to uid,
                        "friendUid" to fromUid,
                        "friendUsername" to fromUsername,
                        "friendDisplayName" to fromDisplayName,
                        "relation" to ContactRelation.FRIEND.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val peerContactRef = db.collection("users").document(fromUid).collection("contacts").document(uid)
                tx.set(
                    peerContactRef,
                    mapOf(
                        "ownerUid" to fromUid,
                        "friendUid" to uid,
                        "friendUsername" to toUsername,
                        "friendDisplayName" to toDisplayName,
                        "relation" to ContactRelation.FRIEND.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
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
        if (friendUid.isBlank() || friendUid == uid) {
            return Result.failure(IllegalArgumentException("معرّف الصديق غير صالح"))
        }
        val myContactRef = db.collection("users").document(uid).collection("contacts").document(friendUid)
        val peerContactRef = db.collection("users").document(friendUid).collection("contacts").document(uid)
        val reqABRef = db.collection("friend_requests").document("${uid}_${friendUid}")
        val reqBARef = db.collection("friend_requests").document("${friendUid}_${uid}")

        suspend fun runLocalOnlyRemoval() {
            db.runTransaction { tx ->
                val mySnap = tx.get(myContactRef)
                val reqAB = tx.get(reqABRef)
                val reqBA = tx.get(reqBARef)
                if (mySnap.exists()) tx.delete(myContactRef)
                if (reqAB.exists() && reqAB.getString("status") == FriendRequestStatus.ACCEPTED.name) {
                    tx.delete(reqABRef)
                }
                if (reqBA.exists() && reqBA.getString("status") == FriendRequestStatus.ACCEPTED.name) {
                    tx.delete(reqBARef)
                }
            }.await()
        }

        // First try atomic mutual removal (deletes both FRIEND docs + any ACCEPTED request in one commit).
        var mutualFailedDueToPeer = false
        try {
            db.runTransaction { tx ->
                val mySnap = tx.get(myContactRef)
                val reqAB = tx.get(reqABRef)
                val reqBA = tx.get(reqBARef)
                if (!mySnap.exists()) return@runTransaction
                val relation = mySnap.getString("relation")
                tx.delete(myContactRef)
                if (relation == ContactRelation.FRIEND.name) {
                    tx.delete(peerContactRef)
                }
                if (reqAB.exists() && reqAB.getString("status") == FriendRequestStatus.ACCEPTED.name) {
                    tx.delete(reqABRef)
                }
                if (reqBA.exists() && reqBA.getString("status") == FriendRequestStatus.ACCEPTED.name) {
                    tx.delete(reqBARef)
                }
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            // Peer already removed us or holds a BLOCKED record (never allowed to delete peer's BLOCKED doc).
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                mutualFailedDueToPeer = true
            } else {
                throw e
            }
        }
        if (mutualFailedDueToPeer) {
            runLocalOnlyRemoval()
        }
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
                            muted = uid in c.mutedBy,
                            unreadCount = c.unreadCountFor(uid).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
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

    suspend fun getCachedConversations(): List<CachedConversationEntity> =
        try { cacheDao.getAllConversations() } catch (_: Exception) { emptyList() }

    suspend fun getOrCreateDirectConversation(me: UserProfile, friend: ContactEntry): Result<Conversation> = try {
        val uid = requireUid()
        if (friend.friendUid.isBlank() || friend.friendUid == uid) {
            return Result.failure(IllegalArgumentException("معرّف الطرف الآخر غير صالح"))
        }
        val convId = directConversationId(uid, friend.friendUid)
        val ref = db.collection("conversations").document(convId)
        var createdNew = false
        db.runTransaction { tx ->
            createdNew = false
            val snap = tx.get(ref)
            if (!snap.exists()) {
                createdNew = true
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
                    "unreadCounts" to members.associateWith { 0L },
                    "archivedBy" to emptyList<String>(),
                    "mutedBy" to emptyList<String>(),
                    "pinnedBy" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(ref, payload)
            }
        }.await()
        if (createdNew) {
            recordMetric(OwnerMetricType.CONVERSATION_CREATE)
        }
        val conv = ref.get().await().toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: throw IllegalStateException("تعذّر تحميل المحادثة")
        Result.success(conv)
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
                    "unreadCounts" to memberUids.associateWith { 0L },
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
        if (field != "pinnedBy" && field != "archivedBy" && field != "mutedBy") {
            return Result.failure(IllegalArgumentException("Unknown flag"))
        }
        val convRef = db.collection("conversations").document(conv.id)
        db.runTransaction { tx ->
            val snap = tx.get(convRef)
            if (!snap.exists()) return@runTransaction
            val raw = snap.get(field) as? List<*>
            val current = raw?.mapNotNull { it as? String }?.distinct().orEmpty()
            val next = if (uid in current) current - uid else (current + uid).take(50)
            tx.update(convRef, mapOf(field to next, "updatedAt" to FieldValue.serverTimestamp()))
        }.await()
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

    suspend fun updateGroupInfo(conv: Conversation, title: String, description: String): Result<Unit> {
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("اسم المجموعة لا يمكن أن يكون فارغًا"))
        }
        return try {
            db.collection("conversations").document(conv.id).update(
                mapOf(
                    "title" to cleanTitle,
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
    }

    suspend fun leaveGroup(conv: Conversation): Result<Unit> = try {
        val uid = requireUid()
        val convRef = db.collection("conversations").document(conv.id)
        db.runTransaction { tx ->
            val snap = tx.get(convRef)
            if (!snap.exists()) throw IllegalStateException("المحادثة غير موجودة")
            val members = (snap.get("memberUids") as? List<*>)?.mapNotNull { it as? String }?.distinct().orEmpty()
            if (uid !in members) return@runTransaction
            if (members.size <= 1) {
                throw IllegalStateException("أنت العضو الوحيد — يمكنك حذف المجموعة بدل المغادرة")
            }
            val nextMembers = members.filter { it != uid }
            val admins = (snap.get("adminUids") as? List<*>)?.mapNotNull { it as? String }?.distinct().orEmpty()
            val nextAdmins = admins.filter { it != uid }.ifEmpty {
                listOf(nextMembers.first())
            }
            tx.update(
                convRef,
                mapOf(
                    "memberUids" to nextMembers,
                    "adminUids" to nextAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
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
                val list = com.example.data.model.sortMessagesChronologically(
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filterNot { isHiddenSystemMessage(it) }
                        .filter { m -> m.expiresAtMs == null || m.expiresAtMs <= 0L || m.expiresAtMs > nowMs }
                )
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
                            retryCount = 0,
                            starredByMe = m.isStarredBy(currentUid)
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
        if (type == MessageType.TEXT && cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("لا يمكن إرسال رسالة فارغة"))
        }
        if (type == MessageType.IMAGE && mediaInlineData.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("بيانات الصورة غير مكتملة — تعذّر الإرسال"))
        }
        if (type == MessageType.VOICE && mediaInlineData.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("الرسالة الصوتية تتجاوز حد Firestore المباشر (تتطلب Firebase Storage) أو غير مكتملة"))
        }
        if (mediaInlineData != null && mediaInlineData.length > 500_000) {
            return Result.failure(IllegalArgumentException("حجم الوسائط يتجاوز الحد المباشر المسموح داخل Firestore"))
        }
        if ((type == MessageType.FILE || type == MessageType.VIDEO) && attachmentName.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("بيانات المرفق غير مكتملة"))
        }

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
                "starredBy" to emptyMap<String, Boolean>(),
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

            // Idempotent transaction: never double-increments unreadCounts on retry or restart!
            var wasAlreadyCommitted = false
            db.runTransaction { tx ->
                val existingMsg = tx.get(msgRef)
                if (existingMsg.exists()) {
                    wasAlreadyCommitted = true
                    return@runTransaction
                }
                val convSnap = tx.get(convRef)
                if (!convSnap.exists()) {
                    throw IllegalStateException("المحادثة لم تعد موجودة")
                }
                @Suppress("UNCHECKED_CAST")
                val rawUnread = convSnap.get("unreadCounts") as? Map<String, Any?> ?: emptyMap()
                val rawConvMembers = convSnap.get("memberUids") as? List<*>
                val activeMembers = rawConvMembers?.mapNotNull { it as? String }?.ifEmpty { members } ?: members

                val nextUnread = mutableMapOf<String, Long>()
                rawUnread.forEach { (k, v) ->
                    val n = (v as? Number)?.toLong() ?: 0L
                    if (k.isNotBlank()) nextUnread[k] = n.coerceAtLeast(0L)
                }
                nextUnread[pending.senderUid] = 0L
                for (memberUid in activeMembers) {
                    if (memberUid != pending.senderUid) {
                        nextUnread[memberUid] = (nextUnread[memberUid] ?: 0L) + 1L
                    }
                }

                tx.set(msgRef, payload)
                tx.update(
                    convRef,
                    mapOf(
                        "lastMessageId" to pending.messageId,
                        "lastMessageText" to preview.take(240),
                        "lastMessageType" to pending.type,
                        "lastMessageSenderUid" to pending.senderUid,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "unreadCounts" to nextUnread,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            cacheDao.deletePending(pending.messageId)
            if (wasAlreadyCommitted) {
                return Result.success(pending.messageId)
            }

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
                it.id.isNotBlank() &&
                it.senderUid != uid && !it.deletedForAll &&
                ((uid !in it.deliveredToUids) || (markRead && uid !in it.readByUids))
        }
        if (toUpdate.isNotEmpty()) {
            try {
                // Chunk in batches of 400 with atomic FieldValue.arrayUnion so concurrent group readers never overwrite each other
                for (chunk in toUpdate.chunked(400)) {
                    val batch = db.batch()
                    for (msg in chunk) {
                        val ref = db.collection("conversations").document(conversationId)
                            .collection("messages").document(msg.id)
                        val updates = mutableMapOf<String, Any>(
                            "deliveredToUids" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (markRead) {
                            updates["readByUids"] = FieldValue.arrayUnion(uid)
                            updates["status"] = MessageStatus.READ.name
                        } else if (msg.status != MessageStatus.READ.name) {
                            updates["status"] = MessageStatus.DELIVERED.name
                        }
                        batch.update(ref, updates)
                    }
                    batch.commit().await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Safe ignore during teardown
            }
        }
        if (markRead) {
            resetUnreadCount(conversationId)
        }
    }

    suspend fun resetUnreadCount(conversationId: String) {
        val uid = auth.currentUser?.uid ?: return
        val convRef = db.collection("conversations").document(conversationId)
        try {
            db.runTransaction { tx ->
                val snap = tx.get(convRef)
                if (!snap.exists()) return@runTransaction
                @Suppress("UNCHECKED_CAST")
                val rawUnread = snap.get("unreadCounts") as? Map<String, Any?> ?: emptyMap()
                val currentCount = (rawUnread[uid] as? Number)?.toLong() ?: 0L
                if (currentCount > 0L) {
                    tx.update(
                        convRef,
                        mapOf(
                            "unreadCounts.$uid" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Safe ignore if offline or already disposed
        }
    }

    suspend fun editMessage(conversationId: String, messageId: String, newText: String): Result<Unit> {
        val clean = newText.trim().take(4000)
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("لا يمكن ترك الرسالة فارغة"))
        }
        return try {
            db.collection("conversations").document(conversationId).collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to clean,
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
        val ref = db.collection("conversations").document(conversationId).collection("messages").document(msg.id)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            if (!snap.exists()) return@runTransaction
            val existingDeleted = (snap.get("deletedForUids") as? List<*>)
                ?.mapNotNull { it as? String }?.distinct().orEmpty()
            val updates = mutableMapOf<String, Any>(
                "deletedForUids" to (existingDeleted + uid).distinct().take(50),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val existingStars = (snap.get("starredBy") as? Map<String, Any?>)
                ?.mapValues { it.value == true }
                ?.filterValues { it }
                ?.toMutableMap()
            if (existingStars != null && existingStars.remove(uid) != null) {
                updates["starredBy"] = existingStars
            }
            tx.update(ref, updates)
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "messages/${msg.id}")
        Result.failure(e)
    }

    suspend fun toggleStarMessage(conversationId: String, msg: ChatMessage): Result<Boolean> = try {
        val uid = requireUid()
        val msgRef = db.collection("conversations").document(conversationId).collection("messages").document(msg.id)
        var nowStarred = false
        db.runTransaction { tx ->
            val snap = tx.get(msgRef)
            if (!snap.exists()) throw IllegalStateException("الرسالة لم تعد موجودة")
            @Suppress("UNCHECKED_CAST")
            val existing = (snap.get("starredBy") as? Map<String, Any?>)
                ?.mapValues { it.value == true }
                ?.filterValues { it }
                ?.toMutableMap()
                ?: mutableMapOf()
            if (existing[uid] == true) {
                existing.remove(uid)
                nowStarred = false
            } else {
                existing[uid] = true
                nowStarred = true
            }
            tx.update(
                msgRef,
                mapOf(
                    "starredBy" to existing,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Result.success(nowStarred)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "messages/${msg.id}")
        Result.failure(e)
    }

    fun observeStarredMessages(uid: String, conversations: List<Conversation>): Flow<List<StarredMessageItem>> {
        if (uid.isBlank() || conversations.isEmpty()) return flowOf(emptyList())
        // Observe ALL conversations (no 25-conversation cap) so no starred message is ever silently hidden
        val flows = conversations.map { conv ->
            val title = conv.displayTitle(uid)
            val isGroup = conv.conversationType == ConversationType.GROUP
            db.collection("conversations").document(conv.id).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { m -> m.isStarredBy(uid) && uid !in m.deletedForUids && !isHiddenSystemMessage(m) }
                        .map { m ->
                            StarredMessageItem(
                                conversationId = conv.id,
                                conversationTitle = title,
                                isGroup = isGroup,
                                message = m
                            )
                        }
                }
                .catch { emit(emptyList()) }
        }
        return combine(flows) { arrays ->
            arrays.flatMap { it }
                .sortedByDescending { it.message.createdAt?.toDate()?.time ?: 0L }
        }
    }

    suspend fun togglePinMessage(conversationId: String, msg: ChatMessage): Result<Unit> = try {
        val ref = db.collection("conversations").document(conversationId).collection("messages").document(msg.id)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            if (!snap.exists()) return@runTransaction
            val currentPin = snap.getBoolean("pinned") ?: false
            tx.update(ref, mapOf("pinned" to !currentPin, "updatedAt" to FieldValue.serverTimestamp()))
        }.await()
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
