package com.example.charging.controller

import com.example.charging.model.AcknowledgementResponse
import com.example.charging.model.StartChargingRequest
import com.example.charging.service.RequestQueueService
import org.springframework.http.ResponseEntity
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.*
import java.net.URI

@RestController
@RequestMapping("/api/v1/charging")
open class ChargingSessionController(
    private val requestQueueService: RequestQueueService
) {
    @PostMapping("/start")
    fun startChargingSession(@RequestBody request: StartChargingRequest): ResponseEntity<AcknowledgementResponse> {
        if (!isValidDriverToken(request.driverToken)) {
            return ResponseEntity.badRequest().body(
                AcknowledgementResponse(request.stationId, request.driverToken, "invalid", "Invalid driver token")
            )
        }
        if (!isValidCallbackUrl(request.callbackUrl)) {
            return ResponseEntity.badRequest().body(
                AcknowledgementResponse(request.stationId, request.driverToken, "invalid", "Invalid callback URL")
            )
        }
        requestQueueService.enqueue(request)

        return ResponseEntity.accepted().body(
            AcknowledgementResponse(
                request.stationId, request.driverToken, "accepted",
                "Request is being processed asynchronously. The result will be sent to the provided callback URL."
            )
        )
    }

    private fun isValidDriverToken(token: String) =
        Regex("^[A-Za-z0-9\\-._~]{20,80}$").matches(token)

    private fun isValidCallbackUrl(url: String): Boolean {
        return try {
            if (!Regex("^https?://.+", RegexOption.IGNORE_CASE).matches(url)) return false
            val uri = java.net.URI(url)
            !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }
}