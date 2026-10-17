package com.localsend.tv.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.localsend.tv.R
import com.localsend.tv.data.model.*
import com.localsend.tv.databinding.FragmentHomeBinding
import com.localsend.tv.ui.filemanager.FileManagerActivity
import com.localsend.tv.ui.receive.ReceiveConfirmActivity
import com.localsend.tv.ui.receive.TransferActivity
import com.localsend.tv.ui.settings.SettingsActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val viewModel: HomeViewModel by viewModels()

    private lateinit var peerAdapter: PeerCardAdapter
    private lateinit var recentAdapter: RecentFileAdapter
    private lateinit var transferAdapter: ActiveTransferAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupUI()
        observeData()
    }

    private fun setupUI() {
        // Device identity
        binding.tvDeviceName.text = viewModel.deviceAlias
        binding.tvDeviceIp.text = "IP: ${viewModel.deviceIp}"

        // Peer grid
        peerAdapter = PeerCardAdapter { peer ->
            // Peer tapped - show context menu
            Toast.makeText(context, "Connecting to ${peer.info.alias}...", Toast.LENGTH_SHORT).show()
        }
        binding.rvPeers.adapter = peerAdapter

        // Recent files
        recentAdapter = RecentFileAdapter { file ->
            navigateToFileManager()
        }
        binding.rvRecentFiles.adapter = recentAdapter

        // Active transfers
        transferAdapter = ActiveTransferAdapter(
            onCancel = { session -> viewModel.cancelSession(session.sessionId) },
            onView = { session ->
                val intent = Intent(requireContext(), TransferActivity::class.java)
                intent.putExtra(TransferActivity.EXTRA_SESSION_ID, session.sessionId)
                startActivity(intent)
            }
        )
        binding.rvActiveTransfers.adapter = transferAdapter

        // Navigation buttons
        binding.btnFileManager.setOnClickListener { navigateToFileManager() }
        binding.btnSettings.setOnClickListener {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }
        binding.btnRefreshPeers.setOnClickListener { viewModel.refreshPeers() }

        // D-pad focus handling for TV
        binding.btnFileManager.isFocusable = true
        binding.btnSettings.isFocusable = true
        binding.btnRefreshPeers.isFocusable = true
    }

    private fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.peers.collect { peers ->
                peerAdapter.submitList(peers)
                binding.tvPeersEmpty.visibility = if (peers.isEmpty()) View.VISIBLE else View.GONE
                binding.rvPeers.visibility = if (peers.isEmpty()) View.GONE else View.VISIBLE
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.activeSessions.collect { sessions ->
                transferAdapter.submitList(sessions)
                val hasSessions = sessions.isNotEmpty()
                binding.sectionActiveTransfers.visibility = if (hasSessions) View.VISIBLE else View.GONE
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.recentFiles.collect { files ->
                recentAdapter.submitList(files)
                val hasFiles = files.isNotEmpty()
                binding.sectionRecentFiles.visibility = if (hasFiles) View.VISIBLE else View.GONE
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.incompleteFiles.collect { files ->
                if (files.isNotEmpty()) {
                    binding.incompleteWarningBanner.visibility = View.VISIBLE
                    binding.tvIncompleteCount.text =
                        "${files.size} incomplete transfer${if (files.size != 1) "s" else ""} detected"
                } else {
                    binding.incompleteWarningBanner.visibility = View.GONE
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.networkState.collect { state ->
                when (state) {
                    is NetworkState.Scanning -> {
                        binding.networkStatusIcon.setImageResource(R.drawable.ic_wifi_searching)
                        binding.tvNetworkStatus.text = "Scanning network..."
                        binding.progressScanning.visibility = View.VISIBLE
                    }
                    is NetworkState.Discovered -> {
                        binding.networkStatusIcon.setImageResource(R.drawable.ic_wifi_connected)
                        binding.tvNetworkStatus.text = "Ready to receive"
                        binding.progressScanning.visibility = View.GONE
                    }
                    is NetworkState.NoNetwork -> {
                        binding.networkStatusIcon.setImageResource(R.drawable.ic_wifi_off)
                        binding.tvNetworkStatus.text = "No network connection"
                        binding.progressScanning.visibility = View.GONE
                    }
                    is NetworkState.Error -> {
                        binding.tvNetworkStatus.text = "Network error"
                        binding.progressScanning.visibility = View.GONE
                    }
                }
            }
        }

        // Incoming transfer requests
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.incomingRequest.collect { session ->
                // Navigate to accept/reject dialog
                val intent = Intent(requireContext(), ReceiveConfirmActivity::class.java).apply {
                    putExtra(ReceiveConfirmActivity.EXTRA_SESSION_ID, session.sessionId)
                    putExtra(ReceiveConfirmActivity.EXTRA_SENDER_ALIAS, session.senderAlias)
                    putExtra(ReceiveConfirmActivity.EXTRA_FILE_COUNT, session.fileCount)
                    putExtra(ReceiveConfirmActivity.EXTRA_TOTAL_SIZE, session.totalBytes)
                }
                startActivity(intent)
            }
        }
    }

    private fun navigateToFileManager() {
        startActivity(Intent(requireContext(), FileManagerActivity::class.java))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
