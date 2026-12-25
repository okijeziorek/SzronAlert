package pl.oki.frostalert.utils

import android.content.Context
import android.util.Log
import pl.oki.frostalert.R
import pl.oki.frostalert.data.local.TemperatureRecord
import pl.oki.frostalert.data.remote.HourlyForecast
import pl.oki.frostalert.shared.core.FrostCore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object WeatherCalculations {

    private const val TAG = "WeatherCalculations"

    data class NightFrostRisk(
        val minTemp: Double,
        val hasRisk: Boolean,
        val frostProbability: Int,
        val temperature: Double,
        val humidity: Double,
        val precipitation: Double,
        val weatherCode: Int,
        val windSpeed: Double
    )

    private data class HourlyWeather(
        val temperature: Double,
        val humidity: Double,
        val precipitation: Double,
        val weatherCode: Int,
        val windSpeed: Double
    )
    
    fun calculateDewPoint(temp: Double, humidity: Double): Double {
        if (humidity <= 0.0 || humidity > 100.0) {
            Log.w(TAG, "calculateDewPoint: invalid humidity=$humidity, falling back to temp=$temp")
            return temp
        }
        return FrostCore.calculateDewPoint(temp, humidity)
    }

    fun estimateSurfaceTemp(temp: Double, weatherCode: Int, sensitivity: Double = 1.0, appMode: Int = 0): Double {
        return FrostCore.estimateSurfaceTemp(temp, weatherCode, sensitivity, appMode)
    }

    fun hasFrostRisk(
        temp: Double,
        humidity: Double,
        precip: Double,
        weatherCode: Int,
        tempThreshold: Double,
        humidityThreshold: Double,
        precipitationThreshold: Double,
        sensitivity: Double = 1.0,
        windSpeed: Double = 0.0,
        appMode: Int = 0
    ): Boolean {
        return FrostCore.hasFrostRisk(
            temp = temp,
            humidity = humidity,
            precip = precip,
            weatherCode = weatherCode,
            tempThreshold = tempThreshold,
            humidityThreshold = humidityThreshold,
            precipitationThreshold = precipitationThreshold,
            sensitivity = sensitivity,
            windSpeed = windSpeed,
            appMode = appMode
        )
    }

    /**
     * Oblicza prawdopodobieństwo szronu jako wartość 0-100.
     * Uwzględnia: odległość temperatury od progu, punkt rosy, wilgotność,
     * kod pogody (czyste niebo = wyższe ryzyko) oraz wiatr.
     */
    fun calculateFrostProbability(
        temp: Double,
        humidity: Double,
        precip: Double,
        weatherCode: Int,
        tempThreshold: Double,
        humidityThreshold: Double,
        precipitationThreshold: Double,
        sensitivity: Double = 1.0,
        windSpeed: Double = 0.0,
        appMode: Int = 0
    ): Int {
        return FrostCore.calculateFrostProbability(
            temp = temp,
            humidity = humidity,
            precip = precip,
            weatherCode = weatherCode,
            tempThreshold = tempThreshold,
            humidityThreshold = humidityThreshold,
            precipitationThreshold = precipitationThreshold,
            sensitivity = sensitivity,
            windSpeed = windSpeed,
            appMode = appMode
        )
    }

    /**
     * Poziom ryzyka szronu na podstawie prawdopodobieństwa.
     */
    enum class FrostProbabilityLevel {
        VERY_HIGH, HIGH, MODERATE, LOW, MINIMAL
    }

    /**
     * Zwraca poziom ryzyka szronu na podstawie prawdopodobieństwa (0-100).
     */
    fun getFrostProbabilityLevel(probability: Int): FrostProbabilityLevel {
        return when (FrostCore.getFrostProbabilityLevel(probability)) {
            FrostCore.ProbabilityLevel.VERY_HIGH -> FrostProbabilityLevel.VERY_HIGH
            FrostCore.ProbabilityLevel.HIGH -> FrostProbabilityLevel.HIGH
            FrostCore.ProbabilityLevel.MODERATE -> FrostProbabilityLevel.MODERATE
            FrostCore.ProbabilityLevel.LOW -> FrostProbabilityLevel.LOW
            FrostCore.ProbabilityLevel.MINIMAL -> FrostProbabilityLevel.MINIMAL
        }
    }

    /**
     * Oblicza czas trwania przymrozku (ile godzin poniżej progu)
     */
    fun calculateFrostDuration(hourly: HourlyForecast, threshold: Double): Int {
        return hourly.temperature.count { it != null && it <= threshold }
    }

    /**
     * Zwraca konkretną poradę dla ogrodnika na podstawie intensywności mrozu (bez kontekstu – hardcoded Polish strings).
     * Używany w testach jednostkowych i kodzie niewymagającym lokalizacji.
     */
    fun getGardenTip(minTemp: Double): String = when (gardenFrostLevel(minTemp)) {
        GardenFrostLevel.SAFE -> "Bezpiecznie dla roślin"
        GardenFrostLevel.LIGHT -> "Lekki przymrozek – okryj wrażliwe rośliny"
        GardenFrostLevel.MODERATE -> "Umiarkowany mróz – zabezpiecz rośliny"
        GardenFrostLevel.SEVERE -> "Silny mróz – ryzyko poważnych szkód"
    }

    /**
     * Zwraca konkretną poradę dla ogrodnika na podstawie intensywności mrozu
     */
    fun getGardenTip(context: Context, minTemp: Double): String = when (gardenFrostLevel(minTemp)) {
        GardenFrostLevel.SAFE -> context.getString(R.string.garden_tip_safe)
        GardenFrostLevel.LIGHT -> context.getString(R.string.garden_tip_light_frost)
        GardenFrostLevel.MODERATE -> context.getString(R.string.garden_tip_moderate_frost)
        GardenFrostLevel.SEVERE -> context.getString(R.string.garden_tip_severe_frost)
    }

    fun celsiusToFahrenheit(celsius: Double): Double {
        return (celsius * 9 / 5) + 32
    }

    fun formatTemperature(temp: Double, useFahrenheit: Boolean): String {
        val converted = if (useFahrenheit) celsiusToFahrenheit(temp) else temp
        val unit = if (useFahrenheit) "°F" else "°C"
        return String.format(Locale.US, "%.1f%s", converted, unit)
    }

    /**
     * Generuje komunikat ostrzegawczy (bez kontekstu – hardcoded Polish strings).
     * Używany w testach jednostkowych i kodzie niewymagającym lokalizacji.
     */
    fun getWarningMessage(
        temp: Double,
        humidity: Double,
        precip: Double,
        weatherCode: Int,
        tempThreshold: Double,
        humidityThreshold: Double,
        precipitationThreshold: Double,
        sensitivity: Double = 1.0,
        windSpeed: Double = 0.0,
        appMode: Int = 0,
        useFahrenheit: Boolean = false
    ): String {
        if (windSpeed > 15.0) return "⚠️ Brak ryzyka: silny wiatr powyżej 15 km/h"

        val dewPoint = calculateDewPoint(temp, humidity)
        val surfaceTemp = estimateSurfaceTemp(temp, weatherCode, sensitivity, appMode)

        val formattedTemp = formatTemperature(temp, useFahrenheit)
        val formattedDewPoint = formatTemperature(dewPoint, useFahrenheit)
        val formattedSurface = formatTemperature(surfaceTemp, useFahrenheit)

        return if (hasFrostRisk(temp, humidity, precip, weatherCode, tempThreshold, humidityThreshold, precipitationThreshold, sensitivity, windSpeed, appMode)) {
            val prefix = if (appMode == 1) "⚠️ Ryzyko szronu w ogrodzie!" else "⚠️ Wysokie ryzyko szronu!"
            "$prefix Temp: $formattedTemp, powierzchnia: $formattedSurface, punkt rosy: $formattedDewPoint"
        } else {
            "✅ Bezpiecznie – brak ryzyka szronu. Temperatura: $formattedTemp"
        }
    }

    fun getWarningMessage(
        context: Context,
        temp: Double,
        humidity: Double,
        precip: Double,
        weatherCode: Int,
        tempThreshold: Double,
        humidityThreshold: Double,
        precipitationThreshold: Double,
        sensitivity: Double = 1.0,
        windSpeed: Double = 0.0,
        appMode: Int = 0,
        useFahrenheit: Boolean = false
    ): String {
        if (windSpeed > 15.0) return context.getString(R.string.warning_strong_wind)

        val dewPoint = calculateDewPoint(temp, humidity)
        val surfaceTemp = estimateSurfaceTemp(temp, weatherCode, sensitivity, appMode)

        val formattedTemp = formatTemperature(temp, useFahrenheit)
        val formattedDewPoint = formatTemperature(dewPoint, useFahrenheit)
        val formattedSurface = formatTemperature(surfaceTemp, useFahrenheit)

        return if (hasFrostRisk(temp, humidity, precip, weatherCode, tempThreshold, humidityThreshold, precipitationThreshold, sensitivity, windSpeed, appMode)) {
            val prefix = if (appMode == 1)
                context.getString(R.string.warning_frost_risk_garden)
            else
                context.getString(R.string.warning_frost_risk_high)
            context.getString(R.string.warning_frost_air_surface, prefix, formattedTemp, formattedSurface, formattedDewPoint)
        } else {
            context.getString(R.string.warning_no_frost_risk, formattedTemp)
        }
    }

    fun getNightMinTemp(hourly: HourlyForecast, referenceTime: Long = System.currentTimeMillis()): Double? {
        return nightIndices(hourly, referenceTime)
            .mapNotNull { index -> hourly.temperature.getOrNull(index) }
            .minOrNull()
    }

    fun evaluateNightFrostRisk(
        hourly: HourlyForecast,
        tempThreshold: Double,
        humidityThreshold: Double,
        precipitationThreshold: Double,
        sensitivity: Double = 1.0,
        appMode: Int = 0,
        temperatureAdjustment: Double = 0.0,
        referenceTime: Long = System.currentTimeMillis()
    ): NightFrostRisk? {
        val indices = nightIndices(hourly, referenceTime)
        val minTemp = indices.mapNotNull { index -> hourly.temperature.getOrNull(index) }
            .minOrNull() ?: return null
        val nightWeather = indices.mapNotNull { index ->
            val temperature = hourly.temperature.getOrNull(index) ?: return@mapNotNull null
            val humidity = hourly.humidity.getOrNull(index) ?: return@mapNotNull null
            val precipitation = hourly.precipitation.getOrNull(index) ?: return@mapNotNull null
            val weatherCode = hourly.weatherCode.getOrNull(index) ?: return@mapNotNull null
            val windSpeed = hourly.windSpeed.getOrNull(index) ?: return@mapNotNull null
            HourlyWeather(
                temperature = temperature + temperatureAdjustment,
                humidity = humidity,
                precipitation = precipitation,
                weatherCode = weatherCode,
                windSpeed = windSpeed
            )
        }
        if (nightWeather.isEmpty()) return null

        val highestProbabilityHour = nightWeather.maxBy { hour ->
            calculateFrostProbability(
                temp = hour.temperature,
                humidity = hour.humidity,
                precip = hour.precipitation,
                weatherCode = hour.weatherCode,
                tempThreshold = tempThreshold,
                humidityThreshold = humidityThreshold,
                precipitationThreshold = precipitationThreshold,
                sensitivity = sensitivity,
                windSpeed = hour.windSpeed,
                appMode = appMode
            )
        }
        val riskHour = nightWeather.firstOrNull { hour ->
            hasFrostRisk(
                temp = hour.temperature,
                humidity = hour.humidity,
                precip = hour.precipitation,
                weatherCode = hour.weatherCode,
                tempThreshold = tempThreshold,
                humidityThreshold = humidityThreshold,
                precipitationThreshold = precipitationThreshold,
                sensitivity = sensitivity,
                windSpeed = hour.windSpeed,
                appMode = appMode
            )
        }
        val representativeHour = riskHour ?: highestProbabilityHour
        return NightFrostRisk(
            minTemp = minTemp + temperatureAdjustment,
            hasRisk = riskHour != null,
            frostProbability = calculateFrostProbability(
                temp = highestProbabilityHour.temperature,
                humidity = highestProbabilityHour.humidity,
                precip = highestProbabilityHour.precipitation,
                weatherCode = highestProbabilityHour.weatherCode,
                tempThreshold = tempThreshold,
                humidityThreshold = humidityThreshold,
                precipitationThreshold = precipitationThreshold,
                sensitivity = sensitivity,
                windSpeed = highestProbabilityHour.windSpeed,
                appMode = appMode
            ),
            temperature = representativeHour.temperature,
            humidity = representativeHour.humidity,
            precipitation = representativeHour.precipitation,
            weatherCode = representativeHour.weatherCode,
            windSpeed = representativeHour.windSpeed
        )
    }

    private fun nightIndices(hourly: HourlyForecast, referenceTime: Long): List<Int> {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
        val now = Calendar.getInstance().apply { timeInMillis = referenceTime }
        val start = Calendar.getInstance().apply {
            timeInMillis = referenceTime
            if (now.get(Calendar.HOUR_OF_DAY) < 8) add(Calendar.DAY_OF_YEAR, -1)
            set(Calendar.HOUR_OF_DAY, 20)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val end = Calendar.getInstance().apply {
            timeInMillis = start.timeInMillis
            add(Calendar.HOUR_OF_DAY, 12)
        }
        val startTime = start.timeInMillis
        val endTime = end.timeInMillis

        return hourly.time.indices.filter { index ->
            val time = try {
                sdf.parse(hourly.time[index])?.time
            } catch (e: Exception) {
                Log.w(TAG, "Error parsing time entry at index $index: ${e.message}")
                null
            }
            time != null && time in startTime..endTime
        }
    }

    fun calculateSeasonStats(records: List<TemperatureRecord>): Pair<Int, Double> {
        val riskCount = records.count { it.hasRisk }
        val avgMinTemp = if (records.isNotEmpty()) records.map { it.minTemp }.average() else 0.0
        return Pair(riskCount, avgMinTemp)
    }

    /**
     * Converts a boolean frost risk + minTemp into a 0.0–1.0 risk level score
     * used by geofencing and broadcast receivers for comparison purposes.
     */
    fun calculateRiskLevel(hasRisk: Boolean, minTemp: Double): Double {
        return FrostCore.calculateRiskLevel(hasRisk, minTemp)
    }

    private enum class GardenFrostLevel { SAFE, LIGHT, MODERATE, SEVERE }

    private fun gardenFrostLevel(minTemp: Double): GardenFrostLevel = when {
        minTemp > 0 -> GardenFrostLevel.SAFE
        minTemp > -2 -> GardenFrostLevel.LIGHT
        minTemp > -5 -> GardenFrostLevel.MODERATE
        else -> GardenFrostLevel.SEVERE
    }
}
