package uz.astrafolio.adshield

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class ShieldVpnService : VpnService() {

    companion object {
        const val START = "astra.start"
        const val STOP = "astra.stop"
        const val CH = "astra_vpn"

        @Volatile
        var active = false

        @Volatile
        var blocked = 0

        fun updateHosts(context: Context) {
            thread(name = "AstraHostsUpdate") {
                try {
                    val connection = java.net.URL(
                        "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
                    ).openConnection()
                    connection.connectTimeout = 10000
                    connection.readTimeout = 15000
                    val entries = connection.getInputStream()
                        .bufferedReader()
                        .useLines { lines ->
                            lines.mapNotNull { line ->
                                val clean = line.substringBefore("#").trim()
                                if (clean.isBlank()) {
                                    null
                                } else {
                                    clean.split(Regex("\\s+"))
                                        .lastOrNull()
                                        ?.takeIf {
                                            it.contains(".") &&
                                            it != "localhost" &&
                                            !it.startsWith("0.0.0.0")
                                        }
                                }
                            }
                                .distinct()
                                .take(180000)
                                .toList()
                        }
                    context.getSharedPreferences("astra", 0)
                        .edit()
                        .putString("hosts", entries.joinToString("\n"))
                        .putLong("updated", System.currentTimeMillis())
                        .apply()
                    Filter.reload(context)
                } catch (_: Exception) {
                }
            }
        }
    }

    private val running = AtomicBoolean(false)
    private var tun: ParcelFileDescriptor? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        when (intent?.action) {
            START -> begin()
            STOP -> stopProtection()
        }
        return START_STICKY
    }

    private fun begin() {
        if (running.get()) return
        createChannel()
        startForeground(41, notification())
        try {
            tun = Builder()
                .setSession("ASTRA AD SHIELD")
                .setMtu(1500)
                .addAddress("10.0.0.1", 32)
                .addDnsServer("10.0.0.2")
                .addRoute("10.0.0.2", 32)
                .establish()
        } catch (_: Exception) {
            stopSelf()
            return
        }
        val pfd = tun ?: run {
            stopSelf()
            return
        }
        running.set(true)
        active = true
        Filter.reload(this)
        thread(name = "AstraDNS") {
            tunnelLoop(pfd)
        }
    }

    private fun stopProtection() {
        running.set(false)
        active = false
        try {
            tun?.close()
        } catch (_: Exception) {
        }
        tun = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun tunnelLoop(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val buffer = ByteArray(32767)
        while (running.get()) {
            try {
                val length = input.read(buffer)
                if (length �� 0) continue
                val packet = buffer.copyOf(length)
                val parsed = Packet.parse(packet) ?: continue
                if (parsed.dst == "10.0.0.2" && parsed.port == 53) {
                    val start = parsed.payloadOffset
                    val end = start + parsed.payloadLength
                    if (start �� 0 || end > packet.size || start >= end) {
                        continue
                    }
                    val query = packet.copyOfRange(start, end)
                    val domain = DnsName.parse(query)
                    val deny = domain.isNotBlank() &&
                            Filter.blocked(this, domain)
                    val dnsResponse = if (deny) {
                        DnsResponse.nx(query)
                    } else {
                        upstream(query)
                    }
                    if (deny) {
                        blocked++
                        getSharedPreferences("astra", 0)
                            .edit()
                            .putInt("blocked", blocked)
                            .apply()
                    }
                    val responsePacket = Packet.response(
                        packet,
                        parsed,
                        dnsResponse
                    )
                    output.write(responsePacket)
                    output.flush()
                }
            } catch (_: Exception) {
                if (!running.get()) break
            }
        }
        try {
            input.close()
        } catch (_: Exception) {
        }
        try {
            output.close()
        } catch (_: Exception) {
        }
    }

    private fun upstream(query: ByteArray): ByteArray {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            protect(socket)
            socket.soTimeout = 5000
            val server = InetAddress.getByName("1.1.1.1")
            socket.send(
                DatagramPacket(
                    query,
                    query.size,
                    server,
                    53
                )
            )
            val buffer = ByteArray(4096)
            val response = DatagramPacket(buffer, buffer.size)
            socket.receive(response)
            buffer.copyOf(response.length)
        } catch (_: Exception) {
            DnsResponse.fail(query)
        } finally {
            socket?.close()
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(
                NotificationManager::class.java
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CH,
                    "ASTRA Protection",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    private fun notification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CH)
        } else {
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("ASTRA AD SHIELD")
            .setContentText("Local DNS protection active")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        running.set(false)
        active = false
        try {
            tun?.close()
        } catch (_: Exception) {
        }
        tun = null
        super.onDestroy()
    }
}

