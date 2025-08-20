package com.example.charging.service

import com.example.charging.model.StartChargingRequest
import com.example.charging.queue.MessageQueue
import com.example.charging.queue.QueueEnvelope
import org.springframework.stereotype.Service

@Service
class RequestQueueService(private val messageQueue: MessageQueue) {
    private val log = org.slf4j.LoggerFactory.getLogger(javaClass)
    fun enqueue(request: StartChargingRequest) {
        log.info("Enqueuing request: stationId={}, callback={}", request.stationId, request.callbackUrl)
        messageQueue.publish(QueueEnvelope(request))
    }
}
