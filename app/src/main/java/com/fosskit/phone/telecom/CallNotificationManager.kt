package com.fosskit.phone.telecom

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.fosskit.phone.CallActivity
import android.widget.RemoteViews
import com.fosskit.phone.R

class CallNotificationManager(private val context: Context) {

    companion object {
        private const val CHANNEL_INCOMING = "fosskit_incoming_calls"
        private const val CHANNEL_ONGOING = "fosskit_ongoing_calls"
        private const val NOTIFICATION_ID = 1001
    }

    init {
        createChannels()
    }

    private fun createChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        // High priority for heads-up incoming calls (sound is null so it doesn't double-ring with Telecom)
        val incomingChannel = NotificationChannel(
            CHANNEL_INCOMING,
            "Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Heads-up alerts for incoming phone calls"
            setSound(null, null)
            enableVibration(false)
        }

        // Low priority for silent ongoing call status
        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING,
            "Ongoing Calls",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Active call controls in the notification shade"
            setSound(null, null)
        }

        manager.createNotificationChannel(incomingChannel)
        manager.createNotificationChannel(ongoingChannel)
    }

    fun showOrUpdate(state: ActiveCallUiState) {
        if (state.status == FosskitCallStatus.DISCONNECTED) {
            cancel()
            return
        }
        if (state.status == FosskitCallStatus.RINGING && CallManager.isCallActivityVisible) {
            cancel()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val displayName = state.callerName ?: state.callerNumber
        val callerPerson = Person.Builder()
            .setName(displayName)
            .setImportant(true)
            .build()

        val callActivityIntent = Intent(context, CallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            callActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isIncoming = state.status == FosskitCallStatus.RINGING
        val channelId = if (isIncoming) CHANNEL_INCOMING else CHANNEL_ONGOING

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentIntent(contentPendingIntent)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (isIncoming) {
            val answerIntent = actionPendingIntent(CallActionReceiver.ACTION_ANSWER, 1)
            val declineIntent = actionPendingIntent(CallActionReceiver.ACTION_DECLINE, 2)

            val initial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
            val subtitle = if (state.callerName != null) {
                "Incoming call • ${state.callerNumber}"
            } else {
                "Incoming call"
            }

            val customView = RemoteViews(context.packageName, R.layout.notification_incoming_call).apply {
                setTextViewText(R.id.tv_avatar, initial)
                setTextViewText(R.id.tv_caller_name, displayName)
                setTextViewText(R.id.tv_caller_subtitle, subtitle)
                setOnClickPendingIntent(R.id.btn_decline, declineIntent)
                setOnClickPendingIntent(R.id.btn_answer, answerIntent)
            }

            builder
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setFullScreenIntent(contentPendingIntent, true)
                .setCustomContentView(customView)
                .setCustomBigContentView(customView)
                .setCustomHeadsUpContentView(customView)
        } else {
            val endIntent = actionPendingIntent(CallActionReceiver.ACTION_END, 3)
            val statusLabel = when (state.status) {
                FosskitCallStatus.DIALING -> "Dialing..."
                FosskitCallStatus.CONNECTING -> "Connecting..."
                FosskitCallStatus.HOLDING -> "On hold"
                else -> "Ongoing call"
            }

            builder
                .setContentTitle(displayName)
                .setContentText(statusLabel)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setUsesChronometer(state.status == FosskitCallStatus.ACTIVE)
                .setWhen(
                    if (state.connectTimeMillis > 0L) state.connectTimeMillis
                    else System.currentTimeMillis()
                )
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Hang Up",
                    endIntent
                )
        }

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (_: Exception) {
            // Never let a notification error crash an active call
        }
    }

    fun cancel() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, CallActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}