package com.velo.core.database

import com.velo.core.database.repository.RoomRideRepository
import com.velo.core.model.RideStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class RoomRideRepositoryTest {
    private val db = inMemoryDatabase()
    private val repo = RoomRideRepository(db.rideDao())

    @After fun close() = db.close()

    @Test
    fun `start ride stores the ride and the recovery pointer`() = runTest {
        val r = ride(status = RideStatus.ACTIVE)
        repo.startRide(r, recovery(r.id))
        assertEquals(r, repo.getRide(r.id))
        assertEquals(recovery(r.id), repo.getRecoveryState())
    }

    @Test
    fun `all ride fields round trip including nulls`() = runTest {
        val r = ride(status = RideStatus.ACTIVE).copy(endedAt = null)
        repo.startRide(r, recovery(r.id))
        val p = point(r.id, 1, altitude = null).copy(accuracyMeters = null, speedMps = null)
        repo.checkpoint(r, listOf(p), recovery(r.id))
        assertEquals(r, repo.getRide(r.id))
        assertEquals(p.copy(id = 1), repo.getTrackPoints(r.id).single())
    }

    @Test
    fun `checkpoints append points in recording order and update aggregates`() = runTest {
        val r = ride(status = RideStatus.ACTIVE, distance = 0.0)
        repo.startRide(r, recovery(r.id))
        repo.checkpoint(r.copy(totalDistanceMeters = 50.0), (0L..9L).map { point(r.id, it) }, recovery(r.id))
        repo.checkpoint(r.copy(totalDistanceMeters = 100.0, status = RideStatus.PAUSED), (10L..19L).map { point(r.id, it, segment = 1) }, recovery(r.id, RideStatus.PAUSED))

        val points = repo.getTrackPoints(r.id)
        assertEquals(20, points.size)
        assertEquals((0L..19L).map { T0.plusSeconds(it) }, points.map { it.recordedAt })
        assertEquals(listOf(0, 1), points.map { it.segment }.distinct())
        assertEquals(100.0, repo.getRide(r.id)!!.totalDistanceMeters, 0.0)
        assertEquals(RideStatus.PAUSED, repo.getRecoveryState()!!.status)
        assertEquals(20, repo.observeTrackPoints(r.id).first().size)
    }

    @Test
    fun `finish writes final data and clears the recovery pointer`() = runTest {
        val r = ride(status = RideStatus.ACTIVE)
        repo.startRide(r, recovery(r.id))
        val done = r.copy(status = RideStatus.COMPLETED, endedAt = T0.plusSeconds(600))
        repo.finishRide(done, listOf(point(r.id, 1), point(r.id, 2)))
        assertEquals(done, repo.getRide(r.id))
        assertEquals(2, repo.getTrackPoints(r.id).size)
        assertNull(repo.getRecoveryState())
    }

    @Test
    fun `checkpoint for a missing ride rolls back completely`() = runTest {
        val existing = ride(status = RideStatus.ACTIVE)
        repo.startRide(existing, recovery(existing.id))
        val ghost = ride()
        try {
            repo.checkpoint(ghost, listOf(point(ghost.id, 1)), recovery(ghost.id))
            fail("expected failure")
        } catch (expected: IllegalStateException) {
        }
        assertTrue(repo.getTrackPoints(ghost.id).isEmpty())
        assertEquals("recovery pointer unchanged", existing.id, repo.getRecoveryState()!!.rideId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `points of another ride are refused`() = runTest {
        val r = ride(status = RideStatus.ACTIVE)
        repo.startRide(r, recovery(r.id))
        repo.checkpoint(r, listOf(point(UUID.randomUUID(), 1)), recovery(r.id))
    }

    @Test
    fun `observe rides filters by status newest first`() = runTest {
        val old = ride(startedAt = T0)
        val newer = ride(startedAt = T0.plusSeconds(86_400))
        val active = ride(startedAt = T0.plusSeconds(90_000), status = RideStatus.ACTIVE)
        listOf(old, newer).forEach { repo.startRide(it, recovery(it.id)) }
        repo.startRide(active, recovery(active.id))

        assertEquals(listOf(newer.id, old.id), repo.observeRides().first().map { it.id })
        assertEquals(listOf(active.id), repo.observeRides(setOf(RideStatus.ACTIVE)).first().map { it.id })
        assertEquals(3, repo.observeRides(RideStatus.entries.toSet()).first().size)
    }

    @Test
    fun `date range query is start inclusive and end exclusive`() = runTest {
        val a = ride(startedAt = T0)
        val b = ride(startedAt = T0.plusSeconds(3_600))
        val c = ride(startedAt = T0.plusSeconds(7_200))
        listOf(a, b, c).forEach { repo.startRide(it, recovery(it.id)) }
        val result = repo.observeRidesStartedBetween(T0, T0.plusSeconds(7_200)).first()
        assertEquals(listOf(b.id, a.id), result.map { it.id })
    }

    @Test
    fun `mark interrupted keeps data and clears the matching pointer`() = runTest {
        val r = ride(status = RideStatus.ACTIVE)
        repo.startRide(r, recovery(r.id))
        repo.checkpoint(r, listOf(point(r.id, 1)), recovery(r.id))
        repo.markInterrupted(r.id, T0.plusSeconds(999))
        val stored = repo.getRide(r.id)!!
        assertEquals(RideStatus.INTERRUPTED, stored.status)
        assertEquals(T0.plusSeconds(999), stored.endedAt)
        assertEquals(1, repo.getTrackPoints(r.id).size)
        assertNull(repo.getRecoveryState())
    }

    @Test
    fun `deleting a ride cascades to points and recovery pointer`() = runTest {
        val r = ride(status = RideStatus.ACTIVE)
        repo.startRide(r, recovery(r.id))
        repo.checkpoint(r, (1L..5L).map { point(r.id, it) }, recovery(r.id))
        repo.deleteRide(r.id)
        assertNull(repo.getRide(r.id))
        assertTrue(repo.getTrackPoints(r.id).isEmpty())
        assertNull(repo.getRecoveryState())
    }

    @Test
    fun `observed ride updates after checkpoint`() = runTest {
        val r = ride(status = RideStatus.ACTIVE, distance = 0.0)
        repo.startRide(r, recovery(r.id))
        repo.checkpoint(r.copy(totalDistanceMeters = 42.0), emptyList(), recovery(r.id))
        assertEquals(42.0, repo.observeRide(r.id).first()!!.totalDistanceMeters, 0.0)
    }

    @Test
    fun `a long ride batch of ten thousand points is stored in one transaction`() = runTest {
        val r = ride(status = RideStatus.ACTIVE)
        repo.startRide(r, recovery(r.id))
        repo.checkpoint(r, (0L until 10_000L).map { point(r.id, it) }, recovery(r.id))
        assertEquals(10_000, db.rideDao().countPoints(r.id))
    }
}
