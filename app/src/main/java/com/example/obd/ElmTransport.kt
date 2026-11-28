package com.example.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class PairedBluetoothDevice(
  val name: String,
  val address: String,
)

interface ElmTransport {
  suspend fun connect()
  suspend fun sendCommand(command: String, timeoutMs: Long): String
  suspend fun disconnect()
  fun isConnected(): Boolean
}

class BluetoothSppTransport(
  private val context: Context,
  private val deviceAddress: String,
  private val connectTimeoutMs: Long = 5000L,
) : ElmTransport {

  private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
  private var socket: BluetoothSocket? = null
  private var input: InputStream? = null
  private var output: OutputStream? = null

  @SuppressLint("MissingPermission")
  override suspend fun connect() =
    withContext(Dispatchers.IO) {
      disconnectSync()
      val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
      val adapter: BluetoothAdapter =
        manager?.adapter ?: throw IOException("Perangkat tidak memiliki adaptor Bluetooth.")
      if (!adapter.isEnabled) {
        throw IOException("Bluetooth belum aktif. Aktifkan Bluetooth terlebih dahulu.")
      }
      val device =
        try {
          adapter.getRemoteDevice(deviceAddress)
        } catch (e: IllegalArgumentException) {
          throw IOException("Alamat MAC Bluetooth tidak valid: $deviceAddress", e)
        }
      try {
        adapter.cancelDiscovery()
      } catch (_: SecurityException) {
        // Ignore if BLUETOOTH_SCAN not granted; bonded connect uses BLUETOOTH_CONNECT.
      }
      val btSocket =
        try {
          val primary = device.createRfcommSocketToServiceRecord(sppUuid)
          primary.connect()
          primary
        } catch (primaryErr: Exception) {
          if (primaryErr is CancellationException) throw primaryErr
          try {
            delay(200)
            val insecure = device.createInsecureRfcommSocketToServiceRecord(sppUuid)
            insecure.connect()
            insecure
          } catch (insecureErr: Exception) {
            if (insecureErr is CancellationException) throw insecureErr
            try {
              delay(200)
              val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
              val fallback = method.invoke(device, 1) as BluetoothSocket
              fallback.connect()
              fallback
            } catch (e: Exception) {
              if (e is CancellationException) throw e
              throw IOException("Gagal terhubung ke Bluetooth SPP (${e.message ?: primaryErr.message ?: "timeout"}).", e)
            }
          }
        }
      socket = btSocket
      input = btSocket.inputStream
      output = btSocket.outputStream
    }

  override suspend fun sendCommand(command: String, timeoutMs: Long): String =
    withContext(Dispatchers.IO) {
      val out = output ?: throw IOException("Koneksi Bluetooth belum terbuka.")
      val inp = input ?: throw IOException("Stream Bluetooth tidak tersedia.")
      drainInput(inp)
      val payload = (command.trim() + "\r").toByteArray(Charsets.US_ASCII)
      out.write(payload)
      out.flush()
      readUntilPrompt(inp, timeoutMs)
    }

  override suspend fun disconnect() = withContext(Dispatchers.IO) { disconnectSync() }

  override fun isConnected(): Boolean = socket?.isConnected == true

  private fun disconnectSync() {
    try {
      input?.close()
    } catch (_: IOException) {}
    try {
      output?.close()
    } catch (_: IOException) {}
    try {
      socket?.close()
    } catch (_: IOException) {}
    input = null
    output = null
    socket = null
  }
}

class WifiTcpTransport(
  private val host: String,
  private val port: Int,
  private val connectTimeoutMs: Int = 4000,
) : ElmTransport {

  private var socket: Socket? = null
  private var input: InputStream? = null
  private var output: OutputStream? = null

  override suspend fun connect() =
    withContext(Dispatchers.IO) {
      disconnectSync()
      val cleanHost = host.trim()
      if (cleanHost.isEmpty() || port !in 1..65535) {
        throw IOException("Alamat IP atau port Wi-Fi tidak valid ($cleanHost:$port).")
      }
      val tcpSocket = Socket()
      try {
        tcpSocket.connect(InetSocketAddress(cleanHost, port), connectTimeoutMs)
        tcpSocket.soTimeout = connectTimeoutMs
        socket = tcpSocket
        input = tcpSocket.getInputStream()
        output = tcpSocket.getOutputStream()
      } catch (e: Exception) {
        try {
          tcpSocket.close()
        } catch (_: IOException) {}
        if (e is CancellationException) throw e
        throw IOException("Gagal terhubung ke Wi-Fi $cleanHost:$port (${e.message ?: "timeout"}).", e)
      }
    }

  override suspend fun sendCommand(command: String, timeoutMs: Long): String =
    withContext(Dispatchers.IO) {
      val sock = socket ?: throw IOException("Koneksi Wi-Fi TCP belum terbuka.")
      sock.soTimeout = timeoutMs.toInt().coerceAtLeast(500)
      val out = output ?: throw IOException("Output stream Wi-Fi tidak tersedia.")
      val inp = input ?: throw IOException("Input stream Wi-Fi tidak tersedia.")
      drainInput(inp)
      val payload = (command.trim() + "\r").toByteArray(Charsets.US_ASCII)
      out.write(payload)
      out.flush()
      readUntilPrompt(inp, timeoutMs)
    }

  override suspend fun disconnect() = withContext(Dispatchers.IO) { disconnectSync() }

  override fun isConnected(): Boolean = socket?.isConnected == true && socket?.isClosed == false

  private fun disconnectSync() {
    try {
      input?.close()
    } catch (_: IOException) {}
    try {
      output?.close()
    } catch (_: IOException) {}
    try {
      socket?.close()
    } catch (_: IOException) {}
    input = null
    output = null
    socket = null
  }
}

internal fun drainInput(input: InputStream) {
  try {
    val trash = ByteArray(256)
    while (input.available() > 0) {
      val read = input.read(trash)
      if (read <= 0) break
    }
  } catch (_: IOException) {}
}

internal fun readUntilPrompt(input: InputStream, timeoutMs: Long): String {
  val deadline = System.currentTimeMillis() + timeoutMs.coerceAtLeast(400L)
  val sb = StringBuilder()
  val buffer = ByteArray(256)
  while (System.currentTimeMillis() < deadline) {
    if (input.available() > 0) {
      val read = input.read(buffer)
      if (read == -1) break
      val chunk = String(buffer, 0, read, Charsets.US_ASCII).replace("\u0000", "")
      sb.append(chunk)
      if (sb.indexOf(">") >= 0) break
    } else {
      Thread.sleep(16)
    }
  }
  return sb.toString().replace("\u0000", "").replace(">", "").trim()
}
