package com.crazylabs.localsendplus.core

import com.google.firebase.crashlytics.FirebaseCrashlytics

/** Safe, non-sensitive diagnostics attached to Firebase Crashlytics reports. */
object FirebaseDiagnostics {
    fun log(message: String) {
        FirebaseCrashlytics.getInstance().log(message)
    }

    fun recordException(throwable: Throwable) {
        FirebaseCrashlytics.getInstance().recordException(throwable)
    }

    fun setContext(key: String, value: String) {
        FirebaseCrashlytics.getInstance().setCustomKey(key, value)
    }
}
