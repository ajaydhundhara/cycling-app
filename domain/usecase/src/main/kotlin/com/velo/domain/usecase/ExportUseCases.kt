package com.velo.domain.usecase

import com.velo.core.export.CsvWriter
import com.velo.core.export.GpxWriter
import com.velo.core.export.RideSummaryCsv
import com.velo.core.export.TrackPointCsv
import com.velo.core.model.RideSession
import com.velo.domain.analytics.CalendarPeriods
import com.velo.domain.analytics.CountedRides
import com.velo.domain.repository.CalendarSource
import com.velo.domain.repository.ExportDocumentSink
import com.velo.domain.repository.ExportWriteException
import com.velo.domain.repository.RideRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject

enum class ExportFormat(val mimeType: String, val extension: String, val needsRoute: Boolean) {
    GPX("application/gpx+xml", "gpx", needsRoute = true),
    RIDE_SUMMARY_CSV("text/csv", "csv", needsRoute = false),
    TRACK_POINTS_CSV("text/csv", "csv", needsRoute = true),
}

sealed interface ExportScope {
    data class SingleRide(val rideId: UUID) : ExportScope
    data object AllRides : ExportScope

    /** Rides that started on local dates `first..last` (inclusive) in the current time zone. */
    data class DateRange(val first: LocalDate, val last: LocalDate) : ExportScope
}

enum class ExportBlocker {
    /** No finished ride in the scope. */
    NO_RIDES,

    /** The format needs GPS points and no ride in the scope has any (e.g. sensor-only rides). */
    NO_ROUTE,

    /** The date range ends before it starts. */
    INVALID_RANGE,

    /** The chosen ride does not exist (any more) or is still being recorded. */
    RIDE_NOT_FOUND,
}

/** What an export will contain, computed before the user picks a file. */
data class ExportPlan(
    val scope: ExportScope,
    val format: ExportFormat,
    /** Oldest first. */
    val rides: List<RideSession>,
    val zone: ZoneId,
    val suggestedFileName: String,
    val blocker: ExportBlocker?,
) {
    val ridesWithRoute: Int get() = rides.count { it.gpsPointCount > 0 }

    /** Rides that the format leaves out because they have no GPS points. */
    val ridesWithoutRoute: Int get() = if (format.needsRoute) rides.size - ridesWithRoute else 0
    val pointCount: Long get() = rides.sumOf { it.gpsPointCount.toLong() }
    val canExport: Boolean get() = blocker == null
}

sealed interface ExportResult {
    data class Success(val rides: Int, val rows: Int, val skippedRides: Int) : ExportResult
    data class Failed(val reason: ExportFailure) : ExportResult
}

enum class ExportFailure { NOTHING_TO_EXPORT, WRITE_FAILED }

/** Finished rides, newest first, for choosing a single ride to export. */
class ObserveExportableRidesUseCase @Inject constructor(private val rides: RideRepository) {
    operator fun invoke(): Flow<List<RideSession>> =
        rides.observeRides(CountedRides.STATUSES).map { list -> list.sortedByDescending { it.startedAt } }
}

/** Resolves a scope to rides using local calendar boundaries, and checks the format can be produced. */
class PlanExportUseCase @Inject constructor(
    private val rides: RideRepository,
    private val calendar: CalendarSource,
) {
    suspend operator fun invoke(scope: ExportScope, format: ExportFormat): ExportPlan {
        val cal = calendar.observe().first()
        val zone = cal.zone
        val selected: List<RideSession>
        var blocker: ExportBlocker? = null
        when (scope) {
            is ExportScope.SingleRide -> {
                val ride = rides.getRide(scope.rideId)?.takeIf(CountedRides::isCounted)
                selected = listOfNotNull(ride)
                if (ride == null) blocker = ExportBlocker.RIDE_NOT_FOUND
            }
            ExportScope.AllRides -> selected = rides.observeRides(CountedRides.STATUSES).first()
            is ExportScope.DateRange -> {
                if (scope.last < scope.first) {
                    selected = emptyList()
                    blocker = ExportBlocker.INVALID_RANGE
                } else {
                    val (from, to) = CalendarPeriods.instantRange(scope.first, scope.last.plusDays(1), zone)
                    selected = rides.observeRidesStartedBetween(from, to, CountedRides.STATUSES).first()
                }
            }
        }
        val ordered = selected.sortedWith(compareBy({ it.startedAt }, { it.id }))
        val plan = ExportPlan(scope, format, ordered, zone, ExportNames.fileName(scope, format, ordered, cal.today, zone), blocker)
        return when {
            plan.blocker != null -> plan
            ordered.isEmpty() -> plan.copy(blocker = ExportBlocker.NO_RIDES)
            format.needsRoute && plan.ridesWithRoute == 0 -> plan.copy(blocker = ExportBlocker.NO_ROUTE)
            else -> plan
        }
    }
}

