package com.example.update

import android.content.Context
import com.farsitel.bazaar.updater.BazaarUpdater
import com.farsitel.bazaar.updater.NewVersionState
import kotlinx.coroutines.CoroutineScope

/**
 * پیاده‌سازی flavor کافه‌بازار با استفاده از BazaarUpdater SDK.
 */
object StoreUpdateBridge {
    fun checkForStoreUpdate(
        context: Context,
        scope: CoroutineScope,
        currentVersion: String,
        isManual: Boolean,
        onMessage: (String) -> Unit,
        onDone: () -> Unit
    ) {
        try {
            BazaarUpdater.getNewVersionState(context, scope) { result ->
                when (result.getState()) {
                    NewVersionState.NEW_VERSION_DOWNLOADED -> {
                        if (isManual) {
                            BazaarUpdater.installDownloadedUpdate(context)
                            onMessage("نسخه جدید از کافه‌بازار آماده نصب است.")
                        } else {
                            onMessage("نسخه جدید برنامه از کافه‌بازار دانلود شده است؛ از بخش تنظیمات نصب کنید.")
                        }
                    }
                    NewVersionState.NEW_VERSION_AVAILABLE -> {
                        if (isManual) {
                            BazaarUpdater.updateApplication(context)
                        } else {
                            onMessage("نسخه جدیدی از برنامه در کافه‌بازار منتشر شده است.")
                        }
                    }
                    NewVersionState.NO_NEW_VERSION -> {
                        if (isManual) {
                            onMessage("برنامه شما به‌روز است (نسخه فعلی: $currentVersion)")
                        }
                    }
                    NewVersionState.UNKNOWN -> {
                        if (isManual) {
                            BazaarUpdater.updateApplication(context)
                        }
                    }
                }
                onDone()
            }
        } catch (_: Exception) {
            if (isManual) {
                try {
                    BazaarUpdater.updateApplication(context)
                } catch (_: Exception) {
                    onMessage("به‌روزرسانی این نسخه از طریق کافه‌بازار انجام می‌شود (نسخه فعلی: $currentVersion)")
                }
            }
            onDone()
        }
    }
}
