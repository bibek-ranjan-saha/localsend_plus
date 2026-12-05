package com.crazylabs.localsendplus.ui.connect

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.connect.ConnectCode
import com.crazylabs.localsendplus.data.connect.ConnectCodeException
import com.crazylabs.localsendplus.data.connect.ConnectCodes
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.formatDuration
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.ScreenScaffold
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ConnectMode { SHOW, ENTER }

/**
 * "Connect with a code": the fallback when two devices can't see each other
 * through discovery. One side shows a short code, the other types it in; the
 * code only resolves to connection details, and the transfer itself is direct.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ConnectCodeScreen(
    onBack: () -> Unit,
    onPeerResolved: (Peer) -> Unit,
    initialMode: ConnectMode = ConnectMode.SHOW,
) {
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    LaunchedEffect(Unit) { FirebaseEvents.track("feature_used", "feature_name" to "connect_code") }

    ScreenScaffold(
        title = stringResource(R.string.connect_title),
        onBack = onBack,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ModeSwitch(mode = mode, onModeChange = { mode = it })
            Spacer(Modifier.height(20.dp))
            Box(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                when (mode) {
                    ConnectMode.SHOW -> ShareCodePanel()
                    ConnectMode.ENTER -> EnterCodePanel(onResolved = onPeerResolved)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.connect_privacy_note),
                modifier = Modifier.widthIn(max = 560.dp).padding(horizontal = 8.dp),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = AppTheme.colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ModeSwitch(mode: ConnectMode, onModeChange: (ConnectMode) -> Unit) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .background(colors.card, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf(
            ConnectMode.SHOW to stringResource(R.string.connect_tab_show),
            ConnectMode.ENTER to stringResource(R.string.connect_tab_enter),
        ).forEach { (value, label) ->
            val active = value == mode
            TvButton(
                label = label,
                containerColor = if (active) colors.accent else colors.card,
                contentColor = if (active) colors.onAccent else colors.textSecondary,
                onClick = { onModeChange(value) },
            )
        }
    }
}

/** Publishes a code for this device and keeps it fresh until the panel closes. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ShareCodePanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf<ConnectCode?>(null) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var generation by remember { mutableStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val newCodeFocus = remember { FocusRequester() }

    // Receiving must be on, or the other device finds the code but nothing answers.
    LaunchedEffect(Unit) {
        if (!LocalSendService.isRunning.get()) LocalSendService.start(context)
    }

    LaunchedEffect(generation) {
        val previous = code
        code = null
        error = null
        previous?.let { LocalSendCore.connectCodes.revoke(it.code) }
        // Give a freshly started receiver a moment to bind its port.
        delay(300)
        try {
            code = LocalSendCore.connectCodes.publish()
            FirebaseEvents.track("connect_code_published", "success" to true)
        } catch (failure: Exception) {
            error = failure
            FirebaseEvents.track("connect_code_published", "success" to false)
        }
    }

    // Tick once a second for the countdown; roll a new code when it expires.
    LaunchedEffect(code) {
        val current = code ?: return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            if (now >= current.expiresAtMillis) break
            delay(1_000)
        }
    }

    // Leaving the screen withdraws the code immediately.
    DisposableEffect(Unit) {
        onDispose {
            code?.let { published ->
                LocalSendCore.backgroundScope.launch { LocalSendCore.connectCodes.revoke(published.code) }
            }
        }
    }

    val current = code
    val expired = current != null && now >= current.expiresAtMillis

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.connect_show_heading),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary,
            )
            when {
                error != null -> {
                    Text(
                        text = connectErrorMessage(error),
                        fontSize = 15.sp,
                        color = colors.error,
                        textAlign = TextAlign.Center,
                    )
                }
                current == null -> {
                    Text(
                        text = stringResource(R.string.connect_show_creating),
                        fontSize = 15.sp,
                        color = colors.textMuted,
                    )
                }
                else -> {
                    CodeCharacters(code = current.code, dimmed = expired)
                    Text(
                        text = if (expired) {
                            stringResource(R.string.connect_show_expired)
                        } else {
                            stringResource(
                                R.string.connect_show_expires,
                                formatDuration((current.expiresAtMillis - now) / 1_000L),
                            )
                        },
                        fontSize = 14.sp,
                        color = if (expired) colors.warning else colors.textMuted,
                    )
                }
            }
            Text(
                text = stringResource(R.string.connect_show_hint),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.connect_show_receiving_on),
                fontSize = 12.sp,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
            TvButton(
                label = stringResource(R.string.connect_show_new),
                modifier = Modifier.focusRequester(newCodeFocus),
                primary = expired || error != null,
                onClick = { scope.launch { generation++ } },
            )
        }
    }
}

/** The code as large, separate tiles — readable across a room. */
@Composable
private fun CodeCharacters(code: String, dimmed: Boolean) {
    val colors = AppTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        code.forEachIndexed { index, char ->
            if (index == 3) Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 60.dp)
                    .background(colors.surface, RoundedCornerShape(10.dp))
                    .border(1.dp, colors.accent.copy(alpha = if (dimmed) 0.15f else 0.45f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = char.toString(),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = if (dimmed) colors.textMuted else colors.textPrimary,
                )
            }
        }
    }
}