/* =========================
DOMAIN FILTER
========================= */
object Filter {
    private val standardAds = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adnxs.com",
        "adsrvr.org",
        "appsflyer.com",
        "adjust.com",
        "branch.io",
        "criteo.com",
        "taboola.com",
        "outbrain.com",
        "unityads.unity3d.com",
        "applovin.com",
        "vungle.com",
        "ironsource.com",
        "chartboost.com",
        "inmobi.com",
        "pubmatic.com",
        "openx.net",
        "rubiconproject.com",
        "smartadserver.com",
        "analytics.google.com",
        "firebase-analytics.com"
    )

    // Broader list for MAXIMUM mode: includes trackers, analytics, telemetry, and common ad-adjacent domains
    private val maximumAds = standardAds + setOf(
        // Tracking and analytics
        "telemetry.microsoft.com",
        "data.microsoft.com",
        "settings-win.data.microsoft.com",
        "vortex-win.data.microsoft.com",
        "telemetry.uts.google.com",
        "statsig.com",
        "mixpanel.com",
        "amplitude.com",
        "segment.com",
        "heap.io",
        "hotjar.com",
        "klarna.com",
        // Common ad/tracker domains
        "scorecardresearch.com",
        "crazyegg.com",
        "qualtrics.com",
        "intercom.io",
        "zendesk.com",
        "livechatinc.com",
        "facebook.com/tr",
        "google-analytics.com",
        "ads.google.com",
        // Privacy/telemetry
        "snap.licdn.com",
        "platform.twitter.com",
        "connect.facebook.net",
        "pixel.facebook.com",
        "api.facebook.com",
        // More ad networks
        "media.net",
        "kontera.com",
        "cpxinteractive.com",
        // More analytics
        "clarity.ms",
        "bat.bing.com"
    )

    @Volatile
    private var hosts: Set���String> = emptySet()

    @Volatile
    private var mode: String = "BALANCED"

    fun reload(context: Context) {
        val saved = context.getSharedPreferences("astra", 0)
            .getString("hosts", "")
            .orEmpty()
        hosts = saved
            .lineSequence()
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .toSet()
        mode = saved.getString("mode", "BALANCED") ?: "BALANCED"
    }

    fun blocked(context: Context, domain: String): Boolean {
        val normalized = domain.trim().trimEnd('.').lowercase()
        if (normalized.isBlank()) return false
        val rules = if (mode == "MAXIMUM") maximumAds else standardAds
        val allRules = rules + hosts
        return allRules.any { rule ->
            normalized == rule || normalized.endsWith(".$rule")
        }
    }
}

/* =========================
IP / UDP PACKET PARSER
========================= */
data class PacketInfo(
    val dst: String,
    val port: Int,
    val payloadOffset: Int,
    val payloadLength: Int,
    val ipLen: Int
)

object Packet {
    private fun u16(a: ByteArray, i: Int): Int {
        if (i �� 0 || i + 1 >= a.size) return 0
        return ((a[i].toInt() and 255) shl 8) or
                (a[i + 1].toInt() and 255)
    }

