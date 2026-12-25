package pl.oki.frostalert.ui.screens

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pl.oki.frostalert.billing.BillingManagerInterface
import pl.oki.frostalert.data.local.UserPreferences
import pl.oki.frostalert.data.repository.SettingsRepository

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private lateinit var viewModel: SettingsViewModel
    private val repository: SettingsRepository = mock()
    private val testDispatcher = StandardTestDispatcher()

    private val defaultPrefs = UserPreferences(
        tempThreshold = 1.0,
        humidityThreshold = 75,
        precipitationThreshold = 0.2,
        sensitivity = 1.0,
        alertStartHour = 19,
        alertEndHour = 8,
        ignoreUntil = 0L,
        carModeHour = 7,
        isAutoModeEnabled = true,
        isCarModeEnabled = true,
        isMataOptionEnabled = false,
        appMode = 0,
        lastFeedbackTimestamp = 0L,
        isProForced = false,
        heatThreshold = 30.0,
        isStormAlertEnabled = true,
        isWateringReminderEnabled = true,
        // geofencing defaults
        isGeofencingEnabled = false,
        // trend notifications
        isTrendChangeNotificationsEnabled = true,
        lastTrend = null,
        pendingTrend = null,
        theme = 2,
        isManualLocationEnabled = false,
        manualLatitude = 52.2297,
        manualLongitude = 21.0122,
        manualLocationName = "Warszawa",
        isOnboardingCompleted = false,
        useFahrenheit = false
        ,
        geofenceRadiusMeters = 20000.0,
        activeLocationId = 0
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        whenever(repository.userPreferencesFlow).thenReturn(MutableStateFlow(defaultPrefs))
        // Use a simple fake registrar implementing the contract
        class FakeRegistrar : pl.oki.frostalert.geofence.GeofenceRegistrarContract {
            override fun registerForCurrentLocation(locationRepo: pl.oki.frostalert.data.repository.LocationRepository) {}
            override fun unregister() {}
            override fun start() {}
            override fun stop() {}
            override fun isRunning(): Boolean = false
        }

        class FakeBillingManager : BillingManagerInterface {
            override val isPro: StateFlow<Boolean> = MutableStateFlow(false)
            override val purchaseError: StateFlow<String?> = MutableStateFlow(null)
            override val purchaseCancelled: StateFlow<Boolean> = MutableStateFlow(false)
            override fun queryProductDetails(onDetailsReady: (com.android.billingclient.api.ProductDetails?) -> Unit) {}
            override fun launchPurchaseFlow(activity: android.app.Activity, productDetails: com.android.billingclient.api.ProductDetails) {}
            override fun restorePurchases() {}
            override fun clearError() {}
            override fun clearCancellation() {}
            override fun disconnect() {}
        }

        val geofenceRegistrar = FakeRegistrar()
        val billingManager = FakeBillingManager()
        val locationRepository: pl.oki.frostalert.data.repository.LocationRepository = mock()
        val savedLocationDao: pl.oki.frostalert.data.local.SavedLocationDao = mock()
        val settingsDataStore: pl.oki.frostalert.data.local.SettingsDataStore = mock()
        whenever(savedLocationDao.getAllLocations()).thenReturn(MutableStateFlow(emptyList()))
        viewModel = SettingsViewModel(repository, geofenceRegistrar, locationRepository, billingManager, savedLocationDao, settingsDataStore)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `updateTheme calls repository`() = runTest(testDispatcher) {
        viewModel.updateTheme(1)
        advanceUntilIdle()
        verify(repository).updateTheme(1)
    }

    @Test
    fun `updateAppMode calls repository`() = runTest(testDispatcher) {
        viewModel.updateAppMode(1)
        advanceUntilIdle()
        verify(repository).updateAppMode(1)
    }

    @Test
    fun `updateMataOptionEnabled calls repository`() = runTest(testDispatcher) {
        viewModel.updateMataOptionEnabled(true)
        advanceUntilIdle()
        verify(repository).updateMataOptionEnabled(true)
    }

    @Test
    fun `updateIsProForced calls repository`() = runTest(testDispatcher) {
        viewModel.updateIsProForced(true)
        advanceUntilIdle()
        verify(repository).updateIsProForced(true)
    }

    @Test
    fun `updateSensitivity calls repository`() = runTest(testDispatcher) {
        viewModel.updateSensitivity(1.5)
        advanceUntilIdle()
        verify(repository).updateSensitivity(1.5)
    }

    @Test
    fun `selectGpsLocation disables manual mode and selects automatic location`() = runTest(testDispatcher) {
        viewModel.selectGpsLocation()
        advanceUntilIdle()

        verify(repository).updateLocationSelection(0, false, 52.2297, 21.0122, "Warszawa")
    }

    @Test
    fun `selectSavedLocation disables manual mode and stores selected id`() = runTest(testDispatcher) {
        val location = pl.oki.frostalert.data.local.SavedLocation(
            id = 3,
            name = "Kraków",
            latitude = 50.0647,
            longitude = 19.9450
        )

        viewModel.selectSavedLocation(location)
        advanceUntilIdle()

        verify(repository).updateLocationSelection(3, false, 52.2297, 21.0122, "Warszawa")
    }

    @Test
    fun `enabling manual location clears any saved location selection`() = runTest(testDispatcher) {
        viewModel.updateManualLocation(true, 50.0, 20.0, "Test")
        advanceUntilIdle()

        verify(repository).updateLocationSelection(0, true, 50.0, 20.0, "Test")
    }

    // ── Morning Brief ─────────────────────────────────────────────────────────

    @Test
    fun `updateMorningBriefEnabled calls repository with true`() = runTest(testDispatcher) {
        viewModel.updateMorningBriefEnabled(true)
        advanceUntilIdle()
        verify(repository).updateMorningBriefEnabled(true)
    }

    @Test
    fun `updateMorningBriefEnabled calls repository with false`() = runTest(testDispatcher) {
        viewModel.updateMorningBriefEnabled(false)
        advanceUntilIdle()
        verify(repository).updateMorningBriefEnabled(false)
    }

    @Test
    fun `updateMorningLearningDays calls repository`() = runTest(testDispatcher) {
        viewModel.updateMorningLearningDays(10)
        advanceUntilIdle()
        verify(repository).updateMorningLearningDays(10)
    }

    @Test
    fun `updateMorningBriefDelayMinutes calls repository`() = runTest(testDispatcher) {
        viewModel.updateMorningBriefDelayMinutes(5)
        advanceUntilIdle()
        verify(repository).updateMorningBriefDelayMinutes(5)
    }
}
