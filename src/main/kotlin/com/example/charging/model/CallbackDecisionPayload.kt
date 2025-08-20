package com.example.charging.model

import com.fasterxml.jackson.databind.PropertyNamingStrategies
import com.fasterxml.jackson.databind.annotation.JsonNaming
import java.util.*

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class CallbackDecisionPayload(
    val requestId: String,
    val stationId: UUID,
    val driverToken: String,
    val status: DecisionStatus
)
