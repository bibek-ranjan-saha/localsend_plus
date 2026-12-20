package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.ui.components.isTelevisionContext

fun createFinderStorageController(context: Context, settings: SettingsStore): FinderStorageController =
    FinderStorageServer(context.applicationContext, settings)

internal fun canShareWithFinder(context: Context): Boolean = !isTelevisionContext(context)
