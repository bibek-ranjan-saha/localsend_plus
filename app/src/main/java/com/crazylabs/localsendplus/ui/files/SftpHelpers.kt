package com.crazylabs.localsendplus.ui.files

import android.content.Context
import com.crazylabs.localsendplus.R
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.SftpException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class SftpProgress(
    val label: String,
    val transferred: Long,
    val total: Long,
)

internal fun formatRemoteDate(seconds: Long): String {
    if (seconds <= 0L) return ""
    return runCatching {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(seconds * 1_000L))
    }.getOrDefault("")
}

internal fun describeSftpError(context: Context, error: Throwable): String {
    val message = error.message.orEmpty()
    return when {
        error is JSchException && message.contains("Auth", ignoreCase = true) ->
            context.getString(R.string.sftp_error_auth)
        error is JSchException && (message.contains("timeout", ignoreCase = true) || message.contains("timed out", ignoreCase = true)) ->
            context.getString(R.string.sftp_error_timeout)
        error is JSchException && message.contains("UnknownHost", ignoreCase = true) ->
            context.getString(R.string.sftp_error_host)
        error is JSchException && message.contains("HostKey", ignoreCase = true) ->
            context.getString(R.string.sftp_error_host_key)
        error is SftpException && error.id == ChannelSftp.SSH_FX_NO_SUCH_FILE ->
            context.getString(R.string.sftp_error_no_file)
        error is SftpException && error.id == ChannelSftp.SSH_FX_PERMISSION_DENIED ->
            context.getString(R.string.sftp_error_permission)
        message.isNotBlank() -> message
        else -> context.getString(R.string.error_unknown)
    }
}
