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
    fun allJobs() = dao.allJobs()
    fun job(id: Long) = dao.job(id)
    fun totalOwedCents() = dao.totalOwedCents()
    fun saveJob(job: JobRecord, done: (Long) -> Unit = {}) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        val id = if (job.id == 0L) dao.insertJob(job.copy(createdAtMs = now, updatedAtMs = now))
                 else { dao.updateJob(job.copy(updatedAtMs = now)); job.id }
        done(id)
    }
    fun deleteJob(job: JobRecord) = viewModelScope.launch { dao.deleteJob(job) }

    /** In-session scan results that auto-fill a new job record. Local memory only. */
    data class SessionDraft(
        val vin: String = "", val vehicle: String = "", val ecuLabel: String = "",
        val radioCode: String = "", val latitude: Double? = null, val longitude: Double? = null,
        val photoRefs: List<String> = emptyList(),
    )
    val session = MutableStateFlow(SessionDraft())
    fun updateSession(transform: (SessionDraft) -> SessionDraft) { session.value = transform(session.value) }
    fun pins(id: Long) = dao.pinsFor(id)
    fun keyBlanks(id: Long) = dao.keyBlanksFor(id)
    fun procedures(id: Long) = dao.proceduresFor(id)

    companion object {
        fun factory(app: MyAutoSmartApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(c: Class<T>) = AppViewModel(app.db.dao(), app.prefs) as T
        }
    }
}
