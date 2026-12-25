package pl.oki.frostalert.ui.screens

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pl.oki.frostalert.R
import pl.oki.frostalert.data.local.SettingsDataStore
import pl.oki.frostalert.data.remote.OpenMeteoApi
import pl.oki.frostalert.data.repository.LocationRepository
import pl.oki.frostalert.utils.AppResult
import pl.oki.frostalert.utils.WeatherCalculations
import javax.inject.Inject

data class MapGridPoint(
    val latOffset: Int,
    val lonOffset: Int,
    val latitude: Double,
    val longitude: Double,
    val frostProbability: Int,
    val minTemp: Double
)

data class FrostMapUiState(
    val gridPoints: List<MapGridPoint> = emptyList(),
    val centerLat: Double = 0.0,
    val centerLon: Double = 0.0,
    val hasCenter: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val radiusKm: Int = 50
)

@HiltViewModel
class FrostMapViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val locationRepository: LocationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FrostMapUiState())
    val uiState: StateFlow<FrostMapUiState> = _uiState.asStateFlow()

    fun loadMapData() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val prefs = settingsDataStore.userPreferencesFlow.first()

                val location = locationRepository.getEffectiveLocation()
                if (location == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = context.getString(R.string.error_location_unavailable)
                    )
                    return@launch
                }
                val centerLat = location.latitude
                val centerLon = location.longitude

                val result = OpenMeteoApi.getWeather(centerLat, centerLon)
                if (result is AppResult.Success) {
                    val weather = result.data
                    val tempThreshold = if (prefs.isAutoModeEnabled) 1.0 else prefs.tempThreshold
                    val humidityThreshold = if (prefs.isAutoModeEnabled) 75.0 else prefs.humidityThreshold.toDouble()
                    val precipitationThreshold = if (prefs.isAutoModeEnabled) 0.2 else prefs.precipitationThreshold
                    if (WeatherCalculations.evaluateNightFrostRisk(
                            hourly = weather.hourly,
                            tempThreshold = tempThreshold,
                            humidityThreshold = humidityThreshold,
                            precipitationThreshold = precipitationThreshold,
                            sensitivity = prefs.sensitivity,
                            appMode = prefs.appMode
                        ) == null
                    ) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            errorMessage = context.getString(R.string.home_pull_to_refresh)
                        )
                        return@launch
                    }

                    val gridSize = 7
                    val halfGrid = gridSize / 2
                    // ~14 km lat step and ~14 km lon step at Polish mid-latitudes (~52°N)
                    val stepDegLat = 0.13
                    val stepDegLon = 0.20

                    val points = mutableListOf<MapGridPoint>()
                    for (row in -halfGrid..halfGrid) {
                        for (col in -halfGrid..halfGrid) {
                            val lat = centerLat + (row * stepDegLat)
                            val lon = centerLon + (col * stepDegLon)
                            val distanceFromCenter = kotlin.math.sqrt((row * row + col * col).toDouble())
                            // Synthetic spatial variation: approximates microclimate differences
                            // using position-based sine wave (±1.5°C) plus distance scaling (+0.15°C/cell)
                            val tempVariation = (kotlin.math.sin(lat * 10 + lon * 10) * 1.5) + (distanceFromCenter * 0.15)
                            val nightRisk = WeatherCalculations.evaluateNightFrostRisk(
                                hourly = weather.hourly,
                                tempThreshold = tempThreshold,
                                humidityThreshold = humidityThreshold,
                                precipitationThreshold = precipitationThreshold,
                                sensitivity = prefs.sensitivity,
                                appMode = prefs.appMode,
                                temperatureAdjustment = tempVariation
                            )

                            if (nightRisk != null) {
                                points.add(MapGridPoint(
                                    row,
                                    col,
                                    lat,
                                    lon,
                                    nightRisk.frostProbability,
                                    nightRisk.minTemp
                                ))
                            }
                        }
                    }

                    _uiState.value = FrostMapUiState(
                        gridPoints = points,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        hasCenter = true,
                        isLoading = false,
                        radiusKm = 50
                    )
                } else if (result is AppResult.Error) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = result.error.message
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = e.message
                )
            }
        }
    }
}
