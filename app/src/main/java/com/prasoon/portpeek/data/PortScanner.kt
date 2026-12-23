package com.prasoon.portpeek.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

interface PortFinder {
    /** Whether wireless debugging is listening on [port]. */
    suspend fun isAdb(port: Int): Boolean

    /** Null if nothing was found within [timeoutMs]. */
    suspend fun find(timeoutMs: Long): Int?
}

/**
 * Finds the port by trying this phone's own ports.
 *
 * The phone also advertises the port over mDNS, but NsdManager can't be used for this: on Android 12
 * the system stops its mDNS daemon soon after a search ends, which drops adb's advertisement until
 * wireless debugging is next toggled.
 *
 * @param ports The system picks a random high port. The exact range varies by phone.
 */
class PortScanner(private val ports: IntRange = 30_000..65_535) : PortFinder {

    override suspend fun isAdb(port: Int) = withContext(Dispatchers.IO) { answersAsAdb(port) }

    override suspend fun find(timeoutMs: Long): Int? = withTimeoutOrNull(timeoutMs) {
        // More than one pass, because adb takes a moment to start after being switched on
        var port = scan()
        while (port == null) {
            delay(200)
            port = scan()
        }
        port
    }

    private suspend fun scan(): Int? {
        val next = AtomicInteger(ports.first)
        val found = AtomicInteger(0)
        coroutineScope {
            repeat(SCANNERS) {
                launch(Dispatchers.IO) {
                    while (isActive && found.get() == 0) {
                        val port = next.getAndIncrement()
                        if (port > ports.last) break
                        if (answersAsAdb(port)) found.set(port)
                    }
                }
            }
        }
        return found.get().takeIf { it != 0 }
    }

    /** Says hello as an adb client. Only wireless debugging answers by asking to switch to TLS. */
    private fun answersAsAdb(port: Int): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(LOOPBACK, port), 200)
            socket.soTimeout = 500
            socket.getOutputStream().write(HELLO)
            val reply = ByteArray(4)
            DataInputStream(socket.getInputStream()).readFully(reply)
            String(reply, Charsets.US_ASCII) == "STLS"
        }
    } catch (e: IOException) {
        false // Closed, or something else
    }

    private companion object {
        const val SCANNERS = 4
        val LOOPBACK: InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

        /** An adb CNXN packet: command, version, max data, length, checksum, inverted command, data. */
        val HELLO: ByteArray = run {
            val command = 0x4e584e43
            val data = "host::".toByteArray()
            ByteBuffer.allocate(24 + data.size).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(command).putInt(0x01000001).putInt(1024 * 1024)
                .putInt(data.size).putInt(data.sumOf { it.toInt() }).putInt(command.inv())
                .put(data).array()
        }
    }
}
