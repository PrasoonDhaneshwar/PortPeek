package com.prasoon.portpeek.data

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Uses real local sockets that answer like adb, or like something else. */
class PortScannerTest {
    private val servers = mutableListOf<ServerSocket>()

    private fun server(reply: String): Int {
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { servers += it }
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().use {
                    it.getInputStream().read(ByteArray(64))
                    it.getOutputStream().write(reply.toByteArray())
                }
            }
        }
        return server.localPort
    }

    @After
    fun tearDown() = servers.forEach { it.close() }

    @Test
    fun `only STLS counts as wireless debugging`() = runBlocking {
        val scanner = PortScanner()
        assertTrue(scanner.isAdb(server("STLS")))
        assertFalse(scanner.isAdb(server("CNXN"))) // adb without TLS
        assertFalse(scanner.isAdb(server("HTTP/1.1 400")))
        assertFalse(scanner.isAdb(server("")))
    }

    @Test
    fun `a closed port isn't adb`() = runBlocking {
        val port = server("STLS")
        servers.single().close()
        assertFalse(PortScanner().isAdb(port))
    }

    @Test
    fun `finds adb among other ports`() = runBlocking {
        server("HTTP/1.1 400")
        val port = server("STLS")
        assertEquals(port, PortScanner(port - 3..port + 3).find(timeoutMs = 20_000))
    }

    @Test
    fun `gives up after the time limit`() = runBlocking {
        val port = server("HTTP/1.1 400")
        assertNull(PortScanner(port..port).find(timeoutMs = 600))
    }
}
