/*
 * Copyright (c) 2026 OneLiteFeather
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.reposilite.console

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI

/**
 * A minimal WebSocket client on a plain [Socket]. Unlike the JDK client it reports the end of the TCP stream directly,
 * so a server that drops the connection without a close handshake is seen as end of stream. Supports one text frame in
 * each direction and fails on any other frame type. A read that gets no bytes within [TIMEOUT_MILLIS] throws.
 */
internal class RawConsoleSocket(uri: URI) : AutoCloseable {

    private val socket = Socket().apply {
        soTimeout = TIMEOUT_MILLIS
        connect(InetSocketAddress(uri.host, uri.port), TIMEOUT_MILLIS)
    }
    private val input = DataInputStream(socket.getInputStream())
    private val output: OutputStream = socket.getOutputStream()

    init {
        output.write(
            (
                "GET ${uri.rawPath} HTTP/1.1\r\n" +
                    "Host: ${uri.host}:${uri.port}\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: $HANDSHAKE_KEY\r\n" +
                    "Sec-WebSocket-Version: 13\r\n" +
                    "\r\n"
                ).toByteArray(Charsets.US_ASCII)
        )
        output.flush()
        val status = readLine()
        check(status.startsWith("HTTP/1.1 101")) { "expected a websocket upgrade, got: $status" }
        while (readLine().isNotEmpty()) {
            // skip the remaining response headers
        }
    }

    /** Sends one masked text frame. */
    fun send(text: String) {
        val payload = text.toByteArray(Charsets.UTF_8)
        val header = ByteArrayOutputStream()
        header.write(0x81)
        when {
            payload.size < 126 -> header.write(0x80 or payload.size)
            payload.size <= 0xFFFF -> {
                header.write(0x80 or 126)
                header.write(payload.size shr 8)
                header.write(payload.size and 0xFF)
            }
            else -> error("payload of ${payload.size} bytes is too long for this helper")
        }
        header.write(MASK)
        header.write(payload.mapIndexed { index, byte -> byte.toInt() xor MASK[index % MASK.size].toInt() }.map { it.toByte() }.toByteArray())
        output.write(header.toByteArray())
        output.flush()
    }

    /** Reads the next frame, which must be an unmasked, unfragmented text frame. */
    fun receiveText(): String {
        val first = input.readUnsignedByte()
        val second = input.readUnsignedByte()
        check(first == 0x81) { "expected a final text frame, got first byte 0x${first.toString(16)}" }
        check(second and 0x80 == 0) { "server frame must not be masked" }
        val length = when (val short = second and 0x7F) {
            126 -> input.readUnsignedShort()
            127 -> error("64 bit frame lengths are not expected")
            else -> short
        }
        val payload = ByteArray(length)
        input.readFully(payload)
        return String(payload, Charsets.UTF_8)
    }

    /** Asserts that the server ends the stream. Any further frame fails, and a read timeout or reset throws. */
    fun awaitEndOfStream() {
        val next = input.read()
        check(next == -1) { "expected the server to close the connection, but it sent another byte: $next" }
    }

    override fun close() {
        socket.close()
    }

    private fun readLine(): String {
        val line = StringBuilder()
        while (true) {
            val byte = input.read()
            check(byte != -1) { "stream ended during the handshake: $line" }
            if (byte == '\n'.code) return line.toString().removeSuffix("\r")
            line.append(byte.toChar())
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000
        const val HANDSHAKE_KEY = "dGhlIHNhbXBsZSBub25jZQ=="
        val MASK = byteArrayOf(0x37, 0xfa.toByte(), 0x21, 0x3d)
    }

}
