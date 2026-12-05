package com.madeso.guru.tracking

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.madeso.guru.MainActivity
import com.madeso.guru.R
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GoalReachedAction
import com.madeso.guru.domain.HomeAgainAction
import com.madeso.guru.domain.UnitSystem

/**
 * The notifications tracking posts besides its own ongoing one: Home again and goal reached. The settings post the
 * same ones with sample values to test them.
 */
object AlertNotifications {
    const val HOME_AGAIN_NOTIFICATION_ID = 2
    const val HOME_AGAIN_CHANNEL_ID = "home_again"
    const val GOAL_NOTIFICATION_ID = 3
    const val GOAL_CHANNEL_ID = "goal"

    /** What the notification is about; tests pass sample values. */
    data class Summary(val type: String, val distanceMeters: Double, val elapsedMs: Long, val units: UnitSystem) {
        val text: String get() = listOf(Formatters.distance(distanceMeters, units), Formatters.duration(elapsedMs)).joinToString(" • ")
    }

    /** [silent] updates the notification without its sound, for repeated reminders that play their own. */
    fun showHomeAgain(context: Context, summary: Summary, wifi: String, action: HomeAgainAction, silent: Boolean = false) {
        val builder = NotificationCompat.Builder(context, HOME_AGAIN_CHANNEL_ID)
            .setSilent(silent)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                when {
                    action.completes -> "Home again: ${summary.type} saved"
                    action.pauses -> "Home again: ${summary.type} paused"
                    else -> "Home again: you're at $wifi"
                },
            )
            .setContentText(
                when {
                    action.completes -> "${summary.text}. Completed on joining $wifi."
                    action.pauses -> "${summary.text}. Paused on joining $wifi; resume or complete it."
                    else -> "${summary.text}. Still tracking; complete the activity when you're done."
                },
            )
            .setContentIntent(openApp(context, 5))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
        if (!action.completes) {
            if (action.pauses) {
                builder.addAction(R.drawable.ic_play, "Resume", TrackingService.actionIntent(context, TrackingService.ACTION_RESUME, 6))
            } else {
                builder.addAction(R.drawable.ic_pause, "Pause", TrackingService.actionIntent(context, TrackingService.ACTION_PAUSE, 8))
            }
            builder.addAction(R.drawable.ic_stop, "Complete", TrackingService.actionIntent(context, TrackingService.ACTION_STOP, 7))
        }
        context.getSystemService(NotificationManager::class.java).notify(HOME_AGAIN_NOTIFICATION_ID, builder.build())
    }

    fun showGoal(context: Context, summary: Summary, goal: ActivityGoal?, action: GoalReachedAction) {
        val builder = NotificationCompat.Builder(context, GOAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                when (action) {
                    GoalReachedAction.KEEP_GOING -> "Goal reached"
                    GoalReachedAction.PAUSE -> "Goal reached: ${summary.type} paused"
                    GoalReachedAction.COMPLETE -> "Goal reached: ${summary.type} saved"
                },
            )
            .setContentText(listOfNotNull(summary.text, goal?.let { "Goal: " + ActivityGoals.describe(it, summary.units) }).joinToString(". "))
            .setContentIntent(openApp(context, 9))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
        when (action) {
            GoalReachedAction.KEEP_GOING ->
                builder.addAction(R.drawable.ic_pause, "Pause", TrackingService.actionIntent(context, TrackingService.ACTION_PAUSE, 10))
            GoalReachedAction.PAUSE ->
                builder.addAction(R.drawable.ic_play, "Resume", TrackingService.actionIntent(context, TrackingService.ACTION_RESUME, 11))
            GoalReachedAction.COMPLETE -> Unit
        }
        if (action != GoalReachedAction.COMPLETE) {
            builder.addAction(R.drawable.ic_stop, "Complete", TrackingService.actionIntent(context, TrackingService.ACTION_STOP, 12))
        }
        context.getSystemService(NotificationManager::class.java).notify(GOAL_NOTIFICATION_ID, builder.build())
    }

    private fun openApp(context: Context, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )
}
