package com.velo.service.ridetracking

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.velo.core.model.GpsSignal
import com.velo.core.model.SensorSignal
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Builds the persistent ride notification and its Pause / Resume / Finish actions. */
@Singleton
class RideNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun ensureChannel() {
        NotificationManagerCompat.from(context).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.ride_channel_name))
                .setDescription(context.getString(R.string.ride_channel_description))
                .setShowBadge(false)
                .build(),
        )
    }

    fun build(content: RideNotificationContent): Notification {
        val detail = listOfNotNull(
            content.metrics,
            content.gpsWarning?.let { context.getString(it.label()) },
            content.sensorWarning?.let { context.getString(it.label()) },
        ).joinToString(" · ")
        val problem = content.problem?.let { context.getString(it.label()) }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ride_notification)
            .setContentTitle(context.getString(content.title.label()))
            .setContentText(problem ?: detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(detail.ifEmpty { null }, problem).joinToString("\n")))
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        openAppIntent()?.let(builder::setContentIntent)
        content.actions.forEach { action ->
            builder.addAction(0, context.getString(action.label()), servicePendingIntent(action.serviceAction(), action.ordinal + 1))
        }
        return builder.build()
    }

    private fun openAppIntent(): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        launch.putExtra(EXTRA_OPEN_LIVE_RIDE, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            context,
            requestCode,
            RideTrackingService.intent(context, action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun RideNotificationTitle.label() = when (this) {
        RideNotificationTitle.RECORDING -> R.string.ride_notification_recording
        RideNotificationTitle.PAUSED -> R.string.ride_notification_paused
        RideNotificationTitle.RECOVERED -> R.string.ride_notification_recovered
        RideNotificationTitle.RESTORING -> R.string.ride_notification_restoring
    }

    private fun GpsSignal.label() = when (this) {
        GpsSignal.ACQUIRING -> R.string.ride_notification_gps_acquiring
        GpsSignal.WEAK -> R.string.ride_notification_gps_weak
        else -> R.string.ride_notification_gps_lost
    }

    private fun SensorSignal.label() = when (this) {
        SensorSignal.BLUETOOTH_UNAVAILABLE -> R.string.ride_notification_sensor_bluetooth
        SensorSignal.RECONNECTING -> R.string.ride_notification_sensor_reconnecting
        SensorSignal.NO_DATA -> R.string.ride_notification_sensor_no_data
        else -> R.string.ride_notification_sensor_connecting
    }

    private fun RideProblem.label() = when (this) {
        RideProblem.LOCATION_UNAVAILABLE -> R.string.ride_notification_location_unavailable
        RideProblem.SAVE_FAILED -> R.string.ride_notification_save_failed
    }

    private fun RideNotificationAction.label() = when (this) {
        RideNotificationAction.PAUSE -> R.string.ride_action_pause
        RideNotificationAction.RESUME -> R.string.ride_action_resume
        RideNotificationAction.FINISH -> R.string.ride_action_finish
    }

    private fun RideNotificationAction.serviceAction() = when (this) {
        RideNotificationAction.PAUSE -> RideTrackingService.ACTION_PAUSE
        RideNotificationAction.RESUME -> RideTrackingService.ACTION_RESUME
        RideNotificationAction.FINISH -> RideTrackingService.ACTION_FINISH
    }

    companion object {
        const val CHANNEL_ID = "ride_tracking"
        const val NOTIFICATION_ID = 1001

        /** Set on the launch intent so the app opens the live ride dashboard. */
        const val EXTRA_OPEN_LIVE_RIDE = "com.velo.extra.OPEN_LIVE_RIDE"
    }
}
