package com.tsubushiro.todocompose.di

import com.tsubushiro.todocompose.domain.scheduler.ReminderScheduler
import com.tsubushiro.todocompose.notification.AlarmManagerReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NotificationModule {

    @Binds
    @Singleton
    abstract fun bindReminderScheduler(
        impl: AlarmManagerReminderScheduler
    ): ReminderScheduler
}
