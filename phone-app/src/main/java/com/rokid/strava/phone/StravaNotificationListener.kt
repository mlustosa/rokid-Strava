package com.rokid.strava.phone

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class StravaNotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "StravaNotificationListener"
        private const val STRAVA_PACKAGE_NAME = "com.strava"
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        processNotification(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
    }

    private fun processNotification(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != STRAVA_PACKAGE_NAME) return

        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        Log.d(TAG, "Strava Notification: title='$title', text='$text'")

        val metrics = StravaNotificationParser.parse(title, text)
        if (metrics != null) {
            Log.d(TAG, "Parsed Strava metrics successfully: $metrics")
            // Forward metrics to active StravaService
            StravaService.getActiveInstance()?.sendMetrics(metrics)
        } else {
            Log.w(TAG, "Failed to parse metrics from notification title/text")
        }
    }
}
