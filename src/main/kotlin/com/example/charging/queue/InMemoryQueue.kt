package com.example.charging.queue

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

@Component
class InMemoryQueue : MessageQueue {
    private val queue = LinkedBlockingQueue<QueueEnvelope>()
    private val log = LoggerFactory.getLogger(javaClass)

    override fun publish(envelope: QueueEnvelope) = queue.put(envelope)

    override fun consume(consumer: (QueueEnvelope) -> Unit) {
        thread(start = true) {
            while (true) {
                try { consumer(queue.take()) }
                catch (ex: Exception) { log.error("Queue consumer error: {}", ex.message) }
            }
        }
    }
}
