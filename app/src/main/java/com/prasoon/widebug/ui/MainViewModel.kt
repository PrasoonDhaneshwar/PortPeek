package com.prasoon.widebug.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prasoon.widebug.data.PortRepository
import com.prasoon.widebug.data.PortState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Keeps the app's screen up to date. Outlives rotation, so a search in progress carries on. */
class MainViewModel(private val repository: PortRepository) : ViewModel() {
    private var search: Job? = null

    val state: StateFlow<PortState> = repository.state

    init {
        viewModelScope.launch { repository.changes.collect { refresh() } }
    }

    fun refresh() {
        repository.update()
        if (search?.isActive == true) return
        search = viewModelScope.launch { repository.refresh() }
    }
}
