package com.em87.weirdclock

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

/**
 * The wall round the [Castle]: what is kept there is sealed, and what
 * comes out of it is all that went in or nothing.
 *
 * Sealed with AES-256-GCM, whose key is made inside the phone's security
 * chip and never leaves it: this app can ask for something to be sealed or
 * opened, and cannot see with what. So the file is of no use on any other
 * phone, nor on this one to anybody who has taken it apart; and a byte of
 * it changed, and it does not open.
 *
 * None of the arithmetic is ours. It is the phone's own cipher, asked for
 * by name, which makes up a new number for every sealing itself and
 * refuses to be given one, since the same twice would undo it.
 *
 * What is sealed begins with what shape it is in, and is sealed together
 * with that and with what it is of, so that neither can be put in the
 * place of the other. A phone with nowhere safe to keep a key — which is
 * asked of every key made, and of the one there is each time what it sealed
 * is opened, and not taken for granted — is left with none, and then
 * nothing is kept: see [Castle.keep] and [Castle.open].
 */
internal object Rampart {

    /** The keys: the phone's, or the tests' own. There is one. */
    interface Keys {
        /** The key there is, or null for none. */
        fun key(): SecretKey?

        /** A new one, in place of any. */
        fun make(): SecretKey

        /** None. */
        fun drop()

        /** Whether [key] is in the security chip, and not somewhere the rest of the phone can read. */
        fun safe(key: SecretKey): Boolean
    }

    /** It is not to be opened, now or ever: it has been touched, or its key is gone. */
    class Broken(why: String, cause: Throwable? = null) : GeneralSecurityException(why, cause)

    @Volatile
    internal var keys: Keys = PhoneKeys

    /** Those found to have nowhere safe: not asked for another key while the clock is running. */
    @Volatile
    private var nowhere: Keys? = null

    /** The key, made if there is none; or null with nowhere safe for one. */
    private fun keyToSealWith(): SecretKey? {
        val keys = keys
        keys.key()?.let { return it }
        if (nowhere === keys) return null
        val made = keys.make()
        val safe = try {
            keys.safe(made)
        } catch (e: GeneralSecurityException) {
            false
        } catch (e: ProviderException) {
            false
        }
        if (safe) return made
        nowhere = keys
        keys.drop()
        return null
    }

    /** [plain] sealed as [what]; or null on a phone with nowhere to keep the key, or one that will not just now. */
    fun seal(plain: ByteArray, what: String): ByteArray? = try {
        keyToSealWith()?.let { key ->
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.updateAAD(of(what))
            val sealed = cipher.doFinal(plain)
            HEAD + byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + sealed
        }
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: ProviderException) {
        null
    }

    /**
     * What was sealed as [what]. Throws [Broken] when it never will be
     * opened, and any other complaint of the phone's when it will not just
     * now.
     */
    fun open(sealed: ByteArray, what: String): ByteArray {
        val iv = sealed.getOrNull(HEAD.size)?.toInt() ?: 0
        val from = HEAD.size + 1 + iv
        if (!isSealed(sealed) || iv != IV_BYTES || sealed.size < from + TAG_BITS / 8) throw Broken("not of this shape")
        val key = keys.key() ?: throw Broken("its key is gone")
        val cipher = Cipher.getInstance(CIPHER)
        return try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, HEAD.size + 1, iv))
            cipher.updateAAD(of(what))
            cipher.doFinal(sealed, from, sealed.size - from)
        } catch (e: AEADBadTagException) {
            throw Broken("touched", e)
        } catch (e: android.security.keystore.KeyPermanentlyInvalidatedException) {
            throw Broken("its key will not do any more", e)
        }
    }

    /** Whether [bytes] begin as something sealed does. */
    fun isSealed(bytes: ByteArray): Boolean = bytes.size > HEAD.size && HEAD.indices.all { bytes[it] == HEAD[it] }

    /** What is sealed with it: the shape it is in and what it is of. */
    private fun of(what: String): ByteArray = HEAD + what.toByteArray(Charsets.UTF_8)

    /**
     * No key: what was sealed with it is noise from now on. Taken away
     * without looking at it first, since one that has gone bad cannot be
     * looked at, and would be in the way of the next for good.
     */
    fun raze() = try {
        keys.drop()
    } catch (e: GeneralSecurityException) {
        // There was none.
    } catch (e: ProviderException) {
        // Nor so.
    }

    /** Whether there is a key: whether anything has been sealed since the last time there was nothing. Complains as [open] does. */
    fun hasKey(): Boolean = keys.key() != null

    /**
     * Whether there is one and the phone says that it is in no safe place:
     * says so, and not merely says nothing just now. It was in one when it
     * was made — see [seal] — so this is another Android, or another mind.
     */
    fun isAdrift(): Boolean = try {
        keys.key()?.let { !keys.safe(it) } == true
    } catch (e: GeneralSecurityException) {
        false
    } catch (e: ProviderException) {
        false
    }

    /** Whether there is one and it is in the security chip, for the settings to say. */
    fun isSafe(): Boolean = try {
        keys.key()?.let { keys.safe(it) } == true
    } catch (e: GeneralSecurityException) {
        false
    } catch (e: ProviderException) {
        false
    }

    private const val CIPHER = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** How anything sealed begins: what it is, and what shape it is in. */
    private val HEAD = byteArrayOf('W'.code.toByte(), 'C'.code.toByte(), 2)
}

/**
 * The phone's own keys: Android's keystore, which makes them in the
 * security chip, where they stay. They ask for no fingerprint and no
 * unlocking, because the clock looks at where it is by night, on a table,
 * locked; the file itself is sealed by the phone from when it is started
 * until it is first unlocked.
 */
private object PhoneKeys : Rampart.Keys {

    private const val STORE = "AndroidKeyStore"
    private const val NAME = "castle.1"

    private fun store() = KeyStore.getInstance(STORE).apply { load(null) }

    override fun key(): SecretKey? = store().getKey(NAME, null) as? SecretKey

    override fun make(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
        init(
            KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
    }.generateKey()

    override fun drop() = store().deleteEntry(NAME)

    override fun safe(key: SecretKey): Boolean {
        val info = SecretKeyFactory.getInstance(key.algorithm, STORE).getKeySpec(key, KeyInfo::class.java) as KeyInfo
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            return info.isInsideSecureHardware
        }
        return info.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT ||
            info.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX ||
            info.securityLevel == KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE
    }
}
