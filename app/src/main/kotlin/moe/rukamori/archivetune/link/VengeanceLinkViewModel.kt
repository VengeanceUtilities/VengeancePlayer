package moe.rukamori.archivetune.link

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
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
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import javax.inject.Inject
import kotlin.math.roundToLong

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
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class VengeanceLinkViewModel
    @Inject
    constructor(
        private val repository: VengeanceLinkRepository,
    ) : ViewModel() {
        private val _uiState =
            MutableStateFlow(
                VengeanceLinkUiState(pairing = repository.pairing.value),
            )
        val uiState: StateFlow<VengeanceLinkUiState> = _uiState.asStateFlow()

        private var pollJob: Job? = null

        init {
            viewModelScope.launch {
                repository.pairing.collect { pairing ->
                    _uiState.update { it.copy(pairing = pairing) }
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

        fun setPollingActive(active: Boolean) {
            if (!active) {
                pollJob?.cancel()
                pollJob = null
                return
            }
            if (pollJob?.isActive == true) return
            pollJob =
                viewModelScope.launch {
                    while (isActive) {
                        if (repository.pairing.value.isConfigured) {
                            refreshRemoteState(silent = true)
                        }
                        delay(2000L)
                    }
                }
        }

        fun scanLocalNetwork() {
            if (_uiState.value.isScanning) return
            viewModelScope.launch {
                _uiState.update { it.copy(isScanning = true, errorMessage = null, statusMessage = "Scanning local Wi-Fi…") }
                val found = repository.discoverDesktopHosts()
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        discoveredHosts = found,
                        statusMessage =
                            if (found.isEmpty()) {
                                "No PC found — ensure Vengeance Link is enabled in Desktop Settings"
                            } else {
                                "Found ${found.size} Desktop device(s)"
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
                            _uiState.update {
                                it.copy(
                                    isConnecting = false,
                                    pairing = pairing,
                                    statusMessage = "Paired with ${pairing.deviceName.ifBlank { pairing.host }}",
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
                            _uiState.update {
                                it.copy(
                                    isConnecting = false,
                                    pairing = pairing,
                                    statusMessage = "Paired with ${pairing.deviceName.ifBlank { pairing.host }}",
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
                    statusMessage = "Disconnected from PC",
                    errorMessage = null,
                )
            }
        }

        fun refreshRemoteState(silent: Boolean = false) {
            viewModelScope.launch {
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
                            _uiState.update {
                                it.copy(
                                    isConnected = false,
                                    errorMessage = if (silent && !it.pairing.isConfigured) null else formatFriendlyError(err),
                                )
                            }
                        },
                    )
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
                        refreshRemoteState(silent = true)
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
                Toast.makeText(context, "No track playing on phone", Toast.LENGTH_SHORT).show()
                return
            }
            viewModelScope.launch {
                repository
                    .sendTrackToPc(metadata, positionMs)
                    .onSuccess {
                        _uiState.update { it.copy(statusMessage = "Sent \"${metadata.title}\" to PC", errorMessage = null) }
                        Toast.makeText(context, "Sent \"${metadata.title}\" to PC", Toast.LENGTH_SHORT).show()
                        delay(350L)
                        refreshRemoteState(silent = true)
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
            val track = remote?.track
            if (playerConnection == null || track == null) {
                Toast.makeText(context, "No track playing on PC", Toast.LENGTH_SHORT).show()
                return
            }
            val targetPosMs = (remote.positionSec * 1000.0).roundToLong().coerceAtLeast(0L)
            viewModelScope.launch {
                try {
                    val resolvedSong = repository.resolveYouTubeQueueItem(track.id)
                    if (resolvedSong != null) {
                        playerConnection.playQueue(ListQueue(items = listOf(resolvedSong.toMediaItem())))
                    } else if (Regex("^[A-Za-z0-9_-]{11}$").matches(track.id)) {
                        playerConnection.playQueue(YouTubeQueue(repository.watchEndpointFor(track.id)))
                    } else {
                        val query = "${track.artist} ${track.title}".trim()
                        playerConnection.playFromVoiceSearch(query)
                    }

                    if (targetPosMs > 1500L) {
                        repeat(24) {
                            delay(200L)
                            val p = playerConnection.player
                            val ready = p.playbackState == Player.STATE_READY || p.duration > 0L
                            val sameTrack =
                                !Regex("^[A-Za-z0-9_-]{11}$").matches(track.id) ||
                                    playerConnection.mediaMetadata.value?.id == track.id
                            if (ready && sameTrack) {
                                p.seekTo(targetPosMs)
                                return@launch
                            }
                        }
                    }
                    _uiState.update { it.copy(statusMessage = "Continuing \"${track.title}\" on phone", errorMessage = null) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val msg = formatFriendlyError(e)
                    _uiState.update { it.copy(errorMessage = msg) }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            }
        }

        private fun formatFriendlyError(err: Throwable): String {
            val msg = err.message.orEmpty()
            return when {
                msg.contains("timeout", ignoreCase = true) ||
                    msg.contains("EHOSTUNREACH", ignoreCase = true) ||
                    msg.contains("ENETUNREACH", ignoreCase = true) ||
                    msg.contains("Failed to connect", ignoreCase = true) ->
                    "PC unreachable on local Wi-Fi — check LAN IP & that Vengeance Link is enabled on Desktop"
                else -> msg.ifBlank { "Vengeance Link connection error" }
            }
        }
    }
