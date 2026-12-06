package com.velo.core.database

import androidx.test.platform.app.InstrumentationRegistry
import androidx.room.testing.MigrationTestHelper
import com.velo.core.database.repository.RoomBicycleSettingsRepository
import com.velo.core.database.repository.RoomRideRepository
import com.velo.core.database.repository.RoomSensorDeviceRepository
import com.velo.core.model.BicycleSettings
import com.velo.core.model.RideSensorSample
import com.velo.core.model.RideStatus
import com.velo.core.model.SensorDevice
import com.velo.core.model.SensorType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class SchemaAndDeviceTest {
    private val db = inMemoryDatabase()

    @get:Rule
    val migrationHelper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), VeloDatabase::class.java)

    @After fun close() = db.close()

    private fun names(type: String): Set<String> {
        val c = db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type = '$type'")
        return buildSet { while (c.moveToNext()) add(c.getString(0)) }.also { c.close() }
    }

    @Test
    fun `required indexes exist`() {
        val indexes = names("index")
        listOf(
            "index_ride_session_started_at",
            "index_ride_session_status",
            "index_ride_track_point_ride_id_recorded_at",
            "index_ride_sensor_sample_ride_id_recorded_at",
            "index_sensor_device_device_address",
        ).forEach { assertTrue("missing $it in $indexes", it in indexes) }
    }

    @Test
    fun `uuid and instant columns are stored as text and integer`() = runTest {
        val r = ride()
        RoomRideRepository(db.rideDao()).startRide(r, recovery(r.id))
        val c = db.openHelper.readableDatabase.query("SELECT typeof(id), id, typeof(started_at), started_at FROM ride_session")
        c.moveToFirst()
        assertEquals("text", c.getString(0))
        assertEquals(r.id.toString(), c.getString(1))
        assertEquals("integer", c.getString(2))
        assertEquals(T0.toEpochMilli(), c.getLong(3))
        c.close()
    }

    @Test
    fun `version 1 schema export matches the entities`() {
        // Creates the database from the committed schema JSON, then validates Room's expected schema against it.
        migrationHelper.createDatabase(TEST_DB, 1).close()
        migrationHelper.runMigrationsAndValidate(TEST_DB, VeloDatabase.VERSION, true, *VeloDatabase.ALL_MIGRATIONS).close()
    }

    @Test
    fun `bicycle settings default until saved and validate input`() = runTest {
        val repo = RoomBicycleSettingsRepository(db.bicycleSettingsDao())
        assertEquals(BicycleSettings.default(), repo.settings.first())
        val custom = BicycleSettings(2_096, "Gravel", T0)
        repo.update(custom)
        assertEquals(custom, repo.settings.first())
        listOf(999, 3_001).forEach { bad ->
            runCatching { repo.update(custom.copy(wheelCircumferenceMm = bad)) }.let { assertTrue(it.isFailure) }
        }
        assertTrue(runCatching { repo.update(custom.copy(bicycleName = " ")) }.isFailure)
        assertEquals(custom, repo.settings.first())
    }

    @Test
    fun `sensor devices upsert and forgetting one keeps ride samples`() = runTest {
        val sensors = RoomSensorDeviceRepository(db.sensorDao())
        val rides = RoomRideRepository(db.rideDao())
        val r = ride(status = RideStatus.ACTIVE)
        rides.startRide(r, recovery(r.id))
        val device = SensorDevice(UUID.randomUUID(), "Wahoo Speed", "AA:BB:CC:DD:EE:FF", SensorType.SPEED, "00001816-0000-1000-8000-00805f9b34fb", true, null)
        sensors.upsert(device)
        sensors.upsert(device.copy(displayName = "Rear wheel"))
        assertEquals(listOf(device.copy(displayName = "Rear wheel")), sensors.observeDevices().first())

        sensors.addSamples(listOf(RideSensorSample(rideId = r.id, sensorId = device.id, recordedAt = T0, speedMps = 6.0, cadenceRpm = 85, heartRateBpm = null)))
        sensors.delete(device.id)
        val sample = sensors.getSamples(r.id).single()
        assertNull(sample.sensorId)
        assertEquals(85, sample.cadenceRpm)

        rides.deleteRide(r.id)
        assertTrue(sensors.getSamples(r.id).isEmpty())
    }

    @Test
    fun `device address is unique`() = runTest {
        val sensors = RoomSensorDeviceRepository(db.sensorDao())
        sensors.upsert(SensorDevice(UUID.randomUUID(), "A", "AA:AA", SensorType.CADENCE, "1816", true, null))
        val result = runCatching {
            sensors.upsert(SensorDevice(UUID.randomUUID(), "B", "AA:AA", SensorType.CADENCE, "1816", true, null))
        }
        assertTrue(result.isFailure)
    }

    private companion object {
        const val TEST_DB = "migration-test"
    }
}
