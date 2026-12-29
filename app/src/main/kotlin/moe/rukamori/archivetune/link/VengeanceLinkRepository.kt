package moe.rukamori.archivetune.link

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import timber.log.Timber
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

internal const val VENGEANCE_LINK_DEFAULT_PORT = 38474

class PinRateLimitException(
    val retryAfterSec: Int,
    message: String,
) : IllegalStateException(message)

@Immutable
data class DiscoveredDesktopHost(
    val deviceName: String,
    val host: String,
    val port: Int,
)

@Immutable
data class VengeanceLinkTrack(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationSec: Int = 0,
    val thumbnail: String = "",
    val platform: String = "youtube",
)

@Immutable
data class VengeanceLinkRemoteState(
    val deviceName: String = "",
    val track: VengeanceLinkTrack? = null,
    val isPlaying: Boolean = false,
    val positionSec: Double = 0.0,
    val volume: Int = 85,
    val isMuted: Boolean = false,
    val hudEnabled: Boolean = false,
    val hudLayout: String = "standard",
    val receivedAtElapsedMs: Long = SystemClock.elapsedRealtime(),
) {
    fun livePositionSec(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Double {
        val elapsedExtra =
            if (isPlaying) {
                ((nowElapsedMs - receivedAtElapsedMs).coerceAtLeast(0L)) / 1000.0
            } else {
                0.0
            }
        val pos = (positionSec + elapsedExtra).coerceAtLeast(0.0)
        val dur = track?.durationSec ?: 0
        return if (dur > 0) pos.coerceAtMost(dur.toDouble()) else pos
    }
}

@Immutable
data class VengeanceLinkPairing(
    val host: String = "",
    val port: Int = VENGEANCE_LINK_DEFAULT_PORT,
    val token: String = "",
    val deviceName: String = "",
) {
    val isConfigured: Boolean
        get() = host.isNotBlank() && port in 1..65535 && token.isNotBlank()
}

@Singleton
class VengeanceLinkRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val httpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(2500L, TimeUnit.MILLISECONDS)
                .readTimeout(3500L, TimeUnit.MILLISECONDS)
                .writeTimeout(3500L, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
                .build()

        private val sseClient =
            OkHttpClient
                .Builder()
                .connectTimeout(2500L, TimeUnit.MILLISECONDS)
                .readTimeout(35_000L, TimeUnit.MILLISECONDS)
                .writeTimeout(3500L, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
                .build()

        private val _pairing = MutableStateFlow(loadPairing())
        val pairing: StateFlow<VengeanceLinkPairing> = _pairing.asStateFlow()

        private val _pendingPairUri = MutableStateFlow<String?>(null)
        val pendingPairUri: StateFlow<String?> = _pendingPairUri.asStateFlow()

        private val _remoteState = MutableStateFlow<VengeanceLinkRemoteState?>(null)
        val remoteState: StateFlow<VengeanceLinkRemoteState?> = _remoteState.asStateFlow()

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _isStreamingEvents = MutableStateFlow(false)
        val isStreamingEvents: StateFlow<Boolean> = _isStreamingEvents.asStateFlow()

        private val _pausePcOnHandoff = MutableStateFlow(prefs.getBoolean(KEY_PAUSE_PC_ON_HANDOFF, true))
        val pausePcOnHandoff: StateFlow<Boolean> = _pausePcOnHandoff.asStateFlow()

        private var streamJob: Job? = null
        private var isAppForeground: Boolean = false

        private val processLifecycleObserver =
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    isAppForeground = true
                    reconcileEventStream()
                }

                override fun onStop(owner: LifecycleOwner) {
                    isAppForeground = false
                    reconcileEventStream()
                }
            }

        init {
            repoScope.launch(Dispatchers.Main.immediate) {
                runCatching {
                    val lifecycle = ProcessLifecycleOwner.get().lifecycle
                    isAppForeground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                    lifecycle.addObserver(processLifecycleObserver)
                    reconcileEventStream()
                }
            }
        }

        fun setPendingPairUri(uri: String) {
            _pendingPairUri.value = uri
        }

        fun consumePendingPairUri(): String? {
            val current = _pendingPairUri.value
            _pendingPairUri.value = null
            return current
        }

        private fun loadPairing(): VengeanceLinkPairing =
            VengeanceLinkPairing(
                host = prefs.getString(KEY_HOST, "").orEmpty(),
                port = prefs.getInt(KEY_PORT, DEFAULT_LINK_PORT).takeIf { it in 1..65535 } ?: DEFAULT_LINK_PORT,
                token = prefs.getString(KEY_TOKEN, "").orEmpty(),
                deviceName = prefs.getString(KEY_DEVICE_NAME, "").orEmpty(),
            )

        fun savePairing(
            host: String,
            port: Int,
            token: String,
            deviceName: String,
        ) {
            val cleanHost = host.trim()
            val cleanPort = port.coerceIn(1, 65535)
            val cleanToken = token.trim()
            val cleanName = deviceName.trim()
            prefs
                .edit()
                .putString(KEY_HOST, cleanHost)
                .putInt(KEY_PORT, cleanPort)
                .putString(KEY_TOKEN, cleanToken)
                .putString(KEY_DEVICE_NAME, cleanName)
                .apply()
            _pairing.value = VengeanceLinkPairing(cleanHost, cleanPort, cleanToken, cleanName)
            reconcileEventStream(restart = true)
        }

        fun setPausePcOnHandoff(enabled: Boolean) {
            prefs.edit().putBoolean(KEY_PAUSE_PC_ON_HANDOFF, enabled).apply()
            _pausePcOnHandoff.value = enabled
        }

        fun clearPairing() {
            prefs
                .edit()
                .remove(KEY_HOST)
                .remove(KEY_PORT)
                .remove(KEY_TOKEN)
                .remove(KEY_DEVICE_NAME)
                .apply()
            _pairing.value = VengeanceLinkPairing()
            _remoteState.value = null
            _isConnected.value = false
            reconcileEventStream()
        }

        private fun reconcileEventStream(restart: Boolean = false) {
            val cfg = _pairing.value
            if (!isAppForeground || !cfg.isConfigured) {
                streamJob?.cancel()
                streamJob = null
                _isStreamingEvents.value = false
                return
            }
            if (restart) {
                streamJob?.cancel()
                streamJob = null
            }
            if (streamJob?.isActive == true) return
            streamJob =
                repoScope.launch {
                    var backoffMs = 2500L
                    try {
                        while (isActive && isAppForeground && _pairing.value.isConfigured) {
                            fetchRemoteState()
                            val currentCfg = _pairing.value
                            if (!currentCfg.isConfigured || !isAppForeground) break
                            val streamOk =
                                try {
                                    runEventStreamOnce(currentCfg)
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: Exception) {
                                    Timber.tag(TAG).d(e, "SSE live handoff stream ended")
                                    false
                                }
                            _isStreamingEvents.value = false
                            if (!isAppForeground || !_pairing.value.isConfigured) break
                            backoffMs = if (streamOk) 1500L else (backoffMs * 2L).coerceAtMost(12_000L)
                            if (!streamOk) {
                                _isConnected.value = false
                            }
                            delay(backoffMs)
                        }
                    } finally {
                        _isStreamingEvents.value = false
                    }
                }
        }

        private fun runEventStreamOnce(cfg: VengeanceLinkPairing): Boolean {
            val req =
                Request
                    .Builder()
                    .url(buildLinkUrl(cfg.host, cfg.port, "/api/link/events"))
                    .header(HEADER_TOKEN, cfg.token)
                    .header("Accept", "text/event-stream")
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()

            sseClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) {
                    _isConnected.value = false
                    return false
                }
                if (!resp.isSuccessful) {
                    return false
                }
                val source = resp.body?.source() ?: return false
                _isStreamingEvents.value = true
                _isConnected.value = true

                var currentEvent = ""
                val dataBuf = StringBuilder()

                while (isAppForeground && _pairing.value.token == cfg.token) {
                    val line = source.readUtf8Line() ?: break
                    when {
                        line.isEmpty() -> {
                            val payload = dataBuf.toString().trim()
                            dataBuf.setLength(0)
                            val ev = currentEvent
                            currentEvent = ""
                            if (payload.isNotEmpty() && (ev.isEmpty() || ev == "handoff" || ev == "state")) {
                                runCatching {
                                    val parsed = parseRemoteStateJson(payload, cfg)
                                    _remoteState.value = parsed
                                    _isConnected.value = true
                                }
                            }
                        }
                        line.startsWith(":") -> Unit
                        line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                        line.startsWith("data:") -> {
                            if (dataBuf.isNotEmpty()) dataBuf.append('\n')
                            dataBuf.append(line.removePrefix("data:").trimStart())
                        }
                    }
                }
                return true
            }
        }

        suspend fun discoverDesktopHosts(timeoutMs: Long = 1600L): List<DiscoveredDesktopHost> =
            withContext(Dispatchers.IO) {
                val results = linkedMapOf<String, DiscoveredDesktopHost>()
                runCatching {
                    DatagramSocket().use { socket ->
                        socket.broadcast = true
                        socket.soTimeout = 350
                        val probe = DISCOVERY_MAGIC.toByteArray(Charsets.UTF_8)
                        val targets = collectBroadcastAddresses()
                        for (addr in targets) {
                            runCatching {
                                socket.send(DatagramPacket(probe, probe.size, addr, DISCOVERY_PORT))
                            }
                        }

                        val deadline = System.currentTimeMillis() + timeoutMs
                        val buf = ByteArray(2048)
                        while (System.currentTimeMillis() < deadline) {
                            val packet = DatagramPacket(buf, buf.size)
                            val received =
                                runCatching {
                                    socket.receive(packet)
                                    true
                                }.getOrDefault(false)
                            if (!received) continue
                            val text = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                            runCatching {
                                val json = JSONObject(text)
                                if (json.optString("service") == "vengeance-link") {
                                    val reportedHost = json.optString("host").takeIf { it.isNotBlank() }
                                        ?: packet.address?.hostAddress.orEmpty()
                                    val port = json.optInt("port", DEFAULT_LINK_PORT)
                                    val name = json.optString("deviceName", "Vengeance Desktop")
                                    if (reportedHost.isNotBlank()) {
                                        results["$reportedHost:$port"] =
                                            DiscoveredDesktopHost(
                                                deviceName = name,
                                                host = reportedHost,
                                                port = port,
                                            )
                                    }
                                }
                            }
                        }
                    }
                }.onFailure {
                    Timber.tag(TAG).w(it, "UDP LAN discovery error")
                }
                results.values.toList()
            }

        private fun collectBroadcastAddresses(): List<InetAddress> {
            val out = linkedSetOf<InetAddress>()
            runCatching { out += InetAddress.getByName("255.255.255.255") }
            runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()
                while (interfaces != null && interfaces.hasMoreElements()) {
                    val iface = interfaces.nextElement()
                    if (!iface.isUp || iface.isLoopback) continue
                    for (ifaceAddr in iface.interfaceAddresses) {
                        val addr = ifaceAddr.address
                        if (addr is Inet4Address) {
                            ifaceAddr.broadcast?.let { out += it }
                        }
                    }
                }
            }
            return out.toList()
        }

        private fun requireLocalLanHost(rawHost: String): String {
            val cleaned =
                rawHost
                    .trim()
                    .removePrefix("[")
                    .substringBefore("]")
                    .substringBefore("%")
            require(cleaned.isNotBlank()) { "Desktop host is empty" }

            val lower = cleaned.lowercase()
            if (
                lower == "localhost" ||
                !lower.contains('.') ||
                lower.endsWith(".local") ||
                lower.endsWith(".lan") ||
                lower.endsWith(".home") ||
                lower.endsWith(".internal")
            ) {
                return cleaned
            }

            val ipv4Parts = cleaned.split('.')
            if (ipv4Parts.size == 4) {
                val octets = ipv4Parts.mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 0..255 } }
                if (octets.size == 4) {
                    val b0 = octets[0]
                    val b1 = octets[1]
                    val allowedIpv4 =
                        b0 == 10 ||
                            (b0 == 172 && b1 in 16..31) ||
                            (b0 == 192 && b1 == 168) ||
                            b0 == 127 ||
                            (b0 == 169 && b1 == 254) ||
                            (b0 == 100 && b1 in 64..127)
                    require(allowedIpv4) {
                        "Vengeance Link only allows local LAN or private network IP addresses"
                    }
                    return cleaned
                }
            }

            val resolvedAllowed =
                runCatching {
                    val addr = InetAddress.getByName(cleaned)
                    val bytes = addr.address
                    val isUniqueLocalV6 = bytes.size == 16 && ((bytes[0].toInt() and 0xFE) == 0xFC)
                    addr.isLoopbackAddress ||
                        addr.isSiteLocalAddress ||
                        addr.isLinkLocalAddress ||
                        isUniqueLocalV6
                }.getOrDefault(false)
            require(resolvedAllowed) {
                "Vengeance Link only allows local LAN or private network addresses"
            }
            return cleaned
        }

        private fun buildLinkUrl(
            rawHost: String,
            port: Int,
            path: String,
        ): String {
            val safeHost = requireLocalLanHost(rawHost)
            val urlHost = if (safeHost.contains(':')) "[$safeHost]" else safeHost
            return "http://$urlHost:$port$path"
        }

        suspend fun pairWithUri(rawUri: String): Result<VengeanceLinkPairing> =
            withContext(Dispatchers.IO) {
                val previous = _pairing.value
                runCatching {
                    val uri = Uri.parse(rawUri.trim())
                    require(uri.scheme.equals("vengeance-link", ignoreCase = true)) {
                        "Link must start with vengeance-link://"
                    }
                    val host = requireLocalLanHost(uri.getQueryParameter("host").orEmpty())
                    val port = uri.getQueryParameter("port")?.toIntOrNull() ?: DEFAULT_LINK_PORT
                    val token = uri.getQueryParameter("token")?.trim().orEmpty()
                    val name = uri.getQueryParameter("name")?.trim().orEmpty()
                    require(host.isNotBlank() && token.isNotBlank()) {
                        "QR / pair link is missing host or session token"
                    }
                    savePairing(host, port, token, name)
                    val stateRes = fetchRemoteState()
                    val resolved =
                        stateRes.getOrElse { err ->
                            if (previous.isConfigured) {
                                savePairing(previous.host, previous.port, previous.token, previous.deviceName)
                            } else {
                                clearPairing()
                            }
                            throw err
                        }
                    val finalPairing =
                        VengeanceLinkPairing(
                            host = host,
                            port = port,
                            token = token,
                            deviceName = resolved.deviceName.ifBlank { name },
                        )
                    savePairing(finalPairing.host, finalPairing.port, finalPairing.token, finalPairing.deviceName)
                    finalPairing
                }
            }

        suspend fun pairWithHostAndSecret(
            hostInput: String,
            secretInput: String,
        ): Result<VengeanceLinkPairing> =
            withContext(Dispatchers.IO) {
                runCatching {
                    val trimmedHost = hostInput.trim().removePrefix("http://").removePrefix("https://").substringBefore("/")
                    require(trimmedHost.isNotBlank()) { "Enter your PC's LAN IP address" }
                    val parsedHost =
                        if (trimmedHost.startsWith("[") && trimmedHost.contains("]")) {
                            trimmedHost.substringAfter("[").substringBefore("]")
                        } else {
                            trimmedHost.substringBefore(":")
                        }
                    val host = requireLocalLanHost(parsedHost)
                    val portPart =
                        if (trimmedHost.startsWith("[") && trimmedHost.contains("]:")) {
                            trimmedHost.substringAfter("]:")
                        } else if (!trimmedHost.startsWith("[") && trimmedHost.contains(":")) {
                            trimmedHost.substringAfter(":")
                        } else {
                            ""
                        }
                    val port = portPart.toIntOrNull()?.coerceIn(1, 65535) ?: DEFAULT_LINK_PORT
                    val secret = secretInput.trim()
                    require(secret.isNotBlank()) { "Enter the 6-digit PIN or session token from Desktop Settings" }

                    val bodyJson =
                        JSONObject().apply {
                            if (secret.length == 6 && secret.all(Char::isDigit)) {
                                put("pin", secret)
                            } else {
                                put("token", secret)
                                put("pin", secret)
                            }
                        }
                    val req =
                        Request
                            .Builder()
                            .url(buildLinkUrl(host, port, "/api/link/pair"))
                            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                            .build()

                    httpClient.newCall(req).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (resp.code == 429) {
                            val jsonErr = runCatching { JSONObject(text) }.getOrNull()
                            val retryAfter =
                                (jsonErr?.optInt("retryAfterSec") ?: resp.header("Retry-After")?.toIntOrNull() ?: 60)
                                    .coerceAtLeast(1)
                            val msg = jsonErr?.optString("error").orEmpty()
                            throw PinRateLimitException(retryAfter, msg.ifBlank { "Too many failed PIN attempts. Wait ${retryAfter}s" })
                        }
                        if (!resp.isSuccessful) {
                            val err = runCatching { JSONObject(text).optString("error") }.getOrNull().orEmpty()
                            throw IllegalStateException(err.ifBlank { "Pairing rejected (HTTP ${resp.code})" })
                        }
                        val json = JSONObject(text)
                        val token = json.optString("token")
                        val resolvedHost = json.optString("host").takeIf { it.isNotBlank() }?.let(::requireLocalLanHost) ?: host
                        val resolvedPort = json.optInt("port", port)
                        val name = json.optString("deviceName", "Vengeance Desktop")
                        savePairing(resolvedHost, resolvedPort, token, name)
                        _pairing.value
                    }
                }
            }

        private fun parseRemoteStateJson(
            raw: String,
            cfg: VengeanceLinkPairing,
        ): VengeanceLinkRemoteState {
            val json = JSONObject(raw)
            val trackObj = json.optJSONObject("track")
            val track =
                if (trackObj != null && trackObj.optString("title").isNotBlank()) {
                    VengeanceLinkTrack(
                        id = trackObj.optString("id"),
                        title = trackObj.optString("title"),
                        artist = trackObj.optString("artist"),
                        album = trackObj.optString("album"),
                        durationSec = trackObj.optInt("duration", 0),
                        thumbnail = trackObj.optString("thumbnail"),
                        platform = trackObj.optString("platform", "youtube"),
                    )
                } else {
                    null
                }
            val hudObj = json.optJSONObject("hud")
            return VengeanceLinkRemoteState(
                deviceName = json.optString("deviceName", cfg.deviceName.ifBlank { "Vengeance Desktop" }),
                track = track,
                isPlaying = json.optBoolean("isPlaying", false),
                positionSec = json.optDouble("position", 0.0),
                volume = json.optInt("volume", 85).coerceIn(0, 100),
                isMuted = json.optBoolean("isMuted", false),
                hudEnabled = hudObj?.optBoolean("enabled", false) ?: false,
                hudLayout = hudObj?.optString("layout", "standard") ?: "standard",
                receivedAtElapsedMs = SystemClock.elapsedRealtime(),
            )
        }

        suspend fun fetchRemoteState(): Result<VengeanceLinkRemoteState> =
            withContext(Dispatchers.IO) {
                val cfg = _pairing.value
                if (!cfg.isConfigured) {
                    _isConnected.value = false
                    return@withContext Result.failure(IllegalStateException("Not paired with a PC yet"))
                }
                val result =
                    runCatching {
                        val req =
                            Request
                                .Builder()
                                .url(buildLinkUrl(cfg.host, cfg.port, "/api/link/state"))
                                .header(HEADER_TOKEN, cfg.token)
                                .get()
                                .build()
                        httpClient.newCall(req).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (resp.code == 401) {
                                throw IllegalStateException("Session expired or invalid token — re-pair with your PC PIN")
                            }
                            if (!resp.isSuccessful) {
                                throw IllegalStateException("Desktop returned HTTP ${resp.code}")
                            }
                            parseRemoteStateJson(raw, cfg)
                        }
                    }
                result
                    .onSuccess { state ->
                        _remoteState.value = state
                        _isConnected.value = true
                    }.onFailure { err ->
                        if (err !is CancellationException) {
                            _isConnected.value = false
                        }
                    }
                result
            }

        suspend fun sendRemoteControl(
            action: String,
            value: Any? = null,
        ): Result<Unit> =
            withContext(Dispatchers.IO) {
                val cfg = _pairing.value
                if (!cfg.isConfigured) {
                    return@withContext Result.failure(IllegalStateException("Not paired with a PC yet"))
                }
                runCatching {
                    val bodyJson = JSONObject().put("action", action)
                    if (value != null) bodyJson.put("value", value)
                    val req =
                        Request
                            .Builder()
                            .url(buildLinkUrl(cfg.host, cfg.port, "/api/link/control"))
                            .header(HEADER_TOKEN, cfg.token)
                            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                            .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("Command failed (HTTP ${resp.code})")
                        }
                    }
                }
            }

        suspend fun sendTrackToPc(
            metadata: MediaMetadata,
            positionMs: Long,
        ): Result<Unit> =
            withContext(Dispatchers.IO) {
                val cfg = _pairing.value
                if (!cfg.isConfigured) {
                    return@withContext Result.failure(IllegalStateException("Not paired with Vengeance Desktop yet"))
                }
                runCatching {
                    val bodyJson =
                        JSONObject().apply {
                            put("videoId", metadata.id)
                            put("title", metadata.title)
                            put("artist", metadata.artists.joinToString(", ") { it.name })
                            put("album", metadata.album?.title.orEmpty())
                            put("duration", metadata.duration.coerceAtLeast(0))
                            put("thumbnail", metadata.thumbnailUrl.orEmpty())
                            put("positionMs", positionMs.coerceAtLeast(0L))
                        }
                    val req =
                        Request
                            .Builder()
                            .url(buildLinkUrl(cfg.host, cfg.port, "/api/link/handoff"))
                            .header(HEADER_TOKEN, cfg.token)
                            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                            .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            val raw = resp.body?.string().orEmpty()
                            val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull().orEmpty()
                            throw IllegalStateException(msg.ifBlank { "Handoff failed (HTTP ${resp.code})" })
                        }
                    }
                }
            }

        suspend fun resolveYouTubeQueueItem(videoId: String): SongItem? =
            withContext(Dispatchers.IO) {
                if (!YOUTUBE_ID_REGEX.matches(videoId)) return@withContext null
                runCatching {
                    YouTube.queue(listOf(videoId)).getOrNull()?.firstOrNull()
                }.getOrNull()
            }

        suspend fun continuePcTrackOnPhone(
            playerConnection: PlayerConnection?,
            targetState: VengeanceLinkRemoteState? = null,
        ): Result<VengeanceLinkTrack> {
            val remote = targetState ?: _remoteState.value
            val track = remote?.track
            if (playerConnection == null || track == null) {
                return Result.failure(IllegalStateException("No track playing on PC"))
            }
            return try {
                val targetPosMs = (remote.livePositionSec() * 1000.0).roundToLong().coerceAtLeast(0L)
                val resolvedSong = resolveYouTubeQueueItem(track.id)
                withContext(Dispatchers.Main.immediate) {
                    if (resolvedSong != null) {
                        playerConnection.playQueue(ListQueue(items = listOf(resolvedSong.toMediaItem())))
                    } else if (YOUTUBE_ID_REGEX.matches(track.id)) {
                        playerConnection.playQueue(YouTubeQueue(watchEndpointFor(track.id)))
                    } else {
                        val query = "${track.artist} ${track.title}".trim()
                        playerConnection.playFromVoiceSearch(query)
                    }

                    if (_pausePcOnHandoff.value && remote.isPlaying) {
                        _remoteState.value =
                            remote.copy(
                                isPlaying = false,
                                positionSec = remote.livePositionSec(),
                                receivedAtElapsedMs = SystemClock.elapsedRealtime(),
                            )
                        repoScope.launch {
                            sendRemoteControl("pause")
                        }
                    }

                    if (targetPosMs > 1500L) {
                        val isYt = YOUTUBE_ID_REGEX.matches(track.id)
                        repeat(24) {
                            delay(200L)
                            val p = playerConnection.player
                            val ready = p.playbackState == androidx.media3.common.Player.STATE_READY || p.duration > 0L
                            val sameTrack = !isYt || playerConnection.mediaMetadata.value?.id == track.id
                            if (ready && sameTrack) {
                                p.seekTo(targetPosMs)
                                return@withContext
                            }
                        }
                    }
                }
                Result.success(track)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        fun watchEndpointFor(videoId: String): WatchEndpoint = WatchEndpoint(videoId = videoId)

        private companion object {
            const val TAG = "VengeanceLink"
            const val PREFS_NAME = "vengeance_link_prefs"
            const val KEY_HOST = "host"
            const val KEY_PORT = "port"
            const val KEY_TOKEN = "token"
            const val KEY_DEVICE_NAME = "device_name"
            const val KEY_PAUSE_PC_ON_HANDOFF = "pause_pc_on_handoff"
            const val DEFAULT_LINK_PORT = 38474
            const val DISCOVERY_PORT = 38475
            const val DISCOVERY_MAGIC = "VENGEANCE_LINK_DISCOVER"
            const val HEADER_TOKEN = "X-Vengeance-Link-Token"
            val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
            val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
        }
    }
