package com.shopbill.erp.util

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object Sec {
    private const val ITER = 120_000
    private const val LEN = 256

    fun newSalt(): String {
        val b = ByteArray(16)
        SecureRandom().nextBytes(b)
        return b.joinToString("") { String.format("%02x", it) }
    }

    fun hash(pin: String, saltHex: String): String {
        val salt = ByteArray(saltHex.length / 2) {
            saltHex.substring(it * 2, it * 2 + 2).toInt(16).toByte()
        }
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITER, LEN)
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
        return f.generateSecret(spec).encoded.joinToString("") { String.format("%02x", it) }
    }

    fun verify(pin: String, salt: String, hash: String): Boolean {
        return try { hash(pin, salt) == hash } catch (e: Exception) { false }
    }
}
