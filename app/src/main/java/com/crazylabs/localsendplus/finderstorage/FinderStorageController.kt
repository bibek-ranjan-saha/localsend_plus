package com.crazylabs.localsendplus.finderstorage

import kotlinx.coroutines.flow.StateFlow
import java.io.File

sealed interface FinderShareState {
    data object Off : FinderShareState
    data object Starting : FinderShareState
    data object NoLocalNetwork : FinderShareState
    data object Failed : FinderShareState
    data class Ready(val url: String, val password: String, val certificate: File) : FinderShareState
}

interface FinderStorageController {
    val state: StateFlow<FinderShareState>

    fun start()

    fun setEnabled(enabled: Boolean)

    fun stop()
}
