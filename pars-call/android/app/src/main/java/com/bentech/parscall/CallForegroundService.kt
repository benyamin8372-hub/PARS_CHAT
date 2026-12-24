package com.bentech.parscall

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class CallForegroundService : Service() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val serverUrl = intent?.getStringExtra(CallActivity.EXTRA_SERVER_URL)
        val token = intent?.getStringExtra(CallActivity.EXTRA_TOKEN)
        val roomName = intent?.getStringExtra(CallActivity.EXTRA_ROOM_NAME)
        val authToken = intent?.getStringExtra(CallActivity.EXTRA_AUTH_TOKEN)
        val invitationId = intent?.getStringExtra(CallActivity.EXTRA_INVITATION_ID)

        if (
            serverUrl.isNullOrBlank() ||
            token.isNullOrBlank() ||
            roomName.isNullOrBlank() ||
            authToken.isNullOrBlank() ||
            invitationId.isNullOrBlank()
        ) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val resumeIntent = Intent(this, CallActivity::class.java).apply {
            putExtra(CallActivity.EXTRA_SERVER_URL, serverUrl)
            putExtra(CallActivity.EXTRA_TOKEN, token)
            putExtra(CallActivity.EXTRA_ROOM_NAME, roomName)
            putExtra(CallActivity.EXTRA_AUTH_TOKEN, authToken)
            putExtra(CallActivity.EXTRA_INVITATION_ID, invitationId)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            resumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pars_call_notification)
            .setContentTitle("Pars Call · تماس در حال اتصال")
            .setContentText("برای بازگشت به صفحه تماس لمس کنید.")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .build()

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        } catch (exception: Exception) {
            android.util.Log.e("ParsCallService", "Could not start call foreground service", exception)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "تماس‌های Pars Call",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "اعلان ثابت برای حفظ تماس فعال در پس‌زمینه"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "pars_call_active_call"
        private const val NOTIFICATION_ID = 8372
        private const val ACTION_STOP = "com.bentech.parscall.action.STOP_CALL_SERVICE"

        fun start(
            context: Context,
            serverUrl: String,
            token: String,
            roomName: String,
            authToken: String,
            invitationId: String,
        ) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                putExtra(CallActivity.EXTRA_SERVER_URL, serverUrl)
                putExtra(CallActivity.EXTRA_TOKEN, token)
                putExtra(CallActivity.EXTRA_ROOM_NAME, roomName)
                putExtra(CallActivity.EXTRA_AUTH_TOKEN, authToken)
                putExtra(CallActivity.EXTRA_INVITATION_ID, invitationId)
            }
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallForegroundService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
