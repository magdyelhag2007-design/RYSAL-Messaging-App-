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
    private val avatarListeners = mutableMapOf<String, ListenerRegistration>()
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
        val peerUids = mutableSetOf<String>()

        if (myUsername.isNotBlank()) usernames.add(normalizeUsername(myUsername))

        conversations.forEach { conv ->
            conv.memberUids
                .filter { it.isNotBlank() && it != myUid }
                .forEach { peerUids.add(it) }

            val peerUname = conv.peerUsername(myUid)
            if (peerUname.isNotBlank()) usernames.add(normalizeUsername(peerUname))
            conv.participantUsernames.values.forEach { u ->
                if (u.isNotBlank()) usernames.add(normalizeUsername(u))
            }
        }

        contacts.forEach { c ->
            if (c.friendUid.isNotBlank() && c.friendUid != myUid) {
                peerUids.add(c.friendUid)
            }
            if (c.friendUsername.isNotBlank()) {
                usernames.add(normalizeUsername(c.friendUsername))
            }
        }

        requests.forEach { r ->
            if (r.fromUid.isNotBlank() && r.fromUid != myUid) peerUids.add(r.fromUid)
            if (r.toUid.isNotBlank() && r.toUid != myUid) peerUids.add(r.toUid)
            if (r.fromUsername.isNotBlank()) usernames.add(normalizeUsername(r.fromUsername))
            if (r.toUsername.isNotBlank()) usernames.add(normalizeUsername(r.toUsername))
        }

        stories.forEach { s ->
            if (s.authorUid.isNotBlank() && s.authorUid != myUid) {
                peerUids.add(s.authorUid)
            }
            if (s.authorUsername.isNotBlank()) {
                usernames.add(normalizeUsername(s.authorUsername))
            }
        }

        peerUids.forEach { uid -> watchAvatar(uid) }

        val ownerU = _state.value.ownerUsername
        if (ownerU.isNotBlank()) usernames.add(ownerU)

        usernames.filter { it.length in 3..24 }.take(40).forEach { uname ->
            watchUsername(uname, isOwnerDoc = (uname == ownerU))
            refreshSingleUsername(uname)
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

    private fun watchAvatar(uid: String) {
        if (uid.isBlank() || uid in avatarListeners) return

        val reg = db.collection("userAvatars").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(tag, "Avatar access unavailable for $uid: ${err.message}")
                    avatarListeners.remove(uid)
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (!snap.exists()) {
                    _state.update { current ->
                        current.copy(
                            avatarByUid = current.avatarByUid - uid,
                            ownerCard = current.ownerCard?.takeIf { it.uid != uid }
                                ?: current.ownerCard?.copy(avatarInline = null)
                        )
                    }
                    return@addSnapshotListener
                }

                val image = snap.getString("imageBase64")
                    ?.takeIf { it.isNotBlank() }

                _state.update { current ->
                    current.copy(
                        avatarByUid = if (image != null) {
                            current.avatarByUid + (uid to image)
                        } else {
                            current.avatarByUid - uid
                        },
                        ownerCard = current.ownerCard?.takeIf { it.uid != uid }
                            ?: current.ownerCard?.copy(avatarInline = image)
                    )
                }
            }

        avatarListeners[uid] = reg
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

        // Validate that the username index matches its document ID.
        if (cleanUname.isBlank() || cleanUname != documentUsername) return

        // Avatar data must come only from the separately protected UID document.
        watchAvatar(idx.uid)

        val displayName = idx.displayName.takeIf { it.isNotBlank() }

        _state.update { current ->
            val stillCurrentOwner =
                current.ownerUid == idx.uid && current.ownerUsername == cleanUname

            current.copy(
                ownerCard = if (stillCurrentOwner) {
                    idx.copy(
                        avatarInline = current.avatarByUid[idx.uid],
                        displayName = displayName.orEmpty()
                    )
                } else {
                    current.ownerCard
                },
                // Never import legacy avatarInline data from public username documents.
                displayNameByUid = if (displayName != null) {
                    current.displayNameByUid + (idx.uid to displayName)
                } else {
                    current.displayNameByUid - idx.uid
                }
            )
        }
    }

    fun dispose() {
        verifiedRegListener?.remove()
        verifiedRegListener = null
        usernameListeners.values.forEach { it.remove() }
        usernameListeners.clear()
        avatarListeners.values.forEach { it.remove() }
        avatarListeners.clear()
    }
}
