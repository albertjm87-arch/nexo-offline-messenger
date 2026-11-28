package com.nexo.messenger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ContactsWhite = Color(0xFFF2F7FF)
private val ContactsCyan = Color(0xFF75D7FF)
private val ContactsMuted = Color(0xFF9CB2CC)
private val ContactsLine = Color(0xFF8CCFFF).copy(alpha = 0.22f)

@Composable
fun ContactsScreen(
    contacts: List<NexoContact>,
    phoneContacts: List<NexoContact>,
    hasReadPermission: Boolean,
    contactsLoadError: String?,
    phoneContactsLoadError: String?,
    onRequestPhoneContacts: () -> Unit,
    onImportContact: (NexoContact) -> Unit,
    onAddContact: (String, String, Boolean) -> Unit,
    onSelectContact: (NexoContact) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showPhoneContacts by remember { mutableStateOf(false) }

    val filteredContacts = contacts.filter {
        it.name.contains(search, ignoreCase = true) ||
            it.phone.contains(search, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(22.dp))

        Text(
            "NEXO",
            color = ContactsCyan,
            fontSize = 13.sp,
            letterSpacing = 4.sp
        )

        Spacer(Modifier.height(22.dp))

        Text(
            "Mis contactos",
            color = ContactsWhite,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "Personas guardadas en tu red NEXO",
            color = ContactsMuted,
            fontSize = 12.sp
        )

        Spacer(Modifier.height(20.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Buscar por nombre o teléfono") },
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = ContactsWhite,
                unfocusedTextColor = ContactsWhite,
                focusedBorderColor = ContactsCyan,
                unfocusedBorderColor = ContactsLine,
                cursorColor = ContactsCyan
            )
        )

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF155A91)
                )
            ) {
                Text("+ Agregar")
            }

            OutlinedButton(
                onClick = {
                    showPhoneContacts = true
                    if (!hasReadPermission) {
                        onRequestPhoneContacts()
                    }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = ContactsCyan
                )
            ) {
                Text("Importar")
            }
        }

        Spacer(Modifier.height(22.dp))

        Text(
            "CONTACTOS GUARDADOS · ${contacts.size}",
            color = ContactsCyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            if (contactsLoadError != null) {
                item(key = "contacts-load-error") {
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        tint = Color(0xFF713B42)
                    ) {
                        Text(
                            "No se pudieron leer los contactos guardados. Tus datos existentes se han conservado.",
                            color = Color.White,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            }

            if (filteredContacts.isEmpty() && contactsLoadError == null) {
                item(key = "empty-contacts") {
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            if (contacts.isEmpty()) {
                                "Todavía no tienes contactos guardados. Agrega uno o importa contactos de tu teléfono."
                            } else {
                                "No se encontraron contactos."
                            },
                            color = ContactsMuted,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(filteredContacts, key = { it.id }) { contact ->
                    ContactItem(
                        contact = contact,
                        onClick = { onSelectContact(contact) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddContactDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, phone, saveInPhone ->
                onAddContact(name, phone, saveInPhone)
                showAddDialog = false
            }
        )
    }

    if (showPhoneContacts) {
        PhoneContactsDialog(
            contacts = phoneContacts,
            hasReadPermission = hasReadPermission,
            phoneContactsLoadError = phoneContactsLoadError,
            onDismiss = { showPhoneContacts = false },
            onRequestPermission = onRequestPhoneContacts,
            onImport = onImportContact
        )
    }
}

@Composable
private fun ContactItem(
    contact: NexoContact,
    onClick: () -> Unit
) {
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(Color(0xFF155A91), CircleShape)
                    .border(1.dp, ContactsLine, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    contact.name.firstOrNull()?.uppercase() ?: "?",
                    color = ContactsWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                )
            }

            Spacer(Modifier.width(13.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    contact.name,
                    color = ContactsWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    contact.phone,
                    color = ContactsMuted,
                    fontSize = 12.sp
                )
            }

            Text("›", color = ContactsCyan, fontSize = 27.sp)
        }
    }
}

@Composable
private fun AddContactDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var saveInPhone by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo contacto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Número de teléfono") },
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = saveInPhone,
                        onCheckedChange = { saveInPhone = it }
                    )
                    Text(
                        "Guardar también en la agenda del teléfono",
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && phone.isNotBlank(),
                onClick = { onSave(name.trim(), phone.trim(), saveInPhone) }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun PhoneContactsDialog(
    contacts: List<NexoContact>,
    hasReadPermission: Boolean,
    phoneContactsLoadError: String?,
    onDismiss: () -> Unit,
    onRequestPermission: () -> Unit,
    onImport: (NexoContact) -> Unit
) {
    var search by remember { mutableStateOf("") }

    val filteredContacts = contacts.filter {
        it.name.contains(search, ignoreCase = true) ||
            it.phone.contains(search, ignoreCase = true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agenda del teléfono") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasReadPermission && phoneContactsLoadError == null) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text("Buscar por nombre o teléfono")
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ContactsWhite,
                            unfocusedTextColor = ContactsWhite,
                            focusedBorderColor = ContactsCyan,
                            unfocusedBorderColor = ContactsLine,
                            cursorColor = ContactsCyan
                        )
                    )
                }

                when {
                    !hasReadPermission -> {
                        Text("NEXO necesita permiso para consultar los contactos de tu teléfono.")
                    }
                    phoneContactsLoadError != null -> {
                        Text(
                            "No se pudo consultar la agenda. Comprueba el permiso e inténtalo de nuevo."
                        )
                    }
                    contacts.isEmpty() -> {
                        Text("No se encontraron contactos con número de teléfono.")
                    }
                    filteredContacts.isEmpty() -> {
                        Text("No se encontraron contactos que coincidan con la búsqueda.")
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredContacts, key = { it.id + it.phone }) { contact ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onImport(contact) }
                                        .padding(vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(contact.name, fontWeight = FontWeight.Bold)
                                        Text(
                                            contact.phone,
                                            color = ContactsMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Text("＋", color = ContactsCyan, fontSize = 22.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!hasReadPermission) {
                TextButton(onClick = onRequestPermission) {
                    Text("Dar permiso")
                }
            } else if (phoneContactsLoadError != null) {
                TextButton(onClick = onRequestPermission) {
                    Text("Reintentar")
                }
            }
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}
