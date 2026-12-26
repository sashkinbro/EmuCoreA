// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.xmb

import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Demuxes and decodes PSP ICON1.PMF animated icons (MPEG-PS / H.264 AVC, 144x80 @ 29.97 fps)
 * using Android's MediaCodec and streams RGBA frames to the native XMB renderer.
 */
object XmbIconVideoPlayer {
    private const val TAG = "XmbIconVideo"
    private const val FRAME_INTERVAL_NS = 33_366_667L // 29.97 fps
    private const val FRAME_DURATION_US = 33_367L
    private const val DEFAULT_WIDTH = 144
    private const val DEFAULT_HEIGHT = 80

    private val generation = AtomicInteger(0)

    @Volatile
    private var currentPath: String? = null

    @Volatile
    private var currentGameIndex: Int = -1

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "XmbIconVideoDecoder").apply {
            priority = Thread.NORM_PRIORITY
            isDaemon = true
        }
    }

    fun play(gameIndex: Int, pmfPath: String?) {
        if (gameIndex < 0 || pmfPath.isNullOrBlank() || !File(pmfPath).isFile) {
            stop()
            return
        }
        if (currentGameIndex == gameIndex && currentPath == pmfPath) {
            return
        }
        val gen = generation.incrementAndGet()
        currentGameIndex = gameIndex
        currentPath = pmfPath
        XmbNative.nativeClearIconVideo()
        executor.execute { decodeLoop(gameIndex, pmfPath, gen) }
    }

    fun stop() {
        generation.incrementAndGet()
        currentGameIndex = -1
        currentPath = null
        XmbNative.nativeClearIconVideo()
    }

    internal data class ParsedPmf(
        val sps: ByteArray,
        val pps: ByteArray,
        val accessUnits: List<ByteArray>,
    )

    internal fun parsePmf(bytes: ByteArray): ParsedPmf? {
        if (bytes.size < 0x10) return null
        if (bytes[0] != 'P'.code.toByte() || bytes[1] != 'S'.code.toByte() ||
            bytes[2] != 'M'.code.toByte() || bytes[3] != 'F'.code.toByte()
        ) {
            return null
        }
        val streamOffset = readU32BE(bytes, 8).coerceIn(0, bytes.size)
        val rawStreamSize = readU32BE(bytes, 12)
        val streamEnd = if (rawStreamSize > 0 && streamOffset + rawStreamSize <= bytes.size) {
            streamOffset + rawStreamSize
        } else {
            bytes.size
        }
        if (streamOffset >= streamEnd) return null

        val annexB = extractVideoElementaryStream(bytes, streamOffset, streamEnd)
        if (annexB.isEmpty()) return null
        return splitAccessUnits(annexB)
    }

    private fun extractVideoElementaryStream(bytes: ByteArray, start: Int, end: Int): ByteArray {
        val out = ByteArrayOutputStream(end - start)
        var pos = start
        while (pos + 4 <= end) {
            if (bytes[pos] == 0.toByte() && bytes[pos + 1] == 0.toByte() && bytes[pos + 2] == 1.toByte()) {
                val streamId = bytes[pos + 3].toInt() and 0xFF
                when {
                    streamId == 0xBA -> {
                        // MPEG-2 pack header: 14 bytes + stuffing length
                        if (pos + 14 > end) break
                        val stuffing = bytes[pos + 13].toInt() and 0x07
                        pos += 14 + stuffing
                    }
                    streamId == 0xB9 -> {
                        // MPEG program end code
                        break
                    }
                    streamId in 0xE0..0xEF -> {
                        if (pos + 6 > end) break
                        val pesLen = readU16BE(bytes, pos + 4)
                        val packetEnd = if (pesLen == 0) end else minOf(end, pos + 6 + pesLen)
                        if (pos + 9 <= packetEnd && (bytes[pos + 6].toInt() and 0xC0) == 0x80) {
                            val headerDataLen = bytes[pos + 8].toInt() and 0xFF
                            val payloadStart = pos + 9 + headerDataLen
                            if (payloadStart < packetEnd) {
                                out.write(bytes, payloadStart, packetEnd - payloadStart)
                            }
                        }
                        pos = packetEnd
                    }
                    streamId == 0xBB || streamId == 0xBC || streamId == 0xBD ||
                        streamId == 0xBE || streamId == 0xBF || streamId in 0xC0..0xDF -> {
                        if (pos + 6 > end) break
                        val pesLen = readU16BE(bytes, pos + 4)
                        pos = if (pesLen == 0) pos + 4 else minOf(end, pos + 6 + pesLen)
                    }
                    else -> {
                        pos += 1
                    }
                }
            } else {
                pos += 1
            }
        }
        return out.toByteArray()
    }

    private fun splitAccessUnits(stream: ByteArray): ParsedPmf? {
        val nalStarts = ArrayList<Int>()
        var i = 0
        while (i + 3 < stream.size) {
            if (stream[i] == 0.toByte() && stream[i + 1] == 0.toByte()) {
                if (stream[i + 2] == 1.toByte()) {
                    nalStarts.add(i)
                    i += 3
                    continue
                } else if (i + 3 < stream.size && stream[i + 2] == 0.toByte() && stream[i + 3] == 1.toByte()) {
                    nalStarts.add(i)
                    i += 4
                    continue
                }
            }
            i++
        }
        if (nalStarts.isEmpty()) return null

        var sps: ByteArray? = null
        var pps: ByteArray? = null
        val accessUnits = ArrayList<ByteArray>()
        val currentAu = ByteArrayOutputStream()
        var currentHasSlice = false

        fun flushAu() {
            if (currentHasSlice && currentAu.size() > 0) {
                accessUnits.add(currentAu.toByteArray())
            }
            currentAu.reset()
            currentHasSlice = false
        }

        for (n in nalStarts.indices) {
            val start = nalStarts[n]
            val end = if (n + 1 < nalStarts.size) nalStarts[n + 1] else stream.size
            val prefixLen = if (stream[start + 2] == 1.toByte()) 3 else 4
            val nalHeaderPos = start + prefixLen
            if (nalHeaderPos >= end) continue
            val nalType = stream[nalHeaderPos].toInt() and 0x1F

            when (nalType) {
                7 -> { // SPS
                    if (currentHasSlice) flushAu()
                    if (sps == null) sps = withFourByteStartCode(stream, nalHeaderPos, end)
                    currentAu.write(0); currentAu.write(0); currentAu.write(0); currentAu.write(1)
                    currentAu.write(stream, nalHeaderPos, end - nalHeaderPos)
                }
                8 -> { // PPS
                    if (currentHasSlice) flushAu()
                    if (pps == null) pps = withFourByteStartCode(stream, nalHeaderPos, end)
                    currentAu.write(0); currentAu.write(0); currentAu.write(0); currentAu.write(1)
                    currentAu.write(stream, nalHeaderPos, end - nalHeaderPos)
                }
                9 -> { // Access Unit Delimiter
                    if (currentHasSlice) flushAu()
                }
                1, 5 -> { // Non-IDR or IDR slice
                    val isFirstMbZero = nalHeaderPos + 1 < end && (stream[nalHeaderPos + 1].toInt() and 0x80) != 0
                    if (currentHasSlice && isFirstMbZero) {
                        flushAu()
                    }
                    currentAu.write(0); currentAu.write(0); currentAu.write(0); currentAu.write(1)
                    currentAu.write(stream, nalHeaderPos, end - nalHeaderPos)
                    currentHasSlice = true
                }
                6 -> { // SEI
                    if (currentHasSlice) flushAu()
                    currentAu.write(0); currentAu.write(0); currentAu.write(0); currentAu.write(1)
                    currentAu.write(stream, nalHeaderPos, end - nalHeaderPos)
                }
            }
        }
        flushAu()

        val resolvedSps = sps ?: return null
        val resolvedPps = pps ?: return null
        if (accessUnits.isEmpty()) return null
        return ParsedPmf(resolvedSps, resolvedPps, accessUnits)
    }

    private fun withFourByteStartCode(src: ByteArray, nalStart: Int, nalEnd: Int): ByteArray {
        val len = nalEnd - nalStart
        val out = ByteArray(4 + len)
        out[0] = 0; out[1] = 0; out[2] = 0; out[3] = 1
        System.arraycopy(src, nalStart, out, 4, len)
        return out
    }

    private fun decodeLoop(gameIndex: Int, pmfPath: String, gen: Int) {
        if (generation.get() != gen) return
        val bytes = runCatching { File(pmfPath).readBytes() }.getOrNull() ?: return
        if (generation.get() != gen) return
        val parsed = parsePmf(bytes)
        if (parsed == null) {
            Log.w(TAG, "could not parse ICON1.PMF: $pmfPath")
            return
        }

        var codec: MediaCodec? = null
        try {
            val format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                DEFAULT_WIDTH,
                DEFAULT_HEIGHT,
            ).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(parsed.sps))
                setByteBuffer("csd-1", ByteBuffer.wrap(parsed.pps))
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
                )
            }
            codec = createAvcDecoder(DEFAULT_WIDTH, DEFAULT_HEIGHT)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var rgbaBuf = ByteArray(DEFAULT_WIDTH * DEFAULT_HEIGHT * 4)
            var nextFrameNs = System.nanoTime()

            while (generation.get() == gen) {
                var inputIndex = 0
                var inputEosSent = false
                var outputEos = false
                var ptsIndex = 0L

                while (generation.get() == gen && !outputEos) {
                    if (!inputEosSent) {
                        val inBufId = codec.dequeueInputBuffer(5_000L)
                        if (inBufId >= 0) {
                            val inBuf = codec.getInputBuffer(inBufId)
                            if (inBuf != null) {
                                inBuf.clear()
                                if (inputIndex < parsed.accessUnits.size) {
                                    val au = parsed.accessUnits[inputIndex++]
                                    if (au.size <= inBuf.capacity()) {
                                        inBuf.put(au)
                                        codec.queueInputBuffer(
                                            inBufId,
                                            0,
                                            au.size,
                                            ptsIndex * FRAME_DURATION_US,
                                            0,
                                        )
                                        ptsIndex++
                                    } else {
                                        codec.queueInputBuffer(inBufId, 0, 0, 0L, 0)
                                    }
                                } else {
                                    codec.queueInputBuffer(
                                        inBufId,
                                        0,
                                        0,
                                        ptsIndex * FRAME_DURATION_US,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                    )
                                    inputEosSent = true
                                }
                            }
                        }
                    }

                    val outBufId = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outBufId >= 0) {
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputEos = true
                        }
                        if (bufferInfo.size > 0 && generation.get() == gen) {
                            val image = runCatching { codec.getOutputImage(outBufId) }.getOrNull()
                            if (image != null) {
                                try {
                                    val crop = image.cropRect
                                    val w = crop.width()
                                    val h = crop.height()
                                    if (w > 0 && h > 0) {
                                        val needed = w * h * 4
                                        if (rgbaBuf.size != needed) {
                                            rgbaBuf = ByteArray(needed)
                                        }
                                        yuv420ImageToRgba(image, rgbaBuf)
                                        val now = System.nanoTime()
                                        val waitNs = nextFrameNs - now
                                        if (waitNs > 1_000_000L) {
                                            try {
                                                Thread.sleep(waitNs / 1_000_000L, (waitNs % 1_000_000L).toInt())
                                            } catch (_: InterruptedException) {
                                                return
                                            }
                                        }
                                        nextFrameNs = maxOf(System.nanoTime(), nextFrameNs + FRAME_INTERVAL_NS)
                                        if (generation.get() == gen) {
                                            XmbNative.nativeUpdateIconVideoFrame(gameIndex, rgbaBuf, w, h)
                                        }
                                    }
                                } finally {
                                    image.close()
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outBufId, false)
                    }
                }

                if (generation.get() == gen) {
                    codec.flush()
                }
            }
        } catch (error: Throwable) {
            Log.w(TAG, "ICON1.PMF playback failed for $pmfPath", error)
        } finally {
            val _ = runCatching { codec?.stop() }
            val _ = runCatching { codec?.release() }
        }
    }

    private fun yuv420ImageToRgba(image: Image, outRgba: ByteArray) {
        val crop = image.cropRect
        val width = crop.width()
        val height = crop.height()
        val planes = image.planes
        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        val cropLeft = crop.left
        val cropTop = crop.top
        var dst = 0

        for (row in 0 until height) {
            val yRowOffset = (cropTop + row) * yRowStride + cropLeft * yPixelStride
            val uvRow = (cropTop + row) shr 1
            val uRowOffset = uvRow * uRowStride + (cropLeft shr 1) * uPixelStride
            val vRowOffset = uvRow * vRowStride + (cropLeft shr 1) * vPixelStride

            for (col in 0 until width) {
                val yVal = (yBuf.get(yRowOffset + col * yPixelStride).toInt() and 0xFF) - 16
                val uvCol = col shr 1
                val uVal = (uBuf.get(uRowOffset + uvCol * uPixelStride).toInt() and 0xFF) - 128
                val vVal = (vBuf.get(vRowOffset + uvCol * vPixelStride).toInt() and 0xFF) - 128

                val y1192 = 1192 * maxOf(0, yVal)
                var r = (y1192 + 1634 * vVal) shr 10
                var g = (y1192 - 833 * vVal - 400 * uVal) shr 10
                var b = (y1192 + 2066 * uVal) shr 10

                if (r < 0) r = 0 else if (r > 255) r = 255
                if (g < 0) g = 0 else if (g > 255) g = 255
                if (b < 0) b = 0 else if (b > 255) b = 255

                outRgba[dst++] = r.toByte()
                outRgba[dst++] = g.toByte()
                outRgba[dst++] = b.toByte()
                outRgba[dst++] = 0xFF.toByte()
            }
        }
    }

    private fun createAvcDecoder(width: Int, height: Int): MediaCodec {
        val candidates = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
            !info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
        }
        val softwareFirst = candidates.sortedBy { info ->
            val isSoft = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isSoftwareOnly
            } else {
                info.name.startsWith("c2.android.", ignoreCase = true) ||
                    info.name.startsWith("OMX.google.", ignoreCase = true)
            }
            if (isSoft) 0 else 1
        }
        for (info in softwareFirst) {
            val caps = runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC) }.getOrNull()
            val supported = caps?.videoCapabilities?.isSizeSupported(width, height) ?: true
            if (supported) {
                val _ = runCatching { return MediaCodec.createByCodecName(info.name) }
            }
        }
        return MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    }

    private fun readU16BE(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

    private fun readU32BE(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}
