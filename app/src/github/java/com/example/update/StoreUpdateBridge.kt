package com.example.update

import android.content.Context
import kotlinx.coroutines.CoroutineScope

/**
 * پیاده‌سازی flavor گیت‌هاب: به‌روزرسانی مستقیم از GitHub Releases انجام می‌شود،
 * بنابراین نیاز به فراخوانی SDK کافه‌بازار نیست.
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
        onDone()
    }
}
