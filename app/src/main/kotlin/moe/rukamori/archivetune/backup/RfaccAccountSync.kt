package moe.rukamori.archivetune.backup

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.constants.CustomThemeColorKey
import moe.rukamori.archivetune.ui.screens.settings.DarkMode
import moe.rukamori.archivetune.constants.DarkModeKey
import moe.rukamori.archivetune.constants.DynamicThemeKey
import moe.rukamori.archivetune.constants.PureBlackKey
import moe.rukamori.archivetune.constants.RandomThemeOnStartupKey
import moe.rukamori.archivetune.constants.UiSurfaceStyle
import moe.rukamori.archivetune.constants.UiSurfaceStyleKey
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.db.entities.PlaylistEntity
import moe.rukamori.archivetune.db.entities.PlaylistSongMap
import moe.rukamori.archivetune.db.entities.SongArtistMap
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.ui.vengeance.HelioxThemePreset
import moe.rukamori.archivetune.ui.vengeance.HelioxThemePresets
import moe.rukamori.archivetune.utils.dataStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.time.LocalDateTime
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class RfaccImportSummary(
    val importedPlaylists: Int,
    val importedLikedSongs: Int,
    val importedTracks: Int,
    val themeApplied: Boolean,
)

object RfaccCrypto {
    private val MAGIC = "VACC".toByteArray(Charsets.US_ASCII)
    private val LEGACY_MAGIC = "RFAC".toByteArray(Charsets.US_ASCII)
    private const val FORMAT_VERSION: Byte = 1
    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_PASSWORD_LENGTH = 256
    const val MAX_FILE_BYTES = 16 * 1024 * 1024
    private const val HEADER_SIZE = 4 + 1 + 16 + 12 + 16 // 49 bytes

    fun validatePassword(password: String) {
        require(password.length >= MIN_PASSWORD_LENGTH) {
            "Backup password must be at least $MIN_PASSWORD_LENGTH characters"
        }
        require(password.length <= MAX_PASSWORD_LENGTH) {
            "Backup password exceeds $MAX_PASSWORD_LENGTH characters"
        }
    }

    fun encrypt(
        jsonString: String,
        password: String,
    ): ByteArray {
        validatePassword(password)
        val compressed = deflateRaw(jsonString.toByteArray(Charsets.UTF_8))
        val rng = SecureRandom()
        val salt = ByteArray(16).also(rng::nextBytes)
        val iv = ByteArray(12).also(rng::nextBytes)
        val keyBytes = scrypt(password.toByteArray(Charsets.UTF_8), salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        val sealed = cipher.doFinal(compressed)
        require(sealed.size >= 16) { "Unexpected GCM output" }
        val ciphertextLen = sealed.size - 16
        val out = ByteArray(HEADER_SIZE + ciphertextLen)
        System.arraycopy(MAGIC, 0, out, 0, 4)
        out[4] = FORMAT_VERSION
        System.arraycopy(salt, 0, out, 5, 16)
        System.arraycopy(iv, 0, out, 21, 12)
        // Desktop layout puts 16-byte GCM auth tag immediately before ciphertext
        System.arraycopy(sealed, ciphertextLen, out, 33, 16)
        System.arraycopy(sealed, 0, out, 49, ciphertextLen)
        return out
    }

    fun decrypt(
        bytes: ByteArray,
        password: String,
    ): String {
        require(bytes.size >= HEADER_SIZE) { "Invalid or corrupted .rfacc file" }
        require(bytes.size <= MAX_FILE_BYTES) { "Backup file exceeds the 16 MB size limit" }

        val magic = bytes.copyOfRange(0, 4)
        val isV2 = magic.contentEquals(MAGIC)
        val isLegacy = magic.contentEquals(LEGACY_MAGIC)
        require(isV2 || isLegacy) { "Invalid .rfacc header magic" }

        val version = bytes[4].toInt() and 0xFF
        require(version == 1) { "Unsupported .rfacc version: $version" }
        require(password.isNotEmpty()) { "Backup password is required" }

        val salt = bytes.copyOfRange(5, 21)
        val iv = bytes.copyOfRange(21, 33)
        val tag = bytes.copyOfRange(33, 49)
        val ciphertext = bytes.copyOfRange(49, bytes.size)

        val keyBytes = scrypt(password.toByteArray(Charsets.UTF_8), salt)
        val cipherInput = ByteArray(ciphertext.size + 16)
        System.arraycopy(ciphertext, 0, cipherInput, 0, ciphertext.size)
        System.arraycopy(tag, 0, cipherInput, ciphertext.size, 16)

        val compressed =
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
                if (isV2) cipher.updateAAD(MAGIC)
                cipher.doFinal(cipherInput)
            } catch (_: Exception) {
                throw IllegalArgumentException("Incorrect backup password or damaged .rfacc file")
            }

        val inflated = inflateRawBounded(compressed, MAX_FILE_BYTES)
        return String(inflated, Charsets.UTF_8)
    }

