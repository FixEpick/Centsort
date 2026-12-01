package com.centsort.app.data.family

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class DiscoveredDevice(
    val name: String,
    val host: String,
    val port: Int
)

/**
 * Локальный Wi-Fi обмен (mDNS + TCP) без интернета.
 * Рукопожатие: взаимный HMAC-challenge по семейному паролю,
 * затем обмен зашифрованными пакетами в обе стороны.
 */
@Singleton
class FamilyP2pManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val SERVICE_TYPE = "_centsort._tcp."
        const val SERVICE_NAME = "Centsort"
        const val PORT = 47831
        private const val DISCOVERY_MS = 6_000L
        private const val SOCKET_TIMEOUT_MS = 10_000
    }

    private val nsdManager: NsdManager?
        get() = context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    /** Одноразовое обнаружение устройств в сети. */
    suspend fun discoverDevices(timeoutMs: Long = DISCOVERY_MS): List<DiscoveredDevice> =
        withContext(Dispatchers.IO) {
            val manager = nsdManager ?: return@withContext emptyList()
            val found = mutableMapOf<String, DiscoveredDevice>()
            val lock = acquireMulticastLock()
            try {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        if (serviceInfo.serviceType != SERVICE_TYPE) return
                        manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(si: NsdServiceInfo) {
                                val host = si.host?.hostAddress ?: return
                                found[host] = DiscoveredDevice(
                                    name = si.serviceName,
                                    host = host,
                                    port = si.port
                                )
                            }
                        })
                    }
                }
                manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
                delay(timeoutMs)
                runCatching { manager.stopServiceDiscovery(listener) }
                found.values.toList()
            } finally {
                lock?.release()
            }
        }

    /**
     * Полный обмен: регистрируем сервис, принимаем входящие и подключаемся
     * к найденным устройствам. [packageProvider] отдаёт наш пакет,
     * [onPackage] вызывается для каждого полученного пакета.
     */
    suspend fun syncNow(
        password: String,
        packageProvider: suspend () -> ByteArray,
        onPackage: suspend (ByteArray) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val lock = acquireMulticastLock()
            var server: ServerSocket? = null
            var registrationListener: NsdManager.RegistrationListener? = null
            try {
                server = ServerSocket(PORT).apply { reuseAddress = true }
                registrationListener = registerService(server.localPort)
                val srv = server!!

                coroutineScope {
                    // Серверная часть: принимаем входящие подключения
                    val serverJob = async {
                        var handled = 0
                        while (true) {
                            val socket = try {
                                srv.accept()
                            } catch (e: Exception) {
                                break
                            }
                            socket.soTimeout = SOCKET_TIMEOUT_MS
                            runCatching {
                                handleConnection(socket, password, isClient = false, packageProvider, onPackage)
                                handled++
                            }
                            socket.close()
                        }
                        handled
                    }

                    // Клиентская часть: ищем и подключаемся к устройствам
                    delay(1_500) // дать сервисам подняться
                    val devices = discoverDevices(4_000)
                    var clientHandled = 0
                    devices.forEach { device ->
                        runCatching {
                            Socket().use { socket ->
                                socket.connect(
                                    java.net.InetSocketAddress(device.host, device.port),
                                    SOCKET_TIMEOUT_MS
                                )
                                socket.soTimeout = SOCKET_TIMEOUT_MS
                                handleConnection(socket, password, isClient = true, packageProvider, onPackage)
                                clientHandled++
                            }
                        }
                    }

                    delay(1_000) // окно для входящих
                    srv.close()
                    clientHandled + (serverJob.await())
                }
            } finally {
                runCatching { registrationListener?.let { nsdManager?.unregisterService(it) } }
                runCatching { server?.close() }
                lock?.release()
            }
        }
    }

    private fun registerService(port: Int): NsdManager.RegistrationListener? {
        val manager = nsdManager ?: return null
        val info = NsdServiceInfo().apply {
            serviceName = SERVICE_NAME
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(si: NsdServiceInfo, errorCode: Int) {}
            override fun onUnregistrationFailed(si: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceRegistered(si: NsdServiceInfo) {}
            override fun onServiceUnregistered(si: NsdServiceInfo) {}
        }
        return runCatching {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
            listener
        }.getOrNull()
    }

    /**
     * Рукопожатие + обмен пакетами.
     * Сервер: шлёт nonce → ждёт HMAC+nonce клиента → шлёт свой HMAC → читает пакет → шлёт свой.
     * Клиент: читает nonce → шлёт HMAC+nonce → читает HMAC → шлёт пакет → читает пакет.
     */
    private suspend fun handleConnection(
        socket: Socket,
        password: String,
        isClient: Boolean,
        packageProvider: suspend () -> ByteArray,
        onPackage: suspend (ByteArray) -> Unit
    ) = withContext(Dispatchers.IO) {
        val input = DataInputStream(socket.getInputStream())
        val output = DataOutputStream(socket.getOutputStream())

        val myNonce = FamilyCrypto.randomNonce()
        val myPackage = packageProvider()

        if (isClient) {
            // Читаем серверный nonce
            val serverNonce = ByteArray(16).also { input.readFully(it) }
            // Шлём HMAC(serverNonce) + свой nonce
            output.write(FamilyCrypto.hmac(password, serverNonce))
            output.write(myNonce)
            output.flush()
            // Читаем серверный HMAC(clientNonce) и проверяем
            val serverHmac = ByteArray(32).also { input.readFully(it) }
            val expected = FamilyCrypto.hmac(password, myNonce)
            if (!FamilyCrypto.constantTimeEquals(serverHmac, expected)) {
                throw SecurityException("handshake failed")
            }
            // Шлём свой пакет, читаем серверный
            writePackage(output, myPackage)
            val remote = readPackage(input)
            onPackage(remote)
        } else {
            // Шлём свой nonce
            output.write(myNonce)
            output.flush()
            // Читаем HMAC(nonce) клиента и проверяем
            val clientHmac = ByteArray(32).also { input.readFully(it) }
            val expected = FamilyCrypto.hmac(password, myNonce)
            if (!FamilyCrypto.constantTimeEquals(clientHmac, expected)) {
                throw SecurityException("handshake failed")
            }
            // Читаем nonce клиента, шлём HMAC(clientNonce)
            val clientNonce = ByteArray(16).also { input.readFully(it) }
            output.write(FamilyCrypto.hmac(password, clientNonce))
            output.flush()
            // Читаем пакет клиента, шлём свой
            val remote = readPackage(input)
            onPackage(remote)
            writePackage(output, myPackage)
        }
    }

    private fun writePackage(output: DataOutputStream, data: ByteArray) {
        output.writeInt(data.size)
        output.write(data)
        output.flush()
    }

    private fun readPackage(input: DataInputStream): ByteArray {
        val len = input.readInt()
        require(len in 1..50_000_000) { "bad package size" }
        return ByteArray(len).also { input.readFully(it) }
    }

    private fun acquireMulticastLock(): WifiManager.MulticastLock? {
        return try {
            val wifi = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifi?.createMulticastLock("centsort_family")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        } catch (_: Exception) {
            null
        }
    }
}
