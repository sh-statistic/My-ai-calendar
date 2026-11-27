package com.example.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PersistentCalendarRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == PersistentCalendarNotifier.ACTION_REFRESH ||
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            PersistentCalendarNotifier.refresh(context)
        }
    }
}
