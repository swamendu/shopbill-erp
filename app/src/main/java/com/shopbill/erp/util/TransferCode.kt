package com.shopbill.erp.util

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Turns a transfer into a short code two outlets can check without a server. */
object TransferCode {

    private fun mac(secret: ByteArray, data: String): ByteArray {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(secret, "HmacSHA256"))
        return m.doFinal(data.toByteArray(Charsets.UTF_8))
    }

    fun dayBucket(ts: Long = System.currentTimeMillis()): Long = ts / (24L * 3600 * 1000)

    fun code(secret: ByteArray, from: Long, to: Long, itemId: Long, qty: String, seq: Int, bucket: Long): String {
        val raw = mac(secret, "T|$from|$to|$itemId|$qty|$seq|$bucket")
        var n = 0L
        for (i in 0 until 4) n = (n shl 8) or (raw[i].toLong() and 0xFF)
        return (n % 1000000L).toString().padStart(6, '0')
    }

    /** Everything a scanner needs, in one line. */
    fun payload(from: Long, to: Long, itemId: Long, qty: String, seq: Int, bucket: Long, code: String): String =
        "SBX1|$from|$to|$itemId|$qty|$seq|$bucket|$code"

    data class Parsed(val from: Long, val to: Long, val itemId: Long, val qty: String,
                      val seq: Int, val bucket: Long, val code: String)

    fun parse(payload: String): Parsed? = try {
        val p = payload.trim().split("|")
        if (p.size != 8 || p[0] != "SBX1") null
        else Parsed(p[1].toLong(), p[2].toLong(), p[3].toLong(), p[4], p[5].toInt(), p[6].toLong(), p[7])
    } catch (e: Exception) {
        null
    }
}
