package com.nuvio.tv.data.mediaserver.disk

import android.util.Base64
import fi.iki.elonen.NanoHTTPD
import java.net.*
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.*
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request

internal const val LOUNGE_DISK = "lounge-server-v1"
private const val PORT = 49286
internal fun screenSecret() = ByteArray(32).also { SecureRandom().nextBytes(it) }.hex()
private fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 255) }

@Serializable
internal data class RemoteCinema(val ip: String, val certificate: String) {
    val id: String get() = MessageDigest.getInstance("SHA-256")
        .digest(Base64.decode(certificate, Base64.NO_WRAP)).hex().take(8).uppercase()
}

@Serializable
internal data class ScreenAccess(val pc: RemoteCinema, val secret: String)

@Serializable
internal data class CinemaIndex(val library: DiskIndex, val captions: Map<String,List<String>>)

private fun privateIp(text: String): InetAddress {
    require(text.matches(Regex("""[0-9]{1,3}(\.[0-9]{1,3}){3}""")))
    return InetAddress.getByName(text).also { require(it is Inet4Address && it.isSiteLocalAddress) }
}

internal fun discover(address: String = ""): List<RemoteCinema> {
    val inquiry = "LOUNGE/1 DISCOVER".toByteArray()
    val found = linkedMapOf<String, RemoteCinema>()
    DatagramSocket().use { socket ->
        socket.broadcast = true
        socket.soTimeout = 350
        val destinations = if (address.isNotBlank()) listOf(privateIp(address)) else buildList {
            add(InetAddress.getByName("255.255.255.255"))
            runCatching {
                NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                    .flatMap { it.interfaceAddresses }.mapNotNull { it.broadcast }.forEach { add(it) }
            }
        }
        repeat(2) {
            destinations.distinct().forEach { target ->
                runCatching { socket.send(DatagramPacket(inquiry, inquiry.size, target, PORT)) }
            }
            val until = System.nanoTime() + 700_000_000L
            while (System.nanoTime() < until && found.size < 10) {
                val packet = DatagramPacket(ByteArray(1800),1800)
                try { socket.receive(packet) } catch (_: SocketTimeoutException) { continue }
                if (!packet.address.isSiteLocalAddress || packet.port != PORT) continue
                if (address.isNotBlank() && packet.address !in destinations) continue
                val answer = String(packet.data,0,packet.length)
                if (!answer.startsWith("LOUNGE/1 ")) continue
                val pc = RemoteCinema(packet.address.hostAddress ?: continue, answer.removePrefix("LOUNGE/1 "))
                runCatching { found[pc.id] = pc }
            }
            if (found.isNotEmpty()) return found.values.toList()
        }
    }
    return found.values.toList()
}

internal class CinemaTransport(val access: ScreenAccess) {
    private val http: OkHttpClient
    init {
        val pc = access.pc
        privateIp(pc.ip)
        val der = Base64.decode(pc.certificate, Base64.NO_WRAP)
        val leaf = CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
        leaf.checkValidity()
        val trust = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("lounge", leaf)
        }
        val tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(trust) }.trustManagers.filterIsInstance<X509TrustManager>().single()
        val ssl = SSLContext.getInstance("TLS").apply { init(null,arrayOf(tm),null) }
        http = OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory,tm)
            .hostnameVerifier { host, session -> host == pc.ip && session.peerCertificates.firstOrNull() == leaf }
            .connectTimeout(4,TimeUnit.SECONDS).readTimeout(20,TimeUnit.SECONDS)
            .proxy(Proxy.NO_PROXY).followRedirects(false).followSslRedirects(false).build()
    }

    fun request(path: String, range: String? = null, tag: String? = null, head: Boolean = false): okhttp3.Response {
        val b = Request.Builder().url("https://${access.pc.ip}:$PORT/$path")
            .header("Authorization","Bearer ${access.secret}")
        if (path == "pair") b.header("X-Screen",android.os.Build.MODEL.filter { it.code in 32..126 }.take(40))
        if (range != null) b.header("Range", range)
        if (tag != null) b.header("If-None-Match",tag)
        if (head) b.head()
        return http.newCall(b.build()).execute()
    }

    fun close() { http.dispatcher.cancelAll(); http.connectionPool.evictAll() }
}

// Native players and subtitle engines have different TLS stacks. This adapter only
// listens on the device and only accepts the current library's opaque keys.
internal class CinemaPlayback(private val link: CinemaTransport) : NanoHTTPD("127.0.0.1",0) {
    private val prefix = "/" + screenSecret() + "/"
    @Volatile var keys: Set<String> = emptySet()
    fun url(path: String) = "http://127.0.0.1:$listeningPort$prefix${path.substringBefore('/')}.${path.substringAfterLast('.').filter { it.isLetterOrDigit() }.take(6)}"
    override fun serve(session: IHTTPSession): Response {
        val id = session.uri.removePrefix(prefix).substringBefore('.')
        if (!session.uri.startsWith(prefix) || id !in keys || session.method !in listOf(Method.GET,Method.HEAD))
            return newFixedLengthResponse(Response.Status.NOT_FOUND,"text/plain","")
        val head = session.method == Method.HEAD
        return try {
            val reply = link.request("media/$id",range=session.headers["range"],head=head)
            val status = when(reply.code) {
                200 -> Response.Status.OK
                206 -> Response.Status.PARTIAL_CONTENT
                416 -> Response.Status.RANGE_NOT_SATISFIABLE
                else -> Response.Status.NOT_FOUND
            }
            val len = reply.header("Content-Length")?.toLongOrNull() ?: 0L
            val stream = if (head || !reply.isSuccessful) {
                reply.close()
                ByteArray(0).inputStream()
            } else reply.body!!.byteStream()
            newFixedLengthResponse(status, reply.header("Content-Type","application/octet-stream"),stream,len).apply {
                addHeader("Accept-Ranges","bytes")
                reply.header("Content-Range")?.let { addHeader("Content-Range",it) }
                addHeader("Content-Length",len.toString())
                addHeader("Cache-Control","no-store")
            }
        } catch (_: Exception) { newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE,"text/plain","") }
    }
}