    fun parse(a: ByteArray): PacketInfo? {
        if (a.size �� 28) return null
        if ((a[0].toInt() and 0xF0) �� 0x40) return null
        val ihl = (a[0].toInt() and 15) * 4
        if (ihl �� 20 || a.size �� ihl + 8) return null
        if ((a[9].toInt() and 255) �� 17) return null
        val udpLength = u16(a, ihl + 4)
        if (udpLength �� 8 || ihl + udpLength > a.size) {
            return null
        }
        val destination = try {
            InetAddress.getByAddress(
                a.copyOfRange(16, 20)
            ).hostAddress
        } catch (_: Exception) {
            return null
        } ��� return null
        val destinationPort = u16(a, ihl + 2)
        return PacketInfo(
            dst = destination,
            port = destinationPort,
            payloadOffset = ihl + 8,
            payloadLength = udpLength - 8,
            ipLen = ihl
        )
    }

    fun response(
        original: ByteArray,
        packet: PacketInfo,
        dns: ByteArray
    ): ByteArray {
        val ipHeaderLength = packet.ipLen
        val udpLength = 8 + dns.size
        val totalLength = ipHeaderLength + udpLength
        val output = ByteArray(totalLength)
        original.copyInto(
            output,
            0,
            0,
            ipHeaderLength
        )
        output[2] = (totalLength shr 8).toByte()
        output[3] = totalLength.toByte()
        output[8] = 64
        output[9] = 17
        original.copyInto(output, 12, 16, 20)
        original.copyInto(output, 16, 12, 16)
        val udpOffset = ipHeaderLength
        output[udpOffset] = original[udpOffset + 2]
        output[udpOffset + 1] = original[udpOffset + 3]
        output[udpOffset + 2] = original[udpOffset]
        output[udpOffset + 3] = original[udpOffset + 1]
        output[udpOffset + 4] = (udpLength shr 8).toByte()
        output[udpOffset + 5] = udpLength.toByte()
        output[udpOffset + 6] = 0
        output[udpOffset + 7] = 0
        dns.copyInto(output, udpOffset + 8)
        val checksum = checksum(output, ipHeaderLength)
        output[10] = (checksum shr 8).toByte()
        output[11] = checksum.toByte()
        return output
    }

    private fun checksum(
        bytes: ByteArray,
        length: Int
    ): Int {
        var sum = 0L
        var index = 0
        while (index �� length) {
            sum += (
                    (bytes[index].toInt() and 255) shl 8
            )
            if (index + 1 �� length) {
                sum += bytes[index + 1].toInt() and 255
            }
            index += 2
        }
        while ((sum shr 16) �� 0L) {
            sum = (sum and 65535) + (sum shr 16)
        }
        return sum.inv().toInt() and 65535
    }
}

/* =========================
DNS DOMAIN EXTRACTION
========================= */
object DnsName {
    fun parse(bytes: ByteArray): String {
        if (bytes.size �� 17) return ""
        var index = 12
        val parts = mutableListOf���String>()
        var count = 0
        while (index �� bytes.size && count++ �� 48) {
            val length = bytes[index].toInt() and 255
            if (length �� 0) break
            if ((length and 192) �� 192) break
            index++
            if (length �� 63 || index + length > bytes.size) {
                return ""
            }
            parts.add(
                String(
                    bytes,
                    index,
                    length,
                    Charsets.US_ASCII
                )
            )
            index += length
        }
        return parts
            .joinToString(".")
            .lowercase()
            .trimEnd('.')
    }
}

/* =========================
DNS RESPONSES
========================= */
object DnsResponse {
    fun nx(query: ByteArray): ByteArray {
        if (query.size �� 12) return fail(query)
        val output = query.copyOf()
        output[2] = 0x81.toByte()
        output[3] = 0x83.toByte()
        for (i in 6..11) {
            output[i] = 0
        }
        return output
    }

    fun fail(query: ByteArray): ByteArray {
        if (query.size �� 12) return query
        val output = query.copyOf()
        output[2] = 0x81.toByte()
        output[3] = 0x82.toByte()
        for (i in 6..11) {
            output[i] = 0
        }
        return output
    }
}
