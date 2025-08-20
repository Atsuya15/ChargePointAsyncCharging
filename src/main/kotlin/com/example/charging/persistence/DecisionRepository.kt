package com.example.charging.persistence

import com.example.charging.model.Decision
import org.springframework.stereotype.Repository

@Repository
class DecisionRepository {

    private val store = mutableListOf<Decision>()

    fun save(decision: Decision) {
        store.add(decision)
    }

    fun findAll(): List<Decision> = store.toList()
}
