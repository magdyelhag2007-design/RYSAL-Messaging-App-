package com.example.data.firebase

import android.util.Log
import com.example.data.model.ContactEntry
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.OwnerLock
import com.example.data.model.Story
import com.example.data.model.UsernameIndex
import com.example.data.model.VerifiedRegistry
import com.example.data.model.normalizeUsername
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class PeerDirectoryState(
    val ownerUid: String = "",
    val ownerUsername: String = "",
    val ownerCard: UsernameIndex? = null,
    val verifiedUids: Set<String> = emptySet(),
    val verifiedUsernames: Set<String> = emptySet(),
    val avatarByUid: Map<String, String> = emptyMap(),
    val avatarByUsername: Map<String, String> = emptyMap(),
    val displayNameByUid: Map<String, String> = emptyMap()
) {
    fun avatarFor(uid: String?, username: String? = null): String? {
        if (uid.isNullOrBlank()) return null
        return avatarByUid[uid]?.takeIf { it.isNotBlank() }
    }

    fun isOriginalOwner(uid: String?, username: String? = null): Boolean {
        // Owner identity must be verified by immutable Firebase UID only.
        return ownerUid.isNotBlank() && !uid.isNullOrBlank() && uid == ownerUid
    }

    fun isVerified(uid: String?, username: String? = null): Boolean {
        // Sole OWNER is ALWAYS verified permanently
        if (isOriginalOwner(uid, username)) return true
        if (!uid.isNullOrBlank() && uid in verifiedUids) return true
        return false
    }
}

/**
 * Real-time peer avatar, official OWNER card, and verified blue-tick directory.
 * Strictly obeys zero-trust Firestore rules:
 *  - Reads ONLY /system/verified_registry (writable ONLY by sole OWNER)
 *  - Reads exact /usernames/{username} docs for peers already known via chats/friends/requests/stories
 *    plus the single official owner_lock.ownerUsername card (NO directory listing, NO suggestions!).
 */
