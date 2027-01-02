package caching.core

import fr.acinq.secp256k1.Secp256k1
import kotlinx.serialization.json.*
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
fun String.unhex(): ByteArray {
    require(length % 2 == 0) { "odd hex length" }
    return ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)

/** A person's permanent signing key. The secret never leaves the phone except in a backup. */
class Identity(private val secret: ByteArray) {
    /** For saving, sealed, in this phone's private storage and for the backup the person makes. */
    fun secretForStorage() = secret.copyOf()
    val pubkey: String = Secp256k1.pubkeyCreate(secret).copyOfRange(1, 33).hex()

    fun sign(kind: Int, tags: List<List<String>>, content: String, createdAt: Long): SignedMessage {
        val id = SignedMessage.idOf(pubkey, createdAt, kind, tags, content)
        val aux = ByteArray(32).also(random::nextBytes)
        return SignedMessage(id.hex(), pubkey, createdAt, kind, tags, content, Secp256k1.signSchnorr(id, secret, aux).hex())
    }

    /** A key only this person and [other] can work out, for messages nobody else in a race may read. */
    fun shared(other: String): ByteArray = sha256("spotquest-direct".toByteArray() + Secp256k1.pubKeyTweakMul(byteArrayOf(2) + other.unhex(), secret).copyOfRange(1, 33)) // only the x half, which is the same whichever sign either key has

    companion object {
        private val random = SecureRandom()
        fun create(): Identity {
            while (true) {
                val s = ByteArray(32).also(random::nextBytes)
                if (Secp256k1.secKeyVerify(s)) return Identity(s)
            }
        }
    }
}

/** The one signed format, carried by text link or by relay (Nostr NIP-01 layout). */
data class SignedMessage(
    val id: String, val pubkey: String, val createdAt: Long, val kind: Int,
    val tags: List<List<String>>, val content: String, val sig: String,
) {
    fun isValid(): Boolean = try {
        val h = idOf(pubkey, createdAt, kind, tags, content)
        h.hex() == id && Secp256k1.verifySchnorr(sig.unhex(), h, pubkey.unhex())
    } catch (e: Exception) { false }

    fun tag(name: String) = tags.firstOrNull { it.size > 1 && it[0] == name }?.get(1)

    fun toJson() = buildJsonObject {
        put("id", id); put("pubkey", pubkey); put("created_at", createdAt); put("kind", kind)
        put("tags", tagsJson(tags)); put("content", content); put("sig", sig)
    }

    companion object {
        private fun tagsJson(tags: List<List<String>>) =
            JsonArray(tags.map { t -> JsonArray(t.map { JsonPrimitive(it) }) })

        fun idOf(pubkey: String, createdAt: Long, kind: Int, tags: List<List<String>>, content: String): ByteArray =
            sha256(buildJsonArray { add(0); add(pubkey); add(createdAt); add(kind); add(tagsJson(tags)); add(content) }
                .toString().toByteArray())

        fun fromJson(o: JsonObject) = SignedMessage(
            o.getValue("id").jsonPrimitive.content, o.getValue("pubkey").jsonPrimitive.content,
            o.getValue("created_at").jsonPrimitive.long, o.getValue("kind").jsonPrimitive.int,
            o.getValue("tags").jsonArray.map { t -> t.jsonArray.map { it.jsonPrimitive.content } },
            o.getValue("content").jsonPrimitive.content, o.getValue("sig").jsonPrimitive.content,
        )
    }
}

/** AES-256-GCM. Relays and web hosts only ever see the sealed form. */
class RaceCipher(key: ByteArray) {
    private val k = SecretKeySpec(key.also { require(it.size == 32) }, "AES")
    fun seal(plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also(random::nextBytes)
        return iv + Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)); doFinal(plain) }
    }
    fun open(sealed: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, sealed, 0, 12)); doFinal(sealed, 12, sealed.size - 12)
        }
    companion object { private val random = SecureRandom() }
}
