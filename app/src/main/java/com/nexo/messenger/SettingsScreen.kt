package com.nexo.messenger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SettingsWhite: Color
    @Composable get() = LocalNexoPalette.current.text

private val SettingsCyan: Color
    @Composable get() = LocalNexoPalette.current.primary

private val SettingsMuted: Color
    @Composable get() = LocalNexoPalette.current.mutedText

private val SettingsLine: Color
    @Composable get() = LocalNexoPalette.current.glassLine

private data class SettingsOption(
    val title: String,
    val description: String,
    val symbol: String,
    val detail: String
)

@Composable
fun SettingsScreen(
    onChooseImage: () -> Unit,
    onAppearanceModeChange: (String) -> Unit
) {
    var selectedOption by remember {
        mutableStateOf<SettingsOption?>(null)
    }

    val options = listOf(
        SettingsOption(
            "Cuenta y perfil",
            "Tu información personal",
            "◎",
            "Aquí podrás administrar tu nombre, fotografía y datos de perfil. " +
            "Estas herramientas se incorporarán en la etapa de perfil."
        ),
        SettingsOption(
            "Chats",
            "Preferencias de conversación",
            "◉",
            "Aquí se reunirán las preferencias de conversación, fondos personalizados, " +
            "organización y archivado automático de chats."
        ),
        SettingsOption(
            "Conexiones",
            "Búsqueda de dispositivos cercanos",
            "⌁",
            "Configura cuándo NEXO debe buscar dispositivos cercanos para establecer conexiones sin internet."
        ),
        SettingsOption(
            "Notificaciones",
            "Avisos y alertas",
            "♢",
            "Aquí podrás configurar los avisos de NEXO. El sistema de notificaciones " +
            "todavía está pendiente de implementación."
        ),
        SettingsOption(
            "Privacidad",
            "Control de tu información",
            "◇",
            "Aquí se reunirán los controles de privacidad, protección de conversaciones, " +
            "espacio privado y bloqueo de la aplicación."
        ),
        SettingsOption(
            "Apariencia",
            "Temas y personalización",
            "✧",
            "NEXO Adaptive Glass permitirá adaptar los colores y el estilo visual " +
            "a una fotografía elegida por ti."
        ),
        SettingsOption(
            "Almacenamiento",
            "Datos y espacio utilizado",
            "▤",
            "Aquí podrás consultar y administrar los archivos y datos almacenados por NEXO. " +
            "Las herramientas todavía están pendientes."
        ),
        SettingsOption(
            "Acerca de NEXO",
            "Información de la aplicación",
            "ⓘ",
            "NEXO\nTu red. Sin internet.\n\nVersión 0.1.0\n\n" +
            "Mensajería local en desarrollo. La comunicación entre dispositivos " +
            "todavía no está implementada."
        )
    )

    if (selectedOption == null) {
        SettingsMenu(
            options = options,
            onSelect = { selectedOption = it }
        )
    } else {
        SettingsCategoryScreen(
            option = selectedOption!!,
            onBack = { selectedOption = null },
            onChooseImage = onChooseImage,
            onAppearanceModeChange = onAppearanceModeChange
        )
    }
}

