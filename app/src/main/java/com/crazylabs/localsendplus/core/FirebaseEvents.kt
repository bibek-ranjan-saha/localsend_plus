package com.crazylabs.localsendplus.core

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

/** Privacy-conscious product events. Never pass file names, contents, IPs, or peer names. */
object FirebaseEvents {
    private lateinit var analytics: FirebaseAnalytics

    fun initialize(applicationContext: Context) {
        analytics = FirebaseAnalytics.getInstance(applicationContext)
    }

    fun track(name: String, vararg parameters: Pair<String, Any>) {
        if (!::analytics.isInitialized) return
        val bundle = Bundle().apply {
            parameters.forEach { (key, value) ->
                when (value) {
                    is String -> putString(key, value)
                    is Int -> putLong(key, value.toLong())
                    is Long -> putLong(key, value)
                    is Boolean -> putLong(key, if (value) 1L else 0L)
                    is Double -> putDouble(key, value)
                    is Float -> putDouble(key, value.toDouble())
                }
            }
        }
        analytics.logEvent(name, bundle)
    }
}
