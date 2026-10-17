package com.localsend.tv.ui.receive

import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.localsend.tv.data.model.*
import com.localsend.tv.databinding.ActivityTransferBinding
import com.localsend.tv.ui.home.HomeViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * Full-screen transfer progress activity.
 * Shows per-file progress, speed, ETA, and total progress.
 *
 * KEY FEATURE: Unlike the original app which showed 0/1 and got stuck,
 * this screen shows:
 * - Real-time bytes received vs total
 * - Transfer speed in KB/s or MB/s
 * - ETA countdown
 * - Per-file status (Pending / Downloading / ✓ / ⚠ Incomplete / ✗ Failed)
 * - Clear indication when a file is INCOMPLETE (partial transfer detected)
 */
@AndroidEntryPoint
class TransferActivity : FragmentActivity() {

    companion object {
        const val EXTRA_SESSION_ID = "session_id"
    }

    private lateinit var binding: ActivityTransferBinding
    private val viewModel: HomeViewModel by viewModels()
    private lateinit var fileProgressAdapter: FileProgressAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTransferBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val sessionId = intent.getStringExtra(EXTRA_SESSION_ID) ?: run { finish(); return }

        fileProgressAdapter = FileProgressAdapter()
        binding.rvFileProgress.apply {
            layoutManager = LinearLayoutManager(this@TransferActivity)
            adapter = fileProgressAdapter
        }

        binding.btnCancelTransfer.apply {
            isFocusable = true
            setOnClickListener {
                viewModel.cancelSession(sessionId)
                finish()
            }
        }

        observeSession(sessionId)
    }

    private fun observeSession(sessionId: String) {
        lifecycleScope.launch {
            viewModel.activeSessions.collect { sessions ->
                val session = sessions.find { it.sessionId == sessionId }
                if (session == null) {
                    // Session ended
                    binding.tvTransferStatus.text = "Transfer complete"
                    binding.btnCancelTransfer.visibility = View.GONE
                    binding.btnDone.visibility = View.VISIBLE
                    binding.btnDone.requestFocus()
                    return@collect
                }

                updateUI(session)
            }
        }

        binding.btnDone.apply {
            isFocusable = true
            setOnClickListener { finish() }
            visibility = View.GONE
        }
    }

    private fun updateUI(session: TransferSession) {
        // Overall progress
        binding.overallProgressBar.progress = session.progressPercent
        binding.tvOverallProgress.text =
            "${formatBytes(session.receivedBytes)} / ${formatBytes(session.totalBytes)}"
        binding.tvProgressPercent.text = "${session.progressPercent}%"
        binding.tvFilesCount.text = "${session.completedCount} / ${session.fileCount} files"
        binding.tvSenderInfo.text = "From: ${session.senderAlias}"

        // Calculate overall speed
        val totalSpeed = session.files.values.sumOf { it.speedBytesPerSec }
        val remainingBytes = session.totalBytes - session.receivedBytes
        binding.tvSpeed.text = if (totalSpeed > 0) "${formatBytes(totalSpeed)}/s" else "—"
        binding.tvEta.text = if (totalSpeed > 0 && remainingBytes > 0) {
            "ETA: ${formatDuration((remainingBytes / totalSpeed) * 1000)}"
        } else ""

        // Status
        val statusText = when (session.overallStatus) {
            TransferStatus.PENDING -> "Waiting to start..."
            TransferStatus.ACCEPTED -> "Starting transfer..."
            TransferStatus.IN_PROGRESS -> "Receiving files..."
            TransferStatus.COMPLETED -> "✓ All files received!"
            TransferStatus.INCOMPLETE -> "⚠ Some files incomplete"
            TransferStatus.FAILED -> "✗ Transfer failed"
            TransferStatus.CANCELLED -> "Transfer cancelled"
        }
        binding.tvTransferStatus.text = statusText

        // Per-file list
        fileProgressAdapter.submitList(session.files.values.toList())

        // Show cancel only when active
        val isActive = session.overallStatus == TransferStatus.IN_PROGRESS ||
                session.overallStatus == TransferStatus.PENDING ||
                session.overallStatus == TransferStatus.ACCEPTED
        binding.btnCancelTransfer.visibility = if (isActive) View.VISIBLE else View.GONE
        binding.btnDone.visibility = if (!isActive) View.VISIBLE else View.GONE
        if (!isActive) binding.btnDone.requestFocus()
    }
}
