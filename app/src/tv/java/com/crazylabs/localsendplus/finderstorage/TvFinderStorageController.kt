package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import com.crazylabs.localsendplus.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow

private object TvFinderStorageController : FinderStorageController {
    override val state = MutableStateFlow<FinderShareState>(FinderShareState.Off)
    override fun start() = Unit
    override fun setEnabled(enabled: Boolean) = Unit
    override fun stop() = Unit
}

@Suppress("UNUSED_PARAMETER")
fun createFinderStorageController(context: Context, settings: SettingsStore): FinderStorageController =
    TvFinderStorageController
