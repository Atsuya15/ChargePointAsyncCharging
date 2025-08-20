package com.example.charging.service

import com.example.charging.model.CallbackDecisionPayload
import kotlinx.coroutines.delay
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.awaitBodilessEntity

@Service
class CallbackNotifier(private val webClientBuilder: WebClient.Builder) {

    private val log = LoggerFactory.getLogger(javaClass)
    private val maxRetries = 3
    private val retryDelayMs = 1000L

    suspend fun notify(callbackUrl: String, body: CallbackDecisionPayload): Boolean {
        repeat(maxRetries) { idx ->
            val attempt = idx + 1
            try {
                webClientBuilder.build()
                    .post()
                    .uri(callbackUrl)
                    .bodyValue(body)
                    .retrieve()
                    .awaitBodilessEntity()
                log.info("Callback successful for requestId={}", body.requestId)
                return true
            } catch (ex: Exception) {
                log.warn("Attempt {} failed to post callback for requestId={}: {}", attempt, body.requestId, ex.message)
                if (attempt < maxRetries) delay(retryDelayMs)
            }
        }
        log.error("Callback failed after {} attempts for requestId={}", maxRetries, body.requestId)
        return false
    }
}
