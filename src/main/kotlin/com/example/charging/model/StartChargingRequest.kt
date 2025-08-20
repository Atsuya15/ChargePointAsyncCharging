package com.example.charging.model

import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.util.UUID

data class StartChargingRequest(
    val stationId: UUID,

    @field:Size(min = 20, max = 80)
    @field:Pattern(regexp = "^[A-Za-z0-9\\-._~]+$")
    val driverToken: String,
    val callbackUrl: String
)
