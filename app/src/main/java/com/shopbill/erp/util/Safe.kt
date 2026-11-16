package com.shopbill.erp.util

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM backups behind a passphrase. Format: "SBILL1" + salt(16) + iv(12) + ciphertext. */
object Safe {

    private const val MAGIC = "SBILL1"
    private const val ITER = 210000

    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size > 6 && String(bytes, 0, 6, Charsets.US_ASCII) == MAGIC

    fun encrypt(plain: String, passphrase: String): ByteArray {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = derive(passphrase, salt)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        val out = java.io.ByteArrayOutputStream()
        out.write(MAGIC.toByteArray(Charsets.US_ASCII))
        out.write(salt); out.write(iv); out.write(ct)
        return out.toByteArray()
    }

    fun decrypt(bytes: ByteArray, passphrase: String): String {
        require(isEncrypted(bytes)) { "not a ShopBill backup" }
        val salt = bytes.copyOfRange(6, 22)
        val iv = bytes.copyOfRange(22, 34)
        val ct = bytes.copyOfRange(34, bytes.size)
        val key = derive(passphrase, salt)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return String(c.doFinal(ct), Charsets.UTF_8)
    }

    private fun derive(passphrase: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITER, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }
}
