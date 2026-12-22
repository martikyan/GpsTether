package com.example.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.PairedDeviceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

object BluetoothCompat {
    val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun getAdapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        @Suppress("DEPRECATION")
        return manager?.adapter ?: BluetoothAdapter.getDefaultAdapter()
    }

    fun hasConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isEnabled(context: Context): Boolean {
        return runCatching { getAdapter(context)?.isEnabled == true }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(context: Context): List<PairedDeviceInfo> {
        if (!hasConnectPermission(context)) return emptyList()
        val adapter = getAdapter(context) ?: return emptyList()
        return runCatching {
            adapter.bondedDevices.orEmpty().map { device ->
                PairedDeviceInfo(
                    name = device.name?.takeIf { it.isNotBlank() } ?: "Bluetooth Device",
                    address = device.address,
                )
            }.sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }
}

interface NmeaHostTransport {
    fun start()
    fun broadcastLines(lines: List<String>)
    fun stop()
}

interface NmeaClientTransport {
    fun start()
    fun stop()
}

class NmeaTcpServer(
    private val port: Int,
    private val scope: CoroutineScope,
    private val onListening: () -> Unit,
    private val onClientCountChanged: (Int) -> Unit,
    private val onError: (String) -> Unit,
) : NmeaHostTransport {

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val clients = CopyOnWriteArrayList<TcpClientHandle>()
    @Volatile
    private var latestBundle: List<String> = emptyList()

    private class TcpClientHandle(val socket: Socket) {
        val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
        @Synchronized
        fun writeLines(lines: List<String>): Boolean {
            return try {
                for (line in lines) {
                    writer.write(line)
                    writer.write("\r\n")
                }
                writer.flush()
                true
            } catch (_: Throwable) {
                false
            }
        }
        fun closeQuietly() {
            runCatching { writer.close() }
            runCatching { socket.close() }
        }
    }

    override fun start() {
        acceptJob = scope.launch(Dispatchers.IO) {
            try {
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
                serverSocket = ss
                onListening()

                while (isActive && !ss.isClosed) {
                    val clientSocket = ss.accept()
                    clientSocket.tcpNoDelay = true
                    val handle = TcpClientHandle(clientSocket)
                    val snapshot = latestBundle
                    if (snapshot.isNotEmpty()) {
                        handle.writeLines(snapshot)
                    }
                    clients.add(handle)
                    onClientCountChanged(clients.size)
                }
            } catch (t: Throwable) {
                if (isActive && serverSocket?.isClosed != true) {
                    onError(t.message ?: "TCP server error on port $port")
                }
            }
        }
    }

    override fun broadcastLines(lines: List<String>) {
        if (lines.isEmpty()) return
        latestBundle = lines
        if (clients.isEmpty()) return

        scope.launch(Dispatchers.IO) {
            var removed = false
            for (client in clients) {
                if (!client.writeLines(lines)) {
                    client.closeQuietly()
                    clients.remove(client)
                    removed = true
                }
            }
            if (removed) {
                onClientCountChanged(clients.size)
            }
        }
    }

    override fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        for (client in clients) {
            client.closeQuietly()
        }
        clients.clear()
        onClientCountChanged(0)
    }
}

class NmeaBluetoothServer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onListening: () -> Unit,
    private val onClientCountChanged: (Int) -> Unit,
    private val onError: (String) -> Unit,
) : NmeaHostTransport {

    private var serverSocket: BluetoothServerSocket? = null
    private var acceptJob: Job? = null
    private val clients = CopyOnWriteArrayList<BtClientHandle>()
    @Volatile
    private var latestBundle: List<String> = emptyList()

    private class BtClientHandle(val socket: BluetoothSocket) {
        val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))
        @Synchronized
        fun writeLines(lines: List<String>): Boolean {
            return try {
                for (line in lines) {
                    writer.write(line)
                    writer.write("\r\n")
                }
                writer.flush()
                true
            } catch (_: Throwable) {
                false
            }
        }
        fun closeQuietly() {
            runCatching { writer.close() }
            runCatching { socket.close() }
        }
    }

    @SuppressLint("MissingPermission")
    override fun start() {
        acceptJob = scope.launch(Dispatchers.IO) {
            if (!BluetoothCompat.hasConnectPermission(context)) {
                onError("Bluetooth permission required")
                return@launch
            }
            val adapter = BluetoothCompat.getAdapter(context)
            if (adapter == null || !adapter.isEnabled) {
                onError("Bluetooth is turned off")
                return@launch
            }

            try {
                val bss = adapter.listenUsingRfcommWithServiceRecord(
                    "GPS Tether NMEA",
                    BluetoothCompat.SPP_UUID,
                )
                serverSocket = bss
                onListening()

                while (isActive) {
                    val socket = bss.accept()
                    val handle = BtClientHandle(socket)
                    val snapshot = latestBundle
                    if (snapshot.isNotEmpty()) {
                        handle.writeLines(snapshot)
                    }
                    clients.add(handle)
                    onClientCountChanged(clients.size)
                }
            } catch (t: Throwable) {
                if (isActive) {
                    onError(t.message ?: "Bluetooth server error")
                }
            }
        }
    }

    override fun broadcastLines(lines: List<String>) {
        if (lines.isEmpty()) return
        latestBundle = lines
        if (clients.isEmpty()) return

        scope.launch(Dispatchers.IO) {
            var removed = false
            for (client in clients) {
                if (!client.writeLines(lines)) {
                    client.closeQuietly()
                    clients.remove(client)
                    removed = true
                }
            }
            if (removed) {
                onClientCountChanged(clients.size)
            }
        }
    }

    override fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        for (client in clients) {
            client.closeQuietly()
        }
        clients.clear()
        onClientCountChanged(0)
    }
}

