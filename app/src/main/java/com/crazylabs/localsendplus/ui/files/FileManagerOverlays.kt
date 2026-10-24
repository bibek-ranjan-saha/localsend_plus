package com.crazylabs.localsendplus.ui.files

import android.media.audiofx.LoudnessEnhancer
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File

/**
 * Explains which access level is missing and offers it in one press.
 * Non-blocking on purpose: the browser below still works with whatever the
 * app is allowed to see, so this never traps the user.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun PermissionBanner(
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.accent.copy(alpha = 0.14f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.perm_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Text(
                    text = description,
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            TvButton(
                label = actionLabel,
                primary = true,
                onClick = onAction,
            )
        }
    }
}

/** Opens [file] in whatever the TV provides. Returns an error message on failure. */internal fun openFileWithTv(context: Context, file: File): String? {
    return try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase())
            ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        null
    } catch (_: ActivityNotFoundException) {
        context.getString(R.string.open_failed)
    } catch (e: Exception) {
        e.message ?: context.getString(R.string.error_unknown)
    }
}

/**
 * Simple modal card used for confirmations and messages. Kept hand-rolled so it
 * matches the TV focus/border language and avoids pulling in extra dialogs.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun DialogOverlay(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String? = null,
    onDismiss: (() -> Unit)? = null,
    confirmColor: Color = Color.Unspecified,
) {
    val colors = AppTheme.colors
    val confirmBg = if (confirmColor == Color.Unspecified) colors.accent else confirmColor
    val confirmFocus = remember { FocusRequester() }

    // Land focus inside the dialog, and let Back dismiss it.
    LaunchedEffect(Unit) { runCatching { confirmFocus.requestFocus() } }
    if (onDismiss != null) BackHandler { onDismiss() }

    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xCC000000)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(0.95f),
            shape = RoundedCornerShape(16.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.card),
        ) {
            Column(modifier = Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(text = title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Text(text = message, fontSize = 15.sp, color = colors.textMuted)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (dismissLabel != null && onDismiss != null) {
                        TvButton(label = dismissLabel, onClick = onDismiss)
                    }
                    TvButton(
                        label = confirmLabel,
                        modifier = Modifier.focusRequester(confirmFocus),
                        containerColor = confirmBg,
                        onClick = onConfirm,
                    )
                }
            }
        }
    }
}

@Composable
internal fun BasicSearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(color = colors.textPrimary, fontSize = 16.sp),
        cursorBrush = SolidColor(colors.accent),
        modifier = modifier
            .background(colors.surface, RoundedCornerShape(10.dp))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.accent else colors.textMuted.copy(alpha = 0.35f),
                shape = RoundedCornerShape(10.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        decorationBox = { inner ->
            if (value.isBlank()) Text(stringResource(R.string.file_search_hint), color = colors.textMuted, fontSize = 16.sp)
            inner()
        },
    )
}


@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun ImageViewer(file: File, onDismiss: () -> Unit, onShare: () -> Unit) {
    val colors = AppTheme.colors
    BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize().background(Color(0xEE000000)), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(16.dp), colors = SurfaceDefaults.colors(containerColor = colors.card)) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()?.let { bitmap ->
                    Image(bitmap = bitmap, contentDescription = file.name, modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp))
                } ?: Text(stringResource(R.string.image_preview_failed), color = colors.textSecondary)
                Text(file.name, color = colors.textPrimary, modifier = Modifier.padding(vertical = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvButton(label = stringResource(R.string.action_share), onClick = onShare)
                    TvButton(label = stringResource(R.string.close), onClick = onDismiss)
                }
            }
        }
    }
}

internal fun isImageFile(file: File): Boolean = file.extension.lowercase() in
    setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")

internal fun isVideoFile(file: File): Boolean = file.extension.lowercase() in
    setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v", "ts", "mpeg", "mpg")

/** Local playback with Media3's built-in controls and audio/subtitle track menu. */
@Composable
internal fun VideoPlayer(
    file: File,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
) {
    val context = LocalContext.current
    var volumeBoost by remember(file) { mutableStateOf(false) }
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
            prepare()
            playWhenReady = true
        }
    }
    BackHandler(onBack = onDismiss)
    var enhancer by remember(player) { mutableStateOf<LoudnessEnhancer?>(null) }
    val audioListener = remember(player) {
        object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                runCatching { enhancer?.release() }
                enhancer = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
            }
        }
    }
    LaunchedEffect(enhancer, volumeBoost) {
        enhancer?.let { effect ->
            runCatching {
                effect.setTargetGain(800) // 8 dB boost
                effect.enabled = volumeBoost
            }
        }
    }
    DisposableEffect(player, audioListener) {
        player.addListener(audioListener)
        onDispose {
            player.removeListener(audioListener)
            runCatching { enhancer?.release() }
            player.release()
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = true
                    controllerShowTimeoutMs = 5_000
                    requestFocus()
                }
            },
            update = { it.player = player },
        )
        Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            onPrevious?.let { TvButton(label = stringResource(R.string.player_previous), onClick = it) }
            onNext?.let { TvButton(label = stringResource(R.string.player_next), onClick = it) }
            TvButton(label = stringResource(R.string.action_share), onClick = onShare)
            TvButton(label = stringResource(R.string.open_with_another_app), onClick = onOpenExternal)
            TvButton(label = stringResource(R.string.close), onClick = onDismiss)
            TvButton(
                label = if (volumeBoost) "Volume boost: on" else "Volume boost: off",
                primary = volumeBoost,
                onClick = { volumeBoost = !volumeBoost },
            )
        }
    }
}
