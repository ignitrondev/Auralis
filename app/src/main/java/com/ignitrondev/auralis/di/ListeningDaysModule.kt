package com.ignitrondev.auralis.di

import android.content.Context
import com.ignitrondev.auralis.domain.model.ListeningDays
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private class DeviceListeningDays(context: Context) : ListeningDays {
    private val preferences = context.getSharedPreferences("listening_days", Context.MODE_PRIVATE)
    private val recorded = MutableStateFlow(
        preferences.getStringSet("days", emptySet()).orEmpty().mapNotNull(String::toLongOrNull).toSet(),
    )
    override val days = recorded.asStateFlow()

    @Synchronized
    override fun record(day: LocalDate) {
        val epochDay = day.toEpochDay()
        if (epochDay in recorded.value) return
        val updated = recorded.value + epochDay
        preferences.edit().putStringSet("days", updated.map(Long::toString).toSet()).apply()
        recorded.value = updated
    }
}

@Module
@InstallIn(SingletonComponent::class)
object ListeningDaysModule {
    @Provides
    @Singleton
    fun provideListeningDays(@ApplicationContext context: Context): ListeningDays = DeviceListeningDays(context)
}
