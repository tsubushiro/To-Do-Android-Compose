package com.tsubushiro.todocompose.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

interface TimeProvider {
    fun currentTimeMillis(): Long

    fun currentInstant(): Instant = Instant.ofEpochMilli(currentTimeMillis())

    fun zoneId(): ZoneId

    fun today(): LocalDate = currentInstant().atZone(zoneId()).toLocalDate()

    fun now(): LocalDateTime = currentInstant().atZone(zoneId()).toLocalDateTime()
}
