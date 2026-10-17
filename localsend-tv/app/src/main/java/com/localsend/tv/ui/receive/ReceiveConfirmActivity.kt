package com.localsend.tv.ui.receive

import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.localsend.tv.R
import com.localsend.tv.data.model.*
import com.localsend.tv.databinding.ActivityReceiveConfirmBinding
import com.localsend.tv.ui.home.HomeViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * Full-screen accept/reject dialog for incoming transfer requests.
 * TV-optimized: large buttons, clear focus indicators, D-pad navigable.
 * Shows sender details, file list, and total size.
 */
@AndroidEntryPoint
class ReceiveConfirmActivity : FragmentActivity() {

    companion object {
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_SENDER_ALIAS = "sender_alias"
        const val EXTRA_FILE_COUNT = "file_count"
        const val EXTRA_TOTAL_SIZE = "total_size"
    }

    private lateinit var binding: ActivityReceiveConfirmBinding
    private val viewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReceiveConfirmBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val sessionId = intent.getStringExtra(EXTRA_SESSION_ID) ?: run { finish(); return }
        val senderAlias = intent.getStringExtra(EXTRA_SENDER_ALIAS) ?: "Unknown Device"
        val fileCount = intent.getIntExtra(EXTRA_FILE_COUNT, 0)
        val totalSize = intent.getLongExtra(EXTRA_TOTAL_SIZE, 0L)

        setupUI(sessionId, senderAlias, fileCount, totalSize)
    }

    private fun setupUI(sessionId: String, senderAlias: String, fileCount: Int, totalSize: Long) {
        binding.tvSenderName.text = senderAlias
        binding.tvFileInfo.text = "$fileCount file${if (fileCount != 1) "s" else ""} • ${formatBytes(totalSize)}"
        binding.tvIncomingTitle.text = "Incoming Transfer"

        // Show file list from session
        lifecycleScope.launch {
            viewModel.activeSessions.collect { sessions ->
                val session = sessions.find { it.sessionId == sessionId }
                if (session != null) {
                    val filesList = session.files.values.joinToString("\n") { f ->
                        "• ${f.fileName} (${formatBytes(f.totalBytes)})"
                    }
                    binding.tvFilesList.text = filesList
                }
            }
        }

        // ACCEPT button - large, green, focused by default
        binding.btnAccept.apply {
            isFocusable = true
            requestFocus()
            setOnClickListener {
                viewModel.acceptIncoming(sessionId)
                // Navigate to transfer progress screen
                val intent = android.content.Intent(this@ReceiveConfirmActivity, TransferActivity::class.java)
                intent.putExtra(TransferActivity.EXTRA_SESSION_ID, sessionId)
                startActivity(intent)
                finish()
            }
            setOnFocusChangeListener { v, hasFocus ->
                v.animate().scaleX(if (hasFocus) 1.05f else 1f)
                    .scaleY(if (hasFocus) 1.05f else 1f).setDuration(100).start()
            }
        }

        // REJECT button
        binding.btnReject.apply {
            isFocusable = true
            setOnClickListener {
                viewModel.rejectIncoming(sessionId)
                finish()
            }
            setOnFocusChangeListener { v, hasFocus ->
                v.animate().scaleX(if (hasFocus) 1.05f else 1f)
                    .scaleY(if (hasFocus) 1.05f else 1f).setDuration(100).start()
            }
        }

        // D-pad: left/right between buttons
        binding.btnAccept.nextFocusRightId = R.id.btn_reject
        binding.btnReject.nextFocusLeftId = R.id.btn_accept

        // Auto-timeout: if no response in 60s, reject
        binding.progressTimeout.max = 60
        var timeLeft = 60
        lifecycleScope.launch {
            while (timeLeft > 0) {
                kotlinx.coroutines.delay(1000)
                timeLeft--
                binding.progressTimeout.progress = 60 - timeLeft
                binding.tvTimeout.text = "Auto-reject in ${timeLeft}s"
            }
            viewModel.rejectIncoming(sessionId)
            finish()
        }
    }
}
