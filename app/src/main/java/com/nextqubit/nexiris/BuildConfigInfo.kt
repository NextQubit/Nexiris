package com.nextqubit.nexiris

import android.content.Context

/** App version without enabling BuildConfig generation. */
object BuildConfigInfo {
    @Suppress("DEPRECATION")
    fun versionName(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "?"
}
