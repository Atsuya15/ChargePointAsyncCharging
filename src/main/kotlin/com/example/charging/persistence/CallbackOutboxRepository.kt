package com.example.charging.persistence

import org.springframework.stereotype.Repository
import java.util.concurrent.ConcurrentHashMap

@Repository
class CallbackOutboxRepository {
    private val sent = ConcurrentHashMap.newKeySet<String>()
    fun markSent(requestId: String) { sent.add(requestId) }
    fun wasSent(requestId: String) = requestId in sent
}
