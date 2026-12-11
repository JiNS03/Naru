package com.daejeontransit.app.ui.screens

import com.daejeontransit.app.data.bus.busErrorText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daejeontransit.app.TransitApp
import com.daejeontransit.app.data.bus.StopArrivals
import com.daejeontransit.app.data.fav.FavGroup
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.subway.Departure
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.data.subway.TimetableEngine
import com.daejeontransit.app.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class BusState(val data: StopArrivals? = null, val error: String? = null, val loading: Boolean = false)

class FavoritesViewModel(private val app: TransitApp) : ViewModel() {
    val favorites: StateFlow<List<Favorite>> =
        app.favorites.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val groups: StateFlow<List<FavGroup>> =
        app.favorites.groups.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _subway = MutableStateFlow<Map<Long, List<Departure>>>(emptyMap())
    val subway = _subway.asStateFlow()

    private val _bus = MutableStateFlow<Map<String, BusState>>(emptyMap())
    val bus = _bus.asStateFlow()

    private val _isSample = MutableStateFlow(false)
    val isSample = _isSample.asStateFlow()

    private val _dayTypeLabel = MutableStateFlow("")
    val dayTypeLabel = _dayTypeLabel.asStateFlow()

    private var loadedServiceDate: LocalDate? = null

    init {
        viewModelScope.launch { app.favorites.removeDuplicateSubway() }
        viewModelScope.launch { _isSample.value = app.timetables.isSample() }
        viewModelScope.launch {
            favorites.collect { list ->
                reloadSubway(list)
                refreshBus(list, force = false)
            }
        }
        // 버스는 30초마다, 지하철은 운행일이 바뀌면(새벽 3시) 다시 계산한다.
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                refreshBus(favorites.value, force = false)
                if (TimetableEngine.serviceDate(LocalDateTime.now()) != loadedServiceDate) reloadSubway(favorites.value)
            }
        }
    }

    private suspend fun reloadSubway(list: List<Favorite>) {
        val now = LocalDateTime.now()
        _subway.value = list.filter { it.type == FavoriteType.SUBWAY && it.direction != null }.associate {
            it.id to app.timetables.departures(it.placeKey, Direction.valueOf(it.direction!!), now)
        }
        _dayTypeLabel.value = app.timetables.dayTypeFor(now).label
        loadedServiceDate = TimetableEngine.serviceDate(now)
    }

    fun refreshBus(list: List<Favorite> = favorites.value, force: Boolean = true) {
        val stopIds = list.filter { it.type == FavoriteType.BUS_STOP }.map { it.placeKey }.distinct()
        stopIds.forEach { id ->
            viewModelScope.launch {
                _bus.value = _bus.value + (id to (_bus.value[id] ?: BusState()).copy(loading = true))
                val result = app.bus.arrivals(id, force)
                _bus.value = _bus.value + (id to BusState(
                    data = result.getOrNull() ?: _bus.value[id]?.data,
                    error = result.exceptionOrNull()?.let { busErrorText(it) },
                    loading = false,
                ))
            }
        }
    }

    private fun afterChange() {
        viewModelScope.launch {
            app.lastTrainScheduler.rescheduleAll()
            WidgetUpdater.updateNow(app)
        }
    }

    fun update(favorite: Favorite) = viewModelScope.launch { app.favorites.update(favorite); afterChange() }
    fun remove(favorite: Favorite) = viewModelScope.launch { app.favorites.remove(favorite); afterChange() }
    fun move(favorite: Favorite, delta: Int) = viewModelScope.launch { app.favorites.move(favorite, delta); afterChange() }
    fun swap(favorite: Favorite, neighbor: Favorite) = viewModelScope.launch { app.favorites.swap(favorite, neighbor); afterChange() }
    fun addGroup(name: String, then: (Long) -> Unit = {}) =
        viewModelScope.launch { then(app.favorites.addGroup(name)); afterChange() }
    fun renameGroup(group: FavGroup, name: String) = viewModelScope.launch { app.favorites.renameGroup(group, name); afterChange() }
    fun setGroup(favorite: Favorite, groupId: Long?) = viewModelScope.launch { app.favorites.setGroup(favorite, groupId); afterChange() }
    fun removeGroup(group: FavGroup) = viewModelScope.launch { app.favorites.removeGroup(group); afterChange() }
}
