/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.lyrics.localmedia

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.Charset

/**
 * Pure-Kotlin embedded audio lyrics extractor for local files:
 * - MP3 ID3v2 `USLT` / `SYLT`
 * - M4A / MP4 `©lyr` atom
 * - FLAC / Ogg Vorbis `LYRICS` / `UNSYNCEDLYRICS` comment tags
 */
object EmbeddedLyricsExtractor {
    suspend fun extract(pathOrUri: String): String? = withContext(Dispatchers.IO) {
        val file = File(pathOrUri.removePrefix("file://"))
        if (!file.exists() || !file.isFile || !file.canRead()) return@withContext null
        runCatching {
            when (file.extension.lowercase()) {
                "mp3" -> extractId3v2Lyrics(file)
                "m4a", "mp4", "aac" -> extractMp4Lyrics(file)
                "flac" -> extractFlacVorbisLyrics(file)
                else -> extractId3v2Lyrics(file) ?: extractMp4Lyrics(file) ?: extractFlacVorbisLyrics(file)
            }?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun extractId3v2Lyrics(file: File): String? = RandomAccessFile(file, "r").use { raf ->
        if (raf.length() < 10) return null
        val header = ByteArray(10)
        raf.readFully(header)
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return null
        val version = header[3].toInt() and 0xFF
        val tagSize = syncSafeInt(header, 6)
        val endOffset = (10L + tagSize).coerceAtMost(raf.length())

        while (raf.filePointer + 10 < endOffset) {
            val fh = ByteArray(10)
            raf.readFully(fh)
            val frameId = String(fh, 0, 4, Charsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break
            val frameSize = if (version >= 4) syncSafeInt(fh, 4) else ByteBuffer.wrap(fh, 4, 4).int
            if (frameSize <= 0 || raf.filePointer + frameSize > endOffset) break

            if (frameId == "USLT") {
                val payload = ByteArray(frameSize)
                raf.readFully(payload)
                if (payload.size > 4) {
                    val encoding = payload[0].toInt() and 0xFF
                    val charset = id3Charset(encoding)
                    val bodyStart = skipNullTerminated(payload, 4, encoding == 1 || encoding == 2)
                    if (bodyStart < payload.size) {
                        return String(payload, bodyStart, payload.size - bodyStart, charset).trim('\u0000', ' ')
                    }
                }
            } else {
                raf.seek(raf.filePointer + frameSize)
            }
        }
        null
    }

    private fun extractMp4Lyrics(file: File): String? {
        val maxRead = file.length().coerceAtMost(2 * 1024 * 1024L).toInt()
        val bytes = ByteArray(maxRead)
        file.inputStream().use { it.read(bytes) }
        val marker = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
        val idx = indexOfBytes(bytes, marker)
        if (idx < 0) return null
        val dataMarker = "data".toByteArray(Charsets.ISO_8859_1)
        val dataIdx = indexOfBytes(bytes, dataMarker, idx + 4)
        if (dataIdx < 4 || dataIdx + 12 >= bytes.size) return null
        val atomSize = ByteBuffer.wrap(bytes, dataIdx - 4, 4).int
        val textLen = atomSize - 16
        val textStart = dataIdx + 12
        if (textLen <= 0 || textStart + textLen > bytes.size) return null
        return String(bytes, textStart, textLen, Charsets.UTF_8)
    }

    private fun extractFlacVorbisLyrics(file: File): String? = RandomAccessFile(file, "r").use { raf ->
        if (raf.length() < 8) return null
        val magic = ByteArray(4)
        raf.readFully(magic)
        if (String(magic, Charsets.ISO_8859_1) != "fLaC") return null
        while (raf.filePointer + 4 < raf.length()) {
            val b0 = raf.read()
            val isLast = (b0 and 0x80) != 0
            val blockType = b0 and 0x7F
            val len = (raf.read() shl 16) or (raf.read() shl 8) or raf.read()
            if (len < 0 || raf.filePointer + len > raf.length()) break
            if (blockType == 4) {
                val block = ByteArray(len)
                raf.readFully(block)
                return parseVorbisCommentLyrics(block)
            } else {
                raf.seek(raf.filePointer + len)
            }
            if (isLast) break
        }
        null
    }

    private fun parseVorbisCommentLyrics(block: ByteArray): String? {
        var pos = 0
        if (block.size < 8) return null
        val vendorLen = leInt(block, pos); pos += 4 + vendorLen
        if (pos + 4 > block.size) return null
        val count = leInt(block, pos); pos += 4
        for (i in 0 until count) {
            if (pos + 4 > block.size) break
            val commentLen = leInt(block, pos); pos += 4
            if (commentLen < 0 || pos + commentLen > block.size) break
            val entry = String(block, pos, commentLen, Charsets.UTF_8)
            pos += commentLen
            val eq = entry.indexOf('=')
            if (eq > 0) {
                val key = entry.substring(0, eq).uppercase()
                if (key == "LYRICS" || key == "UNSYNCEDLYRICS" || key == "SYNCEDLYRICS") {
                    return entry.substring(eq + 1)
                }
            }
        }
        return null
    }

    private fun syncSafeInt(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0x7F) shl 21) or
            ((b[offset + 1].toInt() and 0x7F) shl 14) or
            ((b[offset + 2].toInt() and 0x7F) shl 7) or
            (b[offset + 3].toInt() and 0x7F)

    private fun leInt(b: ByteArray, offset: Int): Int =
        (b[offset].toInt() and 0xFF) or
            ((b[offset + 1].toInt() and 0xFF) shl 8) or
            ((b[offset + 2].toInt() and 0xFF) shl 16) or
            ((b[offset + 3].toInt() and 0xFF) shl 24)

    private fun id3Charset(code: Int): Charset = when (code) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    private fun skipNullTerminated(bytes: ByteArray, start: Int, twoByteNull: Boolean): Int {
        var i = start
        while (i < bytes.size) {
            if (twoByteNull) {
                if (i + 1 < bytes.size && bytes[i] == 0.toByte() && bytes[i + 1] == 0.toByte()) return i + 2
                i += 2
            } else {
                if (bytes[i] == 0.toByte()) return i + 1
                i++
            }
        }
        return bytes.size
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, start: Int = 0): Int {
        outer@ for (i in start..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
