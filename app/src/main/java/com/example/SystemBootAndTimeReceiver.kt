package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.prayer.FajrAlarmManager
import com.example.update.AppUpdateManager
import com.example.update.UpdateReminderReceiver
import com.example.update.UpdateWorkScheduler
import com.example.widget.PersistentCalendarNotifier

/**
 * گیرنده عمومی (exported="true") منحصراً برای رویدادهای استاندارد سیستم‌عامل اندروید.
 * اکشن‌های داخلی برنامه در Receiverهای جداگانه با exported="false" نگهداری می‌شوند.
 */
class SystemBootAndTimeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            FajrAlarmManager.scheduleAllEnabledAlarms(context)

            if (BuildConfig.ENABLE_SELF_UPDATE) {
                UpdateWorkScheduler.schedulePeriodicCheck(context)
                UpdateWorkScheduler.enqueueImmediateCheck(context)
                val pending = AppUpdateManager.getPendingUpdateInfo(context)
                if (pending != null && pending.isAvailable) {
                    UpdateReminderReceiver.scheduleReminder(context, pending)
                }
            }

            PersistentCalendarNotifier.refresh(context)
            return
        }

        if (action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            PersistentCalendarNotifier.refresh(context)
        }
    }
}
