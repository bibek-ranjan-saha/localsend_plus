package com.crazylabs.localsendplus.ui.theme

/** Shared motion language: controls, navigation, and popups use stable scale and timing. */
object MotionTokens {
    const val PopupDurationMs = 240
    // Popups scale in from slightly smaller (like iOS sheets), not from larger.
    const val PopupScale = 0.94f
    const val FocusScale = 1.035f
    const val FocusDampingRatio = 0.72f
    const val FocusStiffness = 480f
    const val ControlColorDurationMs = 140
    const val ProgressDurationMs = 240
    const val ScreenSlideDivisor = 16
    const val ScreenSpringDampingRatio = 0.86f
    const val ScreenSpringStiffness = 380f
    const val ContentSpringDampingRatio = 0.88f
    const val ContentSpringStiffness = 340f
    const val ComponentEnterMs = 200
    const val ComponentExitMs = 160
    // Optimistic-delete: item slides out before the IO operation confirms.
    const val OptimisticDeleteMs = 220
    // Snappy spring for list-item appear — feels like iOS cell insertion.
    const val ListItemSpringDamping = 0.82f
    const val ListItemSpringStiffness = 400f
}