/**
 * Writes a planned export to the document the user chose. Streams ride by ride, so a long
 * history never has to fit in memory as one string.
 */
class ExportRidesUseCase @Inject constructor(
    private val rides: RideRepository,
    private val sink: ExportDocumentSink,
    private val clock: Clock,
) {
    suspend operator fun invoke(plan: ExportPlan, destination: String): ExportResult {
        if (!plan.canExport) return ExportResult.Failed(ExportFailure.NOTHING_TO_EXPORT)
        var rows = 0
        var skipped = 0
        var written = 0
        try {
            sink.write(destination) { out ->
                when (plan.format) {
                    ExportFormat.RIDE_SUMMARY_CSV -> {
                        val csv = CsvWriter(out)
                        csv.row(RideSummaryCsv.HEADER)
                        plan.rides.forEach { csv.row(RideSummaryCsv.row(it, plan.zone)) }
                        rows = csv.rowsWritten - 1
                        written = plan.rides.size
                    }
                    ExportFormat.TRACK_POINTS_CSV -> {
                        val csv = CsvWriter(out)
                        csv.row(TrackPointCsv.HEADER)
                        for (ride in plan.rides) {
                            val points = rides.getTrackPoints(ride.id)
                            if (points.isEmpty()) { skipped++; continue }
                            points.forEach { csv.row(TrackPointCsv.row(it)) }
                            written++
                        }
                        rows = csv.rowsWritten - 1
                    }
                    ExportFormat.GPX -> {
                        val gpx = GpxWriter(out)
                        val single = plan.rides.singleOrNull()
                        gpx.begin(
                            name = single?.let { ExportNames.rideName(it, plan.zone) } ?: "VELO rides",
                            time = clock.instant(),
                        )
                        for (ride in plan.rides) {
                            val points = rides.getTrackPoints(ride.id)
                            if (points.isEmpty()) { skipped++; continue }
                            gpx.track(ExportNames.rideName(ride, plan.zone), points)
                            written++
                        }
                        gpx.end()
                        rows = gpx.pointsWritten
                    }
                }
            }
        } catch (e: ExportWriteException) {
            return ExportResult.Failed(ExportFailure.WRITE_FAILED)
        }
        return ExportResult.Success(rides = written, rows = rows, skippedRides = skipped)
    }
}

/** File and track names, in the user's current zone. */
object ExportNames {
    private val FILE_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuuMMdd")
    private val FILE_DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuuMMdd-HHmm")
    private val RIDE_NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")

    fun rideName(ride: RideSession, zone: ZoneId): String = "Ride " + RIDE_NAME.format(ride.startedAt.atZone(zone))

    fun fileName(scope: ExportScope, format: ExportFormat, rides: List<RideSession>, today: LocalDate, zone: ZoneId): String {
        val kind = when (format) {
            ExportFormat.GPX -> ""
            ExportFormat.RIDE_SUMMARY_CSV -> "-summary"
            ExportFormat.TRACK_POINTS_CSV -> "-trackpoints"
        }
        val base = when (scope) {
            is ExportScope.SingleRide -> rides.singleOrNull()
                ?.let { "velo-ride-" + FILE_DATE_TIME.format(it.startedAt.atZone(zone)) } ?: "velo-ride"
            ExportScope.AllRides -> "velo-rides-all-" + FILE_DATE.format(today)
            is ExportScope.DateRange -> "velo-rides-" + FILE_DATE.format(scope.first) + "-" + FILE_DATE.format(scope.last)
        }
        return "$base$kind.${format.extension}"
    }
}
