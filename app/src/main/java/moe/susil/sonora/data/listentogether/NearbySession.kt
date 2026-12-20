package moe.susil.sonora.data.listentogether

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.*
import moe.susil.sonora.connect.ConnectCrypto
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.*
import java.security.interfaces.ECPublicKey
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore

internal data class NearbyEndpoint(val code: String, val name: String, val address: InetAddress, val port: Int)
/** Manual discovery fallback accepts only numeric IPv4 addresses on this subnet. */
internal fun manualNearbyEndpoint(code: String, address: String): NearbyEndpoint? {
    val pieces = address.trim().split(':')
    if (pieces.size != 2) return null
    val parts = pieces[0].split('.')
    if (parts.size != 4 || parts.any { it.length !in 1..3 || it.any { c -> c !in '0'..'9' } || (it.toIntOrNull() ?: -1) !in 0..255 }) return null
    val port = pieces[1].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
    val room = code.trim().uppercase().takeIf { it.matches(Regex("[A-F0-9]{6}")) } ?: return null
    val ip = InetAddress.getByAddress(parts.map { it.toInt().toByte() }.toByteArray())
    if (!isLocalPeer(ip)) return null
    return NearbyEndpoint(room, "Nearby host", ip, port)
}

internal data class NearbyApproval(val name: String, val code: String, val host: Boolean, val decision: CompletableDeferred<Boolean>)

/** Separate discovery namespace; never advertises tokens or account details. */
internal class NearbyDiscovery(context: Context) : AutoCloseable {
    private val manager = context.getSystemService(NsdManager::class.java)
    private val _rooms = MutableStateFlow<List<NearbyEndpoint>>(emptyList())
    val rooms = _rooms.asStateFlow()
    private val pending = ArrayDeque<NsdServiceInfo>()
    private val found = mutableSetOf<String>()
    private val resolved = mutableMapOf<String, NearbyEndpoint>()
    private var resolving = false
    private var closed = false
    private val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) {}
        override fun onDiscoveryStopped(type: String) {}
        override fun onStartDiscoveryFailed(type: String, error: Int) { close() }
        override fun onStopDiscoveryFailed(type: String, error: Int) {}
        override fun onServiceFound(service: NsdServiceInfo) {
            synchronized(this@NearbyDiscovery) {
                if (!closed && found.size < 100 && found.add(service.serviceName)) { pending.add(service); resolveNext() }
            }
        }
        override fun onServiceLost(service: NsdServiceInfo) {
            synchronized(this@NearbyDiscovery) {
                found.remove(service.serviceName); resolved.remove(service.serviceName); publish()
            }
        }
    }
    init { runCatching { manager?.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, listener) } }
    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (closed || resolving || pending.isEmpty()) return
        val service = pending.removeFirst()
        if (service.serviceName !in found) { resolveNext(); return }
        resolving = true
        fun finish(info: NsdServiceInfo?) = synchronized(this) {
            if (!closed && info != null && service.serviceName in found) {
                val code = info.attributes["code"]?.toString(Charsets.UTF_8).orEmpty()
                val name = info.attributes["name"]?.toString(Charsets.UTF_8).orEmpty().take(80)
                val address = info.host
                if (code.matches(Regex("[A-F0-9]{6}")) && address != null && isLocalPeer(address) && info.port in 1..65535) {
                    resolved[service.serviceName] = NearbyEndpoint(code, name, address, info.port); publish()
                }
            }
            resolving = false; resolveNext()
        }
        try {
            manager?.resolveService(service, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) = finish(null)
                override fun onServiceResolved(info: NsdServiceInfo) = finish(info)
            }) ?: finish(null)
        } catch (_: Exception) { finish(null) }
    }
    private fun publish() { _rooms.value = resolved.values.distinctBy { it.code to it.address }.toList() }
    override fun close() {
        synchronized(this) {
            if (!closed) {
                closed = true; pending.clear(); found.clear(); resolved.clear(); publish()
                runCatching { manager?.stopServiceDiscovery(listener) }
            }
        }
    }
    companion object { const val TYPE = "_sonora-party._tcp." }
}

