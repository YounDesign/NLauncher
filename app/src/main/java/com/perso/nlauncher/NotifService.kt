package com.perso.nlauncher

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat

class NotifService : NotificationListenerService() {
    override fun onListenerConnected() { inst = this; onChange?.invoke() }
    override fun onListenerDisconnected() { inst = null }
    override fun onNotificationPosted(sbn: StatusBarNotification?) { onChange?.invoke() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { onChange?.invoke() }

    companion object {
        private var inst: NotifService? = null
        var onChange: (() -> Unit)? = null

        fun hasAccess(ctx: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        fun active(): List<StatusBarNotification> =
            try { inst?.activeNotifications?.toList() ?: emptyList() } catch (e: Exception) { emptyList() }

        fun cancel(key: String) { try { inst?.cancelNotification(key) } catch (_: Exception) {} }
        fun cancelAll() { try { inst?.cancelAllNotifications() } catch (_: Exception) {} }

        fun controller(ctx: Context): MediaController? = try {
            val l = ctx.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(ctx, NotifService::class.java))
            l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING && it.metadata != null }
                ?: l.firstOrNull { it.metadata != null }
        } catch (e: Exception) { null }
    }
}
