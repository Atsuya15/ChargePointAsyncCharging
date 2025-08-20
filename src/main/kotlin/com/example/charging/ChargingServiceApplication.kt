package com.example.charging

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
open class ChargingServiceApplication

fun main(args: Array<String>) {
    runApplication<ChargingServiceApplication>(*args)
}
