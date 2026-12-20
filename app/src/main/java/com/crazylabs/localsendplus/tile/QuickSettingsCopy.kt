package com.crazylabs.localsendplus.tile

import androidx.annotation.StringRes

internal data class QuickSettingsCopy(
    @StringRes val settingsTitle: Int,
    @StringRes val settingsDescription: Int,
    @StringRes val onboardingTitle: Int,
    @StringRes val onboardingDescription: Int,
)
