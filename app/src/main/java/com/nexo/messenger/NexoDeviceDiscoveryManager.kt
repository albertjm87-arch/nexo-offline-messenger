package com.nexo.messenger

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.Manifest
import java.util.UUID

internal object NexoDeviceDiscoveryProtocol {
    val SERVICE_UUID: UUID =
        UUID.fromString("7b7e0001-6d4e-4e58-9a31-4e45584f0001")
}

internal enum class NexoDiscoveryTransport {
    BLUETOOTH_LE,
    WIFI_DIRECT
}

internal data class NexoDiscoveredDevice(
    val id: String,
    val displayName: String,
    val transport: NexoDiscoveryTransport
)

internal class NexoDeviceDiscoveryManager(context: Context) {

    private val appContext = context.applicationContext
    private val bluetoothManager =
        appContext.getSystemService(BluetoothManager::class.java)

    private var scanner: BluetoothLeScanner? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var isScanning = false
    val isActive: Boolean
        get() = isScanning

    private var devicesChanged: ((List<NexoDiscoveredDevice>) -> Unit)? = null
    private var statusChanged: ((String) -> Unit)? = null

    private val discoveredDevices =
        linkedMapOf<String, NexoDiscoveredDevice>()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val deviceId = result.device.address ?: return

            val snapshot = synchronized(discoveredDevices) {
                discoveredDevices[deviceId] = NexoDiscoveredDevice(
                    id = deviceId,
                    displayName = "Dispositivo NEXO cercano",
                    transport = NexoDiscoveryTransport.BLUETOOTH_LE
                )
                discoveredDevices.values.toList()
            }

            devicesChanged?.invoke(snapshot)
        }

        override fun onScanFailed(errorCode: Int) {
            val callback = statusChanged
            stop()
            callback?.invoke(
                "La búsqueda BLE falló. Código: $errorCode"
            )
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            statusChanged?.invoke(
                "NEXO está anunciándose y buscando dispositivos cercanos."
            )
        }

        override fun onStartFailure(errorCode: Int) {
            statusChanged?.invoke(
                "La búsqueda continúa, pero falló el anuncio BLE. Código: $errorCode"
            )
        }
    }

    private fun hasRequiredPermissions(): Boolean {
        val requiredPermissions = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        return requiredPermissions.all { permission ->
            appContext.checkSelfPermission(permission) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun start(
        onDevicesChanged: (List<NexoDiscoveredDevice>) -> Unit,
        onStatusChanged: (String) -> Unit
    ): Boolean {
        devicesChanged = onDevicesChanged
        statusChanged = onStatusChanged

        if (isScanning) {
            onStatusChanged("La búsqueda de dispositivos NEXO ya está activa.")
            return true
        }

        if (!hasRequiredPermissions()) {
            stop()
            onStatusChanged("Faltan permisos para descubrir dispositivos cercanos.")
            return false
        }

        val adapter = bluetoothManager?.adapter
        if (adapter == null) {
            stop()
            onStatusChanged("Este dispositivo no dispone de Bluetooth.")
            return false
        }

        val bluetoothEnabled = try {
            adapter.isEnabled
        } catch (_: SecurityException) {
            false
        }

        if (!bluetoothEnabled) {
            stop()
            onStatusChanged("Activa Bluetooth para buscar dispositivos cercanos.")
            return false
        }

        val currentScanner = adapter.bluetoothLeScanner
        if (currentScanner == null) {
            stop()
            onStatusChanged("El escáner Bluetooth LE no está disponible.")
            return false
        }

        scanner = currentScanner
        advertiser = adapter.bluetoothLeAdvertiser

        return try {
            advertiser?.startAdvertising(
                AdvertiseSettings.Builder()
                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                    .setConnectable(false)
                    .build(),
                AdvertiseData.Builder()
                    .addServiceUuid(
                        ParcelUuid(NexoDeviceDiscoveryProtocol.SERVICE_UUID)
                    )
                    .setIncludeDeviceName(false)
                    .setIncludeTxPowerLevel(false)
                    .build(),
                advertiseCallback
            )

            currentScanner.startScan(
                listOf(
                    ScanFilter.Builder()
                        .setServiceUuid(
                            ParcelUuid(NexoDeviceDiscoveryProtocol.SERVICE_UUID)
                        )
                        .build()
                ),
                ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                    .build(),
                scanCallback
            )
            isScanning = true

            if (advertiser == null) {
                onStatusChanged(
                    "Buscando dispositivos NEXO por BLE. Este teléfono no admite publicidad BLE."
                )
            } else {
                onStatusChanged("Buscando dispositivos NEXO cercanos por BLE.")
            }
            true
        } catch (_: SecurityException) {
            stop()
            onStatusChanged("Android denegó el acceso a Bluetooth.")
            false
        } catch (_: IllegalStateException) {
            stop()
            onStatusChanged("Bluetooth no está disponible en este momento.")
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        try {
            scanner?.stopScan(scanCallback)
        } catch (_: SecurityException) {
            // El permiso pudo revocarse mientras se ejecutaba el escaneo.
        } catch (_: IllegalStateException) {
            // El escáner pudo haberse detenido desde el sistema.
        }

        try {
            advertiser?.stopAdvertising(advertiseCallback)
        } catch (_: SecurityException) {
            // El permiso pudo revocarse mientras se anunciaba el servicio.
        } catch (_: IllegalStateException) {
            // La publicidad pudo haberse detenido desde el sistema.
        }

        scanner = null
        advertiser = null
        isScanning = false

        synchronized(discoveredDevices) {
            discoveredDevices.clear()
        }

        devicesChanged?.invoke(emptyList())
        devicesChanged = null
        statusChanged = null
    }
}