/**
 * Type a code, resolve it, and hand the device back. Used by the Connect screen
 * and inline in the Send flow.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun EnterCodePanel(
    onResolved: (Peer) -> Unit,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
) {
    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var input by rememberSaveable { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val fieldFocus = remember { FocusRequester() }
    val normalized = ConnectCodes.normalize(input)
    val complete = ConnectCodes.isComplete(normalized)

    LaunchedEffect(Unit) {
        delay(150)
        runCatching { fieldFocus.requestFocus() }
    }

    fun connect() {
        if (!complete || working) return
        keyboard?.hide()
        working = true
        error = null
        scope.launch {
            try {
                val peer = LocalSendCore.connectCodes.resolve(normalized)
                FirebaseEvents.track("connect_code_resolved", "success" to true)
                onResolved(peer)
            } catch (failure: Exception) {
                error = failure
                FirebaseEvents.track(
                    "connect_code_resolved",
                    "success" to false,
                    "reason" to (failure::class.simpleName ?: "unknown"),
                )
            } finally {
                working = false
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(kind = AppIconKind.LINK, tint = colors.accent, size = 32.dp)
            Text(
                text = stringResource(R.string.connect_enter_heading),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            CodeField(
                value = input,
                onValueChange = {
                    input = ConnectCodes.normalize(it)
                    error = null
                },
                onDone = ::connect,
                modifier = Modifier.focusRequester(fieldFocus),
            )
            error?.let {
                Text(
                    text = connectErrorMessage(it),
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = colors.error,
                    textAlign = TextAlign.Center,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onCancel != null) {
                    TvButton(label = stringResource(R.string.cancel), onClick = onCancel)
                }
                TvButton(
                    label = stringResource(
                        if (working) R.string.connect_enter_working else R.string.connect_enter_action,
                    ),
                    primary = complete && !working,
                    focusable = complete && !working,
                    onClick = ::connect,
                )
            }
        }
    }
}

@Composable
private fun CodeField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    var focused by remember { mutableStateOf(false) }
    // Shown with a gap after three characters, stored without it.
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(
            color = colors.textPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 6.sp,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { onDone() }, onDone = { onDone() }),
        modifier = modifier
            .widthIn(min = 240.dp, max = 360.dp)
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(12.dp))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.accent else colors.textMuted.copy(alpha = 0.35f),
                shape = RoundedCornerShape(12.dp),
            )
            .focusProperties { canFocus = gate }
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (value.isEmpty()) {
                    Text(
                        text = stringResource(R.string.connect_enter_hint),
                        fontSize = 30.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 6.sp,
                        color = colors.textMuted.copy(alpha = 0.5f),
                    )
                }
                inner()
            }
        },
    )
}

@Composable
fun connectErrorMessage(error: Throwable?): String = stringResource(
    when (error) {
        is ConnectCodeException.Offline -> R.string.connect_error_offline
        is ConnectCodeException.NotFound -> R.string.connect_error_not_found
        is ConnectCodeException.Expired -> R.string.connect_error_expired
        is ConnectCodeException.Unreachable -> R.string.connect_error_unreachable
        is ConnectCodeException.NoAddress -> R.string.connect_error_no_address
        else -> R.string.connect_error_generic
    },
)
