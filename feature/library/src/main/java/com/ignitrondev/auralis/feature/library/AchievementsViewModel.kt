package com.ignitrondev.auralis.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignitrondev.auralis.domain.model.ListeningDays
import com.ignitrondev.auralis.domain.model.ListeningStreak
import com.ignitrondev.auralis.domain.model.localListeningDate
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class AchievementsViewModel @Inject constructor(days: ListeningDays) : ViewModel() {
    val streak = combine(days.days, localListeningDate()) { recorded, today ->
        ListeningStreak.from(recorded, today.toEpochDay())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListeningStreak())
}
