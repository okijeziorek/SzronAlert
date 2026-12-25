package pl.oki.frostalert.ui.screens

import android.app.Activity
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import pl.oki.frostalert.utils.LocaleHelper
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView
import pl.oki.frostalert.R
import pl.oki.frostalert.data.local.UserPreferences
import pl.oki.frostalert.receiver.CarModeReceiver
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val userPreferences by viewModel.userPreferences.collectAsState()
    val isPro by viewModel.isPro.collectAsState()
    val purchaseError by viewModel.purchaseError.collectAsState()
    val locationLimitReached by viewModel.locationLimitReached.collectAsState()
    val availableProducts by viewModel.availableProducts.collectAsState()
    val subscriptionState by viewModel.subscriptionState.collectAsState()
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }
    var showPurchaseDialog by remember { mutableStateOf(false) }
    var isPurchasing by remember { mutableStateOf(false) }
    val purchaseCancelled by viewModel.purchaseCancelled.collectAsState()

    purchaseError?.let { error ->
        LaunchedEffect(error) {
            isPurchasing = false
            android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
            viewModel.clearPurchaseError()
        }
    }

    @Composable
    fun LocationSettingsSection(
        viewModel: SettingsViewModel,
        prefs: UserPreferences
    ) {
        val context = LocalContext.current
        val savedLocations by viewModel.savedLocations.collectAsState()
        val gpsLocationStatus by viewModel.gpsLocationStatus.collectAsState()
        var locationPermissionGranted by remember {
            mutableStateOf(hasLocationPermission(context))
        }
        var locationServicesEnabled by remember {
            mutableStateOf(areLocationServicesEnabled(context))
        }
        var permissionRequested by rememberSaveable { mutableStateOf(false) }

        var nameText by remember(prefs.manualLocationName) {
            mutableStateOf(prefs.manualLocationName)
        }
        var latText by remember(prefs.manualLatitude) {
            mutableStateOf(prefs.manualLatitude.toString())
        }
        var lonText by remember(prefs.manualLongitude) {
            mutableStateOf(prefs.manualLongitude.toString())
        }

        val settingsLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            locationPermissionGranted = hasLocationPermission(context)
            locationServicesEnabled = areLocationServicesEnabled(context)
            if (locationPermissionGranted && locationServicesEnabled) {
                viewModel.selectGpsLocation()
                viewModel.refreshGpsLocation()
            }
        }
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            locationPermissionGranted = hasLocationPermission(context)
            locationServicesEnabled = areLocationServicesEnabled(context)
            permissionRequested = true
            if (locationPermissionGranted && locationServicesEnabled) {
                viewModel.selectGpsLocation()
                viewModel.refreshGpsLocation()
            }
        }

        val activity = context as? Activity
        val shouldShowPermissionRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION) ||
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_COARSE_LOCATION)
        } == true
        val permissionPermanentlyDenied =
            permissionRequested && !locationPermissionGranted && !shouldShowPermissionRationale

        fun activateGps() {
            when {
                !locationPermissionGranted -> {
                    permissionRequested = true
                    if (permissionPermanentlyDenied) {
                        settingsLauncher.launch(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }
                !locationServicesEnabled -> settingsLauncher.launch(
                    Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                )
                else -> {
                    viewModel.selectGpsLocation()
                    viewModel.refreshGpsLocation()
                }
            }
        }

        val gpsSelected = prefs.activeLocationId == 0 && !prefs.isManualLocationEnabled
        val gpsStatusText = when {
            !locationPermissionGranted -> stringResource(R.string.location_permission_needed)
            !locationServicesEnabled -> stringResource(R.string.location_services_disabled)
            gpsLocationStatus is GpsLocationStatus.Loading -> stringResource(R.string.location_gps_loading)
            gpsLocationStatus is GpsLocationStatus.Available -> {
                val position = gpsLocationStatus as GpsLocationStatus.Available
                stringResource(
                    R.string.location_gps_found,
                    position.latitude,
                    position.longitude
                )
            }
            gpsLocationStatus is GpsLocationStatus.Unavailable -> stringResource(R.string.location_gps_unavailable)
            else -> stringResource(R.string.location_gps_ready)
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = ::activateGps),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = gpsSelected, onClick = ::activateGps)
                    Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(
                            text = stringResource(R.string.location_gps_auto),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = gpsStatusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (locationPermissionGranted && locationServicesEnabled)
                                MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.error
                        )
                    }
                    if (gpsLocationStatus is GpsLocationStatus.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp).padding(end = 4.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = ::activateGps) {
                        Text(
                            when {
                                !locationPermissionGranted && permissionPermanentlyDenied ->
                                    stringResource(R.string.location_open_app_settings)
                                !locationPermissionGranted -> stringResource(R.string.location_allow_permission)
                                !locationServicesEnabled -> stringResource(R.string.location_open_device_settings)
                                else -> stringResource(R.string.location_refresh_gps)
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        viewModel.updateManualLocation(
                            true,
                            prefs.manualLatitude,
                            prefs.manualLongitude,
                            prefs.manualLocationName
                        )
                    }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = prefs.activeLocationId == 0 && prefs.isManualLocationEnabled,
                    onClick = {
                        viewModel.updateManualLocation(
                            true,
                            prefs.manualLatitude,
                            prefs.manualLongitude,
                            prefs.manualLocationName
                        )
                    }
                )
                Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(
                        text = stringResource(R.string.location_manual_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(R.string.location_manual_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (prefs.isManualLocationEnabled && prefs.activeLocationId == 0) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                label = { Text(stringResource(R.string.location_name_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = nameText.isBlank(),
                supportingText = if (nameText.isBlank()) {
                    { Text(stringResource(R.string.location_name_required)) }
                } else {
                    null
                }
            )
            val latitude = parseCoordinate(latText)
            val longitude = parseCoordinate(lonText)
            val latitudeError = when {
                latitude == null -> stringResource(R.string.location_input_error)
                latitude !in -90.0..90.0 -> stringResource(R.string.location_lat_range_error)
                else -> null
            }
            val longitudeError = when {
                longitude == null -> stringResource(R.string.location_input_error)
                longitude !in -180.0..180.0 -> stringResource(R.string.location_lon_range_error)
                else -> null
            }
            val nameError = nameText.isBlank()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it },
                    label = { Text(stringResource(R.string.location_lat_label)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    isError = latitudeError != null,
                    supportingText = latitudeError?.let { { Text(it) } }
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = { lonText = it },
                    label = { Text(stringResource(R.string.location_lon_label)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    isError = longitudeError != null,
                    supportingText = longitudeError?.let { { Text(it) } }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = {
                        val lat = latitude ?: return@Button
                        val lon = longitude ?: return@Button
                        viewModel.updateManualLocation(true, lat, lon, nameText.trim())
                    },
                    enabled = latitudeError == null && longitudeError == null && !nameError
                ) {
                    Text(stringResource(R.string.save_location))
                }
            }
            OutlinedButton(
                onClick = {
                    val lat = latitude ?: return@OutlinedButton
                    val lon = longitude ?: return@OutlinedButton
                    viewModel.saveCurrentLocation(nameText.trim(), lat, lon)
                },
                modifier = Modifier.align(Alignment.End),
                enabled = latitudeError == null && longitudeError == null && !nameError
            ) {
                Text(stringResource(R.string.location_save_as_separate))
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.location_saved_locations_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        if (savedLocations.isEmpty()) {
            Text(
                text = stringResource(R.string.location_saved_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            savedLocations.forEach { location ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectSavedLocation(location) }
                            .padding(start = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = prefs.activeLocationId == location.id,
                            onClick = { viewModel.selectSavedLocation(location) }
                        )
                        Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(
                                text = location.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.4f, %.4f",
                                    location.latitude,
                                    location.longitude
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.deleteSavedLocation(location) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.location_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    // Reset purchasing state when the user cancels the Play purchase sheet.
    LaunchedEffect(purchaseCancelled) {
        if (purchaseCancelled) {
            isPurchasing = false
            viewModel.clearPurchaseCancellation()
        }
    }

    // Close the purchase dialog automatically once PRO status is confirmed.
    LaunchedEffect(isPro) {
        if (isPro) {
            isPurchasing = false
            showPurchaseDialog = false
        }
    }

    if (locationLimitReached) {
        LaunchedEffect(locationLimitReached) {
            android.widget.Toast.makeText(context, context.getString(R.string.location_limit_reached), android.widget.Toast.LENGTH_SHORT).show()
            viewModel.clearLocationLimitWarning()
        }
    }

    if (userPreferences == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else {
        val prefs = userPreferences!!

        if (!isPro) {
            val adLoader = remember(context) {
                AdLoader.Builder(context, context.getString(R.string.admob_native_unit_id))
                    .forNativeAd { ad: NativeAd ->
                        nativeAd?.destroy()
                        nativeAd = ad
                    }
                    .build()
            }
            LaunchedEffect(adLoader) { adLoader.loadAd(AdRequest.Builder().build()) }
            DisposableEffect(Unit) { onDispose { nativeAd?.destroy() } }
        }

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.settings_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // PRO Status Card (if user has PRO)
                if (isPro) {
                    SubscriptionStatusCard(
                        subscriptionState = subscriptionState,
                        isPro = isPro,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }

                if (!isPro) {
                    Button(onClick = {
                        showPurchaseDialog = true
                    }, modifier = Modifier.fillMaxWidth()) {
                        SingleLineText(text = stringResource(R.string.buy_pro), style = MaterialTheme.typography.bodyLarge)
                    }

                    Spacer(Modifier.height(16.dp))
                    nativeAd?.let { ad ->
                        AndroidView(
                            modifier = Modifier.fillMaxWidth(),
                            factory = { ctx -> LayoutInflater.from(ctx).inflate(R.layout.native_ad_layout, FrameLayout(ctx), false) as NativeAdView },
                            update = { adView -> populateNativeAdView(ad, adView) }
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                }

                SectionTitle(stringResource(R.string.section_app_profile))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = prefs.appMode == 0,
                        onClick = { viewModel.updateAppMode(0) },
                        shape = MaterialTheme.shapes.medium
                    ) {
                        SingleLineText(text = stringResource(R.string.profile_car), style = MaterialTheme.typography.bodyMedium)
                    }
                    SegmentedButton(
                        selected = prefs.appMode == 1,
                        onClick = { viewModel.updateAppMode(1) },
                        shape = MaterialTheme.shapes.medium
                    ) {
                        SingleLineText(text = stringResource(R.string.profile_garden), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    text = if (prefs.appMode == 0) stringResource(R.string.profile_car_desc) else stringResource(R.string.profile_garden_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
                )

                SectionTitle(stringResource(R.string.section_location))
                LocationSettingsSection(viewModel, prefs)

                Spacer(Modifier.height(16.dp))
                var showGeofenceHistory by remember { mutableStateOf(false) }
                Button(onClick = { showGeofenceHistory = true }, modifier = Modifier.fillMaxWidth()) {
                    SingleLineText(text = stringResource(R.string.geofence_history_title), style = MaterialTheme.typography.bodyLarge)
                }

                if (showGeofenceHistory) {
                    Dialog(onDismissRequest = { showGeofenceHistory = false }) {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            GeofenceHistoryScreen()
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
                // Geofence radius setting
                Text(stringResource(R.string.geofence_radius_title), style = MaterialTheme.typography.titleMedium)
                val radiusKm = prefs.geofenceRadiusMeters / 1000.0
                var sliderRadius by remember { mutableFloatStateOf(radiusKm.toFloat()) }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Slider(value = sliderRadius, onValueChange = {
                        sliderRadius = it
                    }, valueRange = 1f..100f, steps = 99)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SingleLineText(text = "${String.format(Locale.US, "%.0f", sliderRadius)} km", style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = { viewModel.updateGeofenceRadius((sliderRadius * 1000.0)) }) {
                            SingleLineText(text = stringResource(R.string.geofence_radius_save), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { sliderRadius = 5f }) { SingleLineText(text = "5 km", style = MaterialTheme.typography.bodyMedium) }
                        Button(onClick = { sliderRadius = 10f }) { SingleLineText(text = "10 km", style = MaterialTheme.typography.bodyMedium) }
                        Button(onClick = { sliderRadius = 20f }) { SingleLineText(text = "20 km", style = MaterialTheme.typography.bodyMedium) }
                        Button(onClick = { sliderRadius = 50f }) { SingleLineText(text = "50 km", style = MaterialTheme.typography.bodyMedium) }
                    }
                }

                SectionTitle(stringResource(R.string.section_summer_settings))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleLineText(text = stringResource(R.string.storm_alert_label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(
                        checked = prefs.isStormAlertEnabled,
                        onCheckedChange = { viewModel.updateStormAlertEnabled(it) }
                    )
                }
                
                if (prefs.appMode == 1) { // Tylko w trybie Garden
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SingleLineText(text = stringResource(R.string.watering_reminder_label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(
                            checked = prefs.isWateringReminderEnabled,
                            onCheckedChange = { viewModel.updateWateringReminderEnabled(it) }
                        )
                    }
                }

                SettingSlider(
                    label = stringResource(R.string.heat_threshold_label),
                    value = prefs.heatThreshold.toFloat(),
                    onValueChange = { viewModel.updateHeatThreshold(it.toDouble()) },
                    range = 20f..40f,
                    steps = 20,
                    format = if (prefs.useFahrenheit) "%.0f °F" else "%.0f °C"
                )

                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))

                SectionTitle(stringResource(R.string.section_frost_options))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleLineText(text = stringResource(R.string.mata_option_label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(
                        checked = prefs.isMataOptionEnabled,
                        onCheckedChange = { viewModel.updateMataOptionEnabled(it) }
                    )
                }
                Text(stringResource(R.string.mata_option_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))

                SectionTitle(stringResource(R.string.section_units))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleLineText(text = stringResource(R.string.use_fahrenheit_label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.useFahrenheit, onCheckedChange = { viewModel.updateUseFahrenheit(it) })
                }

                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))

                SectionTitle(stringResource(R.string.section_appearance))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = prefs.theme == 0, onClick = { viewModel.updateTheme(0) }, shape = MaterialTheme.shapes.medium) { SingleLineText(text = stringResource(R.string.theme_light), style = MaterialTheme.typography.bodyMedium) }
                    SegmentedButton(selected = prefs.theme == 1, onClick = { viewModel.updateTheme(1) }, shape = MaterialTheme.shapes.medium) { SingleLineText(text = stringResource(R.string.theme_dark), style = MaterialTheme.typography.bodyMedium) }
                    SegmentedButton(selected = prefs.theme == 2, onClick = { viewModel.updateTheme(2) }, shape = MaterialTheme.shapes.medium) { SingleLineText(text = stringResource(R.string.theme_auto), style = MaterialTheme.typography.bodyMedium) }
                }

                Spacer(Modifier.height(16.dp))
                SectionTitle(stringResource(R.string.section_language))
                var showLanguageDialog by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLanguageDialog = true }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleLineText(
                        text = stringResource(R.string.settings_language_current),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = LocaleHelper.getLanguageName(context, prefs.appLanguage),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (showLanguageDialog) {
                    AlertDialog(
                        onDismissRequest = { showLanguageDialog = false },
                        title = { Text(stringResource(R.string.settings_language_dialog_title)) },
                        text = {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LocaleHelper.supportedLanguages.forEach { langCode ->
                                    val isSelected = prefs.appLanguage == langCode
                                    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    val bgColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(2.dp, borderColor, RoundedCornerShape(12.dp))
                                            .clickable {
                                                viewModel.updateAppLanguage(langCode)
                                                showLanguageDialog = false
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = bgColor
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = LocaleHelper.getLanguageName(context, langCode),
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {}
                    )
                }

                Spacer(Modifier.height(24.dp))
                SectionTitle(stringResource(R.string.section_algorithm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleLineText(text = stringResource(R.string.auto_mode), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.isAutoModeEnabled, onCheckedChange = { viewModel.updateAutoModeEnabled(it) })
                }
                
                SettingSlider(
                    label = stringResource(R.string.sensitivity_label),
                    value = prefs.sensitivity.toFloat(),
                    onValueChange = { viewModel.updateSensitivity(it.toDouble()) },
                    range = 0.5f..2.0f,
                    steps = 15,
                    format = "x %.1f"
                )
                Text(stringResource(R.string.sensitivity_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 16.dp))

                SettingSlider(
                    label = stringResource(R.string.temp_threshold),
                    value = prefs.tempThreshold.toFloat(),
                    onValueChange = { viewModel.updateTempThreshold(it.toDouble()) },
                    range = -10f..10f,
                    steps = 19,
                    format = if (prefs.useFahrenheit) "%.1f °F" else "%.1f °C",
                    enabled = !prefs.isAutoModeEnabled
                )
                
                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))

                SectionTitle(stringResource(R.string.section_geofencing))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.geofencing_label),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.geofencing_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = prefs.isGeofencingEnabled,
                        onCheckedChange = {
                            // Delegujemy logikę rejestracji do ViewModel / GeofenceRegistrar
                            viewModel.updateGeofencingEnabled(it)
                        }
                    )
                }

                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))

                SectionTitle(stringResource(R.string.section_notifications))
                SettingSlider(label = stringResource(R.string.alert_start), value = prefs.alertStartHour.toFloat(), onValueChange = { viewModel.updateAlertStartHour(it.toInt()) }, range = 0f..23f, steps = 23, format = "%.0f:00")
                SettingSlider(label = stringResource(R.string.alert_end), value = prefs.alertEndHour.toFloat(), onValueChange = { viewModel.updateAlertEndHour(it.toInt()) }, range = 0f..23f, steps = 23, format = "%.0f:00")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleLineText(text = stringResource(R.string.trend_change_notifications_label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(
                        checked = prefs.isTrendChangeNotificationsEnabled,
                        onCheckedChange = { viewModel.updateTrendChangeNotificationsEnabled(it) }
                    )
                }

                // B2: Calendar sync toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.calendar_sync_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.calendar_sync_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = prefs.isCalendarSyncEnabled,
                        onCheckedChange = { viewModel.updateCalendarSyncEnabled(it) }
                    )
                }

                // B4: TTS toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tts_enabled_label),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.tts_enabled_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = prefs.isTtsEnabled,
                        onCheckedChange = { viewModel.updateTtsEnabled(it) }
                    )
                }

                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))

                SectionTitle(stringResource(R.string.section_morning_brief))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.morning_brief_label),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.morning_brief_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = prefs.isMorningBriefEnabled,
                        onCheckedChange = { viewModel.updateMorningBriefEnabled(it) }
                    )
                }
                if (prefs.isMorningBriefEnabled) {
                    SettingSlider(
                        label = stringResource(R.string.morning_brief_delay_label),
                        value = prefs.morningBriefDelayMinutes.toFloat(),
                        onValueChange = { viewModel.updateMorningBriefDelayMinutes(it.toInt()) },
                        range = 0f..30f,
                        steps = 29,
                        format = "%.0f"
                    )
                    SettingSlider(
                        label = stringResource(R.string.morning_brief_learning_days_label),
                        value = prefs.morningLearningDays.toFloat(),
                        onValueChange = { viewModel.updateMorningLearningDays(it.toInt()) },
                        range = 3f..30f,
                        steps = 27,
                        format = "%.0f"
                    )
                }

                Spacer(Modifier.height(24.dp))
                SectionTitle(stringResource(R.string.car_mode_title))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.car_mode_desc),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Switch(
                        checked = prefs.isCarModeEnabled,
                        onCheckedChange = {
                            viewModel.updateCarModeEnabled(it)
                            val carModeReceiver = CarModeReceiver()
                            if (it) carModeReceiver.schedule(context, prefs.carModeHour) else carModeReceiver.cancel(context)
                        }
                    )
                }
                SettingSlider(
                    label = stringResource(R.string.car_mode_check_hour),
                    value = prefs.carModeHour.toFloat(),
                    onValueChange = {
                        viewModel.updateCarModeHour(it.toInt())
                        if (prefs.isCarModeEnabled) CarModeReceiver().schedule(context, it.toInt())
                    },
                    range = 0f..23f,
                    steps = 23,
                    format = "%.0f:00",
                    enabled = prefs.isCarModeEnabled
                )

                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))

                SectionTitle(stringResource(R.string.section_calibration))
                val calibrationViewModel: CalibrationViewModel = hiltViewModel()
                val calibrationState by calibrationViewModel.uiState.collectAsState()

                if (calibrationState.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                } else {
                    calibrationState.calibrationResult?.let { result ->
                        // Dokładność predykcji
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.calibration_accuracy),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "%.1f%%".format(Locale.US, result.accuracyPercentage),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    result.accuracyPercentage >= 80 -> MaterialTheme.colorScheme.primary
                                    result.accuracyPercentage >= 60 -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.error
                                }
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        // Liczba feedbacków
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.calibration_feedback_count),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = result.totalFeedback.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        // Wyjaśnienie
                        Text(
                            text = calibrationViewModel.getCalibrationExplanation(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Przycisk zastosowania rekomendacji
                        if (calibrationState.shouldShowSuggestions) {
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { calibrationViewModel.applyCalibrationRecommendations() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SingleLineText(text = stringResource(R.string.calibration_apply_recommendations), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    } ?: run {
                        // Brak danych
                        Text(
                            text = stringResource(R.string.calibration_no_data),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.calibration_explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))
                SectionTitle(stringResource(R.string.section_advanced_tools))

                var showDashboardConfig by remember { mutableStateOf(false) }
                Button(onClick = { showDashboardConfig = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.dashboard_config_title),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showDashboardConfig) {
                    Dialog(onDismissRequest = { showDashboardConfig = false }) {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            DashboardConfigScreen()
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                var showSmartHome by remember { mutableStateOf(false) }
                Button(onClick = { showSmartHome = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.smart_home_title),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showSmartHome) {
                    Dialog(onDismissRequest = { showSmartHome = false }) {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            SmartHomeSettingsScreen()
                        }
                    }
                }
            }
        }
    }

    // Purchase Dialog
    if (showPurchaseDialog) {
        Dialog(onDismissRequest = {
            isPurchasing = false
            showPurchaseDialog = false
        }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface
            ) {
                PurchaseScreen(
                    availableProducts = availableProducts,
                    isPurchasing = isPurchasing,
                    onProductSelected = { productInfo ->
                        isPurchasing = true
                        viewModel.launchPurchaseFlow(context as Activity, productInfo)
                        // Dialog is closed reactively via LaunchedEffect(isPro) above.
                    },
                    onRestorePurchases = {
                        viewModel.restorePurchases()
                    },
                    onDismiss = {
                        isPurchasing = false
                        showPurchaseDialog = false
                    }
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        HorizontalDivider(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
            thickness = 1.dp
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SingleLineText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    fontWeight: FontWeight? = null
) {
    Text(
        text = text,
        style = style,
        modifier = modifier,
        color = color,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis
    )
}

private fun populateNativeAdView(nativeAd: NativeAd, adView: NativeAdView) {
    adView.headlineView = adView.findViewById(R.id.ad_headline)
    adView.bodyView = adView.findViewById(R.id.ad_body)
    adView.callToActionView = adView.findViewById(R.id.ad_call_to_action)
    (adView.headlineView as? TextView)?.text = nativeAd.headline
    adView.headlineView?.visibility = if (nativeAd.headline == null) View.INVISIBLE else View.VISIBLE
    (adView.bodyView as? TextView)?.text = nativeAd.body
    adView.bodyView?.visibility = if (nativeAd.body == null) View.INVISIBLE else View.VISIBLE
    (adView.callToActionView as? Button)?.text = nativeAd.callToAction
    adView.callToActionView?.visibility = if (nativeAd.callToAction == null) View.INVISIBLE else View.VISIBLE
    adView.setNativeAd(nativeAd)
}

@Composable
private fun SettingSlider(label: String, value: Float, onValueChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, steps: Int, format: String, enabled: Boolean = true) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SingleLineText(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            SingleLineText(
                text = String.format(Locale.US, format, value),
                style = MaterialTheme.typography.bodyLarge
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range, steps = steps, enabled = enabled)
    }
}

private fun parseCoordinate(value: String): Double? =
    value.trim().replace(',', '.').toDoubleOrNull()

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun areLocationServicesEnabled(context: Context): Boolean {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        locationManager.isLocationEnabled
    } else {
        locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }
}
