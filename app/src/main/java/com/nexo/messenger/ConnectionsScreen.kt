package com.nexo.messenger

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


private fun createNexoQrBitmap(payload: String): Bitmap {
    val matrix = QRCodeWriter().encode(
        payload,
        BarcodeFormat.QR_CODE,
        900,
        900
    )
    val pixels = IntArray(matrix.width * matrix.height)

    for (y in 0 until matrix.height) {
        for (x in 0 until matrix.width) {
            pixels[y * matrix.width + x] =
                if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
        }
    }

    return Bitmap.createBitmap(
        pixels,
        matrix.width,
        matrix.height,
        Bitmap.Config.ARGB_8888
    )
}

@Composable
fun ConnectionsScreen(
    repository: NexoChatRepository,
    contacts: List<NexoContact>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pairedDevices by repository.observePairedDevices()
        .collectAsState(initial = emptyList())

    var identity by remember { mutableStateOf<NexoDeviceIdentity?>(null) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val palette = LocalNexoPalette.current
    var fingerprintInput by remember { mutableStateOf("") }

    val bleDiscoveryManager = remember(context) {
        NexoDeviceDiscoveryManager(context)
    }
    val wifiDiscoveryManager = remember(context) {
        NexoWifiDirectDiscoveryManager(context)
    }
    var bleDiscoveredDevices by remember {
        mutableStateOf<List<NexoDiscoveredDevice>>(emptyList())
    }
    var wifiDiscoveredDevices by remember {
        mutableStateOf<List<NexoDiscoveredDevice>>(emptyList())
    }
    var bleDiscoveryStatus by remember { mutableStateOf("BLE: detenido.") }
    var wifiDiscoveryStatus by remember { mutableStateOf("Wi-Fi Direct: detenido.") }
    val discoveryStatus = "$bleDiscoveryStatus\n$wifiDiscoveryStatus"
    var discoveryRunning by remember { mutableStateOf(false) }

    val discoveredDevices = bleDiscoveredDevices + wifiDiscoveredDevices

    val requiredDiscoveryPermissions = buildList {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }.distinct().toTypedArray()

    val beginDeviceDiscovery: () -> Unit = {
        bleDiscoveredDevices = emptyList()
        wifiDiscoveredDevices = emptyList()

        bleDiscoveryManager.start(
            onDevicesChanged = { bleDiscoveredDevices = it },
            onStatusChanged = {
                bleDiscoveryStatus = "BLE: $it"
                discoveryRunning =
                    bleDiscoveryManager.isActive || wifiDiscoveryManager.isActive
            }
        )
        wifiDiscoveryManager.start(
            onDevicesChanged = { wifiDiscoveredDevices = it },
            onStatusChanged = {
                wifiDiscoveryStatus = "Wi-Fi Direct: $it"
                discoveryRunning =
                    bleDiscoveryManager.isActive || wifiDiscoveryManager.isActive
            }
        )
        discoveryRunning = bleDiscoveryManager.isActive || wifiDiscoveryManager.isActive

    }

    val discoveryPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val allPermissionsGranted = requiredDiscoveryPermissions.all { permission ->
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }

        if (allPermissionsGranted) {
            beginDeviceDiscovery()
        } else {
            bleDiscoveryManager.stop()
            wifiDiscoveryManager.stop()
            bleDiscoveredDevices = emptyList()
            wifiDiscoveredDevices = emptyList()
            discoveryRunning = false
            bleDiscoveryStatus = "BLE: se necesitan permisos de dispositivos cercanos."
            wifiDiscoveryStatus = "Wi-Fi Direct: se necesitan permisos de dispositivos cercanos."
        }
    }

    fun requestOrStartDeviceDiscovery() {
        val missingPermissions = requiredDiscoveryPermissions.filter { permission ->
            context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isEmpty()) {
            beginDeviceDiscovery()
        } else {
            discoveryPermissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    fun stopDeviceDiscovery() {
        bleDiscoveryManager.stop()
        wifiDiscoveryManager.stop()
        bleDiscoveredDevices = emptyList()
        wifiDiscoveredDevices = emptyList()
        discoveryRunning = false
        bleDiscoveryStatus = "BLE: detenido."
        wifiDiscoveryStatus = "Wi-Fi Direct: detenido."
    }

    DisposableEffect(bleDiscoveryManager, wifiDiscoveryManager) {
        onDispose {
            bleDiscoveryManager.stop()
            wifiDiscoveryManager.stop()
        }
    }

    LaunchedEffect(context) {
        if (
            NexoPreferences.getDeviceDiscoveryMode(context) ==
            NexoPreferences.DEVICE_DISCOVERY_AUTOMATIC
        ) {
            requestOrStartDeviceDiscovery()
        }
    }

    LaunchedEffect(context) {
        try {
            identity = withContext(Dispatchers.IO) {
                NexoIdentityManager.getOrCreateIdentity(context)
            }
        } catch (error: Exception) {
            errorMessage = error.message ?: "No se pudo cargar la identidad."
        }
    }

    fun generateQr() {
        scope.launch {
            busy = true
            errorMessage = null
            try {
                val payload = withContext(Dispatchers.IO) {
                    NexoPairingProtocol.createOffer(context)
                }
                qrBitmap = withContext(Dispatchers.Default) {
                    createNexoQrBitmap(payload)
                }
                statusMessage = "Código QR válido durante cinco minutos."
            } catch (error: Exception) {
                errorMessage = error.message ?: "No se pudo generar el código QR."
            } finally {
                busy = false
            }
        }
    }

    val scanOptions = remember {
        ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt("Escanea el QR de otro dispositivo NEXO")
            .setBeepEnabled(false)
            .setOrientationLocked(true)
    }

    var scannedPayload by remember { mutableStateOf<String?>(null) }

    val scanLauncher = rememberLauncherForActivityResult(
        ScanContract()
    ) { result ->
        if (!result.contents.isNullOrBlank()) {
            scannedPayload = result.contents
        }
    }

    val cameraPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                scanLauncher.launch(scanOptions)
            } else {
                errorMessage = "Se necesita permiso de cámara para escanear."
            }
        }

    var selectedContactForPairing by remember {
        mutableStateOf<NexoContact?>(null)
    }
    var pendingReplacementDevice by remember {
        mutableStateOf<PairedDeviceEntity?>(null)
    }
    var selectedDeviceForVerification by remember {
        mutableStateOf<PairedDeviceEntity?>(null)
    }
    var selectedDeviceForRemoval by remember {
        mutableStateOf<PairedDeviceEntity?>(null)
    }

    LaunchedEffect(scannedPayload) {
        if (scannedPayload != null) {
            if (contacts.isEmpty()) {
                errorMessage = "Primero guarda un contacto en NEXO."
                scannedPayload = null
            } else {
                selectedContactForPairing = null
            }
        }
    }

    fun importPairingOffer(
        contact: NexoContact,
        expectedExistingFingerprint: String? = null
    ) {
        val payload = scannedPayload ?: return
        scope.launch {
            busy = true
            errorMessage = null
            try {
                withContext(Dispatchers.IO) {
                    repository.ensureConversation(contact)
                    repository.pairDeviceFromOffer(
                        contact.id,
                        payload,
                        expectedExistingFingerprint
                    )
                }
                statusMessage = "Dispositivo asociado. Verifica su huella antes de usarlo."
                scannedPayload = null
                selectedContactForPairing = null
                pendingReplacementDevice = null
            } catch (error: Exception) {
                errorMessage = error.message ?: "No se pudo asociar el dispositivo."
            } finally {
                busy = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassPanel(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Identidad de este dispositivo",
                        color = palette.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        identity?.userId ?: "Cargando identidad...",
                        color = palette.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        identity?.fingerprint?.chunked(4)?.joinToString(" ") ?: "Huella no disponible",
                        color = palette.mutedText
                    )
                    Button(
                        onClick = ::generateQr,
                        enabled = identity != null && !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (busy) "Procesando..." else "Generar mi código QR")
                    }
                    qrBitmap?.let { bitmap ->
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Código QR de emparejamiento NEXO",
                            modifier = Modifier.size(240.dp)
                        )
                    }
                    Text(
                        "El código QR permite asociar otro dispositivo. Después compara las huellas.",
                        color = palette.mutedText
                    )
                }
            }
        }

        item {
            GlassPanel(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Vincular otro dispositivo",
                        color = palette.text,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                    Text(
                        "Escanea el código QR del otro dispositivo NEXO.",
                        color = palette.mutedText
                    )
                    Button(
                        onClick = {
                            if (context.checkSelfPermission(Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                scanLauncher.launch(scanOptions)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Escanear código QR")
                    }
                }
            }
        }

        item {
            GlassPanel(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Dispositivos cercanos",
                        color = palette.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(discoveryStatus, color = palette.mutedText)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { requestOrStartDeviceDiscovery() },
                            enabled = !discoveryRunning,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Buscar dispositivos")
                        }
                        OutlinedButton(
                            onClick = { stopDeviceDiscovery() },
                            enabled = discoveryRunning,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Detener")
                        }
                    }
                    if (discoveredDevices.isEmpty()) {
                        Text(
                            "Todavía no se han encontrado dispositivos NEXO.",
                            color = palette.mutedText
                        )
                    }
                }
            }
        }

        items(
            discoveredDevices,
            key = { "${it.transport}:${it.id}" }
        ) { device ->
            GlassPanel(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        device.displayName,
                        color = palette.text,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (device.transport == NexoDiscoveryTransport.BLUETOOTH_LE) {
                            "Detectado mediante Bluetooth LE"
                        } else {
                            "Detectado mediante Wi-Fi Direct"
                        },
                        color = palette.mutedText
                    )
                    Text(
                        "Para asociarlo, utiliza el código QR y verifica la huella.",
                        color = palette.mutedText
                    )
                }
            }
        }

        item {
            Text(
                "Dispositivos asociados",
                color = palette.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
            )
        }

        if (pairedDevices.isEmpty()) {
            item {
                Text(
                    "Todavía no hay dispositivos asociados.",
                    color = palette.mutedText,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        }

        items(pairedDevices, key = { it.localContactId }) { device ->
            val contactName = contacts.firstOrNull {
                it.id == device.localContactId
            }?.name ?: "Contacto no disponible"

            GlassPanel(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(contactName, color = palette.text, fontWeight = FontWeight.Bold)
                    Text("ID remoto: ${device.remoteUserId}", color = palette.mutedText)
                    Text(
                        device.fingerprint.chunked(4).joinToString(" "),
                        color = palette.primary
                    )
                    Text(
                        if (device.verificationStatus == PairingVerificationStatus.VERIFIED) {
                            "Huella verificada"
                        } else {
                            "Pendiente de verificar"
                        },
                        color = palette.mutedText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                fingerprintInput = ""
                                selectedDeviceForVerification = device
                            },
                            enabled = device.verificationStatus != PairingVerificationStatus.VERIFIED,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Verificar")
                        }
                        TextButton(
                            onClick = { selectedDeviceForRemoval = device },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Desvincular")
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                statusMessage?.let {
                    Text(it, color = palette.primary)
                }
                errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (
        scannedPayload != null &&
        contacts.isNotEmpty() &&
        pendingReplacementDevice == null
    ) {
        AlertDialog(
            onDismissRequest = {
                scannedPayload = null
                selectedContactForPairing = null
            },
            title = { Text("Asociar dispositivo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Selecciona el contacto al que pertenece este dispositivo.")
                    contacts.forEach { contact ->
                        TextButton(
                            onClick = {
                                selectedContactForPairing = contact
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (selectedContactForPairing?.id == contact.id) {
                                    "✓ ${contact.name}"
                                } else {
                                    contact.name
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedContactForPairing != null && !busy,
                    onClick = {
                        selectedContactForPairing?.let { contact ->
                            val existing = pairedDevices.firstOrNull {
                                it.localContactId == contact.id
                            }
                            if (existing == null) {
                                importPairingOffer(contact)
                            } else {
                                pendingReplacementDevice = existing
                            }
                        }
                    }
                ) {
                    Text("Asociar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scannedPayload = null
                        selectedContactForPairing = null
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    pendingReplacementDevice?.let { existingDevice ->
        AlertDialog(
            onDismissRequest = {
                if (!busy) pendingReplacementDevice = null
            },
            title = { Text("Reemplazar dispositivo asociado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Este contacto ya tiene un dispositivo asociado: " +
                            existingDevice.remoteUserId
                    )
                    Text(
                        "Huella actual: " +
                            existingDevice.fingerprint.chunked(4).joinToString(" ")
                    )
                    Text(
                        "Si continúas, se sustituirá esta identidad. " +
                            "El nuevo dispositivo quedará pendiente de verificar."
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && selectedContactForPairing != null,
                    onClick = {
                        selectedContactForPairing?.let { contact ->
                            importPairingOffer(
                                contact,
                                existingDevice.fingerprint
                            )
                        }
                    }
                ) {
                    Text(if (busy) "Procesando..." else "Confirmar reemplazo")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { pendingReplacementDevice = null }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    selectedDeviceForVerification?.let { device ->
        AlertDialog(
            onDismissRequest = {
                if (!busy) selectedDeviceForVerification = null
            },
            title = { Text("Verificar huella digital") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Compara esta huella con la que aparece en el otro dispositivo.")
                    Text(
                        device.fingerprint.chunked(4).joinToString(" "),
                        color = palette.primary,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = fingerprintInput,
                        onValueChange = {
                            fingerprintInput = it.filter { char ->
                                char in "0123456789abcdefABCDEF"
                            }.take(64).uppercase()
                        },
                        label = { Text("Introduce los 64 caracteres") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && fingerprintInput == device.fingerprint,
                    onClick = {
                        scope.launch {
                            busy = true
                            errorMessage = null
                            try {
                                val verified = withContext(Dispatchers.IO) {
                                    repository.confirmPairedDeviceFingerprint(
                                        device.localContactId,
                                        fingerprintInput
                                    )
                                }
                                if (verified) {
                                    statusMessage = "Huella verificada correctamente."
                                    selectedDeviceForVerification = null
                                } else {
                                    errorMessage = "No se pudo confirmar la huella. Comprueba que el dispositivo siga asociado."
                                }
                            } catch (error: Exception) {
                                errorMessage = error.message ?: "Error al verificar la huella."
                            } finally {
                                busy = false
                            }
                        }
                    }
                ) {
                    Text(if (busy) "Verificando..." else "Confirmar huella")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { selectedDeviceForVerification = null }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    selectedDeviceForRemoval?.let { device ->
        AlertDialog(
            onDismissRequest = {
                if (!busy) selectedDeviceForRemoval = null
            },
            title = { Text("Desvincular dispositivo") },
            text = {
                Text(
                    "¿Quieres eliminar la asociación con ${device.remoteUserId}? " +
                        "Tendrás que volver a vincularlo para usarlo."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            errorMessage = null
                            try {
                                val removed = withContext(Dispatchers.IO) {
                                    repository.unpairDevice(device.localContactId)
                                }
                                if (removed) {
                                    statusMessage = "Dispositivo desvinculado."
                                    selectedDeviceForRemoval = null
                                } else {
                                    errorMessage = "El dispositivo ya no estaba asociado."
                                }
                            } catch (error: Exception) {
                                errorMessage = error.message ?: "No se pudo desvincular el dispositivo."
                            } finally {
                                busy = false
                            }
                        }
                    }
                ) {
                    Text(if (busy) "Procesando..." else "Desvincular")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { selectedDeviceForRemoval = null }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}
