package pl.oki.frostalert.receiver

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pl.oki.frostalert.data.local.FrostDatabase
import pl.oki.frostalert.data.local.SettingsDataStore
import pl.oki.frostalert.data.remote.OpenMeteoApi
import pl.oki.frostalert.data.repository.LocationRepository
import pl.oki.frostalert.utils.AppResult
import pl.oki.frostalert.utils.WeatherCalculations
import pl.oki.frostalert.R

class FrostTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val tile = qsTile
        tile.state = Tile.STATE_ACTIVE
        tile.label = getString(R.string.tile_checking)
        tile.updateTile()

        serviceScope.launch {
            try {
                val settingsDataStore = SettingsDataStore(applicationContext)
                val prefs = settingsDataStore.userPreferencesFlow.first()
                val database = FrostDatabase.getDatabase(applicationContext)
                val locationRepository = LocationRepository(
                    applicationContext,
                    settingsDataStore,
                    database.savedLocationDao()
                )
                val location = locationRepository.getEffectiveLocation()
                if (location == null) {
                    launch(Dispatchers.Main) {
                        tile.label = getString(R.string.tile_error)
                        tile.state = Tile.STATE_UNAVAILABLE
                        tile.updateTile()
                    }
                    return@launch
                }

                val weatherResult = OpenMeteoApi.getWeather(location.latitude, location.longitude)

                launch(Dispatchers.Main) {
                    when (weatherResult) {
                        is AppResult.Success -> {
                            val weather = weatherResult.data
                            val nightRisk = WeatherCalculations.evaluateNightFrostRisk(
                                hourly = weather.hourly,
                                tempThreshold = if (prefs.isAutoModeEnabled) 1.0 else prefs.tempThreshold,
                                humidityThreshold = if (prefs.isAutoModeEnabled) 75.0 else prefs.humidityThreshold.toDouble(),
                                precipitationThreshold = if (prefs.isAutoModeEnabled) 0.2 else prefs.precipitationThreshold,
                                sensitivity = prefs.sensitivity,
                                appMode = prefs.appMode
                            )
                            if (nightRisk == null) {
                                tile.label = getString(R.string.tile_error_network)
                                tile.state = Tile.STATE_UNAVAILABLE
                            } else {
                                tile.label = if (nightRisk.hasRisk) getString(R.string.tile_risk_yes) else getString(R.string.tile_risk_no)
                                tile.state = if (nightRisk.hasRisk) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                            }
                        }
                        is AppResult.Error -> {
                            tile.label = getString(R.string.tile_error_network)
                            tile.state = Tile.STATE_UNAVAILABLE
                        }
                    }
                    tile.updateTile()
                }
            } catch (e: Exception) {
                launch(Dispatchers.Main) {
                    tile.label = getString(R.string.tile_error)
                    tile.state = Tile.STATE_UNAVAILABLE
                    tile.updateTile()
                }
            }
        }
    }

    private fun updateTile() {
        val tile = qsTile
        tile.label = getString(R.string.app_name)
        tile.state = Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}
