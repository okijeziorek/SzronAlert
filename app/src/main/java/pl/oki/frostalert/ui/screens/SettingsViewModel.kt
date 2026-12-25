package pl.oki.frostalert.ui.screens

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.oki.frostalert.billing.BillingManagerInterface
import pl.oki.frostalert.billing.BillingClientWrapper
import pl.oki.frostalert.billing.ProductInfo
import pl.oki.frostalert.billing.SubscriptionState
import pl.oki.frostalert.data.local.UserPreferences
import pl.oki.frostalert.data.repository.SettingsRepository
import com.android.billingclient.api.ProductDetails
import javax.inject.Inject

sealed interface GpsLocationStatus {
    data object Idle : GpsLocationStatus
    data object Loading : GpsLocationStatus
    data object Unavailable : GpsLocationStatus
    data class Available(val latitude: Double, val longitude: Double) : GpsLocationStatus
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val geofenceRegistrar: pl.oki.frostalert.geofence.GeofenceRegistrarContract,
    private val locationRepository: pl.oki.frostalert.data.repository.LocationRepository,
    private val billingManager: BillingManagerInterface,
    private val savedLocationDao: pl.oki.frostalert.data.local.SavedLocationDao,
    private val settingsDataStore: pl.oki.frostalert.data.local.SettingsDataStore
) : ViewModel() {

    private val _gpsLocationStatus = MutableStateFlow<GpsLocationStatus>(GpsLocationStatus.Idle)
    val gpsLocationStatus: StateFlow<GpsLocationStatus> = _gpsLocationStatus

    init {
        geofenceRegistrar.start()
    }

    val savedLocations: StateFlow<List<pl.oki.frostalert.data.local.SavedLocation>> =
        savedLocationDao.getAllLocations()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userPreferences: StateFlow<UserPreferences?> = settingsRepository.userPreferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    /** All app features are free; every user receives PRO access. */
    val isPro: StateFlow<Boolean> =
        kotlinx.coroutines.flow.MutableStateFlow(true)

    /** Emits the last billing error message, or `null` when there is no error. */
    val purchaseError: StateFlow<String?> = billingManager.purchaseError
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    /** Emits `true` when the user cancelled the Play purchase sheet. */
    val purchaseCancelled: StateFlow<Boolean> = billingManager.purchaseCancelled
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    /** Available PRO product offerings (subscriptions + one-time). */
    val availableProducts: StateFlow<List<ProductInfo>> =
        (billingManager as? BillingClientWrapper)?.availableProducts
            ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList())

    /** Current subscription state (if user has active subscription). */
    val subscriptionState: StateFlow<SubscriptionState> =
        (billingManager as? BillingClientWrapper)?.subscriptionState
            ?: kotlinx.coroutines.flow.MutableStateFlow(SubscriptionState.inactive())

    /** Initiates the Play Billing purchase flow for a specific product. */
    fun launchPurchaseFlow(activity: Activity, productInfo: ProductInfo) {
        billingManager.launchPurchaseFlow(activity, productInfo.productDetails)
    }

    /** Initiates the Play Billing purchase flow for PRO (legacy - shows first available product). */
    fun launchPurchaseFlow(activity: Activity) {
        billingManager.queryProductDetails { productDetails ->
            productDetails?.let { billingManager.launchPurchaseFlow(activity, it) }
        }
    }

    /** Restores previous purchases from Google Play. */
    fun restorePurchases() {
        billingManager.restorePurchases()
    }

    /** Clears the last purchase error (e.g. after showing a snackbar). */
    fun clearPurchaseError() {
        billingManager.clearError()
    }

    /** Clears the purchase-cancelled signal after the UI has handled it. */
    fun clearPurchaseCancellation() {
        billingManager.clearCancellation()
    }

    fun updateLastFeedbackTimestamp(timestamp: Long) {
        viewModelScope.launch {
            settingsRepository.updateLastFeedbackTimestamp(timestamp)
        }
    }

    fun updateIgnoreUntil(timestamp: Long) {
        viewModelScope.launch {
            settingsRepository.updateIgnoreUntil(timestamp)
        }
    }

    fun updateIsProForced(isForced: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateIsProForced(isForced)
        }
    }

    fun updateAutoModeEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateAutoModeEnabled(isEnabled)
        }
    }

    fun updateMataOptionEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateMataOptionEnabled(isEnabled)
        }
    }

    fun updateAppMode(mode: Int) {
        viewModelScope.launch {
            settingsRepository.updateAppMode(mode)
        }
    }

    fun updateHeatThreshold(threshold: Double) {
        viewModelScope.launch {
            settingsRepository.updateHeatThreshold(threshold)
        }
    }

    fun updateStormAlertEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateStormAlertEnabled(isEnabled)
        }
    }

    fun updateWateringReminderEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateWateringReminderEnabled(isEnabled)
        }
    }

    fun updateTempThreshold(threshold: Double) {
        viewModelScope.launch {
            settingsRepository.updateTempThreshold(threshold)
        }
    }

    fun updateHumidityThreshold(threshold: Int) {
        viewModelScope.launch {
            settingsRepository.updateHumidityThreshold(threshold)
        }
    }

    fun updatePrecipitationThreshold(threshold: Double) {
        viewModelScope.launch {
            settingsRepository.updatePrecipitationThreshold(threshold)
        }
    }

    fun updateSensitivity(value: Double) {
        viewModelScope.launch {
            settingsRepository.updateSensitivity(value)
        }
    }

    fun updateAlertStartHour(hour: Int) {
        viewModelScope.launch {
            settingsRepository.updateAlertStartHour(hour)
        }
    }

    fun updateAlertEndHour(hour: Int) {
        viewModelScope.launch {
            settingsRepository.updateAlertEndHour(hour)
        }
    }

    fun updateCarModeEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateCarModeEnabled(isEnabled)
        }
    }

    fun updateCarModeHour(hour: Int) {
        viewModelScope.launch {
            settingsRepository.updateCarModeHour(hour)
        }
    }

    fun updateTheme(value: Int) {
        viewModelScope.launch {
            settingsRepository.updateTheme(value)
        }
    }

    fun updateManualLocation(isEnabled: Boolean, lat: Double, lon: Double, name: String) {
        viewModelScope.launch {
            settingsRepository.updateLocationSelection(0, isEnabled, lat, lon, name)
            registerGeofenceForCurrentSettings()
        }
    }

    fun selectGpsLocation() {
        viewModelScope.launch {
            val prefs = settingsRepository.userPreferencesFlow.first()
            settingsRepository.updateLocationSelection(
                0,
                false,
                prefs.manualLatitude,
                prefs.manualLongitude,
                prefs.manualLocationName
            )
            registerGeofenceForCurrentSettings()
        }
    }

    fun selectSavedLocation(location: pl.oki.frostalert.data.local.SavedLocation) {
        viewModelScope.launch {
            val prefs = settingsRepository.userPreferencesFlow.first()
            settingsRepository.updateLocationSelection(
                location.id,
                false,
                prefs.manualLatitude,
                prefs.manualLongitude,
                prefs.manualLocationName
            )
            registerGeofenceForCurrentSettings()
        }
    }

    fun refreshGpsLocation() {
        viewModelScope.launch {
            _gpsLocationStatus.value = GpsLocationStatus.Loading
            val location = locationRepository.getCurrentGpsLocation()
            _gpsLocationStatus.value = if (location == null) {
                GpsLocationStatus.Unavailable
            } else {
                GpsLocationStatus.Available(location.latitude, location.longitude)
            }
        }
    }

    fun setOnboardingCompleted(isCompleted: Boolean) {
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(isCompleted)
        }
    }

    fun updateUseFahrenheit(useFahrenheit: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateUseFahrenheit(useFahrenheit)
        }
    }

    fun updateGeofencingEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateGeofencingEnabled(isEnabled)
            if (isEnabled) {
                registerGeofenceForCurrentSettings()
            } else {
                geofenceRegistrar.unregister()
            }
        }
    }

    fun updateGeofenceRadius(radiusMeters: Double) {
        viewModelScope.launch {
            settingsRepository.updateGeofenceRadius(radiusMeters)
        }
    }

    fun updateTrendChangeNotificationsEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateTrendChangeNotificationsEnabled(isEnabled)
        }
    }

    fun updateCalendarSyncEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateCalendarSyncEnabled(isEnabled)
        }
    }

    fun updateTtsEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateTtsEnabled(isEnabled)
        }
    }

    fun updateEnabledDashboardCards(cards: Set<String>) {
        viewModelScope.launch {
            settingsRepository.updateEnabledDashboardCards(cards)
        }
    }

    fun updateDashboardCardOrder(order: String) {
        viewModelScope.launch {
            settingsRepository.updateDashboardCardOrder(order)
        }
    }

    fun updateSmartHomeEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSmartHomeEnabled(isEnabled)
        }
    }

    fun updateSmartHomeWebhookUrl(url: String) {
        viewModelScope.launch {
            settingsRepository.updateSmartHomeWebhookUrl(url)
        }
    }

    fun updateSmartHomeThreshold(threshold: Int) {
        viewModelScope.launch {
            settingsRepository.updateSmartHomeThreshold(threshold)
        }
    }

    fun updateSmartHomeIftttKey(key: String) {
        viewModelScope.launch {
            settingsRepository.updateSmartHomeIftttKey(key)
        }
    }

    fun updateMorningBriefEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateMorningBriefEnabled(isEnabled)
        }
    }

    fun updateMorningLearningDays(days: Int) {
        viewModelScope.launch {
            settingsRepository.updateMorningLearningDays(days)
        }
    }

    fun updateMorningBriefDelayMinutes(minutes: Int) {
        viewModelScope.launch {
            settingsRepository.updateMorningBriefDelayMinutes(minutes)
        }
    }

    fun updateLastTrend(trend: pl.oki.frostalert.utils.TrendCalculations.TrendDirection?) {
        viewModelScope.launch {
            settingsRepository.updateLastTrend(trend)
        }
    }

    private val _locationLimitReached = kotlinx.coroutines.flow.MutableStateFlow(false)
    val locationLimitReached: StateFlow<Boolean> = _locationLimitReached

    fun saveCurrentLocation(name: String, lat: Double, lon: Double) {
        viewModelScope.launch {
            val count = savedLocationDao.getCount()
            if (count < 5) {
                savedLocationDao.insert(
                    pl.oki.frostalert.data.local.SavedLocation(
                        name = name,
                        latitude = lat,
                        longitude = lon
                    )
                )
                _locationLimitReached.value = false
            } else {
                _locationLimitReached.value = true
            }
        }
    }

    fun clearLocationLimitWarning() {
        _locationLimitReached.value = false
    }

    fun deleteSavedLocation(location: pl.oki.frostalert.data.local.SavedLocation) {
        viewModelScope.launch {
            savedLocationDao.delete(location)
            // Reset active location if deleted
            val prefs = settingsRepository.userPreferencesFlow.first()
            if (prefs.activeLocationId == location.id) {
                settingsDataStore.updateLocationSelection(
                    0,
                    false,
                    prefs.manualLatitude,
                    prefs.manualLongitude,
                    prefs.manualLocationName
                )
            }
        }
    }

    private fun registerGeofenceForCurrentSettings() {
        try {
            geofenceRegistrar.registerForCurrentLocation(locationRepository)
        } catch (e: Exception) {
            android.util.Log.w("SettingsViewModel", "Failed to register geofence: ${e.message}")
        }
    }

    fun updateAppLanguage(languageCode: String) {
        viewModelScope.launch {
            settingsRepository.updateAppLanguage(languageCode)
        }
    }
}
