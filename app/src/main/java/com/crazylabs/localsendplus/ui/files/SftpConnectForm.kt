package com.crazylabs.localsendplus.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.isTelevisionDevice
import com.crazylabs.localsendplus.ui.theme.AppTheme

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun ConnectForm(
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
            Text(text = stringResource(R.string.sftp_connect_title), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text(text = stringResource(if (isTelevisionDevice()) R.string.sftp_connect_subtitle else R.string.sftp_connect_subtitle_device), fontSize = 13.sp, color = colors.textMuted)

            SftpField(stringResource(R.string.sftp_host), host, onHostChange, placeholder = "192.168.1.10", focusRequester = hostFocus)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SftpField(stringResource(R.string.sftp_port), port, onPortChange, placeholder = "22", keyboardType = KeyboardType.Number, modifier = Modifier.width(130.dp))
                SftpField(stringResource(R.string.sftp_username), username, onUsernameChange, placeholder = "user", modifier = Modifier.weight(1f))
            }
            SftpField(stringResource(R.string.sftp_password), password, onPasswordChange, password = true, placeholder = "••••••••", focusRequester = passwordFocus)
            SftpField(stringResource(R.string.sftp_remote_path), remotePath, onRemotePathChange, placeholder = "/home/user")
            Text(text = stringResource(R.string.sftp_secure_hint), fontSize = 11.sp, color = colors.textMuted)

            error?.let { Text(text = it, color = colors.error, fontSize = 13.sp) }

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

@OptIn(ExperimentalTvMaterial3Api::class)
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
        Text(text = label, fontSize = 12.sp, color = colors.textMuted, modifier = Modifier.padding(bottom = 5.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = colors.textPrimary, fontSize = 16.sp),
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password) KeyboardType.Password else keyboardType,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .background(colors.surface, shape)
                .border(width = if (focused) 2.dp else 1.dp, color = if (focused) colors.accent else colors.textMuted.copy(alpha = 0.35f), shape = shape)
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