/** Restrict both directions to a directly attached private/link-local subnet. */
internal fun isLocalPeer(address: InetAddress): Boolean {
    if (address.isLoopbackAddress || address.isAnyLocalAddress || address.isMulticastAddress) return false
    val bytes = address.address
    val privateAddress = address.isSiteLocalAddress || address.isLinkLocalAddress ||
        (bytes.size == 16 && (bytes[0].toInt() and 0xfe) == 0xfc)
    if (!privateAddress) return false
    return runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.any { iface ->
            iface.interfaceAddresses.any { local ->
                val own = local.address.address
                val prefix = local.networkPrefixLength.toInt()
                own.size == bytes.size && prefix in 1..(own.size * 8) &&
                    (0 until prefix).all { bit ->
                        ((own[bit / 8].toInt() xor bytes[bit / 8].toInt()) and (128 shr (bit % 8))) == 0
                    }
            }
        }
    }.getOrDefault(false)
}

/** TCP carries the existing party JSON protocol, sealed by the same existing primitives as Connect. */
internal class NearbySession private constructor(
    val code: String,
    private val name: String,
    private val endpoint: NearbyEndpoint?,
    private val context: Context,
    private val capacity: Int,
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val id = ConnectCrypto.randomId()
    private val host = endpoint == null
    private val room = if (host) NearbyRoom(code, id, name, capacity, SystemClock::elapsedRealtime) else null
    private val _approval = MutableStateFlow<NearbyApproval?>(null)
    val approval = _approval.asStateFlow()
    val incoming = Channel<JsonObject>(256)
    private val sockets = ConcurrentHashMap.newKeySet<Socket>()
    private val keys = ConcurrentHashMap<String, ByteArray>()
    private val permits = Semaphore(12)
    @Volatile private var server: ServerSocket? = null
    @Volatile private var out: Channel<JsonObject>? = null
    @Volatile private var registration: NsdManager.RegistrationListener? = null
    @Volatile private var closed = false
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val self: (JsonObject) -> Unit = { frame -> sendIncoming(frame) }
    private fun frame(type: String, body: JsonObjectBuilder.() -> Unit = {}) = buildJsonObject { put("type", type); body() }
    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun ByteArray.b64() = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun String.bytes() = Base64.decode(this, Base64.NO_WRAP)
    private fun namedId(identity: String, name: String) = "$identity:${name.toByteArray(Charsets.UTF_8).b64()}"
    private fun sendIncoming(value: JsonObject) { if (!incoming.trySend(value).isSuccess) close() }

    fun start() {
        if (host) {
            val listener = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(0)) }
            server = listener
            advertise(listener.localPort)
            room!!.attach(id, name, self)
            scope.launch {
                while (isActive) {
                    val socket = try { listener.accept() } catch (_: Exception) { break }
                    if (!isLocalPeer(socket.inetAddress) || !permits.tryAcquire()) { socket.close(); continue }
                    sockets.add(socket)
                    scope.launch {
                        try { serve(socket) } catch (_: Exception) { }
                        finally { sockets.remove(socket); runCatching { socket.close() }; permits.release() }
                    }
                }
                if (!closed) sendIncoming(frame("nearbyEnded") { put("message", "Nearby host stopped.") })
            }
            scope.launch { while (isActive) { delay(3_000); room?.let { local -> local.heartbeat(); local.expire(); keys.keys.removeAll { !local.contains(it) } } } }
        } else scope.launch { guestLoop(requireNotNull(endpoint)) }
    }

    fun manualAddresses(): List<String> {
        val port = server?.localPort?.takeIf { it > 0 } ?: return emptyList()
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filter { it is Inet4Address && isLocalPeer(it) }
                .mapNotNull { it.hostAddress?.let { address -> "$address:$port" } }.distinct()
        }.getOrDefault(emptyList())
    }

    private fun advertise(hostPort: Int) {
        val manager = checkNotNull(nsd) { "Nearby discovery is unavailable." }
        val callback = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { if (closed) runCatching { manager.unregisterService(this) } }
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {
                sendIncoming(frame("nearbyEnded") { put("message", "Could not advertise nearby room.") })
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) {}
        }
        registration = callback
        manager.registerService(NsdServiceInfo().apply {
            serviceName = "Sonora-$code"
            serviceType = NearbyDiscovery.TYPE
            setPort(hostPort)
            setAttribute("code", code)
            setAttribute("name", name.take(40))
        }, NsdManager.PROTOCOL_DNS_SD, callback)
    }

    private suspend fun confirm(otherName: String, digits: String): Boolean {
        val request = NearbyApproval(otherName.take(80), digits, host, CompletableDeferred())
        synchronized(this) { if (closed || _approval.value != null) return false; _approval.value = request }
        return try { withTimeoutOrNull(60_000) { request.decision.await() } == true }
        finally { synchronized(this) { if (_approval.value === request) _approval.value = null } }
    }

    private class Wire(socket: Socket) {
        private val input = DataInputStream(socket.getInputStream().buffered())
        private val output = DataOutputStream(socket.getOutputStream().buffered())
        private var crypto: ConnectCrypto.Channel? = null
        fun secure(key: ByteArray, client: ByteArray, server: ByteArray, dialing: Boolean) {
            val (a, b) = ConnectCrypto.sessionKeys(key, client, server)
            crypto = if (dialing) ConnectCrypto.Channel(a, b) else ConnectCrypto.Channel(b, a)
        }
        @Synchronized fun write(value: JsonObject) {
            val plain = value.toString().toByteArray(Charsets.UTF_8)
            val bytes = crypto?.seal(plain) ?: plain
            require(bytes.size in 1..MAX_FRAME)
            output.writeInt(bytes.size); output.write(bytes); output.flush()
        }
        fun read(): JsonObject {
            val size = input.readInt()
            require(size in 1..(if (crypto == null) 4096 else MAX_FRAME))
            val bytes = ByteArray(size).also(input::readFully)
            val plain = crypto?.let { requireNotNull(it.open(bytes)) } ?: bytes
            return Json.parseToJsonElement(plain.toString(Charsets.UTF_8)).jsonObject
        }
        companion object { const val MAX_FRAME = 512 * 1024 }
    }

    private suspend fun serve(socket: Socket) = coroutineScope {
        socket.tcpNoDelay = true; socket.soTimeout = 70_000
        val wire = Wire(socket)
        val hello = wire.read()
        require(hello.str("type") == "hello" && hello.str("room") == code && hello.str("version") == "1")
        val peer = hello.str("id")
        require(peer.matches(Regex("[a-fA-F0-9]{24}")) && peer != id)
        val peerName = hello.str("name").take(80)
        val clientNonce = hello.str("nonce").bytes().also { require(it.size == ConnectCrypto.NONCE_BYTES) }
        val serverNonce = ConnectCrypto.nonce()
        val existing = keys[peer]?.takeIf { room!!.contains(peer) }
        if ((hello["resume"] as? JsonPrimitive)?.booleanOrNull == true && existing == null) {
            wire.write(frame("denied")); return@coroutineScope
        }
        val pair = if (existing == null) ConnectCrypto.generateKeyPair() else null
        val serverPub = pair?.let { ConnectCrypto.encodePublic(it.public as ECPublicKey) } ?: byteArrayOf()
        wire.write(frame("hello") {
            put("id", id); put("name", name); put("nonce", serverNonce.b64())
            put("public", serverPub.b64()); put("resume", existing != null)
        })
        val key = existing ?: run {
            val clientPub = hello.str("public").bytes()
            val own = requireNotNull(pair)
            val shared = ConnectCrypto.agree(own, ConnectCrypto.decodePublic(clientPub, own.public as ECPublicKey))
            val transcript = ConnectCrypto.transcript(namedId("sonora-party-v1:$code:$peer", peerName), namedId(id, name), clientNonce, serverNonce, clientPub, serverPub)
            val key = ConnectCrypto.pairingKey(shared, transcript)
            wire.secure(key, clientNonce, serverNonce, false)
            if (!confirm(peerName, ConnectCrypto.pairingCode(shared, transcript))) {
                wire.write(frame("denied")); return@coroutineScope
            }
            key
        }
        if (existing != null) {
            socket.soTimeout = 5_000
            wire.secure(key, clientNonce, serverNonce, false)
        }
        require(wire.read().str("type") == "ready")
        val outgoing = Channel<JsonObject>(128)
        val receive: (JsonObject) -> Unit = { if (!outgoing.trySend(it).isSuccess) socket.close() }
        if (!room!!.attach(peer, peerName, receive)) { wire.write(frame("denied")); return@coroutineScope }
        keys[peer] = key
        socket.soTimeout = 25_000
        val writer = launch { try { for (value in outgoing) { wire.write(value); if (value.str("type") == "bye") break } } finally { socket.close() } }
        try {
            while (isActive) {
                val value = wire.read()
                room.command(peer, value, receive)
                if (value.str("type") == "leave") break
            }
        } finally {
            room.disconnect(peer, receive); outgoing.close(); writer.cancel(); socket.close()
        }
    }

    private suspend fun guestLoop(target: NearbyEndpoint) {
        var pairedKey: ByteArray? = null
        var pairedHost: String? = null
        var deadline = 0L
        while (scope.isActive && !closed) {
            val socket = Socket()
            sockets.add(socket)
            var terminal = false
            try {
                require(isLocalPeer(target.address))
                socket.connect(InetSocketAddress(target.address, target.port), 5_000)
                socket.tcpNoDelay = true; socket.soTimeout = if (pairedKey == null) 70_000 else 5_000
                val wire = Wire(socket)
                val nonce = ConnectCrypto.nonce()
                val pair = ConnectCrypto.generateKeyPair()
                val pub = ConnectCrypto.encodePublic(pair.public as ECPublicKey)
                wire.write(frame("hello") {
                    put("version", "1"); put("room", code); put("id", id); put("name", name)
                    put("nonce", nonce.b64()); put("public", pub.b64()); put("resume", pairedKey != null)
                })
                val hello = wire.read()
                if (hello.str("type") != "hello") { terminal = true; error("Nearby room ended or join declined.") }
                val serverId = hello.str("id").also { require(it.matches(Regex("[a-fA-F0-9]{24}"))) }
                val serverNonce = hello.str("nonce").bytes().also { require(it.size == ConnectCrypto.NONCE_BYTES) }
                val resume = (hello["resume"] as? JsonPrimitive)?.booleanOrNull == true
                val key = if (pairedKey != null) {
                    if (!resume || pairedHost != serverId) { terminal = true; error("Nearby room ended.") }
                    requireNotNull(pairedKey)
                } else {
                    require(!resume)
                    val raw = hello.str("public").bytes()
                    val shared = ConnectCrypto.agree(pair, ConnectCrypto.decodePublic(raw, pair.public as ECPublicKey))
                    val transcript = ConnectCrypto.transcript(namedId("sonora-party-v1:$code:$id", name), namedId(serverId, hello.str("name").take(80)), nonce, serverNonce, pub, raw)
                    if (!confirm(hello.str("name"), ConnectCrypto.pairingCode(shared, transcript))) {
                        terminal = true; error("Nearby pairing cancelled.")
                    }
                    ConnectCrypto.pairingKey(shared, transcript)
                }
                wire.secure(key, nonce, serverNonce, true)
                wire.write(frame("ready"))
                val welcome = wire.read()
                if (welcome.str("type") != "welcome") { terminal = true; error("Nearby join declined or room full.") }
                pairedKey = key; pairedHost = serverId; deadline = 0L
                socket.soTimeout = 25_000
                coroutineScope {
                    val outgoing = Channel<JsonObject>(128)
                    out = outgoing
                    sendIncoming(welcome)
                    val writer = launch { try { for (value in outgoing) wire.write(value) } finally { socket.close() } }
                    try {
                        while (isActive) {
                            val value = wire.read()
                            sendIncoming(value)
                            if (value.str("type") == "bye") { terminal = true; break }
                        }
                    } finally { out = null; outgoing.close(); writer.cancel(); socket.close() }
                }
                if (terminal) return
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                if (closed) return
                if (terminal || pairedKey == null) {
                    sendIncoming(frame("nearbyEnded") { put("message", failure.message?.takeIf { terminal } ?: "Could not connect to nearby room.") })
                    return
                }
            } finally { sockets.remove(socket); runCatching { socket.close() } }
            if (terminal || closed) return
            if (deadline == 0L) {
                deadline = SystemClock.elapsedRealtime() + 40_000
                sendIncoming(frame("nearbyReconnecting"))
            }
            if (SystemClock.elapsedRealtime() >= deadline) {
                sendIncoming(frame("nearbyEnded") { put("message", "Nearby host is no longer reachable.") }); return
            }
            delay(1200)
        }
    }
    fun send(value: JsonObject): Boolean {
        if (closed) return false
        if (host) { room?.command(id, value, self); return true }
        return out?.trySend(value)?.isSuccess == true
    }
    suspend fun leave() {
        try {
            if (!closed) {
                if (host) {
                    runCatching { server?.close() }
                    room?.end()
                } else out?.trySend(frame("leave"))
                delay(150) // allow the already-running writer to flush the terminal frame
            }
        } finally { close() }
    }
    override fun close() {
        synchronized(this) {
            if (closed) return
            closed = true
            _approval.value?.decision?.complete(false); _approval.value = null
        }
        // Abrupt network loss uses the grace period.
        registration?.let { runCatching { nsd?.unregisterService(it) } }
        runCatching { server?.close() }
        sockets.forEach { runCatching { it.close() } }
        scope.cancel(); incoming.close(); keys.clear()
    }
    companion object {
        fun host(context: Context, name: String, capacity: Int) =
            NearbySession(ConnectCrypto.randomId().take(6).uppercase(), name, null, context, capacity)
        fun guest(context: Context, endpoint: NearbyEndpoint, name: String) =
            NearbySession(endpoint.code, name, endpoint, context, 0)
    }
}
