package com.legends1m.island

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifListener : NotificationListenerService() {
    override fun onListenerConnected() { Bus.service?.connectMedia() }
    override fun onNotificationPosted(sbn: StatusBarNotification) { Bus.service?.onNotif(sbn) }
    override fun onNotificationRemoved(sbn: StatusBarNotification) { Bus.service?.onNotifRemoved(sbn) }
}
