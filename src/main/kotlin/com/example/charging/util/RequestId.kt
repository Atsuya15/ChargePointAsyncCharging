package com.example.charging.util

import java.security.MessageDigest

object RequestId {
    fun of(stationId: String, driverToken: String, callbackUrl: String): String {
        val src = "$stationId|$driverToken|$callbackUrl"
        val d = MessageDigest.getInstance("SHA-256").digest(src.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }
}
