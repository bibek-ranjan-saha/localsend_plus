package com.crazylabs.localsendplus.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.StaggeredAppear
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.iconForDeviceType
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import java.io.File

// ── Navigation ───────────────────────────────────────────────────────────────

/** A destination in the top bar. The current one is tinted; focus adds a ring. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun NavTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    val scale = rememberFocusScale(focused)
    val clickSound = rememberClickSound()
    val spec = if (AppTheme.simpleUi) snap<Color>() else tween<Color>(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing)
    val bg by animateColorAsState(
        targetValue = when {
            focused -> colors.accent
            selected -> colors.accent.copy(alpha = 0.22f)
            else -> Color.Transparent
        },
        animationSpec = spec,
        label = "navTabBg",
    )
    val fg by animateColorAsState(
        targetValue = when {
            focused -> colors.onAccent
            selected -> colors.textPrimary
            else -> colors.textSecondary
        },
        animationSpec = spec,
        label = "navTabFg",
    )
    TvFocusFrame(
        focused = focused,
        cornerRadius = 22.dp,
        ringColor = colors.focusRing,
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        val activate = {
            clickSound()
            onClick()
        }
        Surface(
            onClick = activate,
            modifier = Modifier
                .touchClickable(onClick = activate)
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
            colors = ClickableSurfaceDefaults.colors(containerColor = bg, focusedContainerColor = bg),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
            )
        }
    }
}

/** Phone-width navigation: three equal destinations along the bottom. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun BottomNavBar(onFiles: () -> Unit, onSettings: () -> Unit) {
    val colors = AppTheme.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BottomNavItem(stringResource(R.string.nav_home), selected = true, onClick = {}, modifier = Modifier.weight(1f))
            BottomNavItem(stringResource(R.string.nav_files), selected = false, onClick = onFiles, modifier = Modifier.weight(1f))
            BottomNavItem(stringResource(R.string.nav_settings), selected = false, onClick = onSettings, modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BottomNavItem(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val clickSound = rememberClickSound()
    val activate = {
        clickSound()
        onClick()
    }
    Surface(
        onClick = activate,
        modifier = modifier
            .height(52.dp)
            .touchClickable(onClick = activate),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) colors.accent.copy(alpha = 0.18f) else Color.Transparent,
            focusedContainerColor = colors.accent,
            pressedContainerColor = colors.accent.copy(alpha = 0.3f),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) colors.textPrimary else colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

// ── Nearby devices ───────────────────────────────────────────────────────────

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun NearbyDevices(
    peers: List<Peer>,
    hasNetwork: Boolean,
    scanning: Boolean,
    compact: Boolean,
    onScan: () -> Unit,
    onPick: (Peer) -> Unit,
) {
    Column {
        SectionHeader(stringResource(R.string.section_nearby))
        Spacer(Modifier.height(10.dp))
        when {
            // The status card already explains and fixes a missing network.
            !hasNetwork -> HintCard(
                compact = compact,
                title = stringResource(R.string.no_network),
                body = stringResource(R.string.no_network_hint),
            )
            peers.isEmpty() -> HintCard(
                compact = compact,
                title = if (scanning) stringResource(R.string.scanning) else stringResource(R.string.monitor_no_devices),
                body = stringResource(R.string.no_devices_hint),
                action = {
                    TvButton(
                        label = if (scanning) stringResource(R.string.scanning) else stringResource(R.string.send_scan),
                        primary = !scanning,
                        onClick = onScan,
                    )
                },
            )
            compact -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                peers.forEachIndexed { index, peer ->
                    StaggeredAppear(index = index) {
                        DeviceTile(peer = peer, onClick = { onPick(peer) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            else -> LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                // Room for the focus ring and grow on the first and last tile.
                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp),
            ) {
                itemsIndexed(peers, key = { _, peer -> peer.id }) { index, peer ->
                    StaggeredAppear(index = index) {
                        DeviceTile(peer = peer, onClick = { onPick(peer) }, modifier = Modifier.width(264.dp))
                    }
                }
            }
        }
    }
}

/** A device to send to: icon, name and what kind of device it is. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DeviceTile(peer: Peer, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(kind = iconForDeviceType(peer.info.deviceType), tint = colors.accentSecondary, size = 30.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.info.alias,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = deviceTypeLabel(peer),
                    fontSize = 14.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A plain description such as "Mobile · Pixel 8", never the IP address. */
