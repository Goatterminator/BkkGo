package hu.bkkmenetrend.data.realtime

import com.google.transit.realtime.GtfsRealtime.Alert
import com.google.transit.realtime.GtfsRealtime.EntitySelector
import com.google.transit.realtime.GtfsRealtime.FeedEntity
import com.google.transit.realtime.GtfsRealtime.FeedHeader
import com.google.transit.realtime.GtfsRealtime.FeedMessage
import com.google.transit.realtime.GtfsRealtime.Position
import com.google.transit.realtime.GtfsRealtime.TimeRange
import com.google.transit.realtime.GtfsRealtime.TranslatedString
import com.google.transit.realtime.GtfsRealtime.TripDescriptor
import com.google.transit.realtime.GtfsRealtime.VehicleDescriptor
import com.google.transit.realtime.GtfsRealtime.VehiclePosition
import org.junit.Assert.assertEquals
import org.junit.Test

/** A saját GTFS-RT dekódert a hivatalos Google protobuf könyvtárral készült üzeneteken ellenőrizzük. */
class GtfsRealtimeParserTest {
    private fun ts(hu: String, en: String) = TranslatedString.newBuilder()
        .addTranslation(TranslatedString.Translation.newBuilder().setText(en).setLanguage("en"))
        .addTranslation(TranslatedString.Translation.newBuilder().setText(hu).setLanguage("hu")).build()

    private val header = FeedHeader.newBuilder().setGtfsRealtimeVersion("2.0").setIncrementality(FeedHeader.Incrementality.FULL_DATASET).setTimestamp(1_800_000_000L)

    @Test fun parsesAlerts() {
        val msg = FeedMessage.newBuilder().setHeader(header)
            .addEntity(FeedEntity.newBuilder().setId("BKK_123").setAlert(
                Alert.newBuilder()
                    .addActivePeriod(TimeRange.newBuilder().setStart(1_799_000_000L).setEnd(1_801_000_000L))
                    .addInformedEntity(EntitySelector.newBuilder().setAgencyId("BKK").setRouteId("BKK_3060"))
                    .addInformedEntity(EntitySelector.newBuilder().setStopId("BKK_F01755"))
                    .setCause(Alert.Cause.CONSTRUCTION).setEffect(Alert.Effect.DETOUR)
                    .setUrl(ts("https://bkk.hu/x", "https://bkk.hu/en/x"))
                    .setHeaderText(ts("Villamospótló busz", "Replacement bus"))
                    .setDescriptionText(ts("Hosszú leírás ékezetekkel: őű", "Long")),
            )).build()
        val feed = GtfsRealtimeParser.parseAlerts(msg.toByteArray())
        assertEquals(1_800_000_000L, feed.headerTimestamp)
        val a = feed.items.single()
        assertEquals("Villamospótló busz", a.header)
        assertEquals("Hosszú leírás ékezetekkel: őű", a.description)
        assertEquals(listOf("3060"), a.routeIds)
        assertEquals(listOf("F01755"), a.stopIds)
        assertEquals(1_799_000_000L, a.start)
        assertEquals(1_801_000_000L, a.end)
        assertEquals(4, a.effect)
    }

    @Test fun parsesVehicles() {
        val msg = FeedMessage.newBuilder().setHeader(header)
            .addEntity(FeedEntity.newBuilder().setId("v1").setVehicle(
                VehiclePosition.newBuilder()
                    .setTrip(TripDescriptor.newBuilder().setTripId("BKK_C0418310").setRouteId("BKK_8140").setDirectionId(1))
                    .setPosition(Position.newBuilder().setLatitude(47.5f).setLongitude(19.05f).setBearing(90f).setSpeed(10f))
                    .setCurrentStopSequence(3).setStopId("BKK_F04181").setTimestamp(1_800_000_010L)
                    .setVehicle(VehicleDescriptor.newBuilder().setId("BKK_V1").setLabel("Combino").setLicensePlate("V1234")),
            )).build()
        val v = GtfsRealtimeParser.parseVehicles(msg.toByteArray()).items.single()
        assertEquals("C0418310", v.tripId)
        assertEquals("8140", v.routeId)
        assertEquals(47.5, v.lat, 1e-4)
        assertEquals(19.05, v.lon, 1e-4)
        assertEquals(90f, v.bearing)
        assertEquals("F04181", v.stopId)
        assertEquals(1_800_000_010L, v.timestamp)
        assertEquals("V1234", v.licensePlate)
    }
}
