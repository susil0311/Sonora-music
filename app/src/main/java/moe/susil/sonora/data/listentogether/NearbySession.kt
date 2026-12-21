package moe.susil.sonora.data.listentogether

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import java.util.concurrent.atomic.AtomicBoolean
import android.net.Uri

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

internal data class NearbyApproval(val name: String, val code: String, val host: Boolean, val decision: CompletableDeferred<Boolean>, val migration: Boolean = false)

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
    private var started = false
    private val seenBle = mutableMapOf<String, Long>()
    private val discoveryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetooth = NearbyBluetooth(context)
    private val _diagnostic = MutableStateFlow<String?>(null)
    val diagnostic = _diagnostic.asStateFlow()
    private val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) {}
        override fun onDiscoveryStopped(type: String) {}
        override fun onStartDiscoveryFailed(type: String, error: Int) { _diagnostic.value = "Wi-Fi discovery is unavailable. Try QR, Bluetooth or a manual address." }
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
    @Synchronized fun start() {
        if (closed || started) return
        started = true
        runCatching { manager?.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { _diagnostic.value = "Wi-Fi discovery is unavailable. Try QR or a manual address." }
        bluetooth.scan { room -> synchronized(this) {
            if (!closed) {
                val key = "ble:" + room.code + ":" + room.address + ":" + room.port
                if (key in resolved || resolved.size < 100) {
                    val changed = resolved.put(key, room) != room
                    seenBle[key] = SystemClock.elapsedRealtime()
                    if (changed) publish()
                }
            }
        } }
        discoveryScope.launch {
            while (isActive) {
                delay(5_000L)
                synchronized(this@NearbyDiscovery) {
                    if (!closed) {
                        val now = SystemClock.elapsedRealtime()
                        val stale = seenBle.filterValues { now - it > 25_000L }.keys
                        stale.forEach { resolved.remove(it); seenBle.remove(it) }
                        publish()
                    }
                }
            }
        }
    }
    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (closed || resolving || pending.isEmpty()) return
        val service = pending.removeFirst()
        if (service.serviceName !in found) { resolveNext(); return }
        resolving = true
        fun finish(info: NsdServiceInfo?) = synchronized(this) {
            if (info == null) found.remove(service.serviceName)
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
    private fun publish() {
        // Prefer the named mDNS result over the Bluetooth fallback for the
        // same endpoint; reject entries that are no longer on this subnet.
        _rooms.value = resolved.entries.sortedBy { it.key.startsWith("ble:") }.map { it.value }
            .filter { isLocalPeer(it.address) }.distinctBy { Triple(it.code, it.address, it.port) }
            .sortedWith(compareBy<NearbyEndpoint> { it.name.lowercase() }.thenBy { it.code })
    }
    override fun close() {
        synchronized(this) {
            if (!closed) {
                closed = true; discoveryScope.cancel(); bluetooth.close(); pending.clear(); found.clear(); seenBle.clear(); resolved.clear(); publish()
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
    @Volatile private var host = endpoint == null
    @Volatile private var room = if (host) NearbyRoom(code, id, name, capacity, SystemClock::elapsedRealtime) else null
    private val _approval = MutableStateFlow<NearbyApproval?>(null)
    val approval = _approval.asStateFlow()
    val incoming = Channel<JsonObject>(256)
    private val sockets = ConcurrentHashMap.newKeySet<Socket>()
    private val keys = ConcurrentHashMap<String, ByteArray>()
    private val permits = Semaphore(12)
    private val sharing = AtomicBoolean(false)
    private val audioReceiver = NearbyAudio.Receiver(context)
    private val peerOutputs = ConcurrentHashMap<String, Channel<JsonObject>>()
    private val controlOutputs = ConcurrentHashMap<String, Channel<JsonObject>>()
    private val peerAddresses = ConcurrentHashMap<String, InetAddress>()
    private val transferBusy = AtomicBoolean(false)
    @Volatile private var transferReply: Triple<String, String, Channel<JsonObject>>? = null
    @Volatile private var promotion: Promotion? = null
    @Volatile private var promotionOfferToken: String? = null
    private data class Promotion(val token: String, val listener: ServerSocket, var restored: NearbyRoom? = null,
        var tickets: Map<String, ByteArray> = emptyMap())
    private val transferJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val audioAcks = ConcurrentHashMap<Pair<String, String>, CompletableDeferred<Boolean>>()
    private val audioTransferLocks = ConcurrentHashMap<String, Mutex>()
    @Volatile private var activeAudio: NearbyAudioAsset? = null
    @Volatile private var server: ServerSocket? = null
    @Volatile private var out: Channel<JsonObject>? = null
    @Volatile private var registration: NsdManager.RegistrationListener? = null
    @Volatile private var advertisedAddress: String? = null
    @Volatile private var closed = false
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val bluetooth = NearbyBluetooth(context)
    private val self: (JsonObject) -> Unit = { frame -> sendIncoming(frame) }
    private fun frame(type: String, body: JsonObjectBuilder.() -> Unit = {}) = buildJsonObject { put("type", type); body() }
    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun ByteArray.b64() = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun String.bytes() = Base64.decode(this, Base64.NO_WRAP)
    private fun namedId(identity: String, name: String) = "$identity:${name.toByteArray(Charsets.UTF_8).b64()}"
    private fun sendIncoming(value: JsonObject) { if (!incoming.trySend(value).isSuccess) close() }

    fun start() {
        NearbyAudio.cleanInterruptedTransfers(context)
        if (host) {
            NearbyHostService.start(context)
            val listener = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(0)) }
            startHosting(listener)
        } else scope.launch { guestLoop(requireNotNull(endpoint)) }
    }

    private fun startHosting(listener: ServerSocket) {
            server = listener
            advertise(listener.localPort)
            requireNotNull(room).attach(id, name, self)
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
            scope.launch {
            while (isActive && host && !closed) {
                delay(3_000)
                if (closed) break
                room?.let { local -> local.heartbeat(); local.expire(); keys.keys.removeAll { !local.contains(it) } }
                // IP addresses can change on a Wi-Fi or hotspot handover.
                // Keep the Bluetooth fallback current while NSD tracks the service.
                val address = manualAddresses().firstOrNull()
                if (address != advertisedAddress) {
                    synchronized(this@NearbySession) {
                        if (!closed) {
                            bluetooth.close()
                            advertisedAddress = address
                            address?.let { bluetooth.advertise(code, it) }
                        }
                    }
                }
            }
        }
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
        advertisedAddress = manualAddresses().firstOrNull()
        advertisedAddress?.let { address -> bluetooth.advertise(code, address) }
        val manager = nsd ?: return // manual/QR and Bluetooth still work if mDNS is unavailable

        val callback = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { if (closed) runCatching { manager.unregisterService(this) } }
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {
                sendIncoming(frame("error") { put("message", "Wi-Fi discovery failed. Use the room QR or address.") })
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) {}
        }
        registration = callback
        runCatching { manager.registerService(NsdServiceInfo().apply {
            serviceName = "Sonora-$code"
            serviceType = NearbyDiscovery.TYPE
            setPort(hostPort)
            setAttribute("code", code)
            setAttribute("name", name.take(40))
        }, NsdManager.PROTOCOL_DNS_SD, callback) }.onFailure {
            sendIncoming(frame("error") { put("message", "Wi-Fi discovery failed. Use the room QR or address.") })
        }
    }

    private suspend fun confirm(otherName: String, digits: String, migration: Boolean = false): Boolean {
        val request = NearbyApproval(otherName.take(80), digits, host, CompletableDeferred(), migration)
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
        val localRoom = requireNotNull(room)
        val hello = wire.read()
        require(hello.str("type") == "hello" && hello.str("room") == code && hello.str("version") == "1")
        val peer = hello.str("id")
        require(peer.matches(Regex("[a-fA-F0-9]{24}")) && peer != id)
        if (!localRoom.canJoin(peer) || (sharing.get() && !localRoom.contains(peer))) { wire.write(frame("denied")); return@coroutineScope }
        val peerName = hello.str("name").take(80)
        val clientNonce = hello.str("nonce").bytes().also { require(it.size == ConnectCrypto.NONCE_BYTES) }
        val serverNonce = ConnectCrypto.nonce()
        val existing = keys[peer]?.takeIf { localRoom.contains(peer) }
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
        val audioOutgoing = Channel<JsonObject>(4)
        val receive: (JsonObject) -> Unit = { if (!outgoing.trySend(it).isSuccess) socket.close() }
        if (!localRoom.attach(peer, peerName, receive)) { wire.write(frame("denied")); return@coroutineScope }
        keys[peer] = key
        peerOutputs[peer] = audioOutgoing
        controlOutputs[peer] = outgoing
        peerAddresses[peer] = socket.inetAddress
        socket.soTimeout = 25_000
        val writer = launch {
            try {
                while (isActive) {
                    val value = select<JsonObject?> {
                        outgoing.onReceiveCatching { it.getOrNull() }
                        audioOutgoing.onReceiveCatching { it.getOrNull() }
                    } ?: break
                    wire.write(value)
                    if (value.str("type") == "bye") break
                }
            } finally { socket.close() }
        }
        val audioJob = activeAudio?.let { asset ->
            launch { if (runCatching { transmit(peer, audioOutgoing, asset) }.getOrDefault(false)) outgoing.send(frame("audioCommit") { put("id", asset.track.videoId) }) }
        }
        try {
            while (isActive) {
                val value = wire.read()
                if (value.str("type") in setOf("migrationReady", "migrationPrepared", "migrationDeclined")) {
                    transferReply?.takeIf { it.first == peer && it.second == value.str("token") }?.third?.trySend(value)
                    continue
                }
                if (value.str("type") == "audioNeed") {
                    val asset = activeAudio
                    if (asset != null && asset.track.videoId == value.str("id") && !audioAcks.containsKey(peer to asset.track.videoId)) {
                        launch { if (runCatching { transmit(peer, audioOutgoing, asset) }.getOrDefault(false)) outgoing.send(frame("audioCommit") { put("id", asset.track.videoId) }) }
                    }
                    continue
                }
                if (value.str("type") == "audioReady") {
                    audioAcks[peer to value.str("id")]?.complete((value["ok"] as? JsonPrimitive)?.booleanOrNull == true)
                    continue
                }
                localRoom.command(peer, value, receive)
                if (value.str("type") == "leave") break
            }
        } finally {
            audioJob?.cancel()
            peerOutputs.remove(peer, audioOutgoing); audioOutgoing.close()
            if (controlOutputs.remove(peer, outgoing)) peerAddresses.remove(peer)
            audioAcks.entries.filter { it.key.first == peer }.forEach { it.value.complete(false) }
            localRoom.disconnect(peer, receive); outgoing.close(); writer.cancel(); socket.close()
        }
    }

    private suspend fun guestLoop(initial: NearbyEndpoint) {
        var target = initial
        var pairedKey: ByteArray? = null
        var pairedHost: String? = null
        var deadline = 0L
        var discovery: NearbyDiscovery? = null
        var discoveryStarted = 0L
        var attempts = 0
        var lastGood = initial
        // Discovery only suggests endpoints. The old pairing key and host ID
        // must authenticate every resumed connection; never auto-pair a new host.
        try {
        while (scope.isActive && !closed) {
            val socket = Socket()
            sockets.add(socket)
            var terminal = false
            var redirected = false
            try {
                require(isLocalPeer(target.address))
                val connectTimeout = if (deadline == 0L) 5_000 else
                    (deadline - SystemClock.elapsedRealtime()).coerceIn(500L, 5_000L).toInt()
                socket.connect(InetSocketAddress(target.address, target.port), connectTimeout)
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
                if (hello.str("type") != "hello") { terminal = pairedKey == null; error("Nearby room ended or join declined.") }
                val serverId = hello.str("id").also { require(it.matches(Regex("[a-fA-F0-9]{24}"))) }
                val serverNonce = hello.str("nonce").bytes().also { require(it.size == ConnectCrypto.NONCE_BYTES) }
                val resume = (hello["resume"] as? JsonPrimitive)?.booleanOrNull == true
                val key = if (pairedKey != null) {
                    if (!resume || pairedHost != serverId) error("Nearby host identity did not match.")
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
                lastGood = target; attempts = 0
                discovery?.close(); discovery = null; discoveryStarted = 0L
                socket.soTimeout = 25_000
                coroutineScope {
                    val outgoing = Channel<JsonObject>(128)
                    out = outgoing
                    sendIncoming(welcome)
                    val writer = launch { try { for (value in outgoing) wire.write(value) } finally { socket.close() } }
                    var lastAudioRequest = 0L
                    try {
                        while (isActive) {
                            val value = wire.read()
                            when (value.str("type")) {
                                "migrationOffer" -> {
                                    launch { preparePromotion(value, outgoing) }
                                    continue
                                }
                                "migrationState" -> { preparePromotionState(value, outgoing); continue }
                                "migrationCancel" -> { cancelPromotion(value.str("token")); continue }
                                "migrationCommit" -> {
                                    val ready = promotion
                                    if (ready != null && ready.token == value.str("token") && ready.restored != null) {
                                        promotion = null
                                        room = ready.restored
                                        keys.clear(); keys.putAll(ready.tickets)
                                        host = true
                                        sendIncoming(frame("nearbyReconnecting"))
                                        startHosting(ready.listener)
                                        return@coroutineScope
                                    }
                                    continue
                                }
                                "migrationRedirect" -> {
                                    val next = manualNearbyEndpoint(code, value.str("address"))
                                    val ticket = runCatching { value.str("ticket").bytes() }.getOrNull()
                                    val leader = value.str("host")
                                    if (next != null && ticket?.size == 32 && leader.matches(Regex("[a-f0-9]{24}"))) {
                                        target = next; lastGood = next; pairedKey = ticket; pairedHost = leader
                                        redirected = true; break
                                    }
                                    continue
                                }
                            }
                            if (value.str("type") in setOf("audioStart", "audioChunk", "audioEnd", "audioCommit", "audioAbort")) {
                                audioReceiver.handle(value)?.let { (id, ok) ->
                                    outgoing.send(frame("audioReady") { put("id", id); put("ok", ok) })
                                }
                                continue
                            }
                            val track = (value["playback"] as? JsonObject)?.get("track") as? JsonObject
                            val sharedId = track?.str("videoId")
                            val at = SystemClock.elapsedRealtime()
                            if (sharedId != null && NearbyAudio.valid(sharedId) && NearbyAudio.file(sharedId) == null && at - lastAudioRequest >= 5_000) {
                                lastAudioRequest = at; outgoing.trySend(frame("audioNeed") { put("id", sharedId) })
                            }
                            sendIncoming(value)
                            if (value.str("type") == "bye") { terminal = true; break }
                        }
                    } finally { out = null; outgoing.close(); writer.cancel(); socket.close() }
                }
                if (terminal) {
                    // The authenticated bye was already emitted to the client.
                    return
                }
                if (host) return
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                if (closed) return
                if (terminal || pairedKey == null) {
                    sendIncoming(frame("nearbyEnded") { put("message", failure.message?.takeIf { terminal } ?: "Could not connect to nearby room.") })
                    return
                }
            } finally { audioReceiver.abort(); sockets.remove(socket); runCatching { socket.close() } }
            if (terminal || closed || host) return
            if (redirected) { deadline = 0L; sendIncoming(frame("nearbyReconnecting")); delay(300); continue }
            val now = SystemClock.elapsedRealtime()
            if (deadline == 0L) {
                deadline = now + 65_000L
                sendIncoming(frame("nearbyReconnecting"))
            }
            if (now >= deadline) {
                sendIncoming(frame("nearbyEnded") { put("message", "Nearby host is no longer reachable.") }); return
            }
            if (discovery == null || now - discoveryStarted > 18_000L) {
                discovery?.close()
                discovery = NearbyDiscovery(context).also { it.start() }
                discoveryStarted = now
            }
            delay((650L + attempts.coerceAtMost(4) * 300L) + kotlin.random.Random.nextLong(250))
            val candidates = (listOf(lastGood) + discovery?.rooms?.value.orEmpty().filter { it.code == code })
                .filter { isLocalPeer(it.address) }.distinctBy { it.address to it.port }.take(8)
            if (candidates.isNotEmpty()) target = candidates[attempts % candidates.size]
            attempts++
        }
        } finally { discovery?.close() }
    }
    private suspend fun preparePromotion(offer: JsonObject, outgoing: Channel<JsonObject>) {
        val token = offer.str("token")
        synchronized(this) {
            if (token.length != 24 || host || promotion != null || promotionOfferToken != null) return
            promotionOfferToken = token
        }
        try {
            if (!confirm(offer.str("name"), "", migration = true) || promotionOfferToken != token) {
                outgoing.trySend(frame("migrationDeclined") { put("token", token) }); return
            }
            NearbyHostService.start(context)
            val listener = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(0)) }
            promotion = Promotion(token, listener)
            outgoing.send(frame("migrationReady") { put("token", token); put("port", listener.localPort) })
            scope.launch { delay(60_000); cancelPromotion(token) }
        } catch (e: Exception) {
            cancelPromotion(token)
            NearbyHostService.stop(context)
            outgoing.trySend(frame("migrationDeclined") { put("token", token) })
        } finally { if (promotionOfferToken == token) promotionOfferToken = null }
    }

    private fun preparePromotionState(value: JsonObject, outgoing: Channel<JsonObject>) {
        val ready = promotion?.takeIf { it.token == value.str("token") } ?: return
        try {
            val snap = transferJson.decodeFromJsonElement(PartySnapshot.serializer(), value.getValue("party"))
            val tickets = value.getValue("tickets").jsonObject.mapValues { it.value.jsonPrimitive.content.bytes() }
            require(tickets.size <= 10 && tickets.values.all { it.size == 32 } &&
                tickets.keys == snap.members.map { it.memberId }.filter { it != id }.toSet())
            val social = transferJson.decodeFromJsonElement(PartySocial.serializer(), value.getValue("social"))
            ready.restored = NearbyRoom(code, id, name, snap.maxMembers, SystemClock::elapsedRealtime).apply {
                restoreTransfer(snap, value["locked"]?.jsonPrimitive?.booleanOrNull == true, social)
            }
            ready.tickets = tickets
            outgoing.trySend(frame("migrationPrepared") { put("token", ready.token) })
        } catch (_: Exception) {
            cancelPromotion(ready.token)
            outgoing.trySend(frame("migrationDeclined") { put("token", ready.token) })
        }
    }

    private fun cancelPromotion(token: String) {
        if (promotionOfferToken == token) {
            promotionOfferToken = null
            _approval.value?.takeIf { it.migration }?.decision?.complete(false)
        }
        val ready = promotion?.takeIf { it.token == token } ?: return
        promotion = null
        runCatching { ready.listener.close() }
        if (!host) NearbyHostService.stop(context)
    }

    suspend fun transferHost(target: String) = withContext(Dispatchers.IO) {
        check(host && !closed && activeAudio == null && !sharing.get() && transferBusy.compareAndSet(false, true)) {
            "Finish local audio sharing before handing off a room."
        }
        val localRoom = requireNotNull(room)
        val token = ConnectCrypto.randomId()
        val replies = Channel<JsonObject>(4)
        var committed = false
        try {
            val recipient = requireNotNull(controlOutputs[target]) { "Listener is unavailable." }
            val address = requireNotNull(peerAddresses[target] as? Inet4Address) { "Host transfer requires IPv4." }
            transferReply = Triple(target, token, replies)
            recipient.send(frame("migrationOffer") { put("token", token); put("name", name) })
            val ready = withTimeoutOrNull(50_000) { replies.receive() } ?: error("Host transfer timed out.")
            check(ready.str("type") == "migrationReady") { "Listener declined hosting." }
            val port = ready["port"]?.jsonPrimitive?.intOrNull ?: error("Invalid new host")
            check(port in 1..65535)
            val snapshot = localRoom.freezeForTransfer()
            val tickets = snapshot.members.filter { it.memberId != target }.associate { it.memberId to (ConnectCrypto.nonce() + ConnectCrypto.nonce()) }
            check(snapshot.members.any { it.memberId == target })
            recipient.send(frame("migrationState") {
                put("token", token); put("party", transferJson.encodeToJsonElement(PartySnapshot.serializer(), snapshot))
                put("locked", localRoom.transferLocked())
                put("social", transferJson.encodeToJsonElement(PartySocial.serializer(), localRoom.transferSocial()))
                put("tickets", buildJsonObject { tickets.forEach { (member, key) -> put(member, key.b64()) } })
            })
            check(withTimeoutOrNull(8_000) { replies.receive() }?.str("type") == "migrationPrepared") { "New host could not prepare the room." }
            recipient.send(frame("migrationCommit") { put("token", token) })
            committed = true
            tickets.forEach { (member, key) ->
                controlOutputs[member]?.trySend(frame("migrationRedirect") {
                    put("address", "${address.hostAddress}:$port"); put("host", target); put("ticket", key.b64())
                })
            }
            withContext(NonCancellable) {
                delay(750)
                sendIncoming(frame("nearbyEnded") { put("message", "Hosting transferred to another listener.") })
            }
        } finally {
            if (!committed) {
                controlOutputs[target]?.trySend(frame("migrationCancel") { put("token", token) })
                localRoom.cancelTransfer()
            }
            transferReply = null; replies.close(); transferBusy.set(false)
        }
    }

    private suspend fun transmit(peer: String, channel: Channel<JsonObject>, asset: NearbyAudioAsset): Boolean =
        audioTransferLocks.computeIfAbsent(peer) { Mutex() }.withLock { transmitLocked(peer, channel, asset) }

    private suspend fun transmitLocked(peer: String, channel: Channel<JsonObject>, asset: NearbyAudioAsset): Boolean {
        val id = asset.track.videoId
        val ack = CompletableDeferred<Boolean>()
        if (audioAcks.putIfAbsent(peer to id, ack) != null) return false
        return try { withTimeoutOrNull(120_000) {
            channel.send(frame("audioStart") {
                put("id", id); put("size", asset.file.length()); put("sha256", asset.sha256)
            })
            asset.file.inputStream().buffered().use { input ->
                val buffer = ByteArray(NEARBY_AUDIO_CHUNK)
                var offset = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    channel.send(frame("audioChunk") {
                        put("id", id); put("offset", offset); put("data", buffer.copyOf(count).b64())
                    })
                    offset += count
                }
            }
            channel.send(frame("audioEnd") { put("id", id) })
            ack.await()
        } == true } finally { audioAcks.remove(peer to id, ack) }
    }

    suspend fun shareAudio(uri: Uri) = withContext(Dispatchers.IO) {
        check(host && !closed && !transferBusy.get() && sharing.compareAndSet(false, true)) { "Only the nearby host can share audio." }
        var prepared: NearbyAudioAsset? = null
        try {
            val asset = NearbyAudio.prepare(context, uri)
            prepared = asset
            val outputs = peerOutputs.entries.map { it.key to it.value }
            val allReady = coroutineScope {
                outputs.map { (peer, output) -> async { transmit(peer, output, asset) } }.awaitAll().all { it }
            }
            check(allReady && !closed) { "A listener did not finish receiving the audio. Try again." }
            val previous = activeAudio
            activeAudio = asset
            room?.publishSharedAudio(asset.track)
            previous?.let { NearbyAudio.remove(it.track.videoId) }
            prepared = null
        } finally {
            prepared?.let { room?.audioStatus("audioAbort", it.track.videoId); NearbyAudio.remove(it.track.videoId) }
            sharing.set(false)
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
        bluetooth.close()
        promotion?.let { cancelPromotion(it.token) }
        if (host) NearbyHostService.stop(context)
        registration?.let { runCatching { nsd?.unregisterService(it) } }
        runCatching { server?.close() }
        sockets.forEach { runCatching { it.close() } }
        scope.cancel(); incoming.close(); keys.clear()
        audioReceiver.close()
        activeAudio?.let { NearbyAudio.remove(it.track.videoId) }; activeAudio = null
        audioAcks.values.forEach { it.complete(false) }; audioAcks.clear(); peerOutputs.clear(); controlOutputs.clear(); peerAddresses.clear(); audioTransferLocks.clear()
    }
    companion object {
        fun host(context: Context, name: String, capacity: Int) =
            NearbySession(ConnectCrypto.randomId().take(6).uppercase(), name, null, context, capacity)
        fun guest(context: Context, endpoint: NearbyEndpoint, name: String) =
            NearbySession(endpoint.code, name, endpoint, context, 0)
    }
}

