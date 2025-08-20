package com.example.charging.service

import com.example.charging.client.AuthorizationServiceClient
import com.example.charging.model.CallbackDecisionPayload
import com.example.charging.model.Decision
import com.example.charging.model.DecisionStatus
import com.example.charging.persistence.CallbackOutboxRepository
import com.example.charging.persistence.DecisionRepository
import com.example.charging.persistence.DeadLetterRepository
import com.example.charging.queue.MessageQueue
import com.example.charging.queue.QueueEnvelope
import com.example.charging.util.RequestId
import jakarta.annotation.PostConstruct
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

@Service
class AuthorizationWorker(
    private val messageQueue: MessageQueue,
    private val authorizationServiceClient: AuthorizationServiceClient,
    private val callbackNotifier: CallbackNotifier,
    private val decisionRepository: DecisionRepository,
    private val deadLetterRepository: DeadLetterRepository,
    private val callbackOutbox: CallbackOutboxRepository
) {

    private val log = LoggerFactory.getLogger(javaClass)

    @PostConstruct
    fun startWorker() {
        log.info("AuthorizationWorker starting: subscribing to MessageQueue.consume(...)")
        messageQueue.consume { env ->
            log.info("AuthorizationWorker received envelope: attempt={}, stationId={}, callback={}",
                env.attempt, env.request.stationId, env.request.callbackUrl)
            runBlocking {
                val request = env.request
                val attempt = env.attempt
                val requestId = RequestId.of(request.stationId.toString(), request.driverToken, request.callbackUrl)

                try {
                    val timeoutMs = 2000L
                    val decision: Decision = withTimeoutOrNull(timeoutMs) {
                        authorizationServiceClient.authorize(request.stationId, request.driverToken)
                    } ?: Decision(request.stationId, request.driverToken, DecisionStatus.UNKNOWN)

                    decisionRepository.save(decision)

                    val payload = CallbackDecisionPayload(
                        requestId = requestId,
                        stationId = decision.stationId,
                        driverToken = decision.driverToken,
                        status = decision.status
                    )

                    if (!callbackOutbox.wasSent(requestId)) {
                        val ok = callbackNotifier.notify(request.callbackUrl, payload)
                        if (ok) {
                            callbackOutbox.markSent(requestId)
                        } else {
                            deadLetterRepository.save(decision)
                        }
                    } else {
                        log.info("Duplicate callback suppressed for requestId={}", requestId)
                    }
                } catch (ex: Exception) {
                    log.error("Auth error on attempt {} for {}: {}", attempt + 1, request, ex.message)
                    val maxAttempts = 3
                    if (attempt + 1 < maxAttempts) {
                        // simple linear backoff
                        delay(500L * (attempt + 1))
                        messageQueue.publish(QueueEnvelope(request, attempt + 1))
                    } else {
                        // give up after max attempts -> DLQ with UNKNOWN (conservative)
                        deadLetterRepository.save(
                            Decision(request.stationId, request.driverToken, DecisionStatus.UNKNOWN)
                        )
                    }
                }
            }
        }
    }
}
