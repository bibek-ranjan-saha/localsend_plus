package com.crazylabs.localsendplus.data.sftp

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import com.jcraft.jsch.ChannelSftp
import java.io.IOException
import java.io.InputStream

/**
 * Lets Media3 play a file straight from an SFTP server, so a long video starts
 * in seconds instead of downloading first, and nothing fills the TV's storage.
 *
 * Every [open] gets its own SFTP channel on the already-authenticated session.
 * Media3 reopens the source at a new offset to seek, and may open the next
 * one before closing the last; separate channels keep those reads from
 * interfering with each other or with folder listings in the browser.
 */
@UnstableApi
class SftpDataSource(
    private val openChannel: () -> ChannelSftp,
    private val remotePath: String,
    private val uri: Uri,
) : BaseDataSource(/* isNetwork = */ true) {

    private var channel: ChannelSftp? = null
    private var input: InputStream? = null
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        try {
            val active = openChannel()
            channel = active
            val size = active.stat(remotePath).size
            if (dataSpec.position > size) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            // JSch starts the stream at the requested offset on the server,
            // so a seek does not read the skipped part of the file.
            input = active.get(remotePath, null, dataSpec.position)
            val available = size - dataSpec.position
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                minOf(dataSpec.length, available)
            } else {
                available
            }
        } catch (error: DataSourceException) {
            closeQuietly()
            throw error
        } catch (error: Exception) {
            closeQuietly()
            throw DataSourceException(error, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }
        val stream = input ?: throw DataSourceException(PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
        val read = try {
            stream.read(buffer, offset, toRead)
        } catch (error: IOException) {
            throw DataSourceException(error, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        }
        if (read == -1) return C.RESULT_END_OF_INPUT
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = if (opened) uri else null

    override fun close() {
        val wasOpened = opened
        opened = false
        closeQuietly()
        if (wasOpened) transferEnded()
    }

    private fun closeQuietly() {
        runCatching { input?.close() }
        runCatching { channel?.disconnect() }
        input = null
        channel = null
    }

    class Factory(
        private val openChannel: () -> ChannelSftp,
        private val remotePath: String,
        private val uri: Uri,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = SftpDataSource(openChannel, remotePath, uri)
    }
}
