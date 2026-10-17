package com.localsend.tv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localsend.tv.data.model.*
import com.localsend.tv.data.repository.LocalSendRepository
import com.localsend.tv.util.DeviceIdentityManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: LocalSendRepository,
    private val identityManager: DeviceIdentityManager
) : ViewModel() {

    val peers: StateFlow<List<Peer>> = repository.peers
        .map { it.values.toList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSessions: StateFlow<List<TransferSession>> = repository.activeSessions
        .map { it.values.toList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val incomingRequest: SharedFlow<TransferSession> = repository.incomingRequest

    val recentFiles: StateFlow<List<ReceivedFileEntity>> = repository.getReceivedFiles()
        .map { it.take(10) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val incompleteFiles: StateFlow<List<ReceivedFileEntity>> = repository.getIncompleteFiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _networkState = MutableStateFlow<NetworkState>(NetworkState.Scanning)
    val networkState: StateFlow<NetworkState> = _networkState.asStateFlow()

    val deviceAlias: String get() = identityManager.alias
    val deviceIp: String get() = identityManager.localIp ?: "Unknown"
    val deviceInfo: DeviceInfo get() = identityManager.deviceInfo

    init {
        checkNetwork()
    }

    private fun checkNetwork() {
        if (!repository.isNetworkAvailable()) {
            _networkState.value = NetworkState.NoNetwork
        } else {
            _networkState.value = NetworkState.Scanning
            viewModelScope.launch {
                val found = repository.scanSubnet()
                _networkState.value = if (found.isEmpty()) NetworkState.Discovered(emptyList())
                else NetworkState.Discovered(found)
            }
        }
    }

    fun refreshPeers() {
        _networkState.value = NetworkState.Scanning
        viewModelScope.launch {
            repository.announce()
            kotlinx.coroutines.delay(2000)
            val peers = peers.value
            _networkState.value = if (peers.isEmpty()) {
                // Try subnet scan as fallback
                val scanned = repository.scanSubnet()
                if (scanned.isEmpty()) NetworkState.Discovered(emptyList())
                else NetworkState.Discovered(scanned)
            } else {
                NetworkState.Discovered(peers)
            }
        }
    }

    fun acceptIncoming(sessionId: String) {
        repository.acceptIncoming(sessionId)
    }

    fun rejectIncoming(sessionId: String) {
        repository.rejectIncoming(sessionId)
    }

    fun cancelSession(sessionId: String) {
        repository.cancelSession(sessionId)
    }
}
