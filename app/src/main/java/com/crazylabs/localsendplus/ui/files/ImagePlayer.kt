@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ImagePlayer(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    title: String = file.name,
    subtitle: String = "",
    shareLabel: String? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onOpenExternal: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    var failed by remember(file) { mutableStateOf(false) }
    var bitmap by remember(file) { mutableStateOf<Bitmap?>(null) }
    var thumbnail by remember(file) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file) {
        bitmap = withContext(Dispatchers.IO) { decodeImage(file, 1920, 1080) }
        failed = bitmap == null
    }
    LaunchedEffect(file, bitmap, failed) {
        thumbnail = if (bitmap == null && !failed) FileThumbnails.load(file) else null
    }
    val image = bitmap ?: thumbnail
    val controlsFocusable = LocalControlsFocusable.current
    val closeFocus = remember(file) { FocusRequester() }
    if (controlsFocusable) RequestInitialFocus(closeFocus, file)
    Box(Modifier.fillMaxSize().blockFocusWhen(!controlsFocusable)) {
        when {
            image != null -> Image(
                bitmap = image.asImageBitmap(), contentDescription = title,
                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
            )
            failed -> ViewerStatus(stringResource(R.string.image_preview_failed), failed = true)
            else -> ViewerStatus(stringResource(R.string.loading))
        }
        ViewerHeader(title, subtitle, onClose, onShare, shareLabel, onOpenExternal, onDelete, closeFocus)
        if (onPrevious != null || onNext != null) {
            Row(Modifier.align(Alignment.BottomCenter).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onPrevious != null) TvButton(stringResource(R.string.player_previous), compact = true, onClick = onPrevious)
                if (onNext != null) TvButton(stringResource(R.string.player_next), compact = true, onClick = onNext)
            }
        }
    }
}

private fun decodeImage(file: File, maxW: Int, maxH: Int): Bitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, opts)
    if (opts.outWidth <= 0) return@runCatching null
    var s = 1; while (opts.outWidth / (s * 2) >= maxW || opts.outHeight / (s * 2) >= maxH) s *= 2
    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
}.getOrNull()
