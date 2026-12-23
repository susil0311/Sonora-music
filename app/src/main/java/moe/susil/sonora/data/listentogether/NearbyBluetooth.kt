package moe.susil.sonora.data.listentogether

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import java.net.Inet4Address
import java.net.NetworkInterface
import java.nio.ByteBuffer
import java.util.UUID

/** BLE advertises only the local address, port and public room code; never room keys. */
@SuppressLint("MissingPermission")
internal class NearbyBluetooth(private val context: Context) : AutoCloseable {
    private val uuid = ParcelUuid(UUID.fromString("ca1f72ff-6cbe-47d3-8b0f-57205ece4ae5"))
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var scanner: BluetoothLeScanner? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var scanCallback: ScanCallback? = null
    private var advertisingCallback: AdvertiseCallback? = null

    fun scan(found: (NearbyEndpoint) -> Unit) {
        if (!allowed(context)) return
        runCatching {
            val s = adapter?.bluetoothLeScanner ?: return
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val raw = result.scanRecord?.getServiceData(uuid) ?: return
                    if (raw.size != 9) return
                    val b = ByteBuffer.wrap(raw)
                    val code = List(3) { "%02X".format(b.get().toInt() and 255) }.joinToString("")
                    val address = List(4) { b.get().toInt() and 255 }.joinToString(".")
                    val port = b.short.toInt() and 0xffff
                    manualNearbyEndpoint(code, "$address:$port")?.let(found)
                }
            }
            scanner = s; scanCallback = callback
            s.startScan(listOf(ScanFilter.Builder().setServiceData(uuid, byteArrayOf()).build()),
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build(), callback)
        }
    }
    fun advertise(code: String, address: String) {
        if (!allowed(context)) return
        val endpoint = manualNearbyEndpoint(code, address) ?: return
        if (endpoint.address !is Inet4Address) return
        runCatching {
            val a = adapter?.bluetoothLeAdvertiser ?: return
            val payload = ByteBuffer.allocate(9).apply {
                code.chunked(2).forEach { put(it.toInt(16).toByte()) }
                put(endpoint.address.address); putShort(endpoint.port.toShort())
            }.array()
            val callback = object : AdvertiseCallback() {}
            advertiser = a; advertisingCallback = callback
            a.startAdvertising(AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                .setConnectable(false).build(),
                AdvertiseData.Builder().addServiceData(uuid, payload).setIncludeDeviceName(false).build(), callback)
        }
    }
    override fun close() {
        runCatching { scanCallback?.let { scanner?.stopScan(it) } }
        runCatching { advertisingCallback?.let { advertiser?.stopAdvertising(it) } }
        scanCallback = null; advertisingCallback = null; scanner = null; advertiser = null
    }
    companion object {
        fun permissions(): Array<String> = if (Build.VERSION.SDK_INT >= 31) arrayOf(
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) else emptyArray()
        fun allowed(context: Context): Boolean = Build.VERSION.SDK_INT >= 31 &&
            permissions().all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }
}

internal fun hasNearbyNetwork(): Boolean = runCatching {
    NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.toList() }.any { it is Inet4Address && isLocalPeer(it) }
}.getOrDefault(false)
