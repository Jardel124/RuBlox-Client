package com.example.data.network

import com.example.data.model.ServerEndpointTarget
import com.example.data.model.ServerUdpProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

/**
 * Performs genuine UDP RakNet reachability and initial connection-request handshakes
 * against game server endpoints (`MachineAddress:ServerPort` or `UdmuxEndpoints`)
 * returned by `gamejoin.roblox.com`.
 *
 * Never fabricates responses and never claims full Luau/RakNet world replication.
 */
object RobloxServerConnector {

    private const val ID_UNCONNECTED_PING: Byte = 0x01
    private const val ID_OPEN_CONNECTION_REQUEST_1: Byte = 0x05
    private const val ID_OPEN_CONNECTION_REPLY_1: Byte = 0x06
    private const val ID_UNCONNECTED_PONG: Byte = 0x1C
    private const val RAKNET_PROTOCOL_VERSION: Byte = 0x06

    val RAKNET_OFFLINE_MAGIC: ByteArray = byteArrayOf(
        0x00, 0xFF.toByte(), 0xFF.toByte(), 0x00,
        0xFE.toByte(), 0xFE.toByte(), 0xFE.toByte(), 0xFE.toByte(),
        0xFD.toByte(), 0xFD.toByte(), 0xFD.toByte(), 0xFD.toByte(),
        0x12, 0x34, 0x56, 0x78,
    )

    fun buildUnconnectedPingPacket(timestampMs: Long, clientGuid: Long): ByteArray {
        val buf = ByteBuffer.allocate(33).order(ByteOrder.BIG_ENDIAN)
        buf.put(ID_UNCONNECTED_PING)
        buf.putLong(timestampMs)
        buf.put(RAKNET_OFFLINE_MAGIC)
        buf.putLong(clientGuid)
        return buf.array()
    }

    fun buildOpenConnectionRequest1(mtuPaddingBytes: Int = 512): ByteArray {
        val total = 18 + mtuPaddingBytes.coerceIn(64, 1400)
        val buf = ByteBuffer.allocate(total)
        buf.put(ID_OPEN_CONNECTION_REQUEST_1)
        buf.put(RAKNET_OFFLINE_MAGIC)
        buf.put(RAKNET_PROTOCOL_VERSION)
        // Remaining bytes stay zeroed MTU padding
        return buf.array()
    }

    suspend fun probeServerUdp(
        target: ServerEndpointTarget,
        timeoutMs: Int = 2200,
    ): ServerUdpProbeResult = withContext(Dispatchers.IO) {
        if (target.address.isBlank() || target.port !in 1..65535) {
            return@withContext ServerUdpProbeResult(
                targetAddress = target.address,
                targetPort = target.port,
                isUdmuxProxy = target.isUdmuxProxy,
                pongReceived = false,
                handshakeReplyReceived = false,
                rttMs = null,
                summary = "Endereço/porta do servidor inválido (${target.address}:${target.port}).",
            )
        }

        var socket: DatagramSocket? = null
        try {
            val inetAddr = InetAddress.getByName(target.address)
            socket = DatagramSocket().apply {
                soTimeout = timeoutMs
            }

            // 1. Send RakNet ID_UNCONNECTED_PING (0x01)
            val pingPayload = buildUnconnectedPingPacket(System.currentTimeMillis(), Random.nextLong())
            val startNs = System.nanoTime()
            socket.send(DatagramPacket(pingPayload, pingPayload.size, inetAddr, target.port))

            val recvBuf = ByteArray(1536)
            val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
            var pongReceived = false
            var rttMs: Long? = null

            try {
                socket.receive(recvPacket)
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                if (recvPacket.length > 0 && recvBuf[0] == ID_UNCONNECTED_PONG) {
                    pongReceived = true
                    rttMs = elapsedMs
                }
            } catch (_: SocketTimeoutException) {
                // Server did not echo unconnected ping (common behind UDMUX proxies)
            }

            // 2. Send RakNet ID_OPEN_CONNECTION_REQUEST_1 (0x05)
            val req1 = buildOpenConnectionRequest1(512)
            val reqStartNs = System.nanoTime()
            socket.send(DatagramPacket(req1, req1.size, inetAddr, target.port))

            var handshakeReplyReceived = false
            try {
                val reqResp = DatagramPacket(recvBuf, recvBuf.size)
                socket.receive(reqResp)
                val elapsedMs = ((System.nanoTime() - reqStartNs) / 1_000_000L).coerceAtLeast(1L)
                if (reqResp.length > 0) {
                    if (recvBuf[0] == ID_OPEN_CONNECTION_REPLY_1) {
                        handshakeReplyReceived = true
                        if (rttMs == null) rttMs = elapsedMs
                    } else if (recvBuf[0] == ID_UNCONNECTED_PONG) {
                        pongReceived = true
                        if (rttMs == null) rttMs = elapsedMs
                    }
                }
            } catch (_: SocketTimeoutException) {
                // Timed out waiting for RakNet open connection reply
            }

            val summary = when {
                handshakeReplyReceived ->
                    "Conexão UDP RakNet respondida por ${target.address}:${target.port} (${rttMs ?: 0} ms)."
                pongReceived ->
                    "Ping UDP respondido por ${target.address}:${target.port} (${rttMs ?: 0} ms); sessão autenticada exige replicação proprietária."
                else ->
                    "Pacotes UDP enviados para ${target.address}:${target.port}, sem resposta (proxy UDMUX exige token/replicação oficial)."
            }

            ServerUdpProbeResult(
                targetAddress = target.address,
                targetPort = target.port,
                isUdmuxProxy = target.isUdmuxProxy,
                pongReceived = pongReceived,
                handshakeReplyReceived = handshakeReplyReceived,
                rttMs = rttMs,
                summary = summary,
            )
        } catch (_: Exception) {
            ServerUdpProbeResult(
                targetAddress = target.address,
                targetPort = target.port,
                isUdmuxProxy = target.isUdmuxProxy,
                pongReceived = false,
                handshakeReplyReceived = false,
                rttMs = null,
                summary = "Falha de socket UDP ao tentar conectar em ${target.address}:${target.port}.",
            )
        } finally {
            runCatching { socket?.close() }
        }
    }
}
