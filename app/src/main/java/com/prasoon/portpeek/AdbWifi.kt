package com.prasoon.portpeek

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import java.io.DataInputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

data class Endpoint(val ip: String, val port: Int)

/** Reads and changes this phone's wireless debugging state. */
object AdbWifi {
    private const val TAG = "PortPeek"
    private const val SETTING = "adb_wifi_enabled"

    val settingUri: Uri = Settings.Global.getUriFor(SETTING)

    /** Null when this Android build doesn't let apps read the setting. */
    fun isEnabled(context: Context): Boolean? = try {
        Settings.Global.getInt(context.contentResolver, SETTING, 0) == 1
    } catch (e: SecurityException) {
        Log.w(TAG, "Can't read $SETTING", e)
        null
    }

    fun canToggle(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun setEnabled(context: Context, enabled: Boolean) {
        Settings.Global.putInt(context.contentResolver, SETTING, if (enabled) 1 else 0)
    }

    /**
     * Finds the port by trying this phone's own ports, starting with [lastPort]. Blocks for up to
     * [timeoutMs], so call it off the main thread.
     *
     * The phone also advertises the port over mDNS, but NsdManager can't be used for this: on
     * Android 12 the system stops its mDNS daemon soon after a search ends, which drops adb's
     * advertisement until wireless debugging is next toggled.
     */
    fun findEndpoint(lastPort: Int?, timeoutMs: Long): Endpoint? {
        val ip = wifiIp() ?: return null
        if (lastPort != null && isAdb(lastPort)) return Endpoint(ip, lastPort)
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        // More than one pass, because adb takes a moment to start after being switched on
        while (SystemClock.elapsedRealtime() < deadline) {
            scan(deadline)?.let { return Endpoint(ip, it) }
            Thread.sleep(200)
        }
        return null
    }

    private fun scan(deadline: Long): Int? {
        val next = AtomicInteger(PORTS.first)
        val found = AtomicInteger(0)
        List(SCAN_THREADS) {
            thread {
                while (found.get() == 0 && SystemClock.elapsedRealtime() < deadline) {
                    val port = next.getAndIncrement()
                    if (port > PORTS.last) break
                    if (isAdb(port)) found.set(port)
                }
            }
        }.forEach { it.join() }
        return found.get().takeIf { it != 0 }
    }

    /** Says hello as an adb client. Only wireless debugging answers by asking to switch to TLS. */
    private fun isAdb(port: Int): Boolean = try {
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

    /** Null when not connected to Wi-Fi. */
    fun wifiIp(): String? = NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && it.name.startsWith("wlan") }
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is Inet4Address }
        ?.hostAddress

    private val LOOPBACK: InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

    /** The system picks a random high port. The exact range varies by phone. */
    private val PORTS = 30_000..65_535
    private const val SCAN_THREADS = 4

    /** An adb CNXN packet: command, version, max data, length, checksum, inverted command, data. */
    private val HELLO: ByteArray = run {
        val command = 0x4e584e43
        val data = "host::".toByteArray()
        ByteBuffer.allocate(24 + data.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command).putInt(0x01000001).putInt(1024 * 1024)
            .putInt(data.size).putInt(data.sumOf { it.toInt() }).putInt(command.inv())
            .put(data).array()
    }
}
