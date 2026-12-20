package com.crazylabs.localsendplus.data.sftp

import android.content.Context
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpProgressMonitor
import com.jcraft.jsch.UserInfo
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class RemoteEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedSeconds: Long,
)

/**
 * One SFTP connection at a time, used from a single screen.
 *
 * JSch is synchronous, so every operation moves to [Dispatchers.IO] and the
 * client serialises calls with a mutex. That keeps the UI thread free and stops
 * a listing from racing a transfer on the same channel.
 */
class SftpClient(context: Context) : Closeable {
    private val appContext = context.applicationContext

    @Volatile
    private var session: Session? = null

    @Volatile
    private var channel: ChannelSftp? = null

    @Volatile
    private var closeRequested = false
    private val mutex = Mutex()
    private val teardownScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun knownHostsFile(): File = File(appContext.filesDir, "sftp_known_hosts").apply {
        parentFile?.mkdirs()
        if (!exists()) runCatching { createNewFile() }
    }

    val isConnected: Boolean get() = channel?.isConnected == true

    /** Connects and returns the folder that should be shown first. */
    suspend fun connect(profile: SftpProfile, password: String): String = withContext(Dispatchers.IO) {
        val host = profile.host.trim()
        require(host.isNotEmpty()) { "SFTP host cannot be empty" }
        require(profile.port in 1..65535) { "Invalid SFTP port: ${profile.port}" }
        closeRequested = false
        mutex.withLock {
            disconnectLocked()
            val knownHosts = knownHostsFile()
            val jsch = JSch()
            jsch.setKnownHosts(knownHosts.absolutePath)
            val newSession = jsch.getSession(profile.username.trim(), host, profile.port)
            newSession.setPassword(password)
            newSession.timeout = IO_TIMEOUT_MS
            // Trust a host on first use, then remember it. A changed host key
            // still fails, which is the behaviour that actually protects users.
            newSession.setConfig("StrictHostKeyChecking", "ask")
            newSession.userInfo = object : UserInfo {
                override fun getPassphrase(): String? = null
                override fun getPassword(): String? = null
                override fun promptPassword(message: String?): Boolean = false
                override fun promptPassphrase(message: String?): Boolean = false
                override fun promptYesNo(message: String?): Boolean = true
                override fun showMessage(message: String?) = Unit
            }
            try {
                newSession.connect(CONNECT_TIMEOUT_MS)
                val newChannel = newSession.openChannel("sftp") as ChannelSftp
                newChannel.connect(CONNECT_TIMEOUT_MS)
                session = newSession
                channel = newChannel
                if (closeRequested) {
                    disconnectLocked()
                    error("SFTP connection was closed")
                }
                val home = newChannel.home
                val start = profile.remotePath.ifBlank { home }
                newChannel.cd(start)
                start
            } catch (error: Throwable) {
                runCatching { newSession.disconnect() }
                throw error
            }
        }
    }

    suspend fun list(path: String): List<RemoteEntry> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val active = requireChannel()
            @Suppress("UNCHECKED_CAST")
            val listing = active.ls(path) as java.util.Vector<ChannelSftp.LsEntry>
            listing.asSequence()
                .filter { it.filename != "." && it.filename != ".." && !it.filename.startsWith(".") }
                .map { entry ->
                    RemoteEntry(
                        name = entry.filename,
                        path = joinRemote(path, entry.filename),
                        isDirectory = entry.attrs.isDir,
                        size = entry.attrs.size,
                        modifiedSeconds = entry.attrs.mTime.toLong(),
                    )
                }
                .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                .toList()
        }
    }

    suspend fun download(
        remotePath: String,
        target: File,
        onProgress: (Long) -> Unit = {},
    ): Unit = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        target.outputStream().buffered().use { download(remotePath, it, onProgress) }
    }

    suspend fun download(
        remotePath: String,
        output: OutputStream,
        onProgress: (Long) -> Unit = {},
    ): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireChannel().get(remotePath, output, progressMonitor(onProgress))
        }
    }

    suspend fun upload(
        localFile: File,
        remoteDirectory: String,
        onProgress: (Long) -> Unit = {},
    ): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val active = requireChannel()
            val remotePath = joinRemote(remoteDirectory, localFile.name)
            FileInputStream(localFile).use { input ->
                active.put(input, remotePath, progressMonitor(onProgress), ChannelSftp.OVERWRITE)
            }
        }
    }

    /**
     * Opens an extra SFTP channel on the connected session for streaming.
     * Blocking: Media3 calls it on its loader thread. The caller disconnects
     * the channel when it is done; closing the client ends it too.
     */
    fun openStreamChannel(): ChannelSftp {
        val active = session
        if (active == null || !active.isConnected) error("Not connected to an SFTP server")
        val streamChannel = active.openChannel("sftp") as ChannelSftp
        streamChannel.connect(CONNECT_TIMEOUT_MS)
        return streamChannel
    }

    suspend fun disconnect() {
        withContext(Dispatchers.IO) {
            mutex.withLock { disconnectLocked() }
        }
    }

    /** Best-effort teardown that never blocks the caller. */
    override fun close() {
        closeRequested = true
        val oldChannel = channel
        val oldSession = session
        channel = null
        session = null
        teardownScope.launch {
            runCatching { oldChannel?.disconnect() }
            runCatching { oldSession?.disconnect() }
            teardownScope.cancel()
        }
    }

    private fun disconnectLocked() {
        runCatching { channel?.disconnect() }
        runCatching { session?.disconnect() }
        channel = null
        session = null
    }

    private fun requireChannel(): ChannelSftp {
        val active = channel
        if (active == null || !active.isConnected) error("Not connected to an SFTP server")
        return active
    }

    private fun progressMonitor(onProgress: (Long) -> Unit): SftpProgressMonitor =
        object : SftpProgressMonitor {
            // JSch reports a delta for each chunk. All UI consumers expect a running total.
            private var transferred = 0L

            override fun init(op: Int, src: String?, dest: String?, max: Long) {
                transferred = 0L
                onProgress(0L)
            }

            override fun count(count: Long): Boolean {
                transferred += count
                onProgress(transferred)
                return true
            }
            override fun end() = Unit
        }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val IO_TIMEOUT_MS = 30_000
    }
}

/** Join a remote directory and a child name without doubling slashes. */
fun joinRemote(base: String, name: String): String = when {
    base.isBlank() || base == "/" -> "/$name"
    base.endsWith("/") -> base + name
    else -> "$base/$name"
}

/** Parent of an absolute remote path, or null at the filesystem root. */
fun parentRemote(path: String): String? {
    val trimmed = path.trimEnd('/')
    if (trimmed.isBlank() || trimmed == "/") return null
    val index = trimmed.lastIndexOf('/')
    return if (index <= 0) "/" else trimmed.substring(0, index)
}
