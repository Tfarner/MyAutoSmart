package com.twentyfourseven.myautosmart.ui

import androidx.lifecycle.*
import com.twentyfourseven.myautosmart.MyAutoSmartApp
import com.twentyfourseven.myautosmart.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(private val dao: AutoDao, private val prefs: Prefs) : ViewModel() {
    val query = MutableStateFlow(""); val year = MutableStateFlow<Int?>(null)
    val results = combine(query, year) { q, y -> q to y }.flatMapLatest { (q, y) -> dao.searchVehicles(q.trim(), y) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val acknowledged = prefs.safetyAcknowledged.map<Boolean, Boolean?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun acknowledge() = viewModelScope.launch { prefs.acknowledge() }

    fun vehicle(id: Long) = dao.vehicle(id)
    fun modules(id: Long) = dao.modulesFor(id)
    fun module(id: Long) = dao.module(id)
    fun allModules() = dao.allModules()
    fun pins(id: Long) = dao.pinsFor(id)
    fun keyBlanks(id: Long) = dao.keyBlanksFor(id)
    fun procedures(id: Long) = dao.proceduresFor(id)

    companion object {
        fun factory(app: MyAutoSmartApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(c: Class<T>) = AppViewModel(app.db.dao(), app.prefs) as T
        }
    }
}
