package com.nexo.messenger

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

internal val LocalNexoPalette = staticCompositionLocalOf {
    NexoPalette.Original
}

private val Night: Color
    @Composable get() = LocalNexoPalette.current.background

private val DeepBlue: Color
    @Composable get() = LocalNexoPalette.current.surface

private val Cyan: Color
    @Composable get() = LocalNexoPalette.current.primary

private val White: Color
    @Composable get() = LocalNexoPalette.current.text

private val Muted: Color
    @Composable get() = LocalNexoPalette.current.mutedText

private val GlassLine: Color
    @Composable get() = LocalNexoPalette.current.glassLine

data class Chat(
    val name: String,
    val message: String,
    val time: String,
    val initials: String,
    val unread: Int = 0,
    val color: Color = Color(0xFF287BC5),
    val id: String = ""
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NexoRoot()
        }
    }
}

@Composable
private fun NexoRoot() {
    val context = LocalContext.current

    val initialPalette = remember {
        when (NexoPreferences.getAppearanceMode(context)) {
            NexoPreferences.ORIGINAL -> NexoPalette.Original
            else -> NexoPreferences.getSavedPalette(context)
                ?: NexoPalette.Original
        }
    }

    var activePalette by remember {
        mutableStateOf(initialPalette)
    }

    val imageExecutor = remember {
        Executors.newSingleThreadExecutor()
    }

    val isActive = remember {
        AtomicBoolean(true)
    }

    DisposableEffect(imageExecutor) {
        isActive.set(true)
        onDispose {
            isActive.set(false)
            imageExecutor.shutdownNow()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { imageUri ->
        if (imageUri != null && isActive.get()) {
            try {
                imageExecutor.execute {
                    if (!isActive.get()) return@execute
                    try {
                        val extracted = NexoColorExtractor.extract(
                            context,
                            imageUri
                        )

                        val newPalette = extracted?.let {
                            NexoThemeEngine.createAdaptivePalette(it)
                        }

                        Handler(Looper.getMainLooper()).post {
                            if (!isActive.get()) return@post
                            if (newPalette != null) {
                                NexoPreferences.saveAutomaticPalette(context, newPalette)
                                activePalette = newPalette

                                Toast.makeText(
                                    context,
                                    "NEXO Adaptive Glass actualizado.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "No se pudieron extraer colores de esa imagen.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    } catch (error: Exception) {
                        Handler(Looper.getMainLooper()).post {
                            if (!isActive.get()) return@post
                            Toast.makeText(
                                context,
                                "No se pudo procesar la fotografía.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            } catch (_: RejectedExecutionException) {
                // El ejecutor ya se cerró; se descarta la solicitud.
            }
        }
    }

    CompositionLocalProvider(LocalNexoPalette provides activePalette) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = activePalette.primary,
                background = activePalette.background,
                surface = activePalette.surface,
                onBackground = activePalette.text,
                onSurface = activePalette.text
            )
        ) {
            NexoApp(
                onAppearanceModeChange = { mode ->
                    when (mode) {
                        NexoPreferences.ORIGINAL -> {
                            activePalette = NexoPalette.Original
                        }
                        NexoPreferences.AUTOMATIC -> {
                            activePalette =
                                NexoPreferences.getSavedPalette(context)
                                    ?: NexoPalette.Original
                        }
                        NexoPreferences.CUSTOM -> {
                            // Conserva la paleta actual hasta implementar el editor.
                        }
                    }
                },
                onChooseImage = {
                    imagePicker.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                }
            )
        }
    }
}

@Composable
fun NexoApp(
    onChooseImage: () -> Unit,
    onAppearanceModeChange: (String) -> Unit
) {
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf("Chats") }
    var selectedChat by remember { mutableStateOf<Chat?>(null) }
    var showingArchivedChats by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var pendingPhoneContact by remember { mutableStateOf<NexoContact?>(null) }
    var contactsLoadError by remember { mutableStateOf<String?>(null) }

    val contacts = remember { mutableStateListOf<NexoContact>() }
    val phoneContacts = remember { mutableStateListOf<NexoContact>() }
    var phoneContactsLoadError by remember { mutableStateOf<String?>(null) }
    var hasReadContactsPermission by remember {
        mutableStateOf(ContactsManager.hasReadPermission(context))
    }

    val chatRepository = remember(context) {
        NexoChatRepository(context)
    }

    val conversationEntities by chatRepository
        .observeActiveConversations()
        .collectAsState(initial = emptyList())

    val archivedConversationEntities by chatRepository
        .observeArchivedConversations()
        .collectAsState(initial = emptyList())

    val chats = remember(conversationEntities) {
        conversationEntities.map { conversation ->
            Chat(
                name = conversation.name,
                message = conversation.lastMessage,
                time = if (conversation.lastMessageAt > 0L) {
                    android.text.format.DateFormat.format(
                        "HH:mm",
                        java.util.Date(conversation.lastMessageAt)
                    ).toString()
                } else {
                    ""
                },
                initials = conversation.initials,
                id = conversation.id
            )
        }
    }

    val archivedChats = remember(archivedConversationEntities) {
        archivedConversationEntities.map { conversation ->
            Chat(
                name = conversation.name,
                message = conversation.lastMessage,
                time = if (conversation.lastMessageAt > 0L) {
                    android.text.format.DateFormat.format(
                        "HH:mm",
                        java.util.Date(conversation.lastMessageAt)
                    ).toString()
                } else {
                    ""
                },
                initials = conversation.initials,
                id = conversation.id
            )
        }
    }

    val appScope = rememberCoroutineScope()

    fun refreshContacts() {
        try {
            val loadedContacts = ContactsManager.getSavedContacts(context)
            contacts.clear()
            contacts.addAll(loadedContacts)
            contactsLoadError = null
        } catch (error: Exception) {
            contactsLoadError = error.message
                ?: "No se pudieron leer los contactos guardados."
        }
    }

    fun refreshPhoneContacts() {
        try {
            val loadedContacts = ContactsManager.readPhoneContacts(context)
            phoneContacts.clear()
            phoneContacts.addAll(loadedContacts)
            phoneContactsLoadError = null
        } catch (error: Exception) {
            phoneContactsLoadError = error.message
                ?: "No se pudo consultar la agenda del teléfono."
        }
    }

    fun savePendingPhoneContact() {
        val contact = pendingPhoneContact ?: return
        val saved = ContactsManager.saveInPhone(
            context,
            contact.name,
            contact.phone
        )
        Toast.makeText(
            context,
            if (saved) "Contacto guardado en la agenda del teléfono."
            else "No se pudo guardar en la agenda. Comprueba los permisos.",
            Toast.LENGTH_LONG
        ).show()
        pendingPhoneContact = null
    }

    val writePermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                savePendingPhoneContact()
            } else {
                pendingPhoneContact = null
                Toast.makeText(
                    context,
                    "El contacto quedó guardado en NEXO, pero no en la agenda.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    val readPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasReadContactsPermission = granted
            if (granted) {
                refreshPhoneContacts()
                val pending = pendingPhoneContact
                if (pending != null) {
                    if (ContactsManager.hasWritePermission(context)) {
                        savePendingPhoneContact()
                    } else {
                        writePermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)
                    }
                }
            } else {
                pendingPhoneContact = null
                Toast.makeText(
                    context,
                    "No se concedió acceso a la agenda. Puedes seguir usando NEXO.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    LaunchedEffect(Unit) {
        try {
            chatRepository.expirePendingMessages()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // La caducidad no debe bloquear la carga inicial.
        }
        refreshContacts()
        if (ContactsManager.hasReadPermission(context)) {
            refreshPhoneContacts()
        }
    }

    LaunchedEffect(chatRepository) {
        while (true) {
            try {
                val archiveDelay = NexoPreferences.getAutoArchiveDelay(context)
                if (archiveDelay != NexoPreferences.NEVER_AUTO_ARCHIVE) {
                    chatRepository.archiveInactiveConversations(archiveDelay)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Un fallo del archivado no debe cerrar la aplicación.
            }

            delay(15L * 60L * 1000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        DeepBlue,
                        Night,
                        Night.copy(alpha = 0.88f)
                    )
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectedChat == null) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                    "Chats" -> {
                        if (showingArchivedChats) {
                            ArchivedChatsScreen(
                                chats = archivedChats,
                                onBack = { showingArchivedChats = false },
                                onOpenChat = { selectedChat = it },
                                onRestore = { chat ->
                                    appScope.launch {
                                        chatRepository.restoreConversation(chat.id)
                                    }
                                }
                            )
                        } else {
                            ChatHome(
                                chats = chats,
                                search = search,
                                onSearch = { search = it },
                                onOpenChat = { selectedChat = it },
                                onAddContact = { selectedTab = "Contactos" },
                                onShowArchived = { showingArchivedChats = true }
                            )
                        }
                    }

                    "Contactos" -> {
                        ContactsScreen(
                            contacts = contacts,
                            phoneContacts = phoneContacts,
                            hasReadPermission = hasReadContactsPermission,
                            contactsLoadError = contactsLoadError,
                            phoneContactsLoadError = phoneContactsLoadError,
                            onRequestPhoneContacts = {
                                if (ContactsManager.hasReadPermission(context)) {
                                    refreshPhoneContacts()
                                } else {
                                    readPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                }
                            },
                            onImportContact = { contact ->
                                try {
                                    ContactsManager.saveInNexo(
                                        context,
                                        contact.name,
                                        contact.phone
                                    )
                                    refreshContacts()
                                    Toast.makeText(
                                        context,
                                        "Contacto importado o ya existente en NEXO.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } catch (error: Exception) {
                                    Toast.makeText(
                                        context,
                                        error.message ?: "No se pudo importar el contacto.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            onAddContact = { name, phone, alsoSaveInPhone ->
                                try {
                                    val saved = ContactsManager.saveInNexo(
                                        context,
                                        name,
                                        phone
                                    )
                                    refreshContacts()
                                    Toast.makeText(
                                        context,
                                        "Contacto guardado en NEXO.",
                                        Toast.LENGTH_SHORT
                                    ).show()

                                    if (alsoSaveInPhone) {
                                        pendingPhoneContact = saved
                                        when {
                                            !ContactsManager.hasReadPermission(context) ->
                                                readPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)

                                            !ContactsManager.hasWritePermission(context) ->
                                                writePermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)

                                            else -> savePendingPhoneContact()
                                        }
                                    }
                                } catch (error: Exception) {
                                    Toast.makeText(
                                        context,
                                        error.message ?: "No se pudo guardar el contacto.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            onSelectContact = { contact ->
                                appScope.launch {
                                    try {
                                        chatRepository.ensureConversation(contact)
                                        selectedChat = Chat(
                                            name = contact.name,
                                            message = "Todavía no hay mensajes",
                                            time = "",
                                            initials = contact.name.firstOrNull()?.uppercase() ?: "N",
                                            id = contact.id
                                        )
                                    } catch (error: Exception) {
                                        Toast.makeText(
                                            context,
                                            error.message ?: "No se pudo abrir la conversación.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        )
                    }

                    "Conexiones" -> SimplePage(
                        "Dispositivos cercanos",
                        "Bluetooth BLE y Wi-Fi Direct\n\nLos servicios de conexión se implementarán en la siguiente etapa."
                    )

                    "Ajustes" -> SettingsScreen(
                        onChooseImage = onChooseImage,
                        onAppearanceModeChange = onAppearanceModeChange
                    )

                    "Perfil" -> ProfileScreen()

                    else -> SimplePage(
                        "NEXO",
                        "Selecciona una sección"
                    )
                }
                }
                BottomNavigation(
                    selected = selectedTab,
                    onSelect = { selectedTab = it }
                )
            } else {
                ChatScreen(
                    chat = selectedChat!!,
                    repository = chatRepository,
                    onBack = { selectedChat = null },
                    onSend = { message ->
                        val conversationId = selectedChat?.id
                            ?: throw IllegalStateException("No se encontró la conversación.")
                        check(conversationId.isNotBlank()) {
                            "El identificador de conversación no es válido."
                        }
                        chatRepository.sendMessage(conversationId, message)
                    }
                )
            }
        }
    }
}

@Composable
fun ChatHome(
    chats: List<Chat>,
    search: String,
    onSearch: (String) -> Unit,
    onOpenChat: (Chat) -> Unit,
    onAddContact: () -> Unit,
    onShowArchived: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "NEXO",
                    color = White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 5.sp
                )
                Text(
                    "TU RED. SIN INTERNET.",
                    color = Cyan,
                    fontSize = 10.sp,
                    letterSpacing = 2.sp
                )
            }
            GlassPanel(
                modifier = Modifier
                    .size(48.dp)
                    .clickable { onAddContact() },
                shape = CircleShape
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("＋", color = Cyan, fontSize = 27.sp)
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Tus conversaciones", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Mensajes entre dispositivos cercanos", color = Muted, fontSize = 12.sp)
            }
            Text("●", color = Color(0xFF51E0B0), fontSize = 11.sp)
            Spacer(Modifier.width(5.dp))
            Text("LOCAL", color = Cyan, fontSize = 10.sp, letterSpacing = 1.sp)
        }

        Spacer(Modifier.height(14.dp))

        GlassPanel(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onShowArchived() },
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("▣", color = Cyan, fontSize = 19.sp)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Conversaciones archivadas",
                    modifier = Modifier.weight(1f),
                    color = White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text("›", color = Cyan, fontSize = 22.sp)
            }
        }

        Spacer(Modifier.height(20.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("⌕", color = Cyan, fontSize = 23.sp)
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = search,
                    onValueChange = onSearch,
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = White,
                        fontSize = 14.sp
                    ),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box {
                            if (search.isEmpty()) {
                                Text("Buscar conversaciones...", color = Muted, fontSize = 14.sp)
                            }
                            inner()
                        }
                    }
                )
            }
        }

        Spacer(Modifier.height(25.dp))

        Text(
            "MENSAJES RECIENTES",
            color = Cyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(11.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            items(chats.filter {
                it.name.contains(search, ignoreCase = true) ||
                    it.message.contains(search, ignoreCase = true)
            }) { chat ->
                ChatRow(chat = chat, onClick = { onOpenChat(chat) })
            }
        }
    }
}

@Composable
fun ArchivedChatsScreen(
    chats: List<Chat>,
    onBack: () -> Unit,
    onOpenChat: (Chat) -> Unit,
    onRestore: (Chat) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "‹ Volver",
                modifier = Modifier.clickable { onBack() },
                color = Cyan,
                fontSize = 14.sp
            )
            Spacer(Modifier.width(18.dp))
            Text(
                "Archivados",
                color = White,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            "Tus conversaciones archivadas siguen guardadas.",
            color = Muted,
            fontSize = 12.sp
        )

        Spacer(Modifier.height(22.dp))

        if (chats.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "No tienes conversaciones archivadas.",
                    color = Muted,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(chats, key = { it.id }) { chat ->
                    Column {
                        ChatRow(
                            chat = chat,
                            onClick = { onOpenChat(chat) }
                        )
                        Text(
                            "Restaurar conversación",
                            modifier = Modifier
                                .align(Alignment.End)
                                .clickable { onRestore(chat) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            color = Cyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChatRow(chat: Chat, onClick: () -> Unit) {
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp)
    ) {
        Row(
            modifier = Modifier.padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(53.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(chat.color, chat.color.copy(alpha = 0.45f))
                        ),
                        CircleShape
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(chat.initials, color = White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(chat.name, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Text(chat.message, color = Muted, fontSize = 12.sp, maxLines = 1)
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(chat.time, color = Muted, fontSize = 10.sp)
                Spacer(Modifier.height(8.dp))
                if (chat.unread > 0) {
                    Box(
                        modifier = Modifier
                            .background(Cyan, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text("${chat.unread}", color = Night, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ChatScreen(
    chat: Chat,
    repository: NexoChatRepository,
    onBack: () -> Unit,
    onSend: suspend (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages by remember(chat.id, repository) {
        repository.observeMessages(chat.id)
    }.collectAsState(initial = emptyList())

    LaunchedEffect(chat.id, repository) {
        while (true) {
            try {
                repository.expirePendingMessages()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Se volverá a comprobar en el siguiente ciclo.
            }
            delay(60_000L)
        }
    }

    val messageListState = rememberLazyListState()

    LaunchedEffect(chat.id, messages.size) {
        if (messages.isNotEmpty()) {
            messageListState.animateScrollToItem(messages.lastIndex)
        }
    }

    var draft by remember { mutableStateOf("") }
    var sending by remember(chat.id) { mutableStateOf(false) }
    var backgroundRevision by remember(chat.id) { mutableIntStateOf(0) }
    var backgroundBitmap by remember(chat.id) { mutableStateOf<ImageBitmap?>(null) }
    var backgroundAvailable by remember(chat.id) { mutableStateOf(false) }
    var backgroundMenuExpanded by remember { mutableStateOf(false) }
    var backgroundBusy by remember(chat.id) { mutableStateOf(false) }

    val backgroundPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (chat.id.isBlank()) {
                Toast.makeText(
                    context,
                    "Esta conversación no tiene un identificador válido.",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                scope.launch {
                    backgroundBusy = true
                    try {
                        val saved = withContext(Dispatchers.IO) {
                            NexoChatBackgrounds.saveBackground(context, chat.id, uri)
                        }
                        if (saved) {
                            backgroundRevision++
                        } else {
                            Toast.makeText(
                                context,
                                "No se pudo guardar el fondo.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } finally {
                        backgroundBusy = false
                    }
                }
            }
        }
    }

    LaunchedEffect(chat.id, backgroundRevision) {
        val path = withContext(Dispatchers.IO) {
            if (chat.id.isBlank()) null
            else NexoChatBackgrounds.getBackgroundPath(context, chat.id)
        }

        backgroundAvailable = path != null

        backgroundBitmap = if (path == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val bounds = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeFile(path, bounds)

                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    null
                } else {
                    var sampleSize = 1
                    while (
                        maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 1600
                    ) {
                        sampleSize *= 2
                    }

                    BitmapFactory.decodeFile(
                        path,
                        BitmapFactory.Options().apply {
                            inSampleSize = sampleSize
                        }
                    )?.asImageBitmap()
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        backgroundBitmap?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = "Fondo de la conversación",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "‹",
                    color = Cyan,
                    fontSize = 36.sp,
                    modifier = Modifier.clickable { onBack() }
                )
                Spacer(Modifier.width(12.dp))

                Box(
                    modifier = Modifier
                        .size(43.dp)
                        .background(chat.color, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        chat.initials,
                        color = White,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        chat.name,
                        color = White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Text(
                        "Conversación local",
                        color = Cyan,
                        fontSize = 11.sp
                    )
                }

                Box {
                    Text(
                        if (backgroundBusy) "…" else "⋮",
                        color = White,
                        fontSize = 27.sp,
                        modifier = Modifier.clickable(enabled = !backgroundBusy) {
                            backgroundMenuExpanded = true
                        }
                    )

                    DropdownMenu(
                        expanded = backgroundMenuExpanded,
                        onDismissRequest = { backgroundMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Cambiar fondo") },
                            onClick = {
                                backgroundMenuExpanded = false
                                if (chat.id.isBlank()) {
                                    Toast.makeText(
                                        context,
                                        "Esta conversación no tiene un identificador válido.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    backgroundPicker.launch(
                                        PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                }
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Quitar fondo") },
                            enabled = backgroundAvailable,
                            onClick = {
                                backgroundMenuExpanded = false
                                scope.launch {
                                    backgroundBusy = true
                                    try {
                                        val removed = withContext(Dispatchers.IO) {
                                            NexoChatBackgrounds.removeBackground(
                                                context,
                                                chat.id
                                            )
                                        }
                                        if (removed) {
                                            backgroundRevision++
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "No se pudo quitar el fondo.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    } finally {
                                        backgroundBusy = false
                                    }
                                }
                            }
                        )
                    }
                }
            }

            HorizontalDivider(color = GlassLine)

            LazyColumn(
                state = messageListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Text(
                            "Todavía no hay mensajes. Envía el primero cuando quieras.",
                            color = Muted,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(messages, key = { message -> message.id }) { message ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (message.isOutgoing) {
                                Arrangement.End
                            } else {
                                Arrangement.Start
                            }
                        ) {
                            GlassPanel(
                                modifier = Modifier.widthIn(max = 290.dp),
                                shape = RoundedCornerShape(18.dp),
                                tint = if (message.isOutgoing) {
                                    Cyan.copy(alpha = 0.22f)
                                } else {
                                    DeepBlue
                                }
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        message.content,
                                        color = White,
                                        fontSize = 14.sp
                                    )

                                    if (message.isOutgoing) {
                                        val statusLabel = when (message.deliveryStatus) {
                                            MessageDeliveryStatus.LOCAL ->
                                                "Guardado en este dispositivo"
                                            MessageDeliveryStatus.PENDING ->
                                                "En cola · esperando conexión"
                                            MessageDeliveryStatus.SENT ->
                                                "Enviado · esperando confirmación"
                                            MessageDeliveryStatus.DELIVERED ->
                                                "Entregado"
                                            MessageDeliveryStatus.EXPIRED ->
                                                "Caducado · no entregado"
                                            else -> "Estado desconocido"
                                        }

                                        Text(
                                            statusLabel,
                                            color = Muted,
                                            fontSize = 10.sp,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            GlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                shape = RoundedCornerShape(28.dp)
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = 16.dp,
                        vertical = 12.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        enabled = !sending,
                        modifier = Modifier.weight(1f),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = White,
                            fontSize = 14.sp
                        ),
                        decorationBox = { inner ->
                            Box {
                                if (draft.isEmpty()) {
                                    Text(
                                        "Escribe un mensaje...",
                                        color = Muted,
                                        fontSize = 14.sp
                                    )
                                }
                                inner()
                            }
                        }
                    )

                    Spacer(Modifier.width(10.dp))

                    Box(
                        modifier = Modifier
                            .background(Cyan, CircleShape)
                            .clickable(enabled = !sending && draft.isNotBlank()) {
                                val messageToSend = draft.trim()
                                if (messageToSend.isNotEmpty() && !sending) {
                                    scope.launch {
                                        sending = true
                                        try {
                                            onSend(messageToSend)
                                            draft = ""
                                        } catch (error: Exception) {
                                            Toast.makeText(
                                                context,
                                                error.message ?: "No se pudo guardar el mensaje.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } finally {
                                            sending = false
                                        }
                                    }
                                }
                            }
                            .padding(
                                horizontal = 15.dp,
                                vertical = 9.dp
                            )
                    ) {
                        Text(
                            "➤",
                            color = Night,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SimplePage(title: String, description: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(22.dp)
    ) {
        Spacer(Modifier.height(22.dp))
        Text("NEXO", color = Cyan, fontSize = 13.sp, letterSpacing = 4.sp)
        Spacer(Modifier.height(28.dp))
        Text(title, color = White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text(
                description,
                color = Muted,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier.padding(20.dp)
            )
        }
    }
}

@Composable
fun BottomNavigation(selected: String, onSelect: (String) -> Unit) {
    val tabs = listOf(
        "Chats" to "◉",
        "Contactos" to "♙",
        "Conexiones" to "⌁",
        "Perfil" to "◎",
        "Ajustes" to "⚙"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .background(
                DeepBlue.copy(alpha = 0.88f),
                RoundedCornerShape(25.dp)
            )
            .border(1.dp, GlassLine, RoundedCornerShape(25.dp))
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        tabs.forEach { (name, symbol) ->
            Column(
                modifier = Modifier
                    .clickable { onSelect(name) }
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(symbol, color = if (selected == name) Cyan else Muted, fontSize = 21.sp)
                Text(
                    name,
                    color = if (selected == name) Cyan else Muted,
                    fontSize = 9.sp
                )
            }
        }
    }
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(20.dp),
    tint: Color? = null,
    content: @Composable () -> Unit
) {
    val panelColor = tint ?: DeepBlue
    val panelBackground = Night

    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    listOf(
                        panelColor.copy(alpha = 0.66f),
                        panelColor.copy(alpha = 0.30f),
                        panelBackground.copy(alpha = 0.72f)
                    )
                ),
                shape
            )
            .border(1.dp, GlassLine, shape)
    ) {
        content()
    }
}
