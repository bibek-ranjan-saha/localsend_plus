@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.ModalOverlayDialog
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun CompactPermissionStrip(description: String, actionLabel: String, onAction: () -> Unit) {
    val colors = AppTheme.colors
    TvCard(
        onClick = onAction,
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = "$description. $actionLabel"
            role = Role.Button
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = description, fontSize = 13.sp, color = colors.textSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(
                modifier = Modifier
                    .background(colors.accent, RoundedCornerShape(7.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(text = actionLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onAccent, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun PermissionBanner(description: String, actionLabel: String, onAction: () -> Unit, actionModifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = SurfaceDefaults.colors(containerColor = colors.accent.copy(alpha = 0.14f))) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.perm_title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Text(text = description, fontSize = 13.sp, color = colors.textSecondary, modifier = Modifier.padding(top = 3.dp))
            }
            TvButton(label = actionLabel, modifier = actionModifier, primary = true, onClick = onAction)
        }
    }
}

@Composable
fun DialogOverlay(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String? = null,
    onDismiss: (() -> Unit)? = null,
    confirmColor: Color = Color.Unspecified,
    focusDismiss: Boolean? = null,
) {
    val colors = AppTheme.colors
    val confirmBg = if (confirmColor == Color.Unspecified) colors.accent else confirmColor
    val shouldFocusDismiss = focusDismiss ?: (dismissLabel != null && onDismiss != null && confirmColor == colors.error)
    val initialFocus = remember { FocusRequester() }

    ModalOverlayDialog(
        onDismiss = onDismiss ?: onConfirm,
        initialFocus = initialFocus,
        dismissOnScrimTap = onDismiss != null,
    ) { closeThen ->
        Surface(modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(0.95f), shape = RoundedCornerShape(16.dp), colors = SurfaceDefaults.colors(containerColor = colors.card)) {
            Column(modifier = Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(text = title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.semantics { heading() })
                Text(text = message, fontSize = 15.sp, color = colors.textMuted)
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dismissLabel != null && onDismiss != null) {
                        TvButton(
                            label = dismissLabel,
                            modifier = if (shouldFocusDismiss) Modifier.focusRequester(initialFocus) else Modifier,
                            onClick = { closeThen(onDismiss) },
                        )
                    }
                    TvButton(
                        label = confirmLabel,
                        modifier = if (!shouldFocusDismiss) Modifier.focusRequester(initialFocus) else Modifier,
                        containerColor = confirmBg,
                        onClick = { closeThen(onConfirm) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun DeleteChoiceOverlay(
    files: List<File>,
    onMoveToBin: () -> Unit,
    onDeleteForever: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    val cancelFocus = remember { FocusRequester() }
    val totalBytes by produceState(initialValue = 0L, files) {
        value = withContext(Dispatchers.IO) { files.sumOf { if (it.isDirectory) 0L else it.length() } }
    }
    val title = if (files.size == 1) stringResource(R.string.delete_confirm_title) else stringResource(R.string.delete_count, files.size)
    val subtitle = stringResource(R.string.delete_choice_desc, formatBytes(totalBytes))

    ModalOverlayDialog(onDismiss = onDismiss, initialFocus = cancelFocus) { closeThen ->
        Surface(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(0.95f), shape = RoundedCornerShape(16.dp), colors = SurfaceDefaults.colors(containerColor = colors.card)) {
            Column(modifier = Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(text = title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.semantics { heading() })
                if (files.size == 1) Text(text = files.first().name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = subtitle, fontSize = 14.sp, color = colors.textMuted)
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvButton(label = stringResource(R.string.cancel), modifier = Modifier.focusRequester(cancelFocus), onClick = { closeThen(onDismiss) })
                    TvButton(label = stringResource(R.string.delete_move_to_bin), containerColor = colors.surface, contentColor = colors.textPrimary, onClick = { closeThen(onMoveToBin) })
                    TvButton(label = stringResource(R.string.delete_permanently), containerColor = colors.error, contentColor = Color.White, onClick = { closeThen(onDeleteForever) })
                }
            }
        }
    }
}

@Composable
internal fun BasicSearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val controlsFocusable = LocalControlsFocusable.current
    val hint = stringResource(R.string.file_search_hint)
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = colors.textPrimary, fontSize = 16.sp),
        cursorBrush = SolidColor(colors.accent),
        modifier = modifier
            .semantics { contentDescription = hint }
            .background(colors.surface, RoundedCornerShape(10.dp))
            .border(width = if (focused) 2.dp else 1.dp, color = if (focused) colors.accent else colors.textMuted.copy(alpha = 0.35f), shape = RoundedCornerShape(10.dp))
            .focusProperties { canFocus = controlsFocusable }
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        decorationBox = { inner ->
            if (value.isBlank()) Text(hint, color = colors.textMuted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            inner()
        },
    )
}
