package com.localsend.tv

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager
import dagger.hilt.android.HiltAndroidApp
import com.localsend.tv.util.DeviceIdentityManager
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class LocalSendTvApp : Application(), Configuration.Provider {

    @Inject lateinit var identityManager: DeviceIdentityManager

    override fun onCreate() {
        super.onCreate()
        MainScope().launch {
            identityManager.initialize()
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()
}
