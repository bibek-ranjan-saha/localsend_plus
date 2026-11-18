package com.crazylabs.localsendplus.ui.files

import android.content.Context
import android.media.MediaScannerConnection
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.data.sftp.RemoteEntry
import com.crazylabs.localsendplus.data.sftp.SftpClient
import com.crazylabs.localsendplus.data.sftp.SftpProfile
import com.crazylabs.localsendplus.data.sftp.SftpProfileStore
import com.crazylabs.localsendplus.data.sftp.parentRemote
import com.crazylabs.localsendplus.ui.components.POPUP_EXIT_DURATION_MS
import com.crazylabs.localsendplus.ui.components.PopupMotion
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.components.consumeTaps
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.SftpException
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class SftpProgress(
    val label: String,
    val transferred: Long,
    val total: Long,
)

/**
 * Remote file access over SFTP.
 *
 * Two modes share one browser:
 *  - download mode: browse the server and pull a file into the receive folder;
 *  - upload mode: browse for a destination folder and push the files selected
 *    in the local file manager.
 *
 * Credentials are entered once and stored with a Keystore-backed password; the
 * host key is trusted on first use and pinned afterwards.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SftpScreen(
    uploadFiles: List<File> = emptyList(),
    onClose: () -> Unit,
    onDownloaded: (File) -> Unit = {},
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val simpleUi = AppTheme.simpleUi
    val scope = rememberCoroutineScope()
    val client = remember { SftpClient(context) }
    val uploadMode = uploadFiles.isNotEmpty()

    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("22") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var remotePath by remember { mutableStateOf("") }

    var connected by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var sessionRoot by remember { mutableStateOf("/") }
    var currentPath by remember { mutableStateOf("/") }
    var entries by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val progressFlow = remember { MutableStateFlow<SftpProgress?>(null) }
    val progress by progressFlow.collectAsState()

    // The remote file open in the player, and the row to return focus to.
    var viewing by remember { mutableStateOf<RemoteEntry?>(null) }
    var lastOpened by remember { mutableStateOf<String?>(null) }
    val returnFocus = remember { FocusRequester() }

    var popupVisible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val scrimAlpha by animateFloatAsState(if (popupVisible) 0.8f else 0f, label = "sftpScrim")

    val hostFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val connectFocus = remember { FocusRequester() }
    val uploadFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }

    DisposableEffect(client) {
        onDispose { client.close() }
    }

    fun connect() {
        if (busy) return
        val portValue = port.toIntOrNull()
        if (host.isBlank() || username.isBlank() || portValue == null || portValue !in 1..65535) {
            error = context.getString(R.string.sftp_error_fields)
            return
        }
        error = null
        notice = null
        busy = true
        scope.launch {
            try {
                val profile = SftpProfile(
                    host = host.trim(),
                    port = portValue,
                    username = username.trim(),
                    remotePath = remotePath.trim(),
                )
                val start = withContext(Dispatchers.IO) { client.connect(profile, password) }
                // Remember the endpoint as soon as authentication succeeds. If
                // the initial folder is unreadable or the user closes the popup
                // while it loads, the connection details are already saved for
                // the next visit.
                withContext(Dispatchers.IO) { SftpProfileStore.save(context, profile, password) }
                val listing = withContext(Dispatchers.IO) { client.list(start) }
                sessionRoot = start
                currentPath = start
                entries = listing
                connected = true
            } catch (failure: Throwable) {
                FirebaseDiagnostics.recordException(failure)
                error = describeSftpError(context, failure)
                delay(80)
                if (!closing) runCatching { connectFocus.requestFocus() }
            } finally {
                busy = false
            }
        }
    }

    fun load(path: String) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                entries = client.list(path)
                currentPath = path
            } catch (failure: Throwable) {
                FirebaseDiagnostics.recordException(failure)
                error = describeSftpError(context, failure)
            } finally {
                busy = false
            }
        }
    }

    fun download(entry: RemoteEntry) {
        if (busy) return
        busy = true
        error = null
        notice = null
        val total = entry.size
        progressFlow.value = SftpProgress(entry.name, 0L, total)
        scope.launch {
            val (target, partial) = withContext(Dispatchers.IO) {
                val directory = LocalSendCore.settings.saveDirectory.apply { mkdirs() }
                val destination = uniqueDestination(directory, entry.name)
                destination to File(destination.parentFile, destination.name + ".part")
            }
            try {
                client.download(entry.path, partial) { done ->
                    progressFlow.value = SftpProgress(entry.name, done, total)
                }
                withContext(Dispatchers.IO) {
                    if (!partial.renameTo(target)) {
                        partial.copyTo(target, overwrite = true)
                        partial.delete()
                    }
                }
                MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
                onDownloaded(target)
                notice = context.getString(R.string.sftp_saved, target.name)
            } catch (failure: Throwable) {
                withContext(Dispatchers.IO) { runCatching { partial.delete() } }
                FirebaseDiagnostics.recordException(failure)
                error = describeSftpError(context, failure)
            } finally {
                progressFlow.value = null
                busy = false
            }
        }
    }

    fun uploadHere() {
        if (busy || uploadFiles.isEmpty()) return
        busy = true
        error = null
        notice = null
        scope.launch {
            var completed = 0
            try {
                uploadFiles.forEach { file ->
                    val total = withContext(Dispatchers.IO) { file.length() }
                    progressFlow.value = SftpProgress(file.name, 0L, total)
                    client.upload(file, currentPath) { done ->
                        progressFlow.value = SftpProgress(file.name, done, total)
                    }
                    completed++
                }
                notice = context.getString(R.string.sftp_uploaded, completed)
            } catch (failure: Throwable) {
                FirebaseDiagnostics.recordException(failure)
                val partial = context.getString(R.string.sftp_upload_partial, completed, uploadFiles.size)
                error = "$partial ${describeSftpError(context, failure)}"
            } finally {
                progressFlow.value = null
                busy = false
            }
        }
    }

    /** Fade/scale the popup out, then let the file manager drop it. */
    fun dismiss() {
        if (closing) return
        closing = true
        popupVisible = false
        scope.launch {
            delay(if (simpleUi) 0L else POPUP_EXIT_DURATION_MS.toLong())
            onClose()
        }
    }

    fun closePopup() {
        if (busy) client.close()
        dismiss()
    }

    fun leaveScreen() {
        if (busy) {
            // Closing the session aborts an in-flight transfer and lets the
            // popup leave instead of trapping the user behind a dead server.
            client.close()
            dismiss()
            return
        }
        if (!connected) {
            dismiss()
            return
        }
        val parent = parentRemote(currentPath)
        if (parent != null && currentPath != sessionRoot) load(parent) else dismiss()
    }

    fun openViewer(entry: RemoteEntry) {
        lastOpened = entry.path
        viewing = entry
    }

    fun closeViewer() {
        viewing = null
        scope.launch {
            delay(80)
            runCatching { returnFocus.requestFocus() }
        }
    }

    BackHandler(enabled = !closing && viewing == null) { leaveScreen() }

    LaunchedEffect(Unit) {
        // Reading the profile and decrypting the password hits SharedPreferences
        // and the Android Keystore. Do it before showing the popup, off-main,
        // so the animation never stutters and the fields never flash blank.
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                SftpProfileStore.load(context) to SftpProfileStore.password(context).orEmpty()
            }.getOrElse { null to "" }
        }
        val profile = loaded.first
        val savedPassword = loaded.second
        host = profile?.host.orEmpty()
        port = (profile?.port ?: 22).toString()
        username = profile?.username.orEmpty()
        remotePath = profile?.remotePath.orEmpty()
        password = savedPassword
        popupVisible = true
        if (profile != null && savedPassword.isNotBlank()) {
            connect()
        } else {
            delay(160)
            runCatching {
                when {
                    profile == null -> hostFocus.requestFocus()
                    savedPassword.isBlank() -> passwordFocus.requestFocus()
                    else -> connectFocus.requestFocus()
                }
            }
        }
    }

    LaunchedEffect(connected, uploadMode, currentPath) {
        if (connected && !closing) {
            delay(100)
            runCatching {
                if (uploadMode) uploadFocus.requestFocus() else backFocus.requestFocus()
            }
        }
    }

    Box(
        // Block taps from reaching the file manager behind. No tap-outside
        // dismiss here: a stray tap must not drop a session or a typed login.
        modifier = Modifier.fillMaxSize().consumeTaps().background(Color.Black.copy(alpha = scrimAlpha)),
        contentAlignment = Alignment.Center,
    ) {
        PopupMotion(visible = popupVisible) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.9f),
                shape = RoundedCornerShape(22.dp),
                colors = SurfaceDefaults.colors(containerColor = colors.card),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TvButton(
                            label = "\u2039 " + stringResource(R.string.go_back),
                            compact = true,
                            filledFocus = true,
                            modifier = Modifier.focusRequester(backFocus),
                            onClick = ::leaveScreen,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    if (uploadMode) R.string.sftp_upload_title else R.string.sftp_title,
                                ),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (connected) {
                                Text(
                                    text = currentPath,
                                    fontSize = 12.sp,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (connected) {
                            TvButton(
                                label = stringResource(R.string.sftp_change_server),
                                compact = true,
                                onClick = {
                                    if (!busy) {
                                        scope.launch {
                                            client.disconnect()
                                            connected = false
                                            entries = emptyList()
                                            notice = null
                                            error = null
                                        }
                                    }
                                },
                            )
                        }
                        TvButton(
                            label = stringResource(R.string.close),
                            compact = true,
                            onClick = ::closePopup,
                        )
                    }

                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider.copy(alpha = 0.65f)))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                    ) {
                        if (!connected) {
                            ConnectForm(
                                host = host,
                                onHostChange = { host = it },
                                port = port,
                                onPortChange = { port = it.filter(Char::isDigit).take(5) },
                                username = username,
                                onUsernameChange = { username = it },
                                password = password,
                                onPasswordChange = { password = it },
                                remotePath = remotePath,
                                onRemotePathChange = { remotePath = it },
                                busy = busy,
                                error = error,
                                hostFocus = hostFocus,
                                passwordFocus = passwordFocus,
                                connectFocus = connectFocus,
                                onConnect = ::connect,
                            )
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (uploadMode) R.string.sftp_choose_folder else R.string.sftp_browse_title,
                                        ),
                                        modifier = Modifier.weight(1f),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                    )
                                    if (uploadMode) {
                                        TvButton(
                                            label = stringResource(R.string.sftp_upload_count, uploadFiles.size),
                                            modifier = Modifier.focusRequester(uploadFocus),
                                            primary = true,
                                            focusable = !busy,
                                            onClick = ::uploadHere,
                                        )
                                    }
                                }

                                notice?.let {
                                    Text(
                                        text = it,
                                        color = colors.success,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                                error?.let {
                                    Text(
                                        text = it,
                                        color = colors.error,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }

                                Surface(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = SurfaceDefaults.colors(
                                        containerColor = colors.surface.copy(alpha = 0.55f),
                                    ),
                                ) {
                                    Box(Modifier.fillMaxSize()) {
                                        if (entries.isEmpty() && currentPath == sessionRoot && !busy) {
                                            Text(
                                                text = stringResource(R.string.sftp_empty),
                                                color = colors.textSecondary,
                                                fontSize = 14.sp,
                                                modifier = Modifier.align(Alignment.Center),
                                            )
                                        } else {
                                            LazyColumn(
                                                modifier = Modifier.fillMaxSize(),
                                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                                    horizontal = 20.dp,
                                                    vertical = 12.dp,
                                                ),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                if (currentPath != sessionRoot) {
                                                    item(key = "..") {
                                                        RemoteRow(
                                                            badge = "↑",
                                                            title = stringResource(R.string.sftp_parent_folder),
                                                            subtitle = "",
                                                            directory = true,
                                                            onClick = {
                                                                parentRemote(currentPath)?.let(::load)
                                                            },
                                                        )
                                                    }
                                                }
                                                items(entries, key = { it.path }) { entry ->
                                                    val playable = !entry.isDirectory && !uploadMode &&
                                                        mediaKindOrNull(entry.name) != null
                                                    RemoteRow(
                                                        modifier = if (entry.path == lastOpened) {
                                                            Modifier.focusRequester(returnFocus)
                                                        } else {
                                                            Modifier
                                                        },
                                                        actionLabel = if (playable) stringResource(R.string.sftp_download) else null,
                                                        onAction = { download(entry) },
                                                        badge = if (entry.isDirectory) "DIR" else entry.name
                                                            .substringAfterLast('.', "")
                                                            .uppercase()
                                                            .take(4)
                                                            .ifBlank { "FILE" },
                                                        title = entry.name,
                                                        subtitle = buildString {
                                                            if (!entry.isDirectory) append(formatBytes(entry.size))
                                                            val date = formatRemoteDate(entry.modifiedSeconds)
                                                            if (date.isNotBlank()) {
                                                                if (isNotEmpty()) append("  ·  ")
                                                                append(date)
                                                            }
                                                        },
                                                        directory = entry.isDirectory,
                                                        onClick = {
                                                            when {
                                                                entry.isDirectory -> load(entry.path)
                                                                uploadMode -> notice = context.getString(R.string.sftp_pick_folder_hint)
                                                                playable -> openViewer(entry)
                                                                else -> download(entry)
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                        if (busy && progress == null) {
                                            Text(
                                                text = stringResource(R.string.sftp_loading),
                                                color = colors.textMuted,
                                                fontSize = 13.sp,
                                                modifier = Modifier.align(Alignment.Center).background(
                                                    colors.card.copy(alpha = 0.9f),
                                                    RoundedCornerShape(8.dp),
                                                ).padding(horizontal = 14.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }

                                progress?.let { active ->
                                    Spacer(Modifier.height(10.dp))
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = SurfaceDefaults.colors(containerColor = colors.card),
                                    ) {
                                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = active.label,
                                                    modifier = Modifier.weight(1f),
                                                    color = colors.textPrimary,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = if (active.total > 0) {
                                                        "${formatBytes(active.transferred)} / ${formatBytes(active.total)}"
                                                    } else {
                                                        formatBytes(active.transferred)
                                                    },
                                                    color = colors.textSecondary,
                                                    fontSize = 12.sp,
                                                )
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            TvProgressBar(
                                                progress = if (active.total > 0) {
                                                    (active.transferred.toFloat() / active.total).coerceIn(0f, 1f)
                                                } else {
                                                    0f
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Full-screen player above the browser. Previous and next step
        // through the playable files of the same kind in this folder.
        viewing?.let { open ->
            val kind = mediaKindOrNull(open.name)
            val siblings = entries.filter { !it.isDirectory && mediaKindOrNull(it.name) == kind }
            val index = siblings.indexOfFirst { it.path == open.path }
            val status = progress?.takeIf { it.label == open.name }?.let { active ->
                val percent = if (active.total > 0) (active.transferred * 100 / active.total).toInt() else 0
                context.getString(R.string.sftp_downloading, percent)
            } ?: notice ?: error
            SftpMediaViewer(
                entry = open,
                client = client,
                status = status,
                onClose = ::closeViewer,
                onDownload = { download(open) },
                onPrevious = siblings.getOrNull(index - 1)?.let { previous -> { openViewer(previous) } },
                onNext = siblings.getOrNull(index + 1)?.let { next -> { openViewer(next) } },
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ConnectForm(
    host: String,
    onHostChange: (String) -> Unit,
    port: String,
    onPortChange: (String) -> Unit,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    remotePath: String,
    onRemotePathChange: (String) -> Unit,
    busy: Boolean,
    error: String?,
    hostFocus: FocusRequester,
    passwordFocus: FocusRequester,
    connectFocus: FocusRequester,
    onConnect: () -> Unit,
) {
    val colors = AppTheme.colors
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.sftp_connect_title),
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
            )
            Text(
                text = stringResource(R.string.sftp_connect_subtitle),
                fontSize = 13.sp,
                color = colors.textMuted,
            )

            SftpField(
                label = stringResource(R.string.sftp_host),
                value = host,
                onValueChange = onHostChange,
                placeholder = "192.168.1.10",
                focusRequester = hostFocus,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SftpField(
                    label = stringResource(R.string.sftp_port),
                    value = port,
                    onValueChange = onPortChange,
                    placeholder = "22",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.width(130.dp),
                )
                SftpField(
                    label = stringResource(R.string.sftp_username),
                    value = username,
                    onValueChange = onUsernameChange,
                    placeholder = "user",
                    modifier = Modifier.weight(1f),
                )
            }
            SftpField(
                label = stringResource(R.string.sftp_password),
                value = password,
                onValueChange = onPasswordChange,
                password = true,
                placeholder = "••••••••",
                focusRequester = passwordFocus,
            )
            SftpField(
                label = stringResource(R.string.sftp_remote_path),
                value = remotePath,
                onValueChange = onRemotePathChange,
                placeholder = "/home/user",
            )

            Text(
                text = stringResource(R.string.sftp_secure_hint),
                fontSize = 11.sp,
                color = colors.textMuted,
            )

            error?.let {
                Text(text = it, color = colors.error, fontSize = 13.sp)
            }

            TvButton(
                label = stringResource(if (busy) R.string.sftp_connecting else R.string.sftp_connect),
                modifier = Modifier.fillMaxWidth().focusRequester(connectFocus),
                primary = true,
                focusable = !busy,
                onClick = onConnect,
            )
        }
    }
}

@Composable
private fun SftpField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    focusRequester: FocusRequester? = null,
) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Column(modifier) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = colors.textMuted,
            modifier = Modifier.padding(bottom = 5.dp),
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = colors.textPrimary, fontSize = 16.sp),
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = if (password) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password) KeyboardType.Password else keyboardType,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
                )
                .background(colors.surface, shape)
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) colors.accent else colors.textMuted.copy(alpha = 0.35f),
                    shape = shape,
                )
                .onFocusChanged { focused = it.isFocused }
                .padding(horizontal = 14.dp, vertical = 11.dp),
            decorationBox = { inner ->
                if (value.isBlank() && placeholder.isNotBlank()) {
                    Text(placeholder, color = colors.textMuted.copy(alpha = 0.7f), fontSize = 15.sp)
                }
                inner()
            },
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RemoteRow(
    badge: String,
    title: String,
    subtitle: String,
    directory: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
    TvCard(onClick = onClick, modifier = modifier.weight(1f)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(38.dp)
                    .background(
                        color = if (directory) colors.accent.copy(alpha = 0.16f) else colors.surface,
                        shape = RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badge,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (directory) colors.accent else colors.textSecondary,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = if (directory) "›" else "",
                color = colors.textMuted,
                fontSize = 18.sp,
            )
        }
    }
    if (actionLabel != null) {
        TvButton(label = actionLabel, compact = true, onClick = onAction)
    }
    }
}

private fun uniqueDestination(directory: File, name: String): File {
    directory.mkdirs()
    var candidate = File(directory, name)
    if (!candidate.exists()) return candidate
    val base = name.substringBeforeLast('.', name)
    val extension = name.substringAfterLast('.', "")
    var index = 1
    while (candidate.exists()) {
        val next = if (extension.isBlank()) "$base ($index)" else "$base ($index).$extension"
        candidate = File(directory, next)
        index++
    }
    return candidate
}

private fun formatRemoteDate(seconds: Long): String {
    if (seconds <= 0L) return ""
    return runCatching {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(seconds * 1_000L))
    }.getOrDefault("")
}

private fun describeSftpError(context: Context, error: Throwable): String {
    val message = error.message.orEmpty()
    return when {
        error is JSchException && message.contains("Auth", ignoreCase = true) ->
            context.getString(R.string.sftp_error_auth)
        error is JSchException && (
            message.contains("timeout", ignoreCase = true) ||
                message.contains("timed out", ignoreCase = true)
            ) -> context.getString(R.string.sftp_error_timeout)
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
