package com.example.charging.queue

interface MessageQueue {
    fun publish(envelope: QueueEnvelope)
    fun consume(consumer: (QueueEnvelope) -> Unit)
}
