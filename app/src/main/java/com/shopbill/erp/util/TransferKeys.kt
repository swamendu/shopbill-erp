package com.shopbill.erp.util

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The shared secret that lets two outlets prove a transfer to each other with no network.
 * The secret itself is kept encrypted by a key that never leaves the Android keystore.
 */
object TransferKeys {

    private const val ALIAS = "shopbill_transfer_kek"
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ" // Crockford base32

    private fun keystore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun kek(): SecretKey {
        val ks = keystore()
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun newSecret(): ByteArray = ByteArray(32).also { SecureRandom().nextBytes(it) }

    /** Encrypts a secret for storage. Returns hex of iv + ciphertext. */
    fun seal(secret: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, kek())
        val ct = c.doFinal(secret)
        return (c.iv + ct).joinToString("") { "%02x".format(it) }
    }

    fun open(blob: String): ByteArray? = try {
        val raw = blob.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val iv = raw.copyOfRange(0, 12)
        val ct = raw.copyOfRange(12, raw.size)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, kek(), GCMParameterSpec(128, iv))
        c.doFinal(ct)
    } catch (e: Exception) {
        null
    }

    fun fingerprint(secret: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256").digest(secret)
        return md.take(4).joinToString("") { "%02X".format(it) }
    }

    fun encode(secret: ByteArray): String {
        val sum = MessageDigest.getInstance("SHA-256").digest(secret).take(2).joinToString("") { "%02X".format(it) }
        return base32(secret) + "-" + sum
    }

    fun decode(code: String): ByteArray? = try {
        val clean = code.trim().replace(" ", "").uppercase()
        val parts = clean.split("-")
        if (parts.size != 2) null else {
            val secret = unBase32(parts[0])
            if (secret != null && encode(secret).endsWith("-" + parts[1])) secret else null
        }
    } catch (e: Exception) {
        null
    }

    private fun base32(data: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                sb.append(ALPHABET[(buffer shr (bits - 5)) and 31])
                bits -= 5
            }
        }
        if (bits > 0) sb.append(ALPHABET[(buffer shl (5 - bits)) and 31])
        return sb.toString()
    }

    private fun unBase32(s: String): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (ch in s) {
            val v = ALPHABET.indexOf(ch)
            if (v < 0) return null
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                out.write((buffer shr (bits - 8)) and 0xFF)
                bits -= 8
            }
        }
        return out.toByteArray()
    }
}
