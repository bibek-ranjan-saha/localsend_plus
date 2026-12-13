package com.crazylabs.localsendplus.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.ModalOverlayDialog
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme

internal fun openPlayListing(context: Context) {
    val uri = Uri.parse("market://details?id=${context.packageName}")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}"))) }
        }
}

/**
 * A titled block of controls. The block itself is not focusable — only the
 * controls inside it are — so the remote never gets stuck on a decorative card.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun SettingsGroup(
    label: String,
    description: String,
    content: @Composable () -> Unit,
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 2.dp),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column {
                Text(
                    text = label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Text(
                    text = description,
                    fontSize = 13.sp,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            content()
        }
    }
}

/** A read-only line. Not focusable on purpose — there is nothing to activate. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun InfoRow(label: String, value: String?, description: String) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 2.dp),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(text = label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            if (value != null) {
                Text(
                    text = value,
                    fontSize = 15.sp,
                    color = colors.accent,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                text = description,
                fontSize = 13.sp,
                color = colors.textMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * Device-name editor.
 *
 * A plain text field inside the standard dialog shell: typing on a TV goes
 * through the system on-screen keyboard, so the field grabs focus on open and
 * the Done key saves. Blank input falls back to the device model rather than
 * saving an empty name that would confuse other devices.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun EditNameOverlay(
    initial: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    var text by remember { mutableStateOf(TextFieldValue(initial)) }

    // Focus starts on the primary action (Done), not on Cancel — pressing OK
    // straight away does the thing the user came here for. One D-pad press up
    // reaches the field to type; OK there opens the keyboard.
    val saveFocus = remember { FocusRequester() }

    ModalOverlayDialog(onDismiss = onDismiss, initialFocus = saveFocus) { closeThen ->
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(0.95f),
            shape = RoundedCornerShape(18.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.card),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = stringResource(R.string.device_name_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_device_name_hint),
                    fontSize = 13.sp,
                    color = colors.textMuted,
                )
                Spacer(Modifier.height(16.dp))

                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { closeThen { onSave(text.text) } },
                    ),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surface, RoundedCornerShape(12.dp))
                                .border(2.dp, colors.accent, RoundedCornerShape(12.dp))
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                        ) {
                            innerTextField()
                        }
                    },
                )

                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TvButton(
                        label = stringResource(R.string.cancel),
                        onClick = { closeThen(onDismiss) },
                    )
                    TvButton(
                        label = stringResource(R.string.settings_save),
                        modifier = Modifier.focusRequester(saveFocus),
                        primary = true,
                        onClick = { closeThen { onSave(text.text) } },
                    )
                }
            }
        }
    }
}
