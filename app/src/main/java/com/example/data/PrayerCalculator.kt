package com.example.data

import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ComputedDayTimes(
    val dateKey: String,
    val fajr: Long,
    val sunrise: Long,
    val dhuhr: Long,
    val asr: Long,
    val maghrib: Long,
    val isha: Long,
) {
    fun timeFor(prayer: DailyPrayer): Long = when (prayer) {
        DailyPrayer.FAJR -> fajr
        DailyPrayer.DHUHR -> dhuhr
        DailyPrayer.ASR -> asr
        DailyPrayer.MAGHRIB -> maghrib
        DailyPrayer.ISHA -> isha
    }

    fun obligatoryEntries(): List<Pair<DailyPrayer, Long>> = listOf(
        DailyPrayer.FAJR to fajr,
        DailyPrayer.DHUHR to dhuhr,
        DailyPrayer.ASR to asr,
        DailyPrayer.MAGHRIB to maghrib,
        DailyPrayer.ISHA to isha,
    )
}

object PrayerCalculator {

    private fun dateKeyFormat(tz: TimeZone): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }

    fun todayDateKey(nowMillis: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): String =
        dateKeyFormat(timeZone).format(Date(nowMillis))

    fun computeForDay(
        latitude: Double,
        longitude: Double,
        calcMethod: CalcMethodOption,
        asrMethod: AsrMethodOption,
        calendar: Calendar,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ComputedDayTimes {
        val coordinates = Coordinates(latitude, longitude)
        val params = calcMethod.adhanMethod.parameters.apply {
            calcMethod.customFajrAngle?.let { fajrAngle = it }
            calcMethod.customIshaAngle?.let { ishaAngle = it }
            madhab = asrMethod.madhab
        }
        val dateComponents = DateComponents(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
        val pt = PrayerTimes(coordinates, dateComponents, params)
        val key = dateKeyFormat(timeZone).format(calendar.time)
        return ComputedDayTimes(
            dateKey = key,
            fajr = pt.fajr.time,
            sunrise = pt.sunrise.time,
            dhuhr = pt.dhuhr.time,
            asr = pt.asr.time,
            maghrib = pt.maghrib.time,
            isha = pt.isha.time,
        )
    }

    fun computeToday(
        latitude: Double,
        longitude: Double,
        calcMethod: CalcMethodOption,
        asrMethod: AsrMethodOption,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ComputedDayTimes {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        return computeForDay(latitude, longitude, calcMethod, asrMethod, cal, timeZone)
    }

    fun computeTomorrow(
        latitude: Double,
        longitude: Double,
        calcMethod: CalcMethodOption,
        asrMethod: AsrMethodOption,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ComputedDayTimes {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }
        return computeForDay(latitude, longitude, calcMethod, asrMethod, cal, timeZone)
    }

    fun findNextPrayerStart(
        latitude: Double,
        longitude: Double,
        calcMethod: CalcMethodOption,
        asrMethod: AsrMethodOption,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): PendingPrayerState {
        val today = computeToday(latitude, longitude, calcMethod, asrMethod, nowMillis, timeZone)
        for ((prayer, time) in today.obligatoryEntries()) {
            if (time > nowMillis) {
                return PendingPrayerState(prayer, today.dateKey, time)
            }
        }
        val tomorrow = computeTomorrow(latitude, longitude, calcMethod, asrMethod, nowMillis, timeZone)
        return PendingPrayerState(DailyPrayer.FAJR, tomorrow.dateKey, tomorrow.fajr)
    }

    /**
     * Returns all obligatory prayers that started between [trackingStartMillis] and [nowMillis]
     * (looking back across yesterday and today) that have not been marked as done in [doneIds].
     */
    fun findDueUnconfirmedPrayers(
        latitude: Double,
        longitude: Double,
        calcMethod: CalcMethodOption,
        asrMethod: AsrMethodOption,
        trackingStartMillis: Long,
        doneIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<PendingPrayerState> {
        if (trackingStartMillis <= 0L) return emptyList()
        val results = mutableListOf<PendingPrayerState>()
        val yesterdayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterday = computeForDay(latitude, longitude, calcMethod, asrMethod, yesterdayCal, timeZone)
        val today = computeToday(latitude, longitude, calcMethod, asrMethod, nowMillis, timeZone)

        for (day in listOf(yesterday, today)) {
            for ((prayer, time) in day.obligatoryEntries()) {
                val id = "${day.dateKey}_${prayer.key}"
                if (time >= trackingStartMillis && time <= nowMillis && id !in doneIds) {
                    results.add(PendingPrayerState(prayer, day.dateKey, time))
                }
            }
        }
        return results.sortedBy { it.scheduledTimeMillis }
    }

    fun formatClock(timeMillis: Long, locale: Locale): String {
        if (timeMillis <= 0L) return "--:--"
        return runCatching {
            val fmt = SimpleDateFormat("HH:mm", locale)
            fmt.format(Date(timeMillis))
        }.getOrDefault("--:--")
    }

    fun formatDurationUntil(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMin = ((targetMillis - nowMillis).coerceAtLeast(0L) + 59_999L) / 60_000L
        val hours = diffMin / 60
        val mins = diffMin % 60
        return if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
    }
}