@Composable
internal fun deviceTypeLabel(peer: Peer): String {
    val type = when (peer.info.deviceType.lowercase()) {
        "mobile" -> stringResource(R.string.device_type_mobile)
        "desktop" -> stringResource(R.string.device_type_desktop)
        "tv" -> stringResource(R.string.device_type_tv)
        "web" -> stringResource(R.string.device_type_web)
        "server" -> stringResource(R.string.device_type_server)
        else -> null
    }
    val model = peer.info.deviceModel?.takeIf { it.isNotBlank() && !it.equals(peer.info.alias, ignoreCase = true) }
    return listOfNotNull(type, model).joinToString(" · ").ifEmpty { peer.info.deviceType }
}

/** An explanation with an optional fix, shown when a list would be empty. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HintCard(title: String, body: String, compact: Boolean = false, action: (@Composable () -> Unit)? = null) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.surface),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        val text: @Composable () -> Unit = {
            Text(
                text = title,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(text = body, fontSize = 15.sp, color = colors.textSecondary)
        }
        if (compact) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
                text()
                if (action != null) {
                    Spacer(Modifier.height(12.dp))
                    action()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) { text() }
                action?.invoke()
            }
        }
    }
}

// ── Recently received ────────────────────────────────────────────────────────

/** A finished file in the receive folder. */
internal data class RecentFile(val file: File, val sizeBytes: Long, val kind: AppIconKind)

private val imageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic")
private val videoExtensions = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v", "ts", "mpeg", "mpg")
private val audioExtensions = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus")
private val partialExtensions = setOf("tmp", "part", "temp", "download")

/** Newest files first, skipping hidden and half-written files. Call off the main thread. */
internal fun loadRecentFiles(directory: File, limit: Int): List<RecentFile> = runCatching {
    directory.listFiles().orEmpty()
        .asSequence()
        .filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase() !in partialExtensions }
        .sortedByDescending { it.lastModified() }
        .take(limit)
        .map { file ->
            val ext = file.extension.lowercase()
            val kind = when (ext) {
                in imageExtensions -> AppIconKind.IMAGE
                in videoExtensions -> AppIconKind.VIDEO
                in audioExtensions -> AppIconKind.MUSIC
                else -> AppIconKind.FILE
            }
            RecentFile(file = file, sizeBytes = file.length(), kind = kind)
        }
        .toList()
}.getOrDefault(emptyList())

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RecentlyReceived(
    files: List<RecentFile>,
    compact: Boolean,
    onOpenReceived: () -> Unit,
) {
    Column {
        SectionHeader(stringResource(R.string.file_manager_received))
        Spacer(Modifier.height(10.dp))
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                files.take(3).forEach { recent ->
                    RecentFileTile(recent, onClick = onOpenReceived, modifier = Modifier.fillMaxWidth())
                }
                BrowseAllTile(onClick = onOpenReceived, modifier = Modifier.fillMaxWidth())
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp),
            ) {
                itemsIndexed(files, key = { _, recent -> recent.file.absolutePath }) { index, recent ->
                    StaggeredAppear(index = index) {
                        RecentFileTile(recent, onClick = onOpenReceived, modifier = Modifier.width(264.dp))
                    }
                }
                item(key = "browse") {
                    BrowseAllTile(onClick = onOpenReceived, modifier = Modifier.width(200.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RecentFileTile(recent: RecentFile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(kind = recent.kind, tint = colors.textSecondary, size = 26.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recent.file.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatBytes(recent.sizeBytes),
                    fontSize = 14.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BrowseAllTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(kind = AppIconKind.FOLDER, tint = colors.accentSecondary, size = 26.dp)
            Text(
                text = stringResource(R.string.section_browse),
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Entry to share codes: the way to connect when discovery can't see the other
 * device (multicast blocked, guest Wi-Fi, different subnets).
 */
@Composable
internal fun ConnectCodeCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(colors.accent.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(kind = AppIconKind.LINK, tint = colors.accent, size = 24.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.connect_home_title),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.connect_home_subtitle),
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(text = "›", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = colors.textMuted)
        }
    }
}
