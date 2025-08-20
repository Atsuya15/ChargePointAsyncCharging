package com.example.charging.controller

import com.example.charging.model.StartChargingRequest
import com.example.charging.service.RequestQueueService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import java.util.UUID
import org.mockito.kotlin.check
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

@WebFluxTest(ChargingSessionController::class)
class ChargingSessionControllerTest(
    @Autowired val webTestClient: WebTestClient
) {

    @MockBean
    lateinit var requestQueueService: RequestQueueService

    @Test
    fun `should return 202 Accepted and enqueue for valid request`() {
        val request = StartChargingRequest(
            stationId = UUID.randomUUID(),
            driverToken = "validDriverToken1234567890",
            callbackUrl = "http://localhost:9999/callback"
        )

        webTestClient.post()
            .uri("/api/v1/charging/start")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(request)
            .exchange()
            .expectStatus().isAccepted
            .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.status").isEqualTo("accepted")

        // verify without null placeholders
        verify(requestQueueService, times(1)).enqueue(check {
            assertThat(it.stationId).isEqualTo(request.stationId)
            assertThat(it.driverToken).isEqualTo(request.driverToken)
            assertThat(it.callbackUrl).isEqualTo(request.callbackUrl)
        })
    }

    @Test
    fun `should return 400 Bad Request for invalid driver token`() {
        val request = StartChargingRequest(
            stationId = UUID.randomUUID(),
            driverToken = "tooShort",
            callbackUrl = "http://localhost:9999/callback"
        )

        webTestClient.post()
            .uri("/api/v1/charging/start")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(request)
            .exchange()
            .expectStatus().isBadRequest
            .expectBody()
            .jsonPath("$.status").isEqualTo("invalid")

        verify(requestQueueService, never()).enqueue(org.mockito.kotlin.any())
    }

    @Test
    fun `should return 400 Bad Request for invalid callback url`() {
        val request = StartChargingRequest(
            stationId = UUID.randomUUID(),
            driverToken = "validDriverToken1234567890",
            callbackUrl = "ftp://not-allowed"
        )

        webTestClient.post()
            .uri("/api/v1/charging/start")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(request)
            .exchange()
            .expectStatus().isBadRequest
            .expectBody()
            .jsonPath("$.status").isEqualTo("invalid")

        verify(requestQueueService, never()).enqueue(org.mockito.kotlin.any())
    }
}
