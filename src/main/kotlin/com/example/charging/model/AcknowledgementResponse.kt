package com.example.charging.model

import java.util.*

data class AcknowledgementResponse(
    val stationId: UUID,
    val driverToken: String,
    val status: String,
    val message: String
)
