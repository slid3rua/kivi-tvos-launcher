package com.slid3r.tvlauncher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AlertState(
    val isAlert: Boolean,
    val statusText: String,
    val startedAtMillis: Long? = null
)

object StatusUpdater {

    suspend fun fetchPoltavaWeather(): String = withContext(Dispatchers.IO) {
        val dateStr = SimpleDateFormat("EEEE, d MMMM", Locale("uk", "UA"))
            .format(Date())
            .replaceFirstChar { it.uppercase() }
        try {
            val url = URL("https://api.open-meteo.com/v1/forecast?latitude=49.5883&longitude=34.5514&current_weather=true")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
            }
            val text = conn.inputStream.bufferedReader().readText()
            val cw = JSONObject(text).getJSONObject("current_weather")
            val temp = Math.round(cw.getDouble("temperature"))
            val code = cw.getInt("weathercode")
            val desc = when (code) {
                0 -> "Ясно"
                1, 2, 3 -> "Хмарно"
                45, 48 -> "Туман"
                51, 53, 55, 61, 63, 65, 80, 81, 82 -> "Дощ"
                71, 73, 75, 85, 86 -> "Сніг"
                95, 96, 99 -> "Гроза"
                else -> "Полтава"
            }
            "$dateStr · ${if (temp > 0) "+$temp" else "$temp"}° $desc"
        } catch (_: Exception) {
            dateStr
        }
    }

    suspend fun fetchPoltavaCityAlert(previousStartMillis: Long?): AlertState = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://ubilling.net.ua/aerialalerts/")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
            }
            val text = conn.inputStream.bufferedReader().readText()
            val root = JSONObject(text)

            val isCityAlert = extractCityAlertFlag(root)
            if (isCityAlert) {
                val startTime = previousStartMillis ?: System.currentTimeMillis()
                val elapsedMinutes = ((System.currentTimeMillis() - startTime) / 60_000L).coerceAtLeast(0L)
                val durationPart = if (elapsedMinutes > 0) " (${elapsedMinutes} хв)" else ""
                AlertState(
                    isAlert = true,
                    statusText = "ПОЛТАВА: ТРИВОГА!$durationPart",
                    startedAtMillis = startTime
                )
            } else {
                AlertState(
                    isAlert = false,
                    statusText = "Полтава: Відбій",
                    startedAtMillis = null
                )
            }
        } catch (_: Exception) {
            val fallbackDuration = previousStartMillis?.let {
                val mins = ((System.currentTimeMillis() - it) / 60_000L).coerceAtLeast(0L)
                " (${mins} хв)"
            } ?: ""
            AlertState(
                isAlert = previousStartMillis != null,
                statusText = if (previousStartMillis != null) "ПОЛТАВА: ТРИВОГА!$fallbackDuration" else "Полтава: Немає зв'язку",
                startedAtMillis = previousStartMillis
            )
        }
    }

    private fun extractCityAlertFlag(root: JSONObject): Boolean {
        val districts = root.optJSONObject("districts") ?: root.optJSONObject("cities")
        if (districts != null) {
            for (key in listOf("Полтава", "м. Полтава", "Полтавська громада", "Полтавська ТГ")) {
                districts.optJSONObject(key)?.let { obj ->
                    if (obj.optBoolean("alertnow", false) || obj.optBoolean("alert", false)) {
                        return true
                    }
                }
            }
        }

        val states = root.optJSONObject("states")
        val poltavaRegion = states?.optJSONObject("Полтавська область")
        if (poltavaRegion != null) {
            val subKeys = poltavaRegion.keys()
            while (subKeys.hasNext()) {
                val subKey = subKeys.next()
                if (subKey.contains("Полтава", ignoreCase = true) && !subKey.contains("область", ignoreCase = true)) {
                    val subObj = poltavaRegion.optJSONObject(subKey)
                    if (subObj != null && (subObj.optBoolean("alertnow", false) || subObj.optBoolean("active", false))) {
                        return true
                    }
                }
            }
            return poltavaRegion.optBoolean("alertnow", false)
        }

        return false
    }
}
