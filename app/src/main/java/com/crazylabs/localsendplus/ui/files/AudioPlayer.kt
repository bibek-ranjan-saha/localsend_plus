@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AudioMetadata(val artwork: Bitmap?, val artist: String?, val album: String?)

@Composable
internal fun AudioPlayer(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val title = file.name.substringBeforeLast('.')
    val metadata by produceState(AudioMetadata(null, null, null), file) {
        value = readAudioMetadata(file)
    }
    val player = remember(file, context) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            playWhenReady = true
            prepare()
        }
    }
    ExoPlayerHost(
        playerKey = file,
        player = player,
        title = title,
        subtitle = stringResource(R.string.player_audio_badge),
        isVideo = false,
        fallbackArt = metadata.artwork,
        audioArtwork = { LocalAudioArtwork(title, metadata) },
        primaryErrorLabel = if (onOpenExternal != null) stringResource(R.string.open_with_title) else null,
        onPrimaryErrorAction = onOpenExternal,
        onClose = onClose,
        onShare = onShare,
        onOpenExternal = onOpenExternal,
        onDelete = onDelete,
    )
}

@Composable
private fun LocalAudioArtwork(title: String, metadata: AudioMetadata) {
    val colors = AppTheme.colors
    Box(Modifier.fillMaxSize().background(Color(0xFF0C0E12))) {
        Column(
            modifier = Modifier.fillMaxSize().padding(top = 76.dp, bottom = 142.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                modifier = Modifier.weight(1f, fill = false).size(212.dp),
                shape = RoundedCornerShape(18.dp),
                colors = SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.07f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val art = metadata.artwork
                    if (art != null) {
                        Image(bitmap = art.asImageBitmap(), contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        AppIcon(AppIconKind.MUSIC, colors.accent, size = 74.dp)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            val subtitle = listOfNotNull(metadata.artist, metadata.album).filter { it.isNotBlank() }.joinToString("  ·  ")
            Text(
                text = subtitle.ifBlank { stringResource(R.string.player_audio_unknown) },
                color = Color.White.copy(alpha = 0.58f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp),
            )
        }

    }
}

private suspend fun readAudioMetadata(file: File): AudioMetadata = withContext(Dispatchers.IO) {
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(file.absolutePath)
        AudioMetadata(
            artwork = r.embeddedPicture?.let { decodeScaledPicture(it, 640) },
            artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
            album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
        )
    } catch (_: Exception) { AudioMetadata(null, null, null) }
    finally { runCatching { r.release() } }
}

private fun decodeScaledPicture(bytes: ByteArray, maxW: Int): Bitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    var s = 1
    while (maxOf(opts.outWidth, opts.outHeight) / (s * 2) >= maxW) s *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })?.let { scaleDown(it, maxW) }
}.getOrNull()
