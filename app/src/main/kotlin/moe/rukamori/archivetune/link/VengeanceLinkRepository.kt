package moe.rukamori.archivetune.link

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.models.MediaMetadata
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

internal const val VENGEANCE_LINK_DEFAULT_PORT = 38474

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
)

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

        private val httpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(2500L, TimeUnit.MILLISECONDS)
                .readTimeout(3500L, TimeUnit.MILLISECONDS)
                .writeTimeout(3500L, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
                .build()

        private val _pairing = MutableStateFlow(loadPairing())
        val pairing: StateFlow<VengeanceLinkPairing> = _pairing.asStateFlow()

        private val _pendingPairUri = MutableStateFlow<String?>(null)
        val pendingPairUri: StateFlow<String?> = _pendingPairUri.asStateFlow()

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
        }

        fun clearPairing() {
            prefs.edit().clear().apply()
            _pairing.value = VengeanceLinkPairing()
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

        suspend fun pairWithUri(rawUri: String): Result<VengeanceLinkPairing> =
            withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(rawUri.trim())
                    require(uri.scheme.equals("vengeance-link", ignoreCase = true)) {
                        "Link must start with vengeance-link://"
                    }
                    val host = uri.getQueryParameter("host")?.trim().orEmpty()
                    val port = uri.getQueryParameter("port")?.toIntOrNull() ?: DEFAULT_LINK_PORT
                    val token = uri.getQueryParameter("token")?.trim().orEmpty()
                    val name = uri.getQueryParameter("name")?.trim().orEmpty()
                    require(host.isNotBlank() && token.isNotBlank()) {
                        "QR / pair link is missing host or session token"
                    }
                    savePairing(host, port, token, name)
                    val stateRes = fetchRemoteState()
                    val resolved = stateRes.getOrElse { throw it }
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
                    val host = trimmedHost.substringBefore(":")
                    val port =
                        if (trimmedHost.contains(":")) {
                            trimmedHost.substringAfter(":").toIntOrNull()?.coerceIn(1, 65535) ?: DEFAULT_LINK_PORT
                        } else {
                            DEFAULT_LINK_PORT
                        }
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
                            .url("http://$host:$port/api/link/pair")
                            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                            .build()

                    httpClient.newCall(req).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            val err = runCatching { JSONObject(text).optString("error") }.getOrNull().orEmpty()
                            throw IllegalStateException(err.ifBlank { "Pairing rejected (HTTP ${resp.code})" })
                        }
                        val json = JSONObject(text)
                        val token = json.optString("token")
                        val resolvedHost = json.optString("host").takeIf { it.isNotBlank() } ?: host
                        val resolvedPort = json.optInt("port", port)
                        val name = json.optString("deviceName", "Vengeance Desktop")
                        savePairing(resolvedHost, resolvedPort, token, name)
                        _pairing.value
                    }
                }
            }

        suspend fun fetchRemoteState(): Result<VengeanceLinkRemoteState> =
            withContext(Dispatchers.IO) {
                val cfg = _pairing.value
                if (!cfg.isConfigured) {
                    return@withContext Result.failure(IllegalStateException("Not paired with a PC yet"))
                }
                runCatching {
                    val req =
                        Request
                            .Builder()
                            .url("http://${cfg.host}:${cfg.port}/api/link/state")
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
                        VengeanceLinkRemoteState(
                            deviceName = json.optString("deviceName", cfg.deviceName.ifBlank { "Vengeance Desktop" }),
                            track = track,
                            isPlaying = json.optBoolean("isPlaying", false),
                            positionSec = json.optDouble("position", 0.0),
                            volume = json.optInt("volume", 85).coerceIn(0, 100),
                            isMuted = json.optBoolean("isMuted", false),
                            hudEnabled = hudObj?.optBoolean("enabled", false) ?: false,
                            hudLayout = hudObj?.optString("layout", "standard") ?: "standard",
                        )
                    }
                }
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
                            .url("http://${cfg.host}:${cfg.port}/api/link/control")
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
                            .url("http://${cfg.host}:${cfg.port}/api/link/handoff")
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

        fun watchEndpointFor(videoId: String): WatchEndpoint = WatchEndpoint(videoId = videoId)

        private companion object {
            const val TAG = "VengeanceLink"
            const val PREFS_NAME = "vengeance_link_prefs"
            const val KEY_HOST = "host"
            const val KEY_PORT = "port"
            const val KEY_TOKEN = "token"
            const val KEY_DEVICE_NAME = "device_name"
            const val DEFAULT_LINK_PORT = 38474
            const val DISCOVERY_PORT = 38475
            const val DISCOVERY_MAGIC = "VENGEANCE_LINK_DISCOVER"
            const val HEADER_TOKEN = "X-Vengeance-Link-Token"
            val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
            val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
        }
    }