    private fun deflateRaw(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size.coerceAtLeast(128))
            val buf = ByteArray(8192)
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                if (count > 0) out.write(buf, 0, count) else break
            }
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflateRawBounded(
        compressed: ByteArray,
        maxBytes: Int,
    ): ByteArray {
        val inflater = Inflater(true)
        try {
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        throw IllegalArgumentException("Truncated compressed .rfacc stream")
                    }
                    break
                }
                total += count
                if (total > maxBytes) {
                    throw IllegalArgumentException(".rfacc backup expands beyond allowed size")
                }
                out.write(buf, 0, count)
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    /**
     * Pure-Kotlin RFC 7914 scrypt matching Node.js `crypto.scrypt(pwd, salt, 32)` defaults:
     * N = 16384, r = 8, p = 1, dkLen = 32.
     */
    internal fun scrypt(
        password: ByteArray,
        salt: ByteArray,
        n: Int = 16384,
        r: Int = 8,
        p: Int = 1,
        dkLen: Int = 32,
    ): ByteArray {
        val blockBytes = 128 * r
        val b = pbkdf2HmacSha256SingleIter(password, salt, p * blockBytes)
        val xWords = 32 * r
        val x = IntArray(xWords)
        val tmpY = IntArray(xWords)
        val tmpB = IntArray(16)
        val v = IntArray(n * xWords)

        for (block in 0 until p) {
            val baseOff = block * blockBytes
            val bb = ByteBuffer.wrap(b, baseOff, blockBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (k in 0 until xWords) x[k] = bb.getInt()

            for (i in 0 until n) {
                System.arraycopy(x, 0, v, i * xWords, xWords)
                scryptBlockMix(x, r, tmpY, tmpB)
            }
            for (i in 0 until n) {
                val j = x[(2 * r - 1) * 16] and (n - 1)
                val vOff = j * xWords
                for (k in 0 until xWords) x[k] = x[k] xor v[vOff + k]
                scryptBlockMix(x, r, tmpY, tmpB)
            }

            val outBb = ByteBuffer.wrap(b, baseOff, blockBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (k in 0 until xWords) outBb.putInt(x[k])
        }

        return pbkdf2HmacSha256SingleIter(password, b, dkLen)
    }

    private fun pbkdf2HmacSha256SingleIter(
        password: ByteArray,
        salt: ByteArray,
        dkLen: Int,
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val out = ByteArray(dkLen)
        val blockNum = ByteArray(4)
        var offset = 0
        var counter = 1
        while (offset < dkLen) {
            blockNum[0] = (counter ushr 24).toByte()
            blockNum[1] = (counter ushr 16).toByte()
            blockNum[2] = (counter ushr 8).toByte()
            blockNum[3] = counter.toByte()
            mac.reset()
            mac.update(salt)
            mac.update(blockNum)
            val digest = mac.doFinal()
            val copyLen = minOf(digest.size, dkLen - offset)
            System.arraycopy(digest, 0, out, offset, copyLen)
            offset += copyLen
            counter++
        }
        return out
    }

    private fun scryptBlockMix(
        b: IntArray,
        r: Int,
        y: IntArray,
        x: IntArray,
    ) {
        val chunks = 2 * r
        System.arraycopy(b, (chunks - 1) * 16, x, 0, 16)
        for (i in 0 until chunks) {
            val bOff = i * 16
            for (k in 0 until 16) x[k] = x[k] xor b[bOff + k]
            salsa208(x)
            val dstChunk = if ((i and 1) == 0) i ushr 1 else r + (i ushr 1)
            System.arraycopy(x, 0, y, dstChunk * 16, 16)
        }
        System.arraycopy(y, 0, b, 0, b.size)
    }

    private fun rotl(
        a: Int,
        b: Int,
    ): Int = (a shl b) or (a ushr (32 - b))

    private fun salsa208(x: IntArray) {
        val z = x.copyOf()
        for (round in 0 until 4) {
            z[4] = z[4] xor rotl(z[0] + z[12], 7)
            z[8] = z[8] xor rotl(z[4] + z[0], 9)
            z[12] = z[12] xor rotl(z[8] + z[4], 13)
            z[0] = z[0] xor rotl(z[12] + z[8], 18)

            z[9] = z[9] xor rotl(z[5] + z[1], 7)
            z[13] = z[13] xor rotl(z[9] + z[5], 9)
            z[1] = z[1] xor rotl(z[13] + z[9], 13)
            z[5] = z[5] xor rotl(z[1] + z[13], 18)

            z[14] = z[14] xor rotl(z[10] + z[6], 7)
            z[2] = z[2] xor rotl(z[14] + z[10], 9)
            z[6] = z[6] xor rotl(z[2] + z[14], 13)
            z[10] = z[10] xor rotl(z[6] + z[2], 18)

            z[3] = z[3] xor rotl(z[15] + z[11], 7)
            z[7] = z[7] xor rotl(z[3] + z[15], 9)
            z[11] = z[11] xor rotl(z[7] + z[3], 13)
            z[15] = z[15] xor rotl(z[11] + z[7], 18)

            z[1] = z[1] xor rotl(z[0] + z[3], 7)
            z[2] = z[2] xor rotl(z[1] + z[0], 9)
            z[3] = z[3] xor rotl(z[2] + z[1], 13)
            z[0] = z[0] xor rotl(z[3] + z[2], 18)

            z[6] = z[6] xor rotl(z[5] + z[4], 7)
            z[7] = z[7] xor rotl(z[6] + z[5], 9)
            z[4] = z[4] xor rotl(z[7] + z[6], 13)
            z[5] = z[5] xor rotl(z[4] + z[7], 18)

            z[11] = z[11] xor rotl(z[10] + z[9], 7)
            z[8] = z[8] xor rotl(z[11] + z[10], 9)
            z[9] = z[9] xor rotl(z[8] + z[11], 13)
            z[10] = z[10] xor rotl(z[9] + z[8], 18)

            z[12] = z[12] xor rotl(z[15] + z[14], 7)
            z[13] = z[13] xor rotl(z[12] + z[15], 9)
            z[14] = z[14] xor rotl(z[13] + z[12], 13)
            z[15] = z[15] xor rotl(z[14] + z[13], 18)
        }
        for (i in 0 until 16) x[i] += z[i]
    }
}

object RfaccThemeBridge {
    fun desktopPresetFromAndroid(presetId: String): String =
        when (presetId) {
            HelioxThemePreset.LIQUID_DARK_PURPLE.id -> "liquid-dark-purple"
            HelioxThemePreset.CRIMSON_NIGHT.id -> "crimson-night"
            HelioxThemePreset.AMOLED_PURE.id -> "amoled-pure"
            HelioxThemePreset.DYNAMIC_ALBUM_ACCENT.id -> "dynamic-album"
            HelioxThemePreset.OBSIDIAN_EMERALD.id -> "obsidian-emerald"
            HelioxThemePreset.SOLAR_AMBER.id -> "solar-amber"
            else -> "liquid-dark-purple"
        }

    fun androidPresetFromDesktop(desktopId: String): HelioxThemePreset? =
        when (desktopId.trim().lowercase()) {
            "liquid-dark-purple", "void-nebula", "royal-violet" -> HelioxThemePreset.LIQUID_DARK_PURPLE
            "crimson-night", "cyber-crimson", "blood-moon" -> HelioxThemePreset.CRIMSON_NIGHT
            "amoled-pure", "oled-midnight" -> HelioxThemePreset.AMOLED_PURE
            "dynamic-album" -> HelioxThemePreset.DYNAMIC_ALBUM_ACCENT
            "obsidian-emerald", "ocean-glass", "ocean-deep" -> HelioxThemePreset.OBSIDIAN_EMERALD
            "solar-amber" -> HelioxThemePreset.SOLAR_AMBER
            else -> null
        }

    fun desktopSurfaceFromAndroid(style: UiSurfaceStyle): String =
        when (style) {
            UiSurfaceStyle.MATTE -> "matte"
            UiSurfaceStyle.GLOSSY -> "glossy"
            UiSurfaceStyle.LIQUID_GLASS -> "liquid-glass"
        }

    fun androidSurfaceFromDesktop(raw: String): UiSurfaceStyle? =
        when (raw.trim().lowercase()) {
            "matte" -> UiSurfaceStyle.MATTE
            "glossy" -> UiSurfaceStyle.GLOSSY
            "liquid-glass" -> UiSurfaceStyle.LIQUID_GLASS
            else -> null
        }
}

object RfaccAccountSyncRepository {
    suspend fun exportToUri(
        context: Context,
        database: MusicDatabase,
        uri: Uri,
        password: String,
    ): RfaccImportSummary =
        withContext(Dispatchers.IO) {
            val likedSongs = database.likedSongsByCreateDateAsc().first()
            val playlists = database.playlistsByCreateDateAsc().first()

            val favArray = JSONArray()
            for (song in likedSongs) {
                favArray.put(songToDesktopJson(song.song.id, song.song.title, song.artists.joinToString(", ") { it.name }, song.song.albumName.orEmpty(), song.song.duration, song.song.thumbnailUrl.orEmpty(), song.song.isLocal))
            }

            val plArray = JSONArray()
            var totalTracks = 0
            for (pl in playlists) {
                val tracks = database.playlistSongs(pl.playlist.id).first()
                val tracksJson = JSONArray()
                for (item in tracks) {
                    val s = item.song
                    tracksJson.put(
                        songToDesktopJson(
                            id = s.song.id,
                            title = s.song.title,
                            artist = s.artists.joinToString(", ") { it.name },
                            album = s.song.albumName.orEmpty(),
                            duration = s.song.duration,
                            thumbnail = s.song.thumbnailUrl.orEmpty(),
                            isLocal = s.song.isLocal,
                        ),
                    )
                    totalTracks++
                }
                plArray.put(
                    JSONObject().apply {
                        put("id", pl.playlist.id)
                        put("name", pl.playlist.name)
                        if (!pl.playlist.thumbnailUrl.isNullOrBlank()) put("cover", pl.playlist.thumbnailUrl)
                        put("tracks", tracksJson)
                    },
                )
            }

            val prefs = context.dataStore.data.first()
            val activePreset =
                HelioxThemePresets.resolveActive(
                    dynamicTheme = prefs[DynamicThemeKey] ?: false,
                    pureBlack = prefs[PureBlackKey] ?: false,
                    customThemeColorValue = prefs[CustomThemeColorKey].orEmpty(),
                    useDarkTheme = true,
                )
            val surfaceStyle =
                runCatching {
                    prefs[UiSurfaceStyleKey]?.let(UiSurfaceStyle::valueOf)
                }.getOrNull() ?: UiSurfaceStyle.LIQUID_GLASS

            val desktopPreset = activePreset?.let { RfaccThemeBridge.desktopPresetFromAndroid(it.id) } ?: "liquid-dark-purple"
            val desktopSurface = RfaccThemeBridge.desktopSurfaceFromAndroid(surfaceStyle)

            val storageDump =
                JSONObject().apply {
                    put("devsize_favorites", favArray.toString())
                    put("devsize_playlists", plArray.toString())
                    put("vengeance_active_theme_preset", desktopPreset)
                    put("vengeance_surface_style", desktopSurface)
                    put("vengeance_amoled", if (activePreset == HelioxThemePreset.AMOLED_PURE) "1" else "0")
                    put("vengeance_theme_mode", if (activePreset == HelioxThemePreset.DYNAMIC_ALBUM_ACCENT) "auto" else "dark")
                }

            val rootPayload =
                JSONObject().apply {
                    put("app", "Vengeance")
                    put("version", "1.0")
                    put("exportedAt", System.currentTimeMillis())
                    put("sourcePlatform", "android")
                    put("localStorage", storageDump)
                }

            val encryptedBytes = RfaccCrypto.encrypt(rootPayload.toString(), password)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(encryptedBytes)
                stream.flush()
            } ?: throw IllegalStateException("Could not open destination file for writing")

            RfaccImportSummary(
                importedPlaylists = playlists.size,
                importedLikedSongs = likedSongs.size,
                importedTracks = totalTracks,
                themeApplied = true,
            )
        }

    suspend fun importFromUri(
        context: Context,
        database: MusicDatabase,
        uri: Uri,
        password: String,
    ): RfaccImportSummary =
        withContext(Dispatchers.IO) {
            val bytes =
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read == -1) break
                        total += read
                        require(total <= RfaccCrypto.MAX_FILE_BYTES) {
                            "Backup file exceeds 16 MB size limit"
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: throw IllegalStateException("Could not open .rfacc file")

            val jsonText = RfaccCrypto.decrypt(bytes, password)
            val root =
                runCatching { JSONObject(jsonText) }.getOrElse {
                    throw IllegalArgumentException("Decrypted .rfacc payload is not valid JSON")
                }
            val store = root.optJSONObject("localStorage") ?: root

            val favArray = parseEmbeddedJsonArray(store.optString("devsize_favorites", "[]"), "devsize_favorites")
            val plArray = parseEmbeddedJsonArray(store.optString("devsize_playlists", "[]"), "devsize_playlists")

            var likedCount = 0
            var playlistCount = 0
            var trackCount = 0
            val now = LocalDateTime.now()

            database.withTransaction {
                for (i in 0 until favArray.length()) {
                    val obj = favArray.optJSONObject(i) ?: continue
                    val songId = ensureSongInDb(database, obj, liked = true, now = now) ?: continue
                    if (songId.isNotBlank()) likedCount++
                }

                for (i in 0 until plArray.length()) {
                    val plObj = plArray.optJSONObject(i) ?: continue
                    val name = plObj.optString("name").trim()
                    if (name.isBlank()) continue
                    val plId = plObj.optString("id").trim().ifBlank { PlaylistEntity.generatePlaylistId() }
                    val cover = plObj.optString("cover").trim().takeIf { it.isNotBlank() }

                    insert(
                        PlaylistEntity(
                            id = plId,
                            name = name,
                            thumbnailUrl = cover,
                            createdAt = now,
                            lastUpdateTime = now,
                            bookmarkedAt = now,
                            isEditable = true,
                        ),
                    )
                    playlistCount++

                    val tracks = plObj.optJSONArray("tracks") ?: continue
                    val existingMaps = getPlaylistSongs(plId).map { it.map.songId }.toHashSet()
                    var pos = existingMaps.size
                    for (tIdx in 0 until tracks.length()) {
                        val tObj = tracks.optJSONObject(tIdx) ?: continue
                        val songId = ensureSongInDb(database, tObj, liked = false, now = now) ?: continue
                        if (!existingMaps.contains(songId)) {
                            insert(
                                PlaylistSongMap(
                                    playlistId = plId,
                                    songId = songId,
                                    position = pos++,
                                ),
                            )
                            existingMaps += songId
                            trackCount++
                        }
                    }
                }
            }

            var themeApplied = false
            val desktopPreset = store.optString("vengeance_active_theme_preset", "")
            val desktopSurface = store.optString("vengeance_surface_style", "")
            val mappedPreset = RfaccThemeBridge.androidPresetFromDesktop(desktopPreset)
            val mappedSurface = RfaccThemeBridge.androidSurfaceFromDesktop(desktopSurface)
            if (mappedPreset != null || mappedSurface != null) {
                context.dataStore.edit { prefs ->
                    mappedPreset?.let { preset ->
                        if (preset.usesDynamicAlbumAccent) {
                            prefs[DynamicThemeKey] = true
                            prefs[PureBlackKey] = false
                        } else {
                            prefs[DynamicThemeKey] = false
                            prefs[RandomThemeOnStartupKey] = false
                            prefs[CustomThemeColorKey] = preset.id
                            prefs[PureBlackKey] = preset.usesPureBlack
                            prefs[DarkModeKey] = DarkMode.ON.name
                        }
                    }
                    mappedSurface?.let { style ->
                        prefs[UiSurfaceStyleKey] = style.name
                    }
                }
                themeApplied = true
            }

            RfaccImportSummary(
                importedPlaylists = playlistCount,
                importedLikedSongs = likedCount,
                importedTracks = trackCount,
                themeApplied = themeApplied,
            )
        }

    private fun parseEmbeddedJsonArray(
        raw: String,
        fieldName: String,
    ): JSONArray {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return JSONArray()
        return runCatching { JSONArray(trimmed) }.getOrElse {
            throw IllegalArgumentException("Corrupted $fieldName array inside .rfacc file")
        }
    }

    private fun songToDesktopJson(
        id: String,
        title: String,
        artist: String,
        album: String,
        duration: Int,
        thumbnail: String,
        isLocal: Boolean,
    ): JSONObject =
        JSONObject().apply {
            put("id", id)
            put("title", title)
            put("artist", artist)
            if (album.isNotBlank()) put("album", album)
            if (duration > 0) put("duration", duration)
            if (thumbnail.isNotBlank()) {
                put("thumbnail", thumbnail)
                put("cover", thumbnail)
            }
            put("platform", if (isLocal) "local" else "youtube")
        }

    private suspend fun ensureSongInDb(
        db: MusicDatabase,
        obj: JSONObject,
        liked: Boolean,
        now: LocalDateTime,
    ): String? {
        val id = obj.optString("id").trim()
        val title = obj.optString("title").trim()
        if (id.isBlank() || title.isBlank()) return null
        val duration = obj.optInt("duration", -1)
        val thumb = obj.optString("cover").ifBlank { obj.optString("thumbnail") }.trim().takeIf { it.isNotBlank() }
        val albumName = obj.optString("album").trim().takeIf { it.isNotBlank() }
        val isLocal = obj.optString("platform").equals("local", ignoreCase = true)

        val inserted =
            db.insert(
                SongEntity(
                    id = id,
                    title = title,
                    duration = duration,
                    thumbnailUrl = thumb,
                    albumName = albumName,
                    liked = liked,
                    likedDate = if (liked) now else null,
                    inLibrary = now,
                    isLocal = isLocal,
                ),
            )
        if (inserted == -1L && liked) {
            val existing = db.song(id).first()?.song
            if (existing != null && !existing.liked) {
                db.update(
                    existing.copy(
                        liked = true,
                        likedDate = existing.likedDate ?: now,
                        inLibrary = existing.inLibrary ?: now,
                    ),
                )
            }
        }

        val artistRaw = obj.optString("artist").trim()
        if (artistRaw.isNotBlank()) {
            val names =
                artistRaw
                    .split(",", "&")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
            names.forEachIndexed { idx, artistName ->
                val existing = db.artistByName(artistName)
                val artistId =
                    existing?.id ?: ArtistEntity.generateArtistId().also { newId ->
                        db.insertArtistEntity(ArtistEntity(id = newId, name = artistName))
                    }
                db.insert(SongArtistMap(songId = id, artistId = artistId, position = idx))
            }
        }
        return id
    }
}
