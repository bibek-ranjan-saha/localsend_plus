@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import android.media.MediaScannerConnection
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.network.sanitiseFileName
import com.crazylabs.localsendplus.data.network.uniqueDestination
import com.crazylabs.localsendplus.data.sftp.RemoteEntry
import com.crazylabs.localsendplus.data.sftp.SftpClient
import com.crazylabs.localsendplus.data.sftp.SftpProfile
import com.crazylabs.localsendplus.data.sftp.SftpProfileStore
import com.crazylabs.localsendplus.data.sftp.parentRemote
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.popupDuration
import com.crazylabs.localsendplus.ui.components.PopupMotion
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import com.crazylabs.localsendplus.ui.components.consumeTaps
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var viewing by remember { mutableStateOf<RemoteEntry?>(null) }
    var lastOpened by remember { mutableStateOf<String?>(null) }
    val returnFocus = remember { FocusRequester() }
    var popupVisible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val scrimAlpha by animateFloatAsState(if (popupVisible) 0.56f else 0f, label = "sftpScrim")

    val hostFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val connectFocus = remember { FocusRequester() }
    val uploadFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }

    DisposableEffect(client) { onDispose { client.close() } }

    fun connect() {
        if (busy) return
        val portValue = port.toIntOrNull()
        if (host.isBlank() || username.isBlank() || portValue == null || portValue !in 1..65535) {
            error = context.getString(R.string.sftp_error_fields); return
        }
        error = null; notice = null; busy = true
        scope.launch {
            try {
                val profile = SftpProfile(host.trim(), portValue, username.trim(), remotePath.trim())
                val start = withContext(Dispatchers.IO) { client.connect(profile, password) }
                withContext(Dispatchers.IO) { SftpProfileStore.save(context, profile, password) }
                val listing = withContext(Dispatchers.IO) { client.list(start) }
                sessionRoot = start; currentPath = start; entries = listing; connected = true
            } catch (failure: Throwable) {
                FirebaseDiagnostics.recordException(failure)
                error = describeSftpError(context, failure)
                delay(80)
                if (!closing) runCatching { connectFocus.requestFocus() }
            } finally { busy = false }
        }
    }

    fun load(path: String) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try { entries = client.list(path); currentPath = path }
            catch (failure: Throwable) { FirebaseDiagnostics.recordException(failure); error = describeSftpError(context, failure) }
            finally { busy = false }
        }
    }

    fun download(entry: RemoteEntry) {
        if (busy) return
        busy = true; error = null; notice = null
        val total = entry.size
        progressFlow.value = SftpProgress(entry.name, 0L, total)
        scope.launch {
            try {
                val target = withContext(Dispatchers.IO) {
                    val name = sanitiseFileName(entry.name)
                    val mimeType = MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                        ?: "application/octet-stream"
                    val settings = LocalSendCore.settings
                    val shared = settings.createSharedDownload(name, mimeType)
                    val onProgress: (Long) -> Unit = { done -> progressFlow.value = SftpProgress(entry.name, done, total) }
                    if (shared != null) {
                        var committed = false
                        try {
                            shared.openOutputStream().buffered().use { client.download(entry.path, it, onProgress) }
                            ensureActive()
                            shared.commit().also { committed = true }
                        } finally {
                            if (!committed) shared.discard()
                        }
                    } else {
                        val directory = settings.prepareSaveDirectory()
                        val partial = File.createTempFile(".sftp-", ".part", directory)
                        try {
                            partial.outputStream().buffered().use { client.download(entry.path, it, onProgress) }
                            ensureActive()
                            val destination = uniqueDestination(directory, name)
                            check(partial.renameTo(destination)) { "Could not finalize the downloaded file" }
                            MediaScannerConnection.scanFile(context, arrayOf(destination.absolutePath), null, null)
                            destination
                        } finally {
                            partial.delete()
                        }
                    }
                }
                onDownloaded(target)
                notice = context.getString(R.string.sftp_saved, target.name)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                FirebaseDiagnostics.recordException(failure)
                error = describeSftpError(context, failure)
            } finally { progressFlow.value = null; busy = false }
        }
    }

    fun uploadHere() {
        if (busy || uploadFiles.isEmpty()) return
        busy = true; error = null; notice = null
        scope.launch {
            var completed = 0
            try {
                uploadFiles.forEach { file ->
                    val total = withContext(Dispatchers.IO) { file.length() }
                    progressFlow.value = SftpProgress(file.name, 0L, total)
                    client.upload(file, currentPath) { done -> progressFlow.value = SftpProgress(file.name, done, total) }
                    completed++
                }
                notice = context.getString(R.string.sftp_uploaded, completed)
            } catch (failure: Throwable) {
                FirebaseDiagnostics.recordException(failure)
                error = "${context.getString(R.string.sftp_upload_partial, completed, uploadFiles.size)} ${describeSftpError(context, failure)}"
            } finally { progressFlow.value = null; busy = false }
        }
    }

    fun dismiss() {
        if (closing) return
        closing = true; popupVisible = false
        scope.launch { delay(popupDuration(simpleUi).toLong()); onClose() }
    }

    fun leaveScreen() {
        if (busy) { client.close(); dismiss(); return }
        if (!connected) { dismiss(); return }
        val parent = parentRemote(currentPath)
        if (parent != null && currentPath != sessionRoot) load(parent) else dismiss()
    }

    BackHandler(enabled = !closing && viewing == null) { leaveScreen() }

    LaunchedEffect(Unit) {
        val (profile, savedPassword) = withContext(Dispatchers.IO) {
            runCatching { SftpProfileStore.load(context) to SftpProfileStore.password(context).orEmpty() }.getOrElse { null to "" }
        }
        host = profile?.host.orEmpty(); port = (profile?.port ?: 22).toString()
        username = profile?.username.orEmpty(); remotePath = profile?.remotePath.orEmpty(); password = savedPassword
        popupVisible = true
        if (profile != null && savedPassword.isNotBlank()) connect()
        else {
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
            runCatching { if (uploadMode) uploadFocus.requestFocus() else backFocus.requestFocus() }
        }
    }

    Box(modifier = Modifier.fillMaxSize().focusGroup().consumeTaps().background(Color.Black.copy(alpha = scrimAlpha)), contentAlignment = Alignment.Center) {
        val controlsAllowed = LocalControlsFocusable.current && viewing == null
        CompositionLocalProvider(LocalControlsFocusable provides controlsAllowed) {
            PopupMotion(visible = popupVisible, modifier = Modifier.blockFocusWhen(!controlsAllowed)) {
                Surface(modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.9f), shape = RoundedCornerShape(22.dp), colors = SurfaceDefaults.colors(containerColor = colors.card)) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                val compactHeader = maxWidth < 580.dp
                Column(Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = if (compactHeader) 14.dp else 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val backLabel = stringResource(R.string.go_back)
                        TvButton(label = backLabel, compact = true, icon = AppIconKind.BACK, iconOnly = compactHeader, modifier = Modifier.focusRequester(backFocus), onClick = ::leaveScreen)
                        Column(Modifier.weight(1f)) {
                            Text(text = stringResource(if (uploadMode) R.string.sftp_upload_title else R.string.sftp_title), fontSize = if (compactHeader) 18.sp else 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (connected) Text(text = currentPath, fontSize = 12.sp, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (connected) {
                            TvButton(
                                label = stringResource(R.string.sftp_change_server), compact = true,
                                icon = if (compactHeader) AppIconKind.LINK else null, iconOnly = compactHeader,
                                onClick = { if (!busy) scope.launch { client.disconnect(); connected = false; entries = emptyList(); notice = null; error = null } },
                            )
                        }
                        TvButton(label = stringResource(R.string.close), compact = true, icon = if (compactHeader) AppIconKind.CLOSE else null, iconOnly = compactHeader, onClick = { if (busy) client.close(); dismiss() })
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider.copy(alpha = 0.65f)))
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = if (compactHeader) 14.dp else 24.dp, vertical = 14.dp)) {
                        if (!connected) {
                            ConnectForm(host, { host = it }, port, { port = it.filter(Char::isDigit).take(5) }, username, { username = it }, password, { password = it }, remotePath, { remotePath = it }, busy, error, hostFocus, passwordFocus, connectFocus, ::connect)
                        } else {
                            SftpBrowserView(
                                uploadMode, uploadFiles.size, busy, sessionRoot, currentPath, entries, notice, error, progress, lastOpened, returnFocus, uploadFocus,
                                ::uploadHere, ::load, { lastOpened = it.path; viewing = it }, ::download, { notice = context.getString(R.string.sftp_pick_folder_hint) },
                            )
                        }
                    }
                }
                }
            }
        }
        }

        viewing?.let { open ->
            val kind = mediaKindOrNull(open.name)
            val siblings = entries.filter { !it.isDirectory && mediaKindOrNull(it.name) == kind }
            val index = siblings.indexOfFirst { it.path == open.path }
            val status = progress?.takeIf { it.label == open.name }?.let { active ->
                context.getString(R.string.sftp_downloading, if (active.total > 0) (active.transferred * 100 / active.total).toInt() else 0)
            } ?: notice ?: error
            SftpMediaViewer(
                entry = open, client = client, status = status,
                onClose = { viewing = null; scope.launch { delay(80); runCatching { returnFocus.requestFocus() } } },
                onDownload = { download(open) },
                onPrevious = siblings.getOrNull(index - 1)?.let { prev -> { lastOpened = prev.path; viewing = prev } },
                onNext = siblings.getOrNull(index + 1)?.let { nxt -> { lastOpened = nxt.path; viewing = nxt } },
            )
        }
    }
}
