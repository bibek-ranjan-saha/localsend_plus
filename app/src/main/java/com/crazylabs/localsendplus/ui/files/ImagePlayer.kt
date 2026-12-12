@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun ImagePlayer(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    shareLabel: String? = null,
    onOpenExternal: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    var failed by remember(file) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, file) {
        val decoded = withContext(Dispatchers.IO) { decodeImage(file, 1920, 1080) }
        failed = decoded == null
        value = decoded
    }
    val controlsFocusable = LocalControlsFocusable.current
    val closeFocus = remember(file) { FocusRequester() }
    if (controlsFocusable) RequestInitialFocus(closeFocus, file)

    Box(Modifier.fillMaxSize().blockFocusWhen(!controlsFocusable).background(Color.Black)) {
        bitmap?.let {
            Image(bitmap = it.asImageBitmap(), contentDescription = file.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        if (bitmap == null) {
            Text(
                text = stringResource(if (failed) R.string.image_preview_failed else R.string.media_preparing),
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 15.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 32.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = file.name,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp)
                .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TvButton(label = shareLabel ?: stringResource(R.string.action_share), compact = true, containerColor = Color.White.copy(alpha = 0.14f), contentColor = Color.White, onClick = onShare)
            if (failed && onOpenExternal != null) {
                TvButton(label = stringResource(R.string.open_with_title), compact = true, containerColor = Color.White.copy(alpha = 0.14f), contentColor = Color.White, onClick = onOpenExternal)
            }
            if (onDelete != null) {
                TvButton(label = stringResource(R.string.delete_file), compact = true, containerColor = AppTheme.colors.error, contentColor = Color.White, onClick = onDelete)
            }
            TvButton(label = stringResource(R.string.close), compact = true, primary = true, modifier = Modifier.focusRequester(closeFocus), onClick = onClose)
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
