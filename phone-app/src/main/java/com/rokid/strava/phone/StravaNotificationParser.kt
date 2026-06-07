package com.rokid.strava.phone

data class StravaMetrics(
    val distance: Float,
    val distanceUnit: String,
    val time: String,
    val paceOrSpeed: String,
    val paceOrSpeedUnit: String,
    val isRunning: Boolean
)

object StravaNotificationParser {
    
    fun parse(title: String, text: String): StravaMetrics? {
        // Examples:
        // Run notification text: "5.42 km 45:12 5:15/km" or "Distance: 5.42 km | Time: 45:12 | Pace: 5:15/km"
        // Ride notification text: "12.5 km 34:20 22.4 km/h" or "Distance: 12.5 km | Time: 34:20 | Speed: 22.4 km/h"
        // Imperial Run: "3.2 mi 25:34 8:30/mi"

        val combinedText = "$title $text"
        
        var distance = 0f
        var distanceUnit = "km"
        var time = "--:--"
        var paceOrSpeed = "--:--"
        var paceOrSpeedUnit = ""
        var isRunning = true // default to running pace format

        // Determine if activity is run or ride based on labels
        if (combinedText.contains("speed", ignoreCase = true) || 
            combinedText.contains("km/h", ignoreCase = true) || 
            combinedText.contains("mph", ignoreCase = true) ||
            combinedText.contains("ride", ignoreCase = true) ||
            combinedText.contains("cycling", ignoreCase = true)) {
            isRunning = false
        }

        // 1. Extract pace (e.g. 5:15/km, 8:30/mi)
        val paceRegex = Regex("""\b(\d{1,2}:\d{2})\s*/\s*(km|mi)\b""")
        val paceMatch = paceRegex.find(combinedText)
        if (paceMatch != null) {
            paceOrSpeed = paceMatch.groupValues[1]
            paceOrSpeedUnit = "/" + paceMatch.groupValues[2]
            isRunning = true
        } else {
            // Check speed for cycling (e.g. 25.4 km/h or 15.8 mph)
            val speedRegex = Regex("""\b(\d+(?:\.\d+)?)\s*(km/h|mph|kph)\b""")
            val speedMatch = speedRegex.find(combinedText)
            if (speedMatch != null) {
                paceOrSpeed = speedMatch.groupValues[1]
                paceOrSpeedUnit = speedMatch.groupValues[2]
                isRunning = false
            }
        }

        // 2. Extract distance (e.g. 5.42 km or 3.2 mi or 12.5 miles)
        val distanceRegex = Regex("""\b(\d+(?:\.\d+)?)\s*(km|mi|miles)\b""")
        val distanceMatch = distanceRegex.find(combinedText)
        if (distanceMatch != null) {
            distance = distanceMatch.groupValues[1].toFloatOrNull() ?: 0f
            distanceUnit = distanceMatch.groupValues[2]
            if (distanceUnit == "miles") distanceUnit = "mi"
        }

        // 3. Extract duration / elapsed time (HH:MM:SS or MM:SS)
        // We find all time formats, but make sure to exclude the pace we already matched
        val timeRegex = Regex("""\b(\d{1,2}:\d{2}:\d{2}|\d{1,2}:\d{2})\b""")
        val timeMatches = timeRegex.findAll(combinedText)
        for (match in timeMatches) {
            val matchedStr = match.value
            // If it's the same string as the pace we extracted, skip it
            if (matchedStr == paceOrSpeed) {
                continue
            }
            // First non-pace time match is typically the duration
            time = matchedStr
            break
        }

        // If we extracted valid metrics, return them
        if (distance > 0f || time != "--:--") {
            return StravaMetrics(
                distance = distance,
                distanceUnit = distanceUnit,
                time = time,
                paceOrSpeed = paceOrSpeed,
                paceOrSpeedUnit = paceOrSpeedUnit,
                isRunning = isRunning
            )
        }

        return null
    }
}
