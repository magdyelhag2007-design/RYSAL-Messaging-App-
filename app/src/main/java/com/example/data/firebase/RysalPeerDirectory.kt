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
    val displayNameByUid: Map<String, String> = emptyMap(),
    val usernameByUid: Map<String, String> = emptyMap()
) {
    fun avatarFor(uid: String?, username: String? = null): String? {
        if (!uid.isNullOrBlank()) {
            avatarByUid[uid]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        if (!username.isNullOrBlank()) {
            avatarByUsername[normalizeUsername(username)]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return null
    }

    fun usernameFor(uid: String?, fallback: String = ""): String {
        if (!uid.isNullOrBlank()) {
            usernameByUid[uid]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return fallback
    }

    fun displayNameFor(uid: String?, fallback: String = ""): String {
        if (!uid.isNullOrBlank()) {
            displayNameByUid[uid]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return fallback
    }

    fun conversationTitle(conv: Conversation, currentUid: String): String {
        if (conv.conversationType == com.example.data.model.ConversationType.GROUP && conv.title.isNotBlank()) {
            return conv.title
        }
        val peerUid = conv.memberUids.firstOrNull { it != currentUid } ?: currentUid
        return displayNameFor(peerUid, "")
            .ifBlank { conv.participantNames[peerUid].orEmpty() }
            .ifBlank {
                val uname = usernameFor(peerUid, conv.participantUsernames[peerUid].orEmpty())
                if (uname.isNotBlank()) "@$uname" else ""
            }
            .ifBlank { conv.title.ifBlank { "RYSAL" } }
    }

    fun isOriginalOwner(uid: String?, username: String? = null): Boolean {
        if (ownerUid.isNotBlank() && uid == ownerUid) return true
        if (ownerUsername.isNotBlank() && !username.isNullOrBlank() &&
            normalizeUsername(username) == normalizeUsername(ownerUsername)
        ) return true
        return false
    }

    fun isVerified(uid: String?, username: String? = null): Boolean {
        // Sole OWNER is ALWAYS verified permanently
        if (isOriginalOwner(uid, username)) return true
        if (!uid.isNullOrBlank()) {
            return uid in verifiedUids
        }
        if (!username.isNullOrBlank() && normalizeUsername(username) in verifiedUsernames) return true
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
        _state.update {
            it.copy(
                ownerUid = ownerLock.ownerUid,
                ownerUsername = cleanOwnerUsername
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
        // Prioritize self, owner, active conversations, contacts, requests, then stories
        val ordered = LinkedHashSet<String>()
        fun addIfValid(raw: String) {
            val clean = normalizeUsername(raw)
            if (clean.length in 3..24) ordered.add(clean)
        }
        addIfValid(myUsername)
        val ownerU = _state.value.ownerUsername
        addIfValid(ownerU)
        conversations.forEach { conv ->
            addIfValid(conv.peerUsername(myUid))
            conv.participantUsernames.values.forEach { addIfValid(it) }
        }
        contacts.forEach { addIfValid(it.friendUsername) }
        requests.forEach {
            addIfValid(it.fromUsername)
            addIfValid(it.toUsername)
        }
        stories.forEach { addIfValid(it.authorUsername) }

        val desired = ordered.take(120).toSet()
        // Remove stale listeners for renamed or removed peers
        (usernameListeners.keys - desired).forEach { staleUname ->
            usernameListeners.remove(staleUname)?.remove()
        }
        desired.forEach { uname ->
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

    fun evictUsername(rawUsername: String) {
        val clean = normalizeUsername(rawUsername)
        if (clean.isBlank()) return
        usernameListeners.remove(clean)?.remove()
        _state.update { cur -> cur.copy(avatarByUsername = cur.avatarByUsername - clean) }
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
        val docUname = normalizeUsername(snap.id)
        if (!snap.exists()) {
            // Stop watching deleted/renamed username doc to prevent listener leaks
            usernameListeners.remove(docUname)?.remove()
            _state.update { cur ->
                val clearedByUname = cur.avatarByUsername - docUname
                cur.copy(avatarByUsername = clearedByUname)
            }
            return
        }
        val idx = snap.toObject(UsernameIndex::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return
        val avatar = idx.avatarInline?.takeIf { it.isNotBlank() }
        val cleanUname = normalizeUsername(idx.username.ifBlank { snap.id })
        _state.update { cur ->
            val nextAvatarUid = if (avatar != null) cur.avatarByUid + (idx.uid to avatar) else cur.avatarByUid - idx.uid
            val nextAvatarUname = if (avatar != null) cur.avatarByUsername + (cleanUname to avatar) else cur.avatarByUsername - cleanUname
            val nextNames = if (idx.displayName.isNotBlank()) cur.displayNameByUid + (idx.uid to idx.displayName) else cur.displayNameByUid
            val nextUsernames = if (cleanUname.isNotBlank()) cur.usernameByUid + (idx.uid to cleanUname) else cur.usernameByUid
            cur.copy(
                ownerCard = if (isOwnerDoc || idx.uid == cur.ownerUid) idx else cur.ownerCard,
                avatarByUid = nextAvatarUid,
                avatarByUsername = nextAvatarUname,
                displayNameByUid = nextNames,
                usernameByUid = nextUsernames
            )
        }
    }

    fun dispose() {
        verifiedRegListener?.remove()
        verifiedRegListener = null
        usernameListeners.values.forEach { it.remove() }
        usernameListeners.clear()
    }
}
