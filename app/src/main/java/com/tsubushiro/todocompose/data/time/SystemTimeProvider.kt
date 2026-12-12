package com.tsubushiro.todocompose.data.time

import com.tsubushiro.todocompose.domain.time.TimeProvider
import java.time.ZoneId
import javax.inject.Inject

class SystemTimeProvider
    @Inject
    constructor() : TimeProvider {
        override fun currentTimeMillis(): Long = System.currentTimeMillis()

        override fun zoneId(): ZoneId = ZoneId.systemDefault()
    }
