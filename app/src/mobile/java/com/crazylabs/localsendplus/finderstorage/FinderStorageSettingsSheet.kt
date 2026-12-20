package com.crazylabs.localsendplus.finderstorage

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.ui.components.ModalOverlayDialog
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvToggleRow
import com.crazylabs.localsendplus.ui.files.StorageAccess
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File

@Composable
fun FinderStorageSettingsOverlay(
    context: Context,
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val colors = AppTheme.colors
    val finderStorage = LocalSendCore.finderStorage
    val state by finderStorage.state.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var hasFullStorage by remember { mutableStateOf(StorageAccess.hasFullAccess(context)) }
    DisposableEffect(context, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hasFullStorage = StorageAccess.hasFullAccess(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    ModalOverlayDialog(onDismiss = onClose) { closeThen ->
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth(0.92f)
                .background(colors.surface, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Mac Finder Wireless Access", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text("Browse and copy files from this phone in Finder. Keep your Mac and phone on the same local network.",
                fontSize = 13.sp, color = colors.textSecondary)

            TvToggleRow(
                label = "Enable Mac Finder Storage",
                description = when (state) {
                    FinderShareState.Off -> if (enabled) "Waiting to start" else "Off"
                    FinderShareState.Starting -> "Starting the WebDAV share…"
                    FinderShareState.NoLocalNetwork -> "Connect this phone to Wi-Fi or Ethernet"
                    FinderShareState.Failed -> "Could not start the WebDAV share"
                    is FinderShareState.Ready -> "Ready for Finder · Read-only"
                },
                checked = enabled,
                onCheckedChange = onToggleEnabled,
            )

            if (!hasFullStorage) {
                Text("Only the LocalSend folder is shared. Grant All Files Access to share the phone’s readable shared storage.",
                    fontSize = 13.sp, color = colors.textSecondary)
                TvButton(label = "Grant All Files Access", compact = true, onClick = { StorageAccess.openFullAccessSettings(context) })
            }

            when (val share = state) {
                is FinderShareState.Ready -> {
                    Text("On your Mac, open Finder and press ⌘K. Enter this address and choose Registered User.",
                        fontSize = 13.sp, color = colors.textSecondary)
                    SelectionContainer {
                        Text("${share.url}\nUsername: localsend\nPassword: ${share.password}", color = colors.textPrimary, fontSize = 14.sp)
                    }
                    TvButton(label = "Copy server address", compact = true, onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Finder server address", share.url))
                    })
                    Text("If macOS asks you to verify the server, share this phone’s certificate to your Mac and trust it for SSL in Keychain Access.",
                        fontSize = 13.sp, color = colors.textSecondary)
                    TvButton(label = "Share server certificate", compact = true, onClick = { shareCertificate(context, share.certificate) })
                }
                FinderShareState.NoLocalNetwork, FinderShareState.Failed ->
                    TvButton(label = "Retry", compact = true, onClick = { onToggleEnabled(true) })
                else -> Unit
            }

            TvButton(label = "Done", fillWidth = true, onClick = { closeThen(onClose) })
        }
    }
}

private fun shareCertificate(context: Context, certificate: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", certificate)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/pkix-cert")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share Finder server certificate"))
}
