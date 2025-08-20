package com.example.charging.queue

import com.example.charging.model.StartChargingRequest

data class QueueEnvelope(
    val request: StartChargingRequest,
    val attempt: Int = 0
)
