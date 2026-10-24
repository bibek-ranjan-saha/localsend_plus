package com.crazylabs.localsendplus

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.LocaleList
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.ui.components.AppBackground
import com.crazylabs.localsendplus.ui.files.FileManagerScreen
import com.crazylabs.localsendplus.ui.files.StorageAccess
import com.crazylabs.localsendplus.ui.home.HomeScreen
import com.crazylabs.localsendplus.ui.onboarding.OnboardingScreen
import com.crazylabs.localsendplus.ui.send.SendScreen
import com.crazylabs.localsendplus.ui.settings.SettingsScreen
import com.crazylabs.localsendplus.ui.theme.LocalSendPlusTheme
import com.crazylabs.localsendplus.ui.theme.ThemeController
import java.util.Locale

internal enum class Screen(val depth: Int) {
        HOME(0),
        SETTINGS(1),
        FILES(1),
        SEND(1),
    }

@Composable
private fun MainAppContent(
    activity: MainActivity,
    lifecycle: androidx.lifecycle.Lifecycle,
    prefs: android.content.SharedPreferences,
    startOnFiles: Boolean,
    startOnSend: Boolean,
    fileNavSignal: androidx.compose.runtime.MutableState<Int>,
    sendNavSignal: androidx.compose.runtime.MutableIntState,
    sendTargetId: androidx.compose.runtime.MutableState<String?>,
    filesStartReceived: androidx.compose.runtime.MutableState<Boolean>,
) {
LocalSendPlusTheme {
                val simpleUi = ThemeController.config.collectAsState().value.simpleUi
                // One shared backdrop behind every screen, so transitions blend
                // instead of flashing between two backgrounds.
                AppBackground {
                    var showOnboarding by rememberSaveable {
                        mutableStateOf(!prefs.getBoolean("first_launch_done", false))
                    }

                    if (showOnboarding) {
                        LaunchedEffect(Unit) {
                            FirebaseEvents.track("screen_opened", "screen_name" to "onboarding")
                        }
                        DisposableEffect(showOnboarding, lifecycle) {
                            var enteredAt = SystemClock.elapsedRealtime()
                            fun finishTiming() {
                                if (enteredAt == 0L) return
                                val elapsed = (SystemClock.elapsedRealtime() - enteredAt).coerceAtLeast(0L)
                                FirebaseEvents.track("screen_time", "screen_name" to "onboarding", "duration_seconds" to (elapsed / 1_000L))
                                enteredAt = 0L
                            }
                            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                when (event) {
                                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> if (enteredAt == 0L) enteredAt = SystemClock.elapsedRealtime()
                                    androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> finishTiming()
                                    else -> Unit
                                }
                            }
                            lifecycle.addObserver(observer)
                            if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) enteredAt = 0L
                            onDispose {
                                finishTiming()
                                lifecycle.removeObserver(observer)
                            }
                        }
                        OnboardingScreen(
                            onFinish = {
                                FirebaseEvents.track("onboarding_completed")
                                prefs.edit().putBoolean("first_launch_done", true).apply()
                                showOnboarding = false
                                if (!LocalSendService.isRunning.get()) {
                                    LocalSendService.start(activity)
                                }
                            },
                        )
                    } else {
                        // Back stack of visited screens. Persisted across config
                        // changes so we never lose the user's place.
                        val backStack = rememberSaveable(
                        saver = listSaver(
                            save = { stack -> stack.map { it.name } },
                            restore = { names ->
                                mutableStateListOf(*names.map { Screen.valueOf(it) }.toTypedArray())
                            }
                        )
                    ) {
                        when {
                            startOnFiles -> mutableStateListOf(Screen.HOME, Screen.FILES)
                            startOnSend -> mutableStateListOf(Screen.HOME, Screen.SEND)
                            else -> mutableStateListOf(Screen.HOME)
                        }
                    }

                    /** Push a screen, ignoring accidental duplicates of the top. */
                    fun open(screen: Screen) {
                        if (backStack.lastOrNull() != screen) backStack.add(screen)
                    }

                    /** Pop one level. Returns false when already at the root. */
                    fun back(): Boolean {
                        if (backStack.size <= 1) return false
                        backStack.removeAt(backStack.lastIndex)
                        return true
                    }

                    // System back: pop while we have somewhere to go, otherwise
                    // let the platform handle it (which exits the app from Home).
                    BackHandler(enabled = backStack.size > 1) { back() }

                    // React to "open file manager" intents arriving while alive.
                    LaunchedEffect(fileNavSignal.value) {
                        if (fileNavSignal.value > 0) open(Screen.FILES)
                    }

                    // React to "send" intents arriving while alive.
                    LaunchedEffect(sendNavSignal.value) {
                        if (sendNavSignal.value > 0) open(Screen.SEND)
                    }

                    val current = backStack.last()
                    LaunchedEffect(current) {
                        FirebaseEvents.track("screen_opened", "screen_name" to current.name.lowercase())
                    }
                    DisposableEffect(current, lifecycle) {
                        var enteredAt = 0L
                        fun beginTiming() {
                            if (enteredAt == 0L) enteredAt = SystemClock.elapsedRealtime()
                        }
                        fun finishTiming() {
                            if (enteredAt == 0L) return
                            val elapsed = (SystemClock.elapsedRealtime() - enteredAt).coerceAtLeast(0L)
                            FirebaseEvents.track(
                                "screen_time",
                                "screen_name" to current.name.lowercase(),
                                "duration_seconds" to (elapsed / 1_000L),
                            )
                            enteredAt = 0L
                        }
                        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                            when (event) {
                                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> beginTiming()
                                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> finishTiming()
                                else -> Unit
                            }
                        }
                        lifecycle.addObserver(observer)
                        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                            beginTiming()
                        }
                        onDispose {
                            finishTiming()
                            lifecycle.removeObserver(observer)
                        }
                    }
                    AnimatedContent(
                        targetState = current,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            if (simpleUi) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                            // Forward and back mirror each other, so the motion
                            // always tells the user which way they just went.
                            val forward = targetState.depth >= initialState.depth
                            val direction = if (forward) 1 else -1
                            val enter = slideInHorizontally(
                                animationSpec = spring(dampingRatio = 0.9f, stiffness = 420f),
                            ) { width -> direction * width / 16 } +
                                fadeIn(tween(190))
                            val exit = slideOutHorizontally(
                                animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
                            ) { width -> -direction * width / 20 } +
                                fadeOut(tween(150))
                            enter togetherWith exit
                            }
                        },
                        label = "screen"
                    ) { screen ->
                        when (screen) {
                            Screen.HOME -> HomeScreen(
                                onNavigateToFiles = { received ->
                                    filesStartReceived.value = received
                                    open(Screen.FILES)
                                },
                                onNavigateToSettings = { open(Screen.SETTINGS) },
                                onNavigateToSend = {
                                    sendTargetId.value = null
                                    open(Screen.SEND)
                                },
                                onSendToDevice = { peerId ->
                                    sendTargetId.value = peerId
                                    open(Screen.SEND)
                                },
                            )
                            Screen.SETTINGS -> SettingsScreen(onBack = { back() })
                            Screen.FILES -> FileManagerScreen(
                                onBack = {
                                    back()
                                    filesStartReceived.value = false
                                },
                                startInReceived = filesStartReceived.value,
                            )
                            Screen.SEND -> SendScreen(
                                onBack = {
                                    back()
                                    sendTargetId.value = null
                                },
                                initialPeerId = sendTargetId.value,
                            )
                        }
                    }
                    }
                }
            }
}