@Composable
private fun SettingsMenu(
    options: List<SettingsOption>,
    onSelect: (SettingsOption) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(25.dp))

        Text(
            "NEXO",
            color = SettingsCyan,
            fontSize = 12.sp,
            letterSpacing = 4.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(12.dp))

        Text(
            "Ajustes",
            color = SettingsWhite,
            fontSize = 29.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "Personaliza tu experiencia",
            color = SettingsMuted,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(25.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp)
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .background(
                            SettingsCyan.copy(alpha = 0.35f),
                            CircleShape
                        )
                        .border(1.dp, SettingsLine, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "N",
                        color = SettingsCyan,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.width(15.dp))

                Column {
                    Text(
                        "NEXO",
                        color = SettingsWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tu red. Sin internet.",
                        color = SettingsMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(26.dp))

        Text(
            "GENERAL",
            color = SettingsCyan,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )

        Spacer(Modifier.height(12.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column {
                options.forEachIndexed { index, option ->
                    SettingsRow(
                        option = option,
                        onClick = { onSelect(option) }
                    )

                    if (index < options.lastIndex) {
                        Spacer(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(1.dp)
                                .background(SettingsLine)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            "NEXO • VERSIÓN 0.1.0",
            color = SettingsMuted,
            fontSize = 10.sp,
            letterSpacing = 1.5.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsCategoryScreen(
    option: SettingsOption,
    onBack: () -> Unit,
    onChooseImage: () -> Unit,
    onAppearanceModeChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(22.dp))

        Row(
            modifier = Modifier
                .clickable(onClick = onBack)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "‹",
                color = SettingsCyan,
                fontSize = 30.sp
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Volver a Ajustes",
                color = SettingsCyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .size(54.dp)
                .background(
                    SettingsCyan.copy(alpha = 0.25f),
                    RoundedCornerShape(16.dp)
                )
                .border(
                    1.dp,
                    SettingsLine,
                    RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                option.symbol,
                color = SettingsCyan,
                fontSize = 27.sp
            )
        }

        Spacer(Modifier.height(17.dp))

        Text(
            option.title,
            color = SettingsWhite,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(6.dp))

        Text(
            option.description,
            color = SettingsMuted,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(24.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp)
        ) {
            Text(
                option.detail,
                modifier = Modifier.padding(18.dp),
                color = SettingsWhite,
                fontSize = 14.sp,
                lineHeight = 22.sp
            )
        }

        Spacer(Modifier.height(20.dp))

        if (option.title == "Apariencia") {
            AppearanceModeSettings(onChooseImage, onAppearanceModeChange)
        } else if (option.title == "Conexiones") {
            DeviceDiscoverySettings()
        } else if (option.title == "Chats") {
            DeferredMessageTtlSettings()
            Spacer(Modifier.height(16.dp))
            AutoArchiveSettings()
        } else if (option.title != "Acerca de NEXO") {
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        "ESTADO",
                        color = SettingsCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )

                    Spacer(Modifier.height(9.dp))

                    Text(
                        "Sección en preparación",
                        color = SettingsWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(Modifier.height(5.dp))

                    Text(
                        "Sus controles se habilitarán cuando implementemos esta etapa de NEXO.",
                        color = SettingsMuted,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(30.dp))
    }
}


@Composable
private fun DeferredMessageTtlSettings() {
    val context = LocalContext.current
    var selectedTtl by remember {
        mutableStateOf(NexoPreferences.getDeferredMessageTtl(context))
    }

    val options = listOf(
        "1 hora" to (1L * 60 * 60 * 1000),
        "6 horas" to (6L * 60 * 60 * 1000),
        "12 horas" to (12L * 60 * 60 * 1000),
        "24 horas" to (24L * 60 * 60 * 1000),
        "3 días" to (3L * 24 * 60 * 60 * 1000),
        "7 días" to (7L * 24 * 60 * 60 * 1000),
        "15 días" to (15L * 24 * 60 * 60 * 1000),
        "30 días" to (30L * 24 * 60 * 60 * 1000),
        "Sin caducidad" to NexoPreferences.NO_EXPIRATION
    )

    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                "CADUCIDAD DE MENSAJES",
                color = SettingsCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )

            Spacer(Modifier.height(8.dp))

            Text(
                "Elige cuánto tiempo permanecerá disponible un mensaje pendiente de entrega. El cambio solo afectará a los mensajes nuevos.",
                color = SettingsMuted,
                fontSize = 12.sp,
                lineHeight = 19.sp
            )

            Spacer(Modifier.height(14.dp))

            options.forEach { (label, duration) ->
                val selected = selectedTtl == duration

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .background(
                            if (selected) SettingsCyan.copy(alpha = 0.16f)
                            else Color.Transparent,
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            if (selected) SettingsCyan else SettingsLine,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            NexoPreferences.setDeferredMessageTtl(context, duration)
                            selectedTtl = duration
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        color = SettingsWhite,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )

                    Text(
                        if (selected) "✓" else "○",
                        color = if (selected) SettingsCyan else SettingsMuted,
                        fontSize = 18.sp
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                "Los mensajes caducados no se entregarán, pero permanecerán en el historial del chat.",
                color = SettingsMuted,
                fontSize = 11.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun AutoArchiveSettings() {
    val context = LocalContext.current
    var selectedDelay by remember {
        mutableStateOf(NexoPreferences.getAutoArchiveDelay(context))
    }

    val options = listOf(
        "24 horas" to (24L * 60 * 60 * 1000),
        "48 horas" to (48L * 60 * 60 * 1000),
        "7 días" to (7L * 24 * 60 * 60 * 1000),
        "Nunca" to NexoPreferences.NEVER_AUTO_ARCHIVE
    )

    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                "ARCHIVADO AUTOMÁTICO",
                color = SettingsCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )

            Spacer(Modifier.height(8.dp))

            Text(
                "Las conversaciones sin actividad se moverán a Archivados después del tiempo elegido. No se eliminarán mensajes ni historiales.",
                color = SettingsMuted,
                fontSize = 12.sp,
                lineHeight = 19.sp
            )

            Spacer(Modifier.height(14.dp))

            options.forEach { (label, duration) ->
                val selected = selectedDelay == duration

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .background(
                            if (selected) SettingsCyan.copy(alpha = 0.16f)
                            else Color.Transparent,
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            if (selected) SettingsCyan else SettingsLine,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            NexoPreferences.setAutoArchiveDelay(context, duration)
                            selectedDelay = duration
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        color = SettingsWhite,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )

                    Text(
                        if (selected) "✓" else "○",
                        color = if (selected) SettingsCyan else SettingsMuted,
                        fontSize = 18.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun AppearanceModeSettings(
    onChooseImage: () -> Unit,
    onAppearanceModeChange: (String) -> Unit
) {
    val context = LocalContext.current

    val savedAppearanceMode = NexoPreferences.getAppearanceMode(context)

    var appearanceMode by remember {
        mutableStateOf(savedAppearanceMode)
    }

    LaunchedEffect(savedAppearanceMode) {
        appearanceMode = savedAppearanceMode
    }

    val modes = listOf(
        NexoPreferences.ORIGINAL to "Original",
        NexoPreferences.AUTOMATIC to "Automático",
        NexoPreferences.CUSTOM to "Personalizado"
    )

    Text(
        "MODO DE APARIENCIA",
        color = SettingsCyan,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 2.sp
    )

    Spacer(Modifier.height(12.dp))

    modes.forEach { (mode, label) ->
        val selected = appearanceMode == mode

        GlassPanel(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    NexoPreferences.setAppearanceMode(context, mode)
                    appearanceMode = mode
                    onAppearanceModeChange(mode)
                },
            shape = RoundedCornerShape(17.dp)
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = 16.dp,
                    vertical = 17.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        label,
                        color = if (selected) SettingsCyan else SettingsWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(Modifier.height(4.dp))

                    Text(
                        when (mode) {
                            NexoPreferences.ORIGINAL ->
                                "Conservar el estilo original de NEXO."
                            NexoPreferences.AUTOMATIC ->
                                "Adapta los colores de NEXO a partir de una fotografía elegida."
                            else ->
                                "La edición manual de colores estará disponible en una próxima actualización."
                        },
                        color = SettingsMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }

                Text(
                    if (selected) "✓" else "○",
                    color = if (selected) SettingsCyan else SettingsMuted,
                    fontSize = 21.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))
    }

    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onChooseImage),
        shape = RoundedCornerShape(17.dp)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Elegir fotografía",
                    color = SettingsWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Usar una imagen como fuente de colores de NEXO Adaptive Glass.",
                    color = SettingsMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
            Text("＋", color = SettingsCyan, fontSize = 24.sp)
        }
    }

    Spacer(Modifier.height(12.dp))

    Text(
        "La paleta de colores extraída queda guardada en este dispositivo.",
        color = SettingsMuted,
        fontSize = 11.sp,
        lineHeight = 17.sp
    )
}

@Composable
private fun SettingsRow(
    option: SettingsOption,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(
                    SettingsCyan.copy(alpha = 0.22f),
                    RoundedCornerShape(13.dp)
                )
                .border(
                    1.dp,
                    SettingsLine,
                    RoundedCornerShape(13.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                option.symbol,
                color = SettingsCyan,
                fontSize = 21.sp
            )
        }

        Spacer(Modifier.width(13.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                option.title,
                color = SettingsWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                option.description,
                color = SettingsMuted,
                fontSize = 11.sp
            )
        }

        Text(
            "›",
            color = SettingsCyan,
            fontSize = 25.sp
        )
    }
}


@Composable
private fun DeviceDiscoverySettings() {
    val context = LocalContext.current
    var selectedMode by remember {
        mutableStateOf(NexoPreferences.getDeviceDiscoveryMode(context))
    }

    val options = listOf(
        Triple(
            NexoPreferences.DEVICE_DISCOVERY_MANUAL,
            "Manual (recomendado)",
            "La búsqueda solo comenzará cuando pulses Buscar dispositivos."
        ),
        Triple(
            NexoPreferences.DEVICE_DISCOVERY_AUTOMATIC,
            "Automática",
            "NEXO iniciará la búsqueda al abrir la sección Conexiones."
        )
    )

    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                "BÚSQUEDA DE DISPOSITIVOS",
                color = SettingsCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )

            Spacer(Modifier.height(8.dp))

            Text(
                "Elige cuándo quieres que NEXO busque dispositivos cercanos. " +
                    "La búsqueda local está diseñada para funcionar sin internet.",
                color = SettingsMuted,
                fontSize = 12.sp,
                lineHeight = 19.sp
            )

            Spacer(Modifier.height(14.dp))

            options.forEach { (mode, title, description) ->
                val selected = selectedMode == mode

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .background(
                            if (selected) SettingsCyan.copy(alpha = 0.16f)
                            else Color.Transparent,
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            if (selected) SettingsCyan else SettingsLine,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            NexoPreferences.setDeviceDiscoveryMode(context, mode)
                            selectedMode = mode
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            title,
                            color = SettingsWhite,
                            fontSize = 14.sp,
                            fontWeight = if (selected) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Normal
                            }
                        )

                        Spacer(Modifier.height(4.dp))

                        Text(
                            description,
                            color = SettingsMuted,
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    Text(
                        if (selected) "✓" else "○",
                        color = if (selected) SettingsCyan else SettingsMuted,
                        fontSize = 18.sp
                    )
                }
            }
        }
    }
}
