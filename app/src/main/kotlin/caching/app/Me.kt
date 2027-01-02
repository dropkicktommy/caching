package caching.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import caching.core.Identity
import caching.core.hex
import caching.core.unhex
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable data class Me(val welcomed: Boolean = false, val nickname: String = "", val pubkey: String = "", val sealedKey: String = "", val since: Long = 0, val theme: String = "Match phone", val look: String = "Standard", val color: String = "Purple", val lamp: Float = .45f, val trail: Boolean = true,
    /** Extra help reading the dials. Everything under it stays off until the owner turns this on. */
    val access: Boolean = false, val words: Boolean = true, val speak: Boolean = false, val plain: Boolean = false,
    val privacySeen: Boolean = false, val agreed: Boolean = false, val known: Set<String> = emptySet(), val blocked: Set<String> = emptySet()) {
    val wordsOn get() = access && words
    val speakOn get() = access && speak
    val plainOn get() = access && plain
    val hasProfile get() = pubkey.isNotEmpty()
}

val LocalMe = androidx.compose.runtime.staticCompositionLocalOf { Me() }

/** Who this phone's owner is. There is no account: the profile is a name and a signing key kept on the phone. */
class MeStore(private val file: File) {
    private val atomic = AtomicFile(file); private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(try { json.decodeFromString(Me.serializer(), String(atomic.readFully())) } catch (e: java.io.FileNotFoundException) { Me() } catch (e: Exception) { file.copyTo(File(file.path + ".damaged"), true); Me() })
    val me: StateFlow<Me> = state

    @Synchronized fun update(change: (Me) -> Me) {
        val next = change(state.value); val out = atomic.startWrite()
        try { out.write(json.encodeToString(Me.serializer(), next).toByteArray()); atomic.finishWrite(out) } catch (e: Exception) { atomic.failWrite(out); throw e }
        state.value = next
    }
    /** Keeps the key when only the name changes, because the key is who they are to everyone else. */
    fun save(nickname: String) = update {
        if (it.hasProfile) it.copy(nickname = nickname) else Identity.create().let { id -> it.copy(nickname = nickname, pubkey = id.pubkey, sealedKey = Vault.seal(id.secretForStorage()).hex(), since = System.currentTimeMillis()) }
    }
    fun identity(): Identity? = state.value.takeIf { it.hasProfile }?.let { Identity(Vault.open(it.sealedKey.unhex())) }
}

/** Seals the signing key with one that Android never lets off the phone. */
private object Vault {
    private const val NAME = "caching-identity"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(NAME, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()); generateKey()
        }
    }
    fun seal(b: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, key()); iv + doFinal(b) }
    fun open(b: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)); doFinal(b, 12, b.size - 12) }
}
