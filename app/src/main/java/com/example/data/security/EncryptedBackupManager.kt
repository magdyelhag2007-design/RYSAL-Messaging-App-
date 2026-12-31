package com.example.data.security

import android.util.Base64
import com.example.data.local.CachedConversationEntity
import com.example.data.local.CachedMessageEntity
import com.example.data.local.MessageDraftEntity
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class RestoredBackupPayload(
    val exportedAtMs: Long,
    val ownerUsername: String,
    val conversations: List<CachedConversationEntity>,
    val messages: List<CachedMessageEntity>,
    val drafts: List<MessageDraftEntity>
)

/**
 * Zero-knowledge client-side encrypted backup manager.
 * Uses AES-256-GCM + PBKDF2WithHmacSHA256 (120,000 iterations, random 16-byte salt, random 12-byte IV).
 * Nobody — not even the server or app owner — can read the backup file without the exact user passphrase.
 */
object EncryptedBackupManager {
    private const val FORMAT_VERSION = 1
    private const val KDF_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    fun encryptBackup(
        passphrase: String,
        ownerUsername: String,
        conversations: List<CachedConversationEntity>,
        messages: List<CachedMessageEntity>,
        drafts: List<MessageDraftEntity>
    ): String {
        require(passphrase.length >= 6) { "كلمة مرور النسخ الاحتياطي يجب أن تكون 6 أحرف على الأقل" }

        val plainObj = JSONObject().apply {
            put("v", FORMAT_VERSION)
            put("exportedAtMs", System.currentTimeMillis())
            put("ownerUsername", ownerUsername)

            put("conversations", JSONArray().apply {
                conversations.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("type", c.type)
                        put("title", c.title)
                        put("lastMessageText", c.lastMessageText)
                        put("lastMessageType", c.lastMessageType)
                        put("lastMessageAtMs", c.lastMessageAtMs)
                        put("pinned", c.pinned)
                        put("archived", c.archived)
                        put("muted", c.muted)
                    })
                }
            })

            put("messages", JSONArray().apply {
                messages.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("conversationId", m.conversationId)
                        put("senderUid", m.senderUid)
                        put("senderName", m.senderName)
                        put("text", m.text)
                        put("type", m.type)
                        put("status", m.status)
                        put("createdAtMs", m.createdAtMs)
                        put("voiceDurationSec", m.voiceDurationSec)
                        put("attachmentName", m.attachmentName)
                    })
                }
            })

            put("drafts", JSONArray().apply {
                drafts.forEach { d ->
                    put(JSONObject().apply {
                        put("conversationId", d.conversationId)
                        put("text", d.text)
                        put("updatedAtMs", d.updatedAtMs)
                    })
                }
            })
        }

        val plainBytes = plainObj.toString().toByteArray(Charsets.UTF_8)
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveKey(passphrase, salt, KDF_ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        return JSONObject().apply {
            put("app", "RYSAL_E2EE_BACKUP")
            put("v", FORMAT_VERSION)
            put("kdf", "PBKDF2WithHmacSHA256")
            put("iter", KDF_ITERATIONS)
            put("cipher", "AES-256-GCM")
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
        }.toString(2)
    }

    fun decryptBackup(passphrase: String, envelopeJson: String): RestoredBackupPayload {
        require(passphrase.isNotBlank()) { "أدخل كلمة مرور فك التشفير" }
        val env = JSONObject(envelopeJson)
        require(env.optString("app") == "RYSAL_E2EE_BACKUP") { "ملف غير صالح — ليس نسخة احتياطية مشفرة من RYSAL" }
        val iter = env.optInt("iter", KDF_ITERATIONS)
        require(iter in 10_000..500_000) { "إعدادات اشتقاق المفتاح غير صالحة في ملف النسخة الاحتياطية" }
        val salt = Base64.decode(env.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(env.getString("iv"), Base64.NO_WRAP)
        val cipherBytes = Base64.decode(env.getString("data"), Base64.NO_WRAP)
        require(salt.size == SALT_BYTES) { "قيمة salt غير صالحة في النسخة الاحتياطية" }
        require(iv.size == IV_BYTES) { "قيمة IV غير صالحة في النسخة الاحتياطية" }
        require(cipherBytes.size > (GCM_TAG_BITS / 8)) { "بيانات النسخة الاحتياطية ناقصة أو تالفة" }

        val key = deriveKey(passphrase, salt, iter)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = try {
            cipher.doFinal(cipherBytes)
        } catch (_: Exception) {
            throw SecurityException("كلمة المرور غير صحيحة أو تم التلاعب بالنسخة الاحتياطية")
        }

        val obj = JSONObject(String(plainBytes, Charsets.UTF_8))
        val convs = mutableListOf<CachedConversationEntity>()
        val convArr = obj.optJSONArray("conversations") ?: JSONArray()
        for (i in 0 until convArr.length()) {
            val c = convArr.getJSONObject(i)
            convs.add(
                CachedConversationEntity(
                    id = c.getString("id"),
                    type = c.optString("type", "DIRECT"),
                    title = c.optString("title", "RYSAL"),
                    lastMessageText = c.optString("lastMessageText", ""),
                    lastMessageType = c.optString("lastMessageType", "TEXT"),
                    lastMessageAtMs = c.optLong("lastMessageAtMs", 0L),
                    pinned = c.optBoolean("pinned", false),
                    archived = c.optBoolean("archived", false),
                    muted = c.optBoolean("muted", false)
                )
            )
        }

        val msgs = mutableListOf<CachedMessageEntity>()
        val msgArr = obj.optJSONArray("messages") ?: JSONArray()
        for (i in 0 until msgArr.length()) {
            val m = msgArr.getJSONObject(i)
            msgs.add(
                CachedMessageEntity(
                    id = m.getString("id"),
                    conversationId = m.getString("conversationId"),
                    senderUid = m.optString("senderUid", ""),
                    senderName = m.optString("senderName", ""),
                    text = m.optString("text", ""),
                    type = m.optString("type", "TEXT"),
                    status = m.optString("status", "SENT"),
                    createdAtMs = m.optLong("createdAtMs", 0L),
                    voiceDurationSec = m.optLong("voiceDurationSec", 0L),
                    attachmentName = m.optString("attachmentName", ""),
                    pendingUpload = false,
                    retryCount = 0
                )
            )
        }

        val drafts = mutableListOf<MessageDraftEntity>()
        val draftArr = obj.optJSONArray("drafts") ?: JSONArray()
        for (i in 0 until draftArr.length()) {
            val d = draftArr.getJSONObject(i)
            drafts.add(
                MessageDraftEntity(
                    conversationId = d.getString("conversationId"),
                    text = d.optString("text", ""),
                    updatedAtMs = d.optLong("updatedAtMs", 0L)
                )
            )
        }

        return RestoredBackupPayload(
            exportedAtMs = obj.optLong("exportedAtMs", 0L),
            ownerUsername = obj.optString("ownerUsername", ""),
            conversations = convs,
            messages = msgs,
            drafts = drafts
        )
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val raw = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return try {
            SecretKeySpec(raw, "AES")
        } finally {
            raw.fill(0)
        }
    }
}
