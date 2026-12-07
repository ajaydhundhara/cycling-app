package com.velo.domain.usecase

import com.velo.core.common.Dispatcher
import com.velo.core.common.VeloDispatcher
import com.velo.core.model.CalendarContext
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.domain.analytics.CountedRides
import com.velo.domain.analytics.RideTotals
import com.velo.domain.calculation.route.RouteShape
import com.velo.domain.calculation.route.RouteShapeBuilder
import com.velo.domain.calculation.series.RideCharts
import com.velo.domain.calculation.series.RideChartsBuilder
import com.velo.domain.repository.CalendarSource
import com.velo.domain.repository.RideRepository
import com.velo.domain.repository.SensorDeviceRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject

/** Which rides the history list shows. Ranges are local calendar dates in the current zone (D-031). */
sealed interface HistoryFilter {
    /** Today and the 6 days before it. */
    data object Last7Days : HistoryFilter

    /** Today and the 29 days before it. */
    data object Last30Days : HistoryFilter

    data object All : HistoryFilter

    /** Rides that started on local dates `first..last`, inclusive. A reversed range is swapped. */
    data class Custom(val first: LocalDate, val last: LocalDate) : HistoryFilter
}

/** The local date range a filter covers today, or null for [HistoryFilter.All]. */
fun HistoryFilter.dates(today: LocalDate): ClosedRange<LocalDate>? = when (this) {
    HistoryFilter.Last7Days -> today.minusDays(6)..today
    HistoryFilter.Last30Days -> today.minusDays(29)..today
    HistoryFilter.All -> null
    is HistoryFilter.Custom -> if (last < first) last..first else first..last
}

/** Rides of one local calendar month, newest first. */
data class HistorySection(val month: YearMonth, val rides: List<RideSession>)

data class RideHistory(
    val filter: HistoryFilter,
    /** Dates covered, or null for all rides. */
    val dates: ClosedRange<LocalDate>?,
    val calendar: CalendarContext,
    /** Newest first, grouped by the local month in which each ride started. */
    val sections: List<HistorySection>,
    /** Weighted totals of the listed rides. */
    val totals: RideTotals,
    /** Whether any ride is saved at all (to tell "no rides yet" from "none in this period"). */
    val hasAnyRides: Boolean,
) {
    val rides: List<RideSession> get() = sections.flatMap { it.rides }
}

/**
 * The ride history list: completed and interrupted rides (never one still recording), filtered by
 * their local start date and recomputed when rides or the local calendar change.
 */
class ObserveRideHistoryUseCase @Inject constructor(
    private val rides: RideRepository,
    private val calendar: CalendarSource,
    @param:Dispatcher(VeloDispatcher.Default) private val dispatcher: CoroutineDispatcher,
) {
    operator fun invoke(filter: HistoryFilter): Flow<RideHistory> = combine(
        rides.observeRides(CountedRides.STATUSES),
        calendar.observe().distinctUntilChanged { a, b -> a.today == b.today && a.zone == b.zone },
    ) { all, cal ->
        val dates = filter.dates(cal.today)
        val listed = all
            .filter { dates == null || it.startedAt.atZone(cal.zone).toLocalDate() in dates }
            .sortedByDescending { it.startedAt }
        val sections = listed
            .groupBy { YearMonth.from(it.startedAt.atZone(cal.zone)) }
            .map { (month, list) -> HistorySection(month, list) }
        RideHistory(
            filter = filter,
            dates = dates,
            calendar = cal,
            sections = sections,
            totals = RideTotals.of(listed),
            hasAnyRides = all.isNotEmpty(),
        )
    }.flowOn(dispatcher)
}

/** Everything the Ride Details screen shows. */
data class RideDetails(
    val ride: RideSession,
    /** Null when the ride has no valid GPS point (e.g. sensors only). */
    val route: RouteShape?,
    val charts: RideCharts,
    /** Stored GPS points. */
    val trackPointCount: Int,
    /** Separate stretches of track: more than one after a pause or a GPS gap. */
    val trackSegmentCount: Int,
    val sensorSampleCount: Int,
) {
    val isRecording: Boolean get() = ride.status == RideStatus.ACTIVE || ride.status == RideStatus.PAUSED
}

sealed interface RideDetailsResult {
    data class Found(val details: RideDetails) : RideDetailsResult

    /** The ride does not exist (any more), e.g. it was deleted. */
    data object NotFound : RideDetailsResult
}

/** One ride with its route shape and charts, rebuilt when the stored ride changes. */
class ObserveRideDetailsUseCase @Inject constructor(
    private val rides: RideRepository,
    private val sensors: SensorDeviceRepository,
    @param:Dispatcher(VeloDispatcher.Default) private val dispatcher: CoroutineDispatcher,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(id: UUID): Flow<RideDetailsResult> = rides.observeRide(id)
        .distinctUntilChanged()
        .mapLatest { ride ->
            if (ride == null) return@mapLatest RideDetailsResult.NotFound
            val points = rides.getTrackPoints(id)
            val samples = sensors.getSamples(id).sortedBy { it.recordedAt }
            val end = ride.endedAt
                ?: listOfNotNull(points.lastOrNull()?.recordedAt, samples.lastOrNull()?.recordedAt).maxOrNull()
                ?: ride.startedAt
            RideDetailsResult.Found(
                RideDetails(
                    ride = ride,
                    route = RouteShapeBuilder.build(points),
                    charts = RideChartsBuilder.build(ride.startedAt, end, points, samples),
                    trackPointCount = points.size,
                    trackSegmentCount = points.map { it.segment }.distinct().size,
                    sensorSampleCount = samples.size,
                ),
            )
        }
        .flowOn(dispatcher)
}

enum class DeleteRideResult { DELETED, NOT_FOUND, STILL_RECORDING }

/**
 * Deletes a saved ride with its track points and sensor samples (database cascade). A ride that is
 * still being recorded, or that the app may still recover, is never deleted.
 */
class DeleteRideUseCase @Inject constructor(private val rides: RideRepository) {
    suspend operator fun invoke(id: UUID): DeleteRideResult {
        val ride = rides.getRide(id) ?: return DeleteRideResult.NOT_FOUND
        if (ride.status == RideStatus.ACTIVE || ride.status == RideStatus.PAUSED) return DeleteRideResult.STILL_RECORDING
        if (rides.getRecoveryState()?.rideId == id) return DeleteRideResult.STILL_RECORDING
        rides.deleteRide(id)
        return DeleteRideResult.DELETED
    }
}