class NmeaTcpClient(
    private val hostProvider: () -> String,
    private val port: Int,
    private val scope: CoroutineScope,
    private val onConnecting: (String) -> Unit,
    private val onConnected: (String) -> Unit,
    private val onReconnecting: (String) -> Unit,
    private val onLineReceived: (String) -> Unit,
    private val onFatalError: (String) -> Unit,
) : NmeaClientTransport {

    private var job: Job? = null
    @Volatile
    private var currentSocket: Socket? = null

    override fun start() {
        job = scope.launch(Dispatchers.IO) {
            var attempt = 0
            while (isActive) {
                val host = hostProvider().trim()
                if (host.isBlank()) {
                    onFatalError("Unable to determine host gateway IP address")
                    break
                }
                try {
                    if (attempt == 0) onConnecting("$host:$port") else onReconnecting("Retrying $host:$port…")
                    val socket = Socket()
                    currentSocket = socket
                    socket.connect(InetSocketAddress(host, port), 5000)
                    socket.keepAlive = true
                    socket.soTimeout = 75_000
                    attempt = 0
                    onConnected("$host:$port")

                    BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8)).use { reader ->
                        while (isActive && !socket.isClosed) {
                            val line = reader.readLine() ?: break
                            if (line.isNotBlank()) {
                                onLineReceived(line)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    if (!isActive) break
                    attempt++
                    onReconnecting(t.message ?: "Connection lost, reconnecting…")
                } finally {
                    runCatching { currentSocket?.close() }
                    currentSocket = null
                }
                if (isActive) {
                    delay(if (attempt < 3) 2500L else 5000L)
                }
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
        runCatching { currentSocket?.close() }
        currentSocket = null
    }
}

class NmeaBluetoothClient(
    private val context: Context,
    private val address: String,
    private val deviceName: String,
    private val scope: CoroutineScope,
    private val onConnecting: () -> Unit,
    private val onConnected: (String) -> Unit,
    private val onReconnecting: (String) -> Unit,
    private val onLineReceived: (String) -> Unit,
    private val onFatalError: (String) -> Unit,
) : NmeaClientTransport {

    private var job: Job? = null
    @Volatile
    private var currentSocket: BluetoothSocket? = null

    @SuppressLint("MissingPermission")
    override fun start() {
        if (address.isBlank()) {
            onFatalError("Select a paired Bluetooth host device first")
            return
        }
        job = scope.launch(Dispatchers.IO) {
            if (!BluetoothCompat.hasConnectPermission(context)) {
                onFatalError("Bluetooth permission required")
                return@launch
            }
            val adapter = BluetoothCompat.getAdapter(context)
            if (adapter == null || !adapter.isEnabled) {
                onFatalError("Bluetooth is turned off")
                return@launch
            }

            var attempt = 0
            while (isActive) {
                try {
                    if (attempt == 0) onConnecting() else onReconnecting("Retrying $deviceName…")
                    val device = adapter.getRemoteDevice(address)
                    val socket = device.createRfcommSocketToServiceRecord(BluetoothCompat.SPP_UUID)
                    currentSocket = socket
                    runCatching { adapter.cancelDiscovery() }
                    socket.connect()
                    attempt = 0
                    onConnected(deviceName.ifBlank { address })

                    BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8)).use { reader ->
                        while (isActive) {
                            val line = reader.readLine() ?: break
                            if (line.isNotBlank()) {
                                onLineReceived(line)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    if (!isActive) break
                    attempt++
                    onReconnecting(t.message ?: "Bluetooth link lost, reconnecting…")
                } finally {
                    runCatching { currentSocket?.close() }
                    currentSocket = null
                }
                if (isActive) {
                    delay(if (attempt < 3) 3000L else 5000L)
                }
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
        runCatching { currentSocket?.close() }
        currentSocket = null
    }
}
