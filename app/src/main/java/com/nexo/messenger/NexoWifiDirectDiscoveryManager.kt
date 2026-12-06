package com.nexo.messenger

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.os.Build
import android.os.Looper
import java.util.UUID

internal class NexoWifiDirectDiscoveryManager(context: Context) {

    companion object {
        private const val SERVICE_TYPE = "_nexo._tcp"
    }

    private val appContext = context.applicationContext
    private val wifiManager =
        appContext.getSystemService(WifiP2pManager::class.java)

    private var channel: WifiP2pManager.Channel? = null
    private var serviceRequest: WifiP2pDnsSdServiceRequest? = null
    private var isRunning = false
    private var isStarting = false
    val isActive: Boolean
        get() = isRunning || isStarting
    private var sessionId = 0L
    private var channelGeneration = 0L

    private fun isCurrentSession(session: Long): Boolean =
        sessionId == session

    private var devicesChanged: ((List<NexoDiscoveredDevice>) -> Unit)? = null
    private var statusChanged: ((String) -> Unit)? = null

    private val discoveredDevices =
        linkedMapOf<String, NexoDiscoveredDevice>()

    private fun hasRequiredPermissions(): Boolean {
        val permission = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }

        return appContext.checkSelfPermission(permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun handleDiscoveredDevice(device: WifiP2pDevice) {
        val deviceId = device.deviceAddress
        if (deviceId.isNullOrBlank()) return

        val snapshot = synchronized(discoveredDevices) {
            discoveredDevices[deviceId] = NexoDiscoveredDevice(
                id = deviceId,
                displayName = "Dispositivo NEXO por Wi-Fi Direct",
                transport = NexoDiscoveryTransport.WIFI_DIRECT
            )
            discoveredDevices.values.toList()
        }

        devicesChanged?.invoke(snapshot)
    }

    private fun reportFailure(message: String) {
        val callback = statusChanged
        stop()
        isStarting = false
        isRunning = false
        callback?.invoke(message)
    }

    fun start(
        onDevicesChanged: (List<NexoDiscoveredDevice>) -> Unit,
        onStatusChanged: (String) -> Unit
    ): Boolean {
        devicesChanged = onDevicesChanged
        statusChanged = onStatusChanged

        if (isRunning || isStarting) {
            onStatusChanged("La búsqueda Wi-Fi Direct ya está activa o iniciándose.")
            return true
        }

        val session = ++sessionId

        if (!hasRequiredPermissions()) {
            stop()
            onStatusChanged(
                "Falta permiso para descubrir dispositivos mediante Wi-Fi Direct."
            )
            return false
        }

        val manager = wifiManager
        if (manager == null) {
            stop()
            onStatusChanged("Wi-Fi Direct no está disponible en este dispositivo.")
            return false
        }

        isStarting = true

        return try {
            val currentChannel = channel ?: run {
                val generation = ++channelGeneration

                val initializedChannel = manager.initialize(
                    appContext,
                    Looper.getMainLooper()
                ) {
                    if (channelGeneration != generation) return@initialize

                    sessionId++
                    channelGeneration++
                    channel = null
                    serviceRequest = null
                    isStarting = false
                    isRunning = false

                    synchronized(discoveredDevices) {
                        discoveredDevices.clear()
                    }
                    devicesChanged?.invoke(emptyList())

                    statusChanged?.invoke(
                        "El canal Wi-Fi Direct se desconectó. Reinicia la búsqueda."
                    )
                } ?: run {
                    reportFailure(
                        "Android no pudo inicializar el canal Wi-Fi Direct."
                    )
                    return false
                }

                channel = initializedChannel
                initializedChannel
            }

            manager.setDnsSdResponseListeners(
                currentChannel,
                { _, _, _ -> },
                { fullDomainName, txtRecordMap, sourceDevice ->
                    if (
                        isCurrentSession(session) &&
                        fullDomainName.contains(SERVICE_TYPE) &&
                        txtRecordMap["protocol"] == "1"
                    ) {
                        handleDiscoveredDevice(sourceDevice)
                    }
                }
            )

            val localService = WifiP2pDnsSdServiceInfo.newInstance(
                "NEXO-${UUID.randomUUID().toString().take(8)}",
                SERVICE_TYPE,
                mapOf("protocol" to "1")
            )

            manager.addLocalService(
                currentChannel,
                localService,
                object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        if (!isCurrentSession(session)) return

                        val request = WifiP2pDnsSdServiceRequest.newInstance(
                            SERVICE_TYPE
                        )
                        serviceRequest = request

                        manager.addServiceRequest(
                            currentChannel,
                            request,
                            object : WifiP2pManager.ActionListener {
                                override fun onSuccess() {
                                    if (!isCurrentSession(session)) return

                                    manager.discoverServices(
                                        currentChannel,
                                        object : WifiP2pManager.ActionListener {
                                            override fun onSuccess() {
                                                if (!isCurrentSession(session)) return
                                                isStarting = false
                                                isRunning = true
                                                statusChanged?.invoke(
                                                    "Buscando dispositivos NEXO por Wi-Fi Direct."
                                                )
                                            }

                                            override fun onFailure(reason: Int) {
                                                if (!isCurrentSession(session)) return
                                                reportFailure(
                                                    "No se pudo iniciar la búsqueda Wi-Fi Direct. Código: $reason"
                                                )
                                            }
                                        }
                                    )
                                }

                                override fun onFailure(reason: Int) {
                                    if (!isCurrentSession(session)) return
                                    reportFailure(
                                        "No se pudo registrar la búsqueda Wi-Fi Direct. Código: $reason"
                                    )
                                }
                            }
                        )
                    }

                    override fun onFailure(reason: Int) {
                        if (!isCurrentSession(session)) return
                        reportFailure(
                            "No se pudo anunciar el servicio NEXO por Wi-Fi Direct. Código: $reason"
                        )
                    }
                }
            )

            true
        } catch (_: SecurityException) {
            reportFailure("Android denegó el acceso a Wi-Fi Direct.")
            false
        } catch (_: IllegalStateException) {
            reportFailure("Wi-Fi Direct no está disponible en este momento.")
            false
        }
    }

    fun stop() {
        sessionId++
        val manager = wifiManager
        val currentChannel = channel

        if (manager != null && currentChannel != null) {
            try {
                manager.stopPeerDiscovery(currentChannel, null)
            } catch (_: SecurityException) {
                // El permiso pudo revocarse durante la búsqueda.
            } catch (_: IllegalStateException) {
                // El canal pudo desconectarse desde el sistema.
            }

            try {
                manager.clearLocalServices(currentChannel, null)
            } catch (_: SecurityException) {
                // Se continúa intentando liberar los demás recursos.
            } catch (_: IllegalStateException) {
                // El canal pudo desconectarse desde el sistema.
            }

            try {
                manager.clearServiceRequests(currentChannel, null)
            } catch (_: SecurityException) {
                // Se continúa con la limpieza local.
            } catch (_: IllegalStateException) {
                // El canal pudo desconectarse desde el sistema.
            }
        }

        isStarting = false
        isRunning = false
        serviceRequest = null

        synchronized(discoveredDevices) {
            discoveredDevices.clear()
        }

        devicesChanged?.invoke(emptyList())
        devicesChanged = null
        statusChanged = null
    }
}
