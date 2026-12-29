package moe.rukamori.archivetune.link

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import javax.inject.Inject

@EntryPoint
@InstallIn(SingletonComponent::class)
interface VengeanceLinkEntryPoint {
    fun vengeanceLinkRepository(): VengeanceLinkRepository
}

@Immutable
data class VengeanceLinkUiState(
    val pairing: VengeanceLinkPairing = VengeanceLinkPairing(),
    val discoveredHosts: List<DiscoveredDesktopHost> = emptyList(),
    val isScanning: Boolean = false,
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val remoteState: VengeanceLinkRemoteState? = null,
    val pausePcOnHandoff: Boolean = true,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class VengeanceLinkViewModel
    @Inject
    constructor(
        @ApplicationContext private val appContext: Context,
        private val repository: VengeanceLinkRepository,
    ) : ViewModel() {
        private val _uiState =
            MutableStateFlow(
                VengeanceLinkUiState(
                    pairing = repository.pairing.value,
                    isConnected = repository.isConnected.value,
                    remoteState = repository.remoteState.value,
                    pausePcOnHandoff = repository.pausePcOnHandoff.value,
                ),
            )
        val uiState: StateFlow<VengeanceLinkUiState> = _uiState.asStateFlow()

        private var pollJob: Job? = null
        private var isPollingRequested: Boolean = false
        private var isAppForeground: Boolean = true

        private val processLifecycleObserver =
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    isAppForeground = true
                    reconcilePollingState()
                }

                override fun onStop(owner: LifecycleOwner) {
                    isAppForeground = false
                    reconcilePollingState()
                }
            }

        init {
            runCatching {
                val lifecycle = ProcessLifecycleOwner.get().lifecycle
                isAppForeground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                lifecycle.addObserver(processLifecycleObserver)
            }
            viewModelScope.launch {
                repository.pairing.collect { pairing ->
                    _uiState.update { it.copy(pairing = pairing) }
                }
            }
            viewModelScope.launch {
                repository.isConnected.collect { connected ->
                    _uiState.update {
                        it.copy(
                            isConnected = connected,
                            errorMessage = if (connected) null else it.errorMessage,
                        )
                    }
                }
            }
            viewModelScope.launch {
                repository.remoteState.collect { remote ->
                    _uiState.update { it.copy(remoteState = remote) }
                }
            }
            viewModelScope.launch {
                repository.pausePcOnHandoff.collect { pausePc ->
                    _uiState.update { it.copy(pausePcOnHandoff = pausePc) }
                }
            }
            viewModelScope.launch {
                repository.pendingPairUri.collect { rawUri ->
                    if (!rawUri.isNullOrBlank()) {
                        repository.consumePendingPairUri()
                        pairWithUri(rawUri)
                    }
                }
            }
        }

        override fun onCleared() {
            super.onCleared()
            pollJob?.cancel()
            pollJob = null
            runCatching {
                ProcessLifecycleOwner.get().lifecycle.removeObserver(processLifecycleObserver)
            }
        }

        fun setPollingActive(active: Boolean) {
            isPollingRequested = active
            reconcilePollingState()
        }

        fun setPausePcOnHandoff(enabled: Boolean) {
            repository.setPausePcOnHandoff(enabled)
        }

        private fun reconcilePollingState() {
            if (!isPollingRequested || !isAppForeground) {
                pollJob?.cancel()
                pollJob = null
                return
            }
            if (pollJob?.isActive == true) return
            pollJob =
                viewModelScope.launch {
                    var didInitialFetch = false
                    while (isActive) {
                        if (repository.pairing.value.isConfigured) {
                            if (!didInitialFetch || !repository.isStreamingEvents.value) {
                                fetchAndApplyRemoteState(silent = true)
                                didInitialFetch = true
                            }
                        }
                        delay(3000L)
                    }
                }
        }

        fun scanLocalNetwork() {
            if (_uiState.value.isScanning) return
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isScanning = true,
                        errorMessage = null,
                        statusMessage = appContext.getString(R.string.vlink_status_scanning),
                    )
                }
                val found = repository.discoverDesktopHosts()
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        discoveredHosts = found,
                        statusMessage =
                            if (found.isEmpty()) {
                                appContext.getString(R.string.vlink_status_no_pc_found)
                            } else {
                                appContext.getString(R.string.vlink_status_found_pcs, found.size)
                            },
                    )
                }
            }
        }

        fun pairWithHostAndSecret(
            hostInput: String,
            secretInput: String,
        ) {
            viewModelScope.launch {
                _uiState.update { it.copy(isConnecting = true, errorMessage = null, statusMessage = null) }
                repository
                    .pairWithHostAndSecret(hostInput, secretInput)
                    .fold(
                        onSuccess = { pairing ->
                            val targetName = pairing.deviceName.ifBlank { pairing.host }
                            _uiState.update {
                                it.copy(
                                    isConnecting = false,
                                    pairing = pairing,
                                    statusMessage = appContext.getString(R.string.vlink_status_paired_with, targetName),
                                )
                            }
                            refreshRemoteState(silent = false)
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isConnecting = false,
                                    isConnected = false,
                                    errorMessage = formatFriendlyError(err),
                                )
                            }
                        },
                    )
            }
        }

        fun pairWithUri(rawUri: String) {
            viewModelScope.launch {
                _uiState.update { it.copy(isConnecting = true, errorMessage = null, statusMessage = null) }
                repository
                    .pairWithUri(rawUri)
                    .fold(
                        onSuccess = { pairing ->
                            val targetName = pairing.deviceName.ifBlank { pairing.host }
                            _uiState.update {
                                it.copy(
                                    isConnecting = false,
                                    pairing = pairing,
                                    statusMessage = appContext.getString(R.string.vlink_status_paired_with, targetName),
                                )
                            }
                            refreshRemoteState(silent = false)
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isConnecting = false,
                                    isConnected = false,
                                    errorMessage = formatFriendlyError(err),
                                )
                            }
                        },
                    )
            }
        }

        fun disconnect() {
            repository.clearPairing()
            _uiState.update {
                it.copy(
                    isConnected = false,
                    remoteState = null,
                    statusMessage = appContext.getString(R.string.vlink_status_disconnected),
                    errorMessage = null,
                )
            }
        }

        fun refreshRemoteState(silent: Boolean = false) {
            viewModelScope.launch {
                fetchAndApplyRemoteState(silent = silent)
            }
        }

        private suspend fun fetchAndApplyRemoteState(silent: Boolean) {
            try {
                repository
                    .fetchRemoteState()
                    .fold(
                        onSuccess = { state ->
                            _uiState.update {
                                it.copy(
                                    isConnected = true,
                                    remoteState = state,
                                    errorMessage = null,
                                )
                            }
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            _uiState.update {
                                it.copy(
                                    isConnected = false,
                                    errorMessage = if (silent && !it.pairing.isConfigured) null else formatFriendlyError(err),
                                )
                            }
                        },
                    )
            } catch (ce: CancellationException) {
                throw ce
            }
        }

        fun sendRemoteControl(
            action: String,
            value: Any? = null,
        ) {
            viewModelScope.launch {
                repository
                    .sendRemoteControl(action, value)
                    .onSuccess {
                        delay(180L)
                        if (!repository.isStreamingEvents.value) {
                            refreshRemoteState(silent = true)
                        }
                    }.onFailure { err ->
                        _uiState.update { it.copy(isConnected = false, errorMessage = formatFriendlyError(err)) }
                    }
            }
        }

        fun sendPhoneTrackToPc(
            context: Context,
            metadata: MediaMetadata?,
            positionMs: Long,
        ) {
            if (metadata == null) {
                Toast.makeText(context, appContext.getString(R.string.vlink_no_track_phone), Toast.LENGTH_SHORT).show()
                return
            }
            viewModelScope.launch {
                repository
                    .sendTrackToPc(metadata, positionMs)
                    .onSuccess {
                        val msg = appContext.getString(R.string.vlink_status_sent_to_pc, metadata.title)
                        _uiState.update { it.copy(statusMessage = msg, errorMessage = null) }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        delay(350L)
                        if (!repository.isStreamingEvents.value) {
                            refreshRemoteState(silent = true)
                        }
                    }.onFailure { err ->
                        val msg = formatFriendlyError(err)
                        _uiState.update { it.copy(errorMessage = msg) }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
            }
        }

        fun continuePcTrackOnPhone(
            context: Context,
            playerConnection: PlayerConnection?,
        ) {
            val remote = _uiState.value.remoteState
            if (playerConnection == null || remote?.track == null) {
                Toast.makeText(context, appContext.getString(R.string.vlink_no_track_pc), Toast.LENGTH_SHORT).show()
                return
            }
            viewModelScope.launch {
                repository
                    .continuePcTrackOnPhone(playerConnection, remote)
                    .onSuccess { track ->
                        _uiState.update {
                            it.copy(
                                statusMessage = appContext.getString(R.string.vlink_status_continuing_on_phone, track.title),
                                errorMessage = null,
                            )
                        }
                    }.onFailure { err ->
                        val msg = formatFriendlyError(err)
                        _uiState.update { it.copy(errorMessage = msg) }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
            }
        }

        private fun formatFriendlyError(err: Throwable): String {
            if (err is PinRateLimitException) {
                return appContext.getString(R.string.vlink_error_rate_limited, err.retryAfterSec)
            }
            val msg = err.message.orEmpty()
            return when {
                msg.contains("timeout", ignoreCase = true) ||
                    msg.contains("EHOSTUNREACH", ignoreCase = true) ||
                    msg.contains("ENETUNREACH", ignoreCase = true) ||
                    msg.contains("Failed to connect", ignoreCase = true) ->
                    appContext.getString(R.string.vlink_error_unreachable)
                else -> msg.ifBlank { appContext.getString(R.string.vlink_error_generic) }
            }
        }
    }
