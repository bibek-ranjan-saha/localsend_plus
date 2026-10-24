package com.crazylabs.localsendplus

import android.content.Intent

/**
 * True when this intent came from an entry point that wants the File Manager
 * opened. Covers both the AppFunctions extra ("navigate_to") and the
 * notification actions ("open_files").
 */
internal fun Intent.requestsFileManager(): Boolean =
    getStringExtra("navigate_to") == "files" || getBooleanExtra("open_files", false)

/** True when this intent wants the send flow opened (AppFunctions / Send tile). */
internal fun Intent.requestsSend(): Boolean =
    getStringExtra("navigate_to") == "send"
