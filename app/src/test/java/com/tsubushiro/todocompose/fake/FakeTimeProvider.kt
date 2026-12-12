package com.tsubushiro.todocompose.fake

import com.tsubushiro.todocompose.domain.time.TimeProvider
import java.time.ZoneId

class FakeTimeProvider(
    private var currentMillis: Long = 1_765_000_000_000L,
    private val zone: ZoneId = ZoneId.of("Asia/Tokyo"),
) : TimeProvider {
    override fun currentTimeMillis(): Long = currentMillis

    override fun zoneId(): ZoneId = zone

    fun setCurrentTimeMillis(millis: Long) {
        currentMillis = millis
    }

    fun advanceMillis(millis: Long) {
        currentMillis += millis
    }
}