class RysalPeerDirectory(
    private val db: FirebaseFirestore,
    private val scope: CoroutineScope
) {
    private val tag = "RysalPeerDir"
    private val _state = MutableStateFlow(PeerDirectoryState())
    val state: StateFlow<PeerDirectoryState> = _state.asStateFlow()

    private val usernameListeners = mutableMapOf<String, ListenerRegistration>()
    private val profileRequestVersions = mutableMapOf<String, Long>()
    private var verifiedRegListener: ListenerRegistration? = null

    fun startVerifiedListener() {
        if (verifiedRegListener != null) return
        verifiedRegListener = db.collection("system").document("verified_registry")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(tag, "Verified registry read skipped: ${err.message}")
                    return@addSnapshotListener
                }
                val reg = snap?.toObject(VerifiedRegistry::class.java)
                val uids = reg?.verifiedUids?.filter { it.isNotBlank() }?.toSet().orEmpty()
                val names = reg?.verifiedUsernames?.map { normalizeUsername(it) }?.filter { it.isNotBlank() }?.toSet().orEmpty()
                _state.update {
                    it.copy(
                        verifiedUids = uids,
                        verifiedUsernames = names
                    )
                }
            }
    }

    fun syncOwnerLock(ownerLock: OwnerLock?) {
        if (ownerLock == null) return
        val cleanOwnerUsername = normalizeUsername(ownerLock.ownerUsername)
        _state.update { current ->
            val ownerChanged =
                current.ownerUid != ownerLock.ownerUid ||
                current.ownerUsername != cleanOwnerUsername

            current.copy(
                ownerUid = ownerLock.ownerUid,
                ownerUsername = cleanOwnerUsername,
                ownerCard = if (ownerChanged) null else current.ownerCard
            )
        }
        if (cleanOwnerUsername.length >= 3) {
            watchUsername(cleanOwnerUsername, isOwnerDoc = true)
        }
    }

    fun syncKnownPeers(
        myUid: String,
        myUsername: String,
        conversations: List<Conversation>,
        contacts: List<ContactEntry>,
        requests: List<FriendRequest>,
        stories: List<Story>
    ) {
        val usernames = mutableSetOf<String>()
        if (myUsername.isNotBlank()) usernames.add(normalizeUsername(myUsername))
        conversations.forEach { conv ->
            val peerUname = conv.peerUsername(myUid)
            if (peerUname.isNotBlank()) usernames.add(normalizeUsername(peerUname))
            conv.participantUsernames.values.forEach { u ->
                if (u.isNotBlank()) usernames.add(normalizeUsername(u))
            }
        }
        contacts.forEach { c ->
            if (c.friendUsername.isNotBlank()) usernames.add(normalizeUsername(c.friendUsername))
        }
        requests.forEach { r ->
            if (r.fromUsername.isNotBlank()) usernames.add(normalizeUsername(r.fromUsername))
            if (r.toUsername.isNotBlank()) usernames.add(normalizeUsername(r.toUsername))
        }
        stories.forEach { s ->
            if (s.authorUsername.isNotBlank()) usernames.add(normalizeUsername(s.authorUsername))
        }
        val ownerU = _state.value.ownerUsername
        if (ownerU.isNotBlank()) usernames.add(ownerU)

        usernames.filter { it.length in 3..24 }.take(40).forEach { uname ->
            watchUsername(uname, isOwnerDoc = (uname == ownerU))
        }
    }

    fun refreshSingleUsername(rawUsername: String) {
        val clean = normalizeUsername(rawUsername)
        if (clean.length < 3) return
        scope.launch {
            try {
                val snap = db.collection("usernames").document(clean).get().await()
                applyUsernameDoc(snap, isOwnerDoc = (clean == _state.value.ownerUsername))
            } catch (_: Exception) {
            }
        }
    }

    private fun watchUsername(cleanUsername: String, isOwnerDoc: Boolean) {
        if (cleanUsername in usernameListeners) return
        val reg = db.collection("usernames").document(cleanUsername)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                applyUsernameDoc(snap, isOwnerDoc || cleanUsername == _state.value.ownerUsername)
            }
        usernameListeners[cleanUsername] = reg
    }

    private fun applyUsernameDoc(snap: DocumentSnapshot, isOwnerDoc: Boolean) {
        if (!snap.exists()) return

        val idx = snap.toObject(
            UsernameIndex::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ) ?: return

        if (idx.uid.isBlank()) return

        val cleanUname = normalizeUsername(idx.username)
        val documentUsername = normalizeUsername(snap.id)

        // A username index must identify the same username as its document ID.
        if (cleanUname.isBlank() || cleanUname != documentUsername) return

        val requestVersion = synchronized(profileRequestVersions) {
            val next = (profileRequestVersions[idx.uid] ?: 0L) + 1L
            profileRequestVersions[idx.uid] = next
            next
        }

        scope.launch {
            try {
                val userSnap = db.collection("users").document(idx.uid).get().await()
                if (!userSnap.exists()) return@launch

                val profileUid = userSnap.getString("uid").orEmpty()
                val profileUsername = normalizeUsername(
                    userSnap.getString("username").orEmpty()
                )

                // Accept profile data only when both immutable UID and current username match.
                if (profileUid != idx.uid || profileUsername != cleanUname) return@launch

                val avatar = userSnap.getString("avatarInline")
                    ?.takeIf { it.isNotBlank() }
                val displayName = userSnap.getString("displayName")
                    ?.takeIf { it.isNotBlank() }

                synchronized(profileRequestVersions) {
                    if (profileRequestVersions[idx.uid] != requestVersion) return@launch

                    _state.update { cur ->
                        val stillCurrentOwner =
                            cur.ownerUid == idx.uid && cur.ownerUsername == cleanUname

                        cur.copy(
                            ownerCard = if (stillCurrentOwner) idx.copy(
                                avatarInline = avatar,
                                displayName = displayName.orEmpty()
                            ) else cur.ownerCard,
                            avatarByUid = if (avatar != null) {
                                cur.avatarByUid + (idx.uid to avatar)
                            } else {
                                cur.avatarByUid - idx.uid
                            },
                            displayNameByUid = if (displayName != null) {
                                cur.displayNameByUid + (idx.uid to displayName)
                            } else {
                                cur.displayNameByUid - idx.uid
                            }
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(tag, "Peer profile validation skipped for UID ${idx.uid}: ${e.message}")
            }
        }
    }

    fun dispose() {
        verifiedRegListener?.remove()
        verifiedRegListener = null
        usernameListeners.values.forEach { it.remove() }
        usernameListeners.clear()
    }
}
