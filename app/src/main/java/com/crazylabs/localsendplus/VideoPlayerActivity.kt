package com.crazylabs.localsendplus

import android.content.ClipData
import android.content.ContentResolver
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppBackground
import com.crazylabs.localsendplus.ui.files.VideoPlayer
import com.crazylabs.localsendplus.ui.files.ViewerSurface
import com.crazylabs.localsendplus.ui.theme.DarkSurface
import com.crazylabs.localsendplus.ui.theme.LocalSendPlusTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Playback entry point for videos handed off by another Android app. */
class VideoPlayerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
        )
        super.onCreate(savedInstanceState)

        val uri = intent.data
        if (intent.action != Intent.ACTION_VIEW || uri?.scheme != ContentResolver.SCHEME_CONTENT) {
            finish()
            return
        }

        setContent {
            LocalSendPlusTheme {
                DarkSurface {
                    val metadata by produceState<VideoMetadata?>(null, uri) {
                        value = withContext(Dispatchers.IO) { readMetadata(uri) }
                    }
                    AppBackground {
                        Box(
                            Modifier.fillMaxSize()
                                .background(Color.Black)
                                .windowInsetsPadding(WindowInsets.safeDrawing),
                        ) {
                            ViewerSurface(::finish) {
                                VideoPlayer(
                                    uri = uri,
                                    title = metadata?.name ?: stringResource(R.string.category_video),
                                    subtitle = metadata?.size?.let(::formatBytes).orEmpty(),
                                    autoPlay = true,
                                    onClose = ::finish,
                                    onShare = { shareVideo(uri) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun readMetadata(uri: Uri): VideoMetadata? = runCatching {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                .takeIf { it >= 0 }?.let(cursor::getString)?.takeIf(String::isNotBlank)
            val size = cursor.getColumnIndex(OpenableColumns.SIZE)
                .takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getLong)?.takeIf { it > 0 }
            VideoMetadata(name, size)
        }
    }.getOrNull()

    private fun shareVideo(uri: Uri) {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = this@VideoPlayerActivity.intent.type?.takeIf { it.startsWith("video/") } ?: "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(Intent.createChooser(share, getString(R.string.share_file))) }
            .onFailure { Toast.makeText(this, R.string.error_unknown, Toast.LENGTH_SHORT).show() }
    }

    private data class VideoMetadata(val name: String?, val size: Long?)
}
