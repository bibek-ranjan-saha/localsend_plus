package com.crazylabs.localsendplus.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.iconForDeviceType
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.theme.AppTheme

@Composable
internal fun CompactHomeNav(
    onNavigateToSend: () -> Unit,
    onNavigateToFiles: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvButton(label = stringResource(R.string.nav_home), compact = true, primary = true, onClick = {})
        TvButton(label = stringResource(R.string.send_title), compact = true, onClick = onNavigateToSend)
        TvButton(label = stringResource(R.string.file_manager_title), compact = true, onClick = onNavigateToFiles)
        TvButton(label = stringResource(R.string.settings_title), compact = true, onClick = onNavigateToSettings)
    }
}

/** Slim nav rail: logo, where you are, where you can go, and the live state. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun NavRail(
    deviceName: String,
    isReceiving: Boolean,
    onNavigateToSend: () -> Unit,
    onNavigateToFiles: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    val colors = AppTheme.colors
    Column(
        modifier = Modifier
            .width(280.dp)
            .fillMaxHeight()
            .background(colors.surface)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_app_logo),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary,
            )
        }

        Spacer(Modifier.height(20.dp))

        RailItem(
            icon = AppIconKind.TV,
            label = stringResource(R.string.nav_home),
            selected = true,
            onClick = {},
        )
        RailItem(
            icon = AppIconKind.SEND,
            label = stringResource(R.string.send_title),
            selected = false,
            onClick = onNavigateToSend,
        )
        RailItem(
            icon = AppIconKind.FOLDER,
            label = stringResource(R.string.file_manager_title),
            selected = false,
            onClick = onNavigateToFiles,
        )
        RailItem(
            icon = AppIconKind.SLIDERS,
            label = stringResource(R.string.settings_title),
            selected = false,
            onClick = onNavigateToSettings,
        )

        Spacer(Modifier.weight(1f))

        // Live state, display-only: the banner owns the control.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(
                        if (isReceiving) colors.success else colors.textMuted,
                        CircleShape,
                    ),
            )
            Text(
                text = deviceName,
                fontSize = 13.sp,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = if (isReceiving) {
                stringResource(R.string.ready_to_receive)
            } else {
                stringResource(R.string.tile_label_inactive)
            },
            fontSize = 12.sp,
            color = colors.textMuted,
        )
    }
}

/** Rail entry. Home is marked selected; the rail never toggles anything. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RailItem(
    icon: AppIconKind,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()

    // Tabs use the exact same focus motion as every other control — same
    // growth, same spring — with the shared ring marking the spot. No shadows:
    // on cheap TV GPUs a coloured glow renders as a grey smear.
    val scale = rememberFocusScale(focused)
    val tint by animateColorAsState(
        targetValue = when {
            selected && focused -> colors.accent.copy(alpha = 0.30f)
            selected -> colors.accent.copy(alpha = 0.20f)
            focused -> colors.accent.copy(alpha = 0.14f)
            else -> Color.Transparent
        },
        animationSpec = if (AppTheme.simpleUi) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "railTint",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected || focused) colors.accent else colors.textSecondary,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "railIcon",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected || focused) colors.textPrimary else colors.textSecondary,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "railLabel",
    )

    TvFocusFrame(
        focused = focused,
        cornerRadius = 12.dp,
        ringColor = colors.accent,
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = {
                clickSound()
                onClick()
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = tint,
                focusedContainerColor = tint,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AppIcon(kind = icon, tint = iconTint, size = 22.dp)
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One device on the rail: glyph, name, address — short so rails stay compact. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun DeviceTile(peer: Peer, onClick: () -> Unit) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = Modifier.width(240.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(
                kind = iconForDeviceType(peer.info.deviceType),
                tint = colors.accent,
                size = 30.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.info.alias,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${peer.info.deviceModel ?: peer.info.deviceType} · ${peer.ip}",
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
