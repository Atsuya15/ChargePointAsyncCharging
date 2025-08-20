package com.example.charging.client

import com.example.charging.model.Decision
import com.example.charging.model.DecisionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.springframework.stereotype.Component
import java.util.*

@Component
class AuthorizationServiceClient {

    // Simulate HTTP call with coroutine suspend function
    suspend fun authorize(stationId: UUID, driverToken: String): Decision = withContext(Dispatchers.IO) {

        // --- TEST HOOKS for different scenarios ---

        //Timeout case:
        // If driverToken starts with "DELAY_", simulate a slow backend (>2s).
        // The worker has a 2s timeout, so this will trigger status=UNKNOWN.
        if (driverToken.startsWith("DELAY_")) {
            delay(3_000) // longer than worker timeout
        }

        // Exception case:
        // If driverToken starts with "ERROR_", throw an exception.
        // Worker will retry 3 times, then push to DLQ with status=UNKNOWN.
        if (driverToken.startsWith("ERROR_")) {
            throw RuntimeException("Forced exception for testing DLQ")
        }

        // --- Normal behaviour (happy path) ---
        delay(100) // pretend network latency

        // Define a simple allowlist of "authorized" tokens
        val allowed = listOf("validDriverToken1234567890", "sampleToken1234567890" , "InvalidDriverToken1234567890")

        val status = when {
            // Happy path: if driverToken is in the allowlist -> ALLOWED
            driverToken in allowed -> DecisionStatus.ALLOWED

            // Otherwise -> NOT_ALLOWED
            else -> DecisionStatus.NOT_ALLOWED
        }

        Decision(stationId, driverToken, status)
    }
}
