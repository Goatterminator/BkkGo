package hu.bkkmenetrend.util

import hu.bkkmenetrend.core.BUDAPEST
import hu.bkkmenetrend.core.serviceDayStartEpoch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object Fmt {
    private val HU = Locale("hu", "HU")
    private val clock = DateTimeFormatter.ofPattern("HH:mm", HU).withZone(BUDAPEST)
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy. MMM d.", HU)
    private val dateTimeFmt = DateTimeFormatter.ofPattern("yyyy. MMM d. HH:mm", HU).withZone(BUDAPEST)
    private val dayFmt = DateTimeFormatter.ofPattern("MMM d., EEEE", HU)

    fun clock(epochSec: Long): String = clock.format(Instant.ofEpochSecond(epochSec))
    fun clock(day: Int, sec: Int): String = clock(serviceDayStartEpoch(day) + sec)
    fun epoch(day: Int, sec: Int): Long = serviceDayStartEpoch(day) + sec
    fun date(epochDay: Int): String = dateFmt.format(LocalDate.ofEpochDay(epochDay.toLong()))
    fun dayName(epochDay: Int): String = dayFmt.format(LocalDate.ofEpochDay(epochDay.toLong()))
    fun dateTime(millis: Long): String = dateTimeFmt.format(Instant.ofEpochMilli(millis))

    fun duration(sec: Int): String {
        val m = (sec + 30) / 60
        return if (m < 60) "$m perc" else "${m / 60} óra" + if (m % 60 > 0) " ${m % 60} perc" else ""
    }

    fun shortDuration(sec: Int): String {
        val m = (sec + 30) / 60
        return if (m < 60) "$m p" else "${m / 60} ó ${m % 60} p"
    }

    /** „most”, „4 perc”, vagy egy órán túl az időpont. */
    fun countdown(epochSec: Long, nowSec: Long = System.currentTimeMillis() / 1000): String {
        val m = ((epochSec - nowSec) / 60).toInt()
        return when {
            m <= 0 -> "most"
            m < 60 -> "$m perc"
            else -> clock(epochSec)
        }
    }

    fun ago(millis: Long, now: Long = System.currentTimeMillis()): String {
        val s = (now - millis) / 1000
        return when {
            s < 60 -> "most"
            s < 3600 -> "${s / 60} perce"
            s < 86_400 -> "${s / 3600} órája"
            else -> "${s / 86_400} napja"
        }
    }

    fun meters(m: Int): String = if (m < 1000) "$m m" else String.format(HU, "%.1f km", m / 1000.0)
}
