package com.example.charging.model

import java.util.*

data class Decision(
    val stationId: UUID,
    val driverToken: String,
    val status: DecisionStatus
)
