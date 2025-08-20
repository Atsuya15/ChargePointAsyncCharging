package com.example.charging.persistence

import com.example.charging.model.Decision
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Repository

@Repository
class DeadLetterRepository {
    private val log = LoggerFactory.getLogger(javaClass)
    private val deadLetters = mutableListOf<Decision>()
    
    fun save(decision: Decision) {
        deadLetters.add(decision)
        log.error("Dead letter recorded for decision: {}", decision)
    }

    fun findAll(): List<Decision> = deadLetters.toList()
}
